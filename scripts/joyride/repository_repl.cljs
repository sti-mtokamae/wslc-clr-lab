(ns repository-repl
  (:require ["vscode" :as vscode]
            ["fs" :as fs]
            ["path" :as path]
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
        (= directory (path/dirname directory)) (fail! "No Git repository found for this file.")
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

(defn plans-for-file [file-path]
  (let [repository (repository-root file-path)
        config-file (path/join repository ".vscode" "settings.json")
        config (js->clj (js/JSON.parse (fs/readFileSync config-file "utf8"))
                       :keywordize-keys true)
        sequences (:calva.replConnectSequences config)]
    (when-not (and (vector? sequences) (seq sequences))
      (fail! "No calva.replConnectSequences in this repository's .vscode/settings.json."))
    (mapv (fn [sequence]
            {:launcher/repository repository
             :launcher/config-file config-file
             :launcher/sequence (resolve-sequence repository sequence)})
          sequences)))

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
                    {:label (get-in plan [:launcher/sequence :name])
                     :description (:launcher/repository plan)
                     :index index})
                  plans)
          picked (await (vscode/window.showQuickPick
                          (clj->js items)
                          #js {:placeHolder "Select this repository's REPL"}))]
      (when picked (nth plans (.-index picked))))))

(defn ^:async launch-plan! [plan]
  (when-not vscode/workspace.isTrusted
    (fail! "Trust this workspace before starting a repository REPL."))
  (let [extension (vscode/extensions.getExtension "betterthantomorrow.calva")]
    (when-not extension (fail! "Install Calva before using this launcher."))
    (when-not (.-isActive extension) (await (.activate extension)))
    (await (vscode/commands.executeCommand
             "calva.jackIn"
             (clj->js {:connectSequence (:launcher/sequence plan)})))
    {:launcher/repository (:launcher/repository plan)
     :launcher/project-root (get-in plan [:launcher/sequence :projectRootPath])
     :launcher/sequence-name (get-in plan [:launcher/sequence :name])}))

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
