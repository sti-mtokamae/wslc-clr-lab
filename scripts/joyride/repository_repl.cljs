(ns repository-repl
  (:require ["vscode" :as vscode]
            ["fs" :as fs]
            ["path" :as path]
            ["child_process" :as child-process]
            [clojure.string :as str]
            [joyride.core :as joyride]))

(defn fail! [message]
  (throw (js/Error. message)))

(defn repository-root [file-path]
  (let [absolute (path/resolve file-path)
        start (if (.isDirectory (fs/statSync absolute))
                absolute
                (path/dirname absolute))]
    (loop [directory start]
      (cond
        (fs/existsSync (path/join directory ".git")) (fs/realpathSync directory)
        (= directory (path/dirname directory))
        (fail! "No Git repository found for this file. Open a source or configuration file in the intended clone.")
        :else (recur (path/dirname directory))))))

(defn inside-repository? [repository directory]
  (let [relative (path/relative repository directory)]
    (and (not (path/isAbsolute relative))
         (not= relative "..")
         (not (str/starts-with? relative (str ".." path/sep))))))

(defn resolve-sequence [repository sequence]
  (let [segments (:projectRootPath sequence)]
    (when-not (and (string? (:name sequence))
                   (string? (:projectType sequence))
                   (vector? segments) (seq segments)
                   (every? string? segments))
      (fail! "Each REPL sequence needs name, projectType and projectRootPath."))
    (let [directory (fs/realpathSync (apply path/resolve repository segments))]
      (when-not (and (.isDirectory (fs/statSync directory))
                     (inside-repository? repository directory)
                     (= "" (path/relative repository (repository-root directory))))
        (fail! "REPL project root must belong to the selected Git repository."))
      (assoc sequence :projectRootPath [directory]))))

(def ^:private clr-star-targets
  {["app-projects" "clr-star-bridge"]
   {:kind "backend" :label "Connect to running CLR Star Bridge backend"
    :guide "app-projects/clr-star-bridge/README.md"}
   ["app-projects" "clr-star-bridge" "browser"]
   {:kind "frontend" :label "Connect to running CLR Star Bridge frontend"
    :guide "app-projects/clr-star-bridge/browser/README.md"}})

(defn- jack-in-plan [repository config-file sequence]
  {:launcher/repository repository
   :launcher/config-file config-file
   :launcher/sequence (resolve-sequence repository sequence)})

(defn- connection-plan [plan target]
  (let [sequence (:launcher/sequence plan)
        options (select-keys sequence [:name :projectType :projectRootPath :cljsType
                                       :replSessionNames :menuSelections])]
    (assoc plan
           :launcher/target target
           :launcher/sequence
           (if (= "backend" (:kind target))
             (assoc options :projectType "generic" :cljsType "none")
             options))))

