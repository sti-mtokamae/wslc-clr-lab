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

(defn read-container!
  "Inspect one container. Raw stdout/data may include environment values."
  [container-name]
  (when (or (not (string? container-name))
            (System.String/IsNullOrWhiteSpace container-name)
            (.StartsWith container-name "-"))
    (throw (ex-info "Specify a container name or ID" {})))
  (with-json (run! (command ["inspect" "--type" "container" container-name])) false))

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
