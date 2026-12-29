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

(defn- connect-options [sequence]
  (select-keys sequence [:name :projectType :projectRootPath :cljsType
                         :replSessionNames :menuSelections]))

(defn- connection-plan [plan target]
  (let [options (connect-options (:launcher/sequence plan))]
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
    (when (next related)
      (fail! (str "Calva has multiple possible connections for this project or port ("
                  (str/join ", " (map #(or (:clientKey (first %)) "unknown client") related))
                  "). Check REPL Sessions before connecting.")))
    (when-let [[{:keys [clientKey projectRoot host port] :as connection} matches?] (first related)]
      (when-not matches?
        (fail! (str "Calva connection " (or clientKey "(unknown client)")
                    " cannot be matched to the requested Project Root and endpoint. Found "
                    (pr-str {:projectRoot projectRoot :host host :port port}) "; requested "
                    (pr-str (assoc listener :project-root root)) ". Check REPL Sessions.")))
      connection)))

(defn- check-browser-build! [extension sequence connection]
  (when-let [build (and (= "shadow-cljs" (:cljsType sequence))
                        (get-in sequence [:menuSelections :cljsDefaultBuild]))]
    (let [api (calva-repl-api extension)
          sessions (when (fn? (.-listSessions api)) (.listSessions api))
          build-id (if (str/starts-with? build ":") build (str ":" build))]
      (when-not (array? sessions)
        (fail! "Calva does not expose its session inventory. Check the browser build in REPL Sessions."))
      (when-not (some #(and (= (:clientKey connection) (:clientKey %))
                            (= "cljs" (:replType %))
                             (= build-id (:currentlyConnectedCljsBuild %)))
                       (js->clj sessions :keywordize-keys true))
        (fail! (str "Calva has this endpoint, but its " build-id
                    " CLJS session is unavailable. Check REPL Sessions."))))))

(defn- report-connection [action plan listener connection]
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

(defn- assert-trusted-workspace! []
  (when-not vscode/workspace.isTrusted
    (fail! "Trust this workspace before using the repository REPL launcher.")))

(defn- ^:async activate-calva! []
  (assert-trusted-workspace!)
  (let [extension (vscode/extensions.getExtension "betterthantomorrow.calva")]
    (when-not extension (fail! "Install Calva before using this launcher."))
    (when-not (.-isActive extension) (await (.activate extension)))
    extension))

(defn ^:async connect-to-running!
  "Get a Calva connection for an already verified endpoint in this window."
  [{:keys [project-root connect-sequence host port]}]
  (when-not (and (string? project-root) (path/isAbsolute project-root)
                 (fs/existsSync project-root) (.isDirectory (fs/statSync project-root)))
    (fail! "Provide an existing absolute Project Root directory."))
  (when-not (and (string? (:name connect-sequence)) (string? (:projectType connect-sequence)))
    (fail! "Provide a Calva connect sequence with name and projectType."))
  (when-not (and (string? host) (not (str/blank? host)) (= host (str/trim host))
                 (integer? port) (<= 1 port 65535))
    (fail! "Provide the verified host and an integer port from 1 to 65535."))
  (when-not (compare-and-set! connecting? false true)
    (fail! "A REPL connection request is already in progress."))
  (try
    (let [root (fs/realpathSync project-root)
          sequence (assoc (connect-options connect-sequence) :projectRootPath [root])
          endpoint {:host host :port port}
          extension (await (activate-calva!))
          existing (check-connection (list-connections extension) root endpoint)
          connection (or existing
                         (do
                           (await (vscode/commands.executeCommand
                                    "calva.connect" (clj->js {:host host :port (str port)
                                                             :connectSequence sequence})))
                           (or (check-connection (list-connections extension) root endpoint)
                               (fail! "Calva did not register this connection. Check Calva's connection log."))))
          {:keys [clientKey replSessionKeys]} connection]
      (check-browser-build! extension sequence connection)
      (when-not (and (seq replSessionKeys)
                     (every? #(and (string? %) (not (str/blank? %))) replSessionKeys))
        (fail! (str "Calva connection " clientKey " has no usable session keys. Check REPL Sessions.")))
      {:action (if existing "reused" "connected")
       :project-root root
       :host host
       :port port
       :clientKey clientKey
       :replSessionKeys replSessionKeys
       :connection connection})
    (finally (reset! connecting? false))))

(defn- ^:async connect-plan! [plan]
  (assert-trusted-workspace!)
  (let [guide (path/join (:launcher/repository plan) (get-in plan [:launcher/target :guide]))]
    (try
      (let [listener (inspect-listener plan)
            sequence (:launcher/sequence plan)
            {:keys [action connection]} (await (connect-to-running!
                                                 (assoc listener
                                                        :project-root (first (:projectRootPath sequence))
                                                        :connect-sequence sequence)))]
        (report-connection action plan listener connection))
      (catch :default error
        (fail! (str (.-message error) " See " guide "."))))))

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
  (if (:launcher/target plan)
    (await (connect-plan! plan))
    (do
      (await (activate-calva!))
      (await (vscode/commands.executeCommand
               "calva.jackIn"
               (clj->js {:connectSequence (:launcher/sequence plan)})))
      {:launcher/repository (:launcher/repository plan)
       :launcher/project-root (get-in plan [:launcher/sequence :projectRootPath])
       :launcher/sequence-name (get-in plan [:launcher/sequence :name])})))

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
