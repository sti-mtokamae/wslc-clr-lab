(ns repl-targets
  (:require [babashka.fs :as fs]
            [babashka.process :as process]
            [cheshire.core :as json]
            [clojure.edn :as edn]
            [clojure.java.io :as io]
            [clojure.string :as str])
  (:import [java.io PushbackReader]
           [java.time Instant]))

(defn- reject [message details]
  (throw (ex-info message details)))

(defn- nonblank? [value]
  (and (string? value) (not (str/blank? value))))

(defn- resolve-in-clone [root relative kind]
  (when-not (and (nonblank? relative) (not (fs/absolute? relative)))
    (reject "Expected a clone-relative path." {:path relative}))
  (let [candidate (fs/path root relative)
        exists? (case kind :file fs/regular-file? :directory fs/directory?)]
    (when-not (exists? candidate)
      (reject "Referenced path does not exist or has the wrong type." {:path relative :kind kind}))
    (let [resolved (fs/real-path candidate)]
      (when-not (.startsWith resolved root)
        (reject "Referenced path leaves the selected clone." {:path relative}))
      resolved)))

(defn- read-targets [file]
  (with-open [reader (PushbackReader. (io/reader (str file) :encoding "UTF-8"))]
    (let [options {:eof ::eof}
          data (edn/read options reader)]
      (when-not (and (vector? data) (every? map? data) (= ::eof (edn/read options reader)))
        (reject "Expected one vector of REPL targets." {:file (str file)}))
      data)))