(defn plans-for-file [file-path]
  (let [repository (repository-root file-path)
        config-file (path/join repository ".vscode" "settings.json")
        config (when (fs/existsSync config-file)
                 (js->clj (js/JSON.parse (fs/readFileSync config-file "utf8"))
                          :keywordize-keys true))
        sequences (:calva.replConnectSequences config)
        launcher (path/join repository "scripts" "joyride" "inspect-clr-star-listener.ps1")]
    (when-not (and (vector? sequences) (seq sequences))
      (fail! "No Calva REPL definitions here. Open a source or configuration file in the intended clone."))
    (let [plans (mapv (partial jack-in-plan repository config-file) sequences)
          targets (when (fs/existsSync launcher)
                    (map #(get clr-star-targets (:projectRootPath %)) sequences))]
      (into plans (keep (fn [[plan target]]
                         (when target (connection-plan plan target)))
                       (map vector plans targets))))))

(defn- inspect-listener [plan]
  (let [script (path/join (:launcher/repository plan) "scripts" "joyride"
                          "inspect-clr-star-listener.ps1")
        root (first (get-in plan [:launcher/sequence :projectRootPath]))
        target (get-in plan [:launcher/target :kind])
        args #js ["-NoProfile" "-NonInteractive" "-File" script
                  "-ProjectRoot" root "-Target" target]
        result (try
                 (child-process/execFileSync
                   "pwsh" args #js {:encoding "utf8" :timeout 15000 :windowsHide true})
                 (catch :default error
                   (fail! (or (some-> (.-stderr error) str str/trim not-empty)
                              (.-message error)))))
        {:keys [host port pid] :as listener}
        (js->clj (js/JSON.parse result) :keywordize-keys true)]
    (when-not (and (= "127.0.0.1" host) (integer? port) (<= 1 port 65535)
                   (integer? pid) (pos? pid))
      (fail! "The listener check did not return a verified loopback endpoint and PID."))
    listener))

(defn- calva-repl-api [extension]
  (let [api (some-> extension .-exports .-v1 .-repl)]
    (when-not (fn? (some-> api .-listConnections))
      (fail! "Calva does not expose its connection inventory. Check the installed Calva version."))
    api))

(defn- list-connections [extension]
  (let [api (calva-repl-api extension)
        connections (.listConnections api)]
    (when-not (array? connections)
      (fail! "Calva returned an unavailable connection inventory."))
    (js->clj connections :keywordize-keys true)))

(defn- connection-root [project-root]
  (when (and (string? project-root) (not (str/blank? project-root)))
    (let [uri (vscode/Uri.parse project-root)]
      (when (= "file" (.-scheme uri))
        (let [directory (.-fsPath uri)]
          (if (fs/existsSync directory)
            (fs/realpathSync directory)
            directory))))))

(defn- connection-overlap [connection root {:keys [host port]}]
  (let [{:keys [projectRoot clientKey] :as info} connection
        actual-root (connection-root projectRoot)
        actual-port (str (:port info))
        same-root? (and actual-root (= "" (path/relative root actual-root)))
        same-port? (= (str port) actual-port)]
    (when (or same-root? same-port? (nil? actual-root)
              (not (re-matches #"[0-9]+" actual-port)))
      [connection (and same-root? same-port? (= host (:host info))
                       (string? clientKey) (not (str/blank? clientKey)))])))

(defn- check-connection [connections root listener]
  (let [related (keep #(connection-overlap % root listener) connections)]
    (when (seq related)
      (let [[[connection matches?]] related]
        (if (and (= 1 (count related)) matches?)
          connection
          (fail! (str "Calva has an ambiguous connection for this project or port ("
                      (str/join ", " (map #(or (:clientKey (first %)) "unknown client") related))
                      "). Check REPL Sessions and the current listener before connecting.")))))))

(defn- check-browser-build! [extension plan connection]
  (when (= "frontend" (get-in plan [:launcher/target :kind]))
    (let [api (calva-repl-api extension)
          sessions (when (fn? (.-listSessions api)) (.listSessions api))]
      (when-not (array? sessions)
        (fail! "Calva does not expose its session inventory. Check the browser build in REPL Sessions."))
      (when-not (some #(and (= (:clientKey connection) (:clientKey %))
                            (= "cljs" (:replType %))
                            (= ":browser" (:currentlyConnectedCljsBuild %)))
                       (js->clj sessions :keywordize-keys true))
        (fail! "Calva has this endpoint, but its :browser CLJS session is unavailable. Check the build and runtime in REPL Sessions.")))))

(defn- report-connection [action extension plan listener connection]
  (check-browser-build! extension plan connection)
  (let [{:keys [host port pid]} listener
        {:keys [clientKey replSessionKeys]} connection]
    (vscode/window.showInformationMessage
      (str "CLR Star Bridge " action " " clientKey " ("
           (str/join ", " replSessionKeys) ") at " host ":" port " · PID " pid))
    {:launcher/action action
     :launcher/repository (:launcher/repository plan)
     :launcher/project-root (get-in plan [:launcher/sequence :projectRootPath])
     :launcher/connection connection
     :launcher/listener listener}))

(defonce ^:private connecting? (atom false))

(defn- ^:async connect-plan! [plan extension]
  (let [guide (path/join (:launcher/repository plan) (get-in plan [:launcher/target :guide]))]
    (when-not (compare-and-set! connecting? false true)
      (fail! "A CLR Star Bridge connection request is already in progress."))
    (try
      (let [{:keys [host port] :as listener} (inspect-listener plan)
            sequence (:launcher/sequence plan)
            root (first (:projectRootPath sequence))]
        (if-let [connection (check-connection (list-connections extension) root listener)]
          (report-connection "reused" extension plan listener connection)
          (do
            (await (vscode/commands.executeCommand
                     "calva.connect" (clj->js {:host host :port (str port) :connectSequence sequence})))
            (if-let [connection (check-connection (list-connections extension) root listener)]
              (report-connection "connected" extension plan listener connection)
              (fail! "Calva did not register this connection. Check Calva's connection log.")))))
      (catch :default error
        (fail! (str (.-message error) " See " guide ".")))
      (finally (reset! connecting? false)))))

(defn active-file []
  (let [uri (some-> vscode/window.activeTextEditor .-document .-uri)]
    (when-not (= "file" (some-> uri .-scheme))
      (fail! "Open a file in the target repository first."))
    (when (= ".calva-repl" (path/extname (.-fsPath uri)))
      (fail! "Open a source or configuration file in the target repository, not REPL output."))
    (.-fsPath uri)))

(defn ^:async choose-plan! [plans]
  (if (= 1 (count plans))
    (first plans)
    (let [items (map-indexed
                  (fn [index plan]
                    {:label (or (get-in plan [:launcher/target :label])
                                (get-in plan [:launcher/sequence :name]))
                     :description (:launcher/repository plan)
                     :index index})
                  plans)
          picked (await (vscode/window.showQuickPick
                          (clj->js items)
                          #js {:placeHolder "Select this repository's REPL"}))]
      (when picked (nth plans (.-index picked))))))

(defn ^:async launch-plan! [plan]
  (when-not vscode/workspace.isTrusted
    (fail! "Trust this workspace before using the repository REPL launcher."))
  (let [extension (vscode/extensions.getExtension "betterthantomorrow.calva")]
    (when-not extension (fail! "Install Calva before using this launcher."))
    (when-not (.-isActive extension) (await (.activate extension)))
    (if (:launcher/target plan)
      (await (connect-plan! plan extension))
      (do
        (await (vscode/commands.executeCommand
                 "calva.jackIn"
                 (clj->js {:connectSequence (:launcher/sequence plan)})))
        {:launcher/repository (:launcher/repository plan)
         :launcher/project-root (get-in plan [:launcher/sequence :projectRootPath])
         :launcher/sequence-name (get-in plan [:launcher/sequence :name])}))))

(defn ^:async launch!
  ([] (await (launch! (active-file))))
  ([file-path]
   (when-let [plan (await (choose-plan! (plans-for-file file-path)))]
     (await (launch-plan! plan)))))

;; Metadata identifies this file even after REPL exploration. Node's path
;; comparison also handles Windows drive-letter casing.
(when-let [invoked (joyride/invoked-script)]
  (when (= "" (path/relative invoked (:file (meta #'launch!))))
    (.catch (launch!)
            (fn [error]
              (vscode/window.showErrorMessage
                (str "Repository REPL: " (.-message error)))))))
