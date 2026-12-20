(ns wslc-clr-lab.readiness
  (:import [WslcClrLab HostReadiness ReadinessPlan ReadinessCommand ReadinessProcessResult]))

(load-file (System.IO.Path/Combine (System.IO.Path/GetDirectoryName *file*) "wslc_cli.clj"))
(require '[wslc-clr-lab.wslc-cli :as cli])

(defn- string-value [value label]
  (when-not (string? value)
    (throw (ex-info "Specify a string value" {:field label})))
  value)

(defn- positive-int [value label]
  (when-not (and (integer? value) (<= 1 value 2147483647))
    (throw (ex-info "Specify a positive Int32 value" {:field label :value value})))
  (int value))

(defn- status-array [statuses]
  (when-not (and (set? statuses) (seq statuses)
                 (every? #(and (integer? %) (<= 100 % 599)) statuses))
    (throw (ex-info "Specify a nonempty set of expected HTTP status codes" {})))
  (into-array System.Int32 (map int statuses)))

(defn- plan-map [^ReadinessPlan plan]
  (merge {:kind (keyword (.Kind plan)) :timeout-ms (.TimeoutMs plan)
          :interval-ms (.IntervalMs plan) :probe-timeout-ms (.ProbeTimeoutMs plan)}
         (if (= "http" (.Kind plan))
           {:url (.Url plan) :expected-statuses (set (.ExpectedStatuses plan))}
           {:container (.Container plan) :host (.Host plan) :port (.Port plan)
            :user (.User plan) :database (.Database plan) :executable (.Executable plan)})))

(defn postgres-plan
  "Describe a PostgreSQL readiness check; no inspect, start or exec occurs."
  [container]
  (when-not (string? container)
    (throw (ex-info "Specify a container name or ID" {})))
  (plan-map (HostReadiness/PostgresPlan container)))

(defn http-plan
  "Describe a header-only HTTP status check without redirects, cookies or login."
  [url expected-statuses]
  (when-not (string? url)
    (throw (ex-info "Specify an absolute HTTP(S) URL" {})))
  (plan-map (HostReadiness/HttpPlan url (status-array expected-statuses))))

(defn- managed-plan [plan]
  (let [managed (case (:kind plan)
                  :http (HostReadiness/HttpPlan (string-value (:url plan) :url)
                                               (status-array (:expected-statuses plan)))
                  :postgres (HostReadiness/PostgresPlan (string-value (:container plan) :container))
                  (throw (ex-info "Unknown readiness kind" {:kind (:kind plan)})))]
    (set! (.TimeoutMs managed) (positive-int (:timeout-ms plan) :timeout-ms))
    (set! (.IntervalMs managed) (positive-int (:interval-ms plan) :interval-ms))
    (set! (.ProbeTimeoutMs managed) (positive-int (:probe-timeout-ms plan) :probe-timeout-ms))
    (when (= :postgres (:kind plan))
      (set! (.Host managed) (string-value (:host plan) :host))
      (set! (.Port managed) (positive-int (:port plan) :port))
      (set! (.User managed) (string-value (:user plan) :user))
      (set! (.Database managed) (string-value (:database plan) :database))
      (set! (.Executable managed) (string-value (get plan :executable "wslc.exe") :executable)))
    managed))

(defn- command-map [^ReadinessCommand command]
  (when command
    {:executable (.Executable command) :arguments (vec (.Arguments command))
     :timeout-ms (.TimeoutMs command)}))

(defn- process-map [^ReadinessProcessResult result]
  (when result
    {:ok? (.Ok result) :exit-code (.ExitCode result)
     :stdout (.Stdout result) :stderr (.Stderr result)
     :timed-out? (.TimedOut result) :elapsed-ms (.ElapsedMs result)}))

(defn- runner []
  (sys-func [ReadinessCommand ReadinessProcessResult] [command]
    (let [result (cli/run! (command-map command))]
      (ReadinessProcessResult. (int (get result :exit-code -1))
                              (or (:stdout result) "") (or (:stderr result) "")
                              (boolean (:timed-out? result))
                              (long (get result :elapsed-ms 0))))))

(defn- check-map [check]
  (when check
    (let [container (.Container check)
          precheck (process-map (.Precheck check))
          command (command-map (.Command check))]
      (cond-> {:ready? (.Ready check) :retryable? (.Retryable check) :retried? (.Retried check)
               :reason (keyword (.Reason check)) :elapsed-ms (.ElapsedMs check)
               :timed-out? (.TimedOut check)}
        container (assoc :container {:id (.Id container) :name (.Name container) :state (.State container)})
        precheck (assoc :precheck (dissoc precheck :stdout))
        command (assoc :command command :stdout (.Stdout check) :stderr (.Stderr check))
        (some? (.ExitCode check)) (assoc :exit-code (.ExitCode check))
        (some? (.StatusCode check)) (assoc :status-code (.StatusCode check))
        (.Error check) (assoc :error (.Error check))))))

(defn wait-ready!
  "Call the shared C# engine. This adapter only maps plans, process results and
  observations; the engine owns validation, probe deadlines and retry policy."
  [plan]
  (let [managed (managed-plan plan)
        result (if (= :postgres (:kind plan))
                 (HostReadiness/Wait managed (runner))
                 (HostReadiness/Wait managed))]
    {:plan (plan-map (.Plan result)) :status (keyword (.Status result))
     :ok? (.Ok result) :reason (keyword (.Reason result)) :timed-out? (.TimedOut result)
     :attempts (.Attempts result) :elapsed-ms (.ElapsedMs result)
     :observations (mapv check-map (.Observations result)) :last-check (check-map (.LastCheck result))
     :dropped-observations (.DroppedObservations result)}))

(comment
  ;; Requires a host built with HostReadiness.cs. Loading does not run checks.
  (load-file "notebooks/readiness.clj")
  (def db-target "<container-name>")
  (def db-check-plan (postgres-plan db-target))
  db-check-plan
  (def db-ready (wait-ready! db-check-plan))
  (select-keys db-ready [:status :ok? :reason :timed-out? :attempts :elapsed-ms])
  (:last-check db-ready)
  ;; Choose the actual URL and response contract. 302 does not mean login success.
  (def web-check-plan (http-plan "http://127.0.0.1:25180/" #{200 302}))
  web-check-plan
  (def web-ready (wait-ready! web-check-plan))
  (select-keys web-ready [:status :ok? :reason :timed-out? :attempts :elapsed-ms])
  (:last-check web-ready)
  (:observations web-ready))
