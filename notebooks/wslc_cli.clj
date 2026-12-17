(ns wslc-clr-lab.wslc-cli
  (:refer-clojure :exclude [run!])
  (:require [clojure.string :as str])
  (:import [WslcClrLab HostProcess]
           [System.Text.Json JsonDocument JsonDocumentOptions JsonElement]))

(defn command
  "Describe a CLI invocation without executing it. Options can be edited as data."
  [arguments]
  {:executable "wslc.exe" :arguments (vec arguments) :timeout-ms 30000})

(defn run!
  "Execute an argument vector directly, without a shell. Keep errors as results.
  Missing executables and invalid arguments throw before a result is available."
  [{:keys [executable arguments timeout-ms] :as plan}]
  (let [result (HostProcess/Run executable (into-array System.String arguments)
                               (int timeout-ms))]
    {:command plan
     :ok? (and (not (.TimedOut result)) (zero? (.ExitCode result)))
     :exit-code (.ExitCode result)
     :stdout (.StandardOutput result) :stderr (.StandardError result)
     :timed-out? (.TimedOut result) :elapsed-ms (.ElapsedMs result)}))

(defn- json-value [^JsonElement element]
  (let [kind (str (.ValueKind element))]
    (case kind
      "Object"
      (into {} (map (fn [property] [(.Name property) (json-value (.Value property))])
                    (.EnumerateObject element)))
      "Array" (mapv json-value (.EnumerateArray element))
      "String" (.GetString element)
      "Number" (.GetDecimal element)
      "True" true
      "False" false
      "Null" nil
      (throw (ex-info "Unsupported JSON value" {:kind kind})))))

(defn- parse-json [text]
  (with-open [document (JsonDocument/Parse ^System.String text (JsonDocumentOptions.))]
    (json-value (.RootElement document))))

(defn- with-json [result json-lines?]
  (if-not (:ok? result)
    result
    (try
      ;; list --format json emits one JSON object per line (including zero lines).
      ;; inspect emits a JSON array. Accept array-form lists as well.
      (let [text (str/trim (:stdout result))]
        (assoc result :data
          (if (and json-lines? (not (.StartsWith text "[")))
            (mapv parse-json (remove str/blank? (str/split-lines text)))
            (parse-json text))))
      (catch System.Text.Json.JsonException error
        (assoc result :ok? false :parse-error (.Message error))))))

(defn read-containers!
  "Read containers in the invoking user's CLI session, including stopped ones."
  []
  (with-json (run! (command ["list" "--all" "--no-trunc" "--format" "json"])) true))

(defn- validate-container-name [container-name]
  (when (or (not (string? container-name))
            (System.String/IsNullOrWhiteSpace container-name)
            (.StartsWith container-name "-"))
    (throw (ex-info "Specify a container name or ID" {}))))

(defn read-container!
  "Inspect one container. Raw stdout/data may include environment values."
  ([container-name] (read-container! container-name 30000))
  ([container-name timeout-ms]
   (validate-container-name container-name)
   (when-not (and (integer? timeout-ms) (pos? timeout-ms) (<= timeout-ms 2147483647))
     (throw (ex-info "Specify a positive timeout-ms within Int32 range" {})))
   (with-json (run! (assoc (command ["inspect" "--type" "container" container-name])
                          :timeout-ms timeout-ms)) false)))

(defn exec-plan
  "Describe a single command in a container; does not inspect, start or execute."
  [container-name argv]
  (validate-container-name container-name)
  (when-not (and (vector? argv) (seq argv) (every? string? argv)
                 (not (System.String/IsNullOrWhiteSpace (first argv)))
                 (not (.StartsWith ^System.String (first argv) "-")))
    (throw (ex-info "Specify a nonempty command vector of strings" {})))
  {:container container-name :argv argv :timeout-ms 30000})

(defn exec!
  "Inspect at execution time, then exec by container ID only when running.
  Does not start a container or retry. A skipped exec has no exit code."
  [{:keys [container argv timeout-ms] :as plan}]
  (exec-plan container argv)
  (when-not (and (integer? timeout-ms) (pos? timeout-ms) (<= timeout-ms 2147483647))
    (throw (ex-info "Specify a positive timeout-ms within Int32 range" {})))
  (let [inspection (read-container! container)
        item (first (:data inspection))
        id (get item "Id")
        running? (get-in item ["State" "Running"])
        context {:id id :name (get item "Name")
                 :state (get-in item ["State" "Status"]) :running? running?}
        precheck (select-keys inspection
                   [:command :ok? :exit-code :timed-out? :stderr :parse-error])
        skipped {:plan plan :container context :precheck precheck
                 :ok? false :executed? false :exit-code nil
                 :stdout "" :stderr "" :timed-out? false}]
    (cond
      (not (:ok? inspection)) (assoc skipped :reason :inspection-failed)
      (or (not (string? id)) (str/blank? id) (not (boolean? running?)))
      (assoc skipped :reason :invalid-inspection)
      (not running?) (assoc skipped :reason :container-not-running)
      :else
      (assoc (run! (assoc (command (into ["exec" id] argv)) :timeout-ms timeout-ms))
             :plan plan :container context :precheck precheck :executed? true))))

(comment
  ;; CLR session `clr`, project root C:\dev\wslc-clr-lab.
  ;; Load definitions only. Evaluate individual forms, not this whole comment.
  (load-file "notebooks/wslc_cli.clj")

  ;; Inspect the plan before running it. No resource is started by command.
  (def plan (command ["list" "--all" "--format" "json"]))
  plan
  (def result (run! plan))
  (select-keys result [:ok? :exit-code :timed-out? :elapsed-ms :stderr])
  (:stdout result)

  ;; Read structured values, retaining the command and raw output in `listed`.
  (def listed (read-containers!))
  (select-keys listed [:ok? :exit-code :timed-out? :stderr :parse-error])
  (mapv #(select-keys % ["ID" "Names" "Image" "State"]) (:data listed))

  ;; Set an actual name from the list; never automatically choose another target.
  (def target "<container-name>")
  (def inspected (read-container! target))
  (select-keys inspected [:ok? :exit-code :timed-out? :stderr :parse-error])
  ;; Avoid printing the entire inspection (Config.Env may contain credentials).
  (select-keys (first (:data inspected)) ["Id" "Name" "Image" "State"])
  ;; End of inspection example.
  )

(comment
  ;; 単発exec。上の対象指定で設定したtargetを使う。対象を変えるなら一覧で確認する。
  ;; 停止中でも自動起動しない。定義の読込みと計画作成だけでは実行しない。
  (load-file "notebooks/wslc_cli.clj")
  (def execution (exec-plan target ["uname" "-s"]))
  execution

  ;; 実行時に状態を取り直す。稼働中ならコマンドを1回だけ実行する。
  (def executed (exec! execution))
  (select-keys executed [:ok? :executed? :reason :exit-code :timed-out?])
  (:container executed)
  (:precheck executed)
  (:stdout executed)
  (:stderr executed)
  ;; 対象が停止中なら :executed? false / :reason :container-not-running。
  ;; :exit-code nil は未実行。precheckのexit-codeはinspect自体の終了コード。
  )
