(ns wslc-clr-lab.wslc-log-follow
  (:import [WslcClrLab HostProcessStream HostStreamSnapshot]))

(load-file "notebooks/wslc_logs.clj")
(require '[wslc-clr-lab.wslc-cli :as cli]
         '[wslc-clr-lab.wslc-logs :as logs])

(defn follow-plan [container tail-lines]
  (assoc (dissoc (logs/logs-plan container tail-lines) :timeout-ms)
         :max-chars 65536 :stop-timeout-ms 5000))

(defn start-follow!
  "Start only the Windows logs client. Keep the returned handle for snapshot/stop."
  [{:keys [container tail-lines timestamps? max-chars stop-timeout-ms] :as plan}]
  (logs/logs-plan container tail-lines)
  (when-not (and (boolean? timestamps?) (integer? max-chars) (<= 1 max-chars 1000000)
                 (integer? stop-timeout-ms) (<= 1 stop-timeout-ms 2147483647))
    (throw (ex-info "Invalid timestamps?, max-chars or stop-timeout-ms" {})))
  (let [inspection (cli/read-container! container)
        item (first (:data inspection))
        id (get item "Id")
        base {:plan plan :started? false :ok? false
              :container {:id id :name (get item "Name") :state (get-in item ["State" "Status"])}
              :precheck (select-keys inspection [:command :ok? :exit-code :timed-out? :stderr :parse-error])}]
    (cond
      (not (:ok? inspection)) (assoc base :reason :inspection-failed)
      (or (not (string? id)) (System.String/IsNullOrWhiteSpace id))
      (assoc base :reason :invalid-inspection)
      :else
      (let [arguments (cond-> ["logs" "--follow" "--tail" (str tail-lines)]
                        timestamps? (conj "--timestamps"))
            invocation (cli/command (conj arguments id))
            stream (HostProcessStream/Start (:executable invocation)
                      (into-array System.String (:arguments invocation)) (int max-chars))]
        (assoc (dissoc base :ok?) :started? true :command (dissoc invocation :timeout-ms)
               :stream stream)))))

(defn snapshot
  "Read bounded retained output; does not wait for or stop the client."
  [follow]
  (if-not (:started? follow)
    (assoc follow :status :not-started)
    (let [state (.Snapshot ^HostProcessStream (:stream follow))
          completed? (.Completed ^HostStreamSnapshot state)
          cancelled? (.Cancelled ^HostStreamSnapshot state)
          exit-code (.ExitCode ^HostStreamSnapshot state)
          error (.Error ^HostStreamSnapshot state)]
      (assoc (dissoc follow :stream)
        :status (cond
                  (and completed? cancelled?) :cancelled
                  (and completed? (or error (not= 0 exit-code))) :failed
                  completed? :completed
                  (some? exit-code) :draining
                  :else :following)
        :completed? completed? :cancelled? cancelled? :exit-code exit-code
        :ok? (when completed? (and (not cancelled?) (nil? error) (= 0 exit-code)))
        :process-id (.ProcessId ^HostStreamSnapshot state)
        :stdout (.StandardOutput ^HostStreamSnapshot state)
        :stderr (.StandardError ^HostStreamSnapshot state)
        :dropped-stdout-chars (.DroppedOutputChars ^HostStreamSnapshot state)
        :dropped-stderr-chars (.DroppedErrorChars ^HostStreamSnapshot state)
        :error error))))

(defn stop-follow!
  "Stop and reap only the log client. Repeated calls retain the final snapshot."
  [follow]
  (when (:started? follow)
    (.Stop ^HostProcessStream (:stream follow) (int (get-in follow [:plan :stop-timeout-ms]))))
  (snapshot follow))

(comment
  ;; New C# types require a freshly built root CLR host (session clr).
  (load-file "notebooks/wslc_log_follow.clj")
  (def follow-target "<container-name>")
  (def following-plan (follow-plan follow-target 20))
  following-plan
  ;; Keep this handle. Do not overwrite it with another start before stopping.
  (def following (start-follow! following-plan))
  (def current-log (snapshot following))
  (select-keys current-log [:status :completed? :cancelled? :exit-code :error
                            :dropped-stdout-chars :dropped-stderr-chars])
  (:stdout current-log)
  (:stderr current-log)
  ;; Evaluate snapshot again to see later output; no automatic REPL printing.
  (def current-log (snapshot following))
  ;; Stops the client, not the container. Retained logs remain readable.
  (def stopped-log (stop-follow! following))
  (select-keys stopped-log [:status :completed? :cancelled? :exit-code :error])
  ;; Inspect the final stopped log for any remaining output.
  )