(defn- find-one [items key value description]
  (let [matches (filterv #(= value (key %)) items)]
    (when-not (= 1 (count matches))
      (reject (str "Expected one " description ".")
              {:selection value :matches (count matches)}))
    (first matches)))

(defn- connect-sequence [root project-root role {:keys [file name]}]
  (when-not (nonblank? name)
    (reject "The Calva definition needs a name." {:file file}))
  (let [settings (slurp (str (resolve-in-clone root file :file)) :encoding "UTF-8")
        definitions (:calva.replConnectSequences (json/parse-string-strict settings true))
        definition (find-one definitions :name name "Calva definition")
        segments (:projectRootPath definition)]
    (when-not (and (vector? segments) (seq segments) (every? nonblank? segments)
                   (every? #(not (fs/absolute? %)) segments)
                   (nonblank? (:projectType definition))
                   (= project-root (resolve-in-clone root (str (apply fs/path segments)) :directory)))
      (reject "Calva definition does not resolve to the target Project Root." {:name name}))
    (let [options (-> (select-keys definition [:name :projectType :cljsType :replSessionNames :menuSelections])
                      (assoc :projectRootPath [(str project-root)]))]
      (case role
        :backend (assoc options :projectType "generic" :cljsType "none")
        :frontend (do
                    (when-not (and (= "shadow-cljs" (:projectType options) (:cljsType options))
                                   (contains? #{"browser" ":browser"}
                                              (get-in options [:menuSelections :cljsDefaultBuild])))
                      (reject "Frontend Calva definition must select the shadow-cljs :browser build."
                              {:name name}))
                    options)))))

(defn resolve-target [clone target-id]
  (when-not (and (nonblank? clone) (fs/directory? clone))
    (reject "Select an existing clone directory." {:clone clone}))
  (let [root (fs/real-path clone)]
    (when-not (fs/exists? (fs/path root ".git"))
      (reject "Select the Git root of the intended clone." {:clone clone}))
    (let [targets (read-targets (resolve-in-clone root ".vscode/repl-targets.edn" :file))
          target (find-one targets :id target-id "REPL target")
          project-root (resolve-in-clone root (:project-root target) :directory)]
      (when-not (contains? #{[:backend "backend"] [:frontend "frontend"]}
                           [(:role target) (get-in target [:listener :target])])
        (reject "Expected a CLR Star Bridge backend or frontend with the matching listener probe."
                {:target-id target-id}))
      (resolve-in-clone root (get-in target [:prepare :file]) :file)
      (resolve-in-clone root (get-in target [:listener :guide]) :file)
      (assoc target
             :project-root (str project-root)
             :connect-sequence (connect-sequence root project-root (:role target) (:connect target))
             :listener-script (str (resolve-in-clone root (get-in target [:listener :file]) :file))))))

(defn- valid-time? [value]
  (and (nonblank? value)
       (try (boolean (Instant/parse value))
            (catch java.time.format.DateTimeParseException _ false))))

(defn- valid-ready? [target {:keys [host port pid reason evidence]}]
  (and (= host "127.0.0.1")
       (integer? port) (<= 1 port 65535)
       (integer? pid) (pos? pid)
       (= (:project-root target) (:projectRoot evidence))
       (= [pid port 1] ((juxt :listenerPid :recordedPort :listenerCount) evidence))
       (case (:role target)
         :backend (and (= reason "verified-loopback-listener") (= "held" (:hostLock evidence)))
         :frontend (and (= reason "verified-shadow-cljs-listener") (= pid (:recordedPid evidence))
                        (nonblank? (:executable evidence)))
         false)))

(defn- valid-stopped? [target {:keys [reason evidence]}]
  (and (= (:project-root target) (:projectRoot evidence))
       (case (:role target)
         :backend (and (= reason "idle-host-lock")
                       (= ["idle" "absent"] ((juxt :hostLock :portFile) evidence)))
         :frontend (and (= reason "shadow-cljs-process-absent")
                        (integer? (:recordedPid evidence)) (pos? (:recordedPid evidence))
                        (integer? (:recordedPort evidence)) (<= 1 (:recordedPort evidence) 65535)
                        (= [false 0 0] ((juxt :recordedPidPresent :javaProcessCount :listenerCount) evidence)))
         false)))

(defn target-response [target {:keys [state reason detail checkedAt evidence host port] :as probe}]
  (let [base {:target-id (:id target) :checked-at checkedAt :reason reason :detail detail :evidence evidence}]
    (if (and (valid-time? checkedAt) (nonblank? reason) (map? evidence))
      (cond
        (= state "unknown") (assoc base :state :unknown)
        (and (= state "stopped") (valid-stopped? target probe))
        (assoc base :state :stopped :prepare (:prepare target))
        (and (= state "ready") (valid-ready? target probe))
        (assoc base :state :ready
               :connect-args {:project-root (:project-root target)
                              :connect-sequence (:connect-sequence target)
                              :host host :port port})
        :else (assoc base :state :unknown :reason "invalid-probe-response"))
      (assoc base :state :unknown :reason "invalid-probe-response"))))

(defn- probe-listener [target]
  (let [failure (fn [detail]
                  {:state "unknown" :reason "listener-probe-failed" :detail detail
                   :checkedAt (str (Instant/now)) :evidence {:step "listener-probe"}})]
    (try
      (let [{:keys [exit out err]}
            (process/shell {:out :string :err :string :continue true}
                           "pwsh" "-NoProfile" "-NonInteractive" "-File" (:listener-script target)
                           "-ProjectRoot" (:project-root target) "-Target" (get-in target [:listener :target])
                           "-ReportStatus")]
        (if (zero? exit)
          (json/parse-string-strict out true)
          (failure (str "Listener probe exited with " exit ": " (str/trim err)))))
      (catch Exception error
        (failure (.getMessage error))))))

(defn inspect-target [clone target-id]
  (let [target (resolve-target clone target-id)]
    (target-response target (probe-listener target))))

(defn -main [& args]
  (when-not (= 2 (count args))
    (reject "Usage: bb scripts/joyride/repl_targets.clj <clone-root> <target-id>" {}))
  (prn (apply inspect-target args)))

(when (= *file* (System/getProperty "babashka.file"))
  (apply -main *command-line-args*))
