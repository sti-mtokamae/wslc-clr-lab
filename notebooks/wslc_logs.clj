(ns wslc-clr-lab.wslc-logs)

(load-file "notebooks/wslc_cli.clj")
(require '[wslc-clr-lab.wslc-cli :as cli])

(defn logs-plan
  "Describe a bounded tail read without inspecting or starting any container."
  [container tail-lines]
  (when (or (not (string? container)) (System.String/IsNullOrWhiteSpace container)
            (.StartsWith container "-"))
    (throw (ex-info "Specify a container name or ID" {})))
  (when-not (and (integer? tail-lines) (<= 1 tail-lines 10000))
    (throw (ex-info "tail-lines must be an integer from 1 to 10000" {})))
  {:container container :tail-lines tail-lines :timestamps? true :timeout-ms 30000})

(defn read-logs!
  "Read a log tail once, by inspected ID. Stopped containers are allowed.
  stderr may contain application log output even when the CLI succeeds."
  [{:keys [container tail-lines timestamps? timeout-ms] :as plan}]
  (logs-plan container tail-lines)
  (when-not (boolean? timestamps?)
    (throw (ex-info "Specify a boolean timestamps?" {})))
  (when-not (and (integer? timeout-ms) (pos? timeout-ms) (<= timeout-ms 2147483647))
    (throw (ex-info "Specify a positive timeout-ms within Int32 range" {})))
  (let [inspection (cli/read-container! container)
        item (first (:data inspection))
        id (get item "Id")
        context {:id id :name (get item "Name") :state (get-in item ["State" "Status"])}
        precheck (select-keys inspection [:command :ok? :exit-code :timed-out? :stderr :parse-error])
        skipped {:plan plan :container context :precheck precheck
                 :ok? false :executed? false :exit-code nil
                 :stdout "" :stderr "" :timed-out? false}]
    (cond
      (not (:ok? inspection)) (assoc skipped :reason :inspection-failed)
      (or (not (string? id)) (System.String/IsNullOrWhiteSpace id))
      (assoc skipped :reason :invalid-inspection)
      :else
      (let [arguments (cond-> ["logs" "--tail" (str tail-lines)]
                        timestamps? (conj "--timestamps"))
            invocation (assoc (cli/command (conj arguments id)) :timeout-ms timeout-ms)]
        (assoc (cli/run! invocation) :plan plan :container context
               :precheck precheck :executed? true)))))

(comment
  ;; CLR session clr. Evaluate ns, then this load form, then individual forms.
  (load-file "notebooks/wslc_logs.clj")
  ;; Replace this example with an actual name from the container list.
  (def log-target "<container-name>")
  (def log-plan (logs-plan log-target 20))
  log-plan
  (def log-result (read-logs! log-plan))
  (select-keys log-result [:ok? :executed? :reason :exit-code :timed-out? :elapsed-ms])
  (:container log-result)
  ;; These can include application data. Keep actual logs out of public records.
  (:stdout log-result)
  (:stderr log-result)
  ;; Success with empty output is possible. stderr alone does not mean failure.
  ;; This reads once; it does not follow, clear logs or start/stop containers.
  )
