(ns wslc-clr-lab.readiness
  (:import [System.Diagnostics Stopwatch]
           [System.Threading Thread CancellationToken]
           [System.Threading.Tasks TaskCanceledException]
           [System Uri UriKind TimeSpan]))

;; Keep ns evaluation alone usable before loading the function definitions.
(System.Reflection.Assembly/Load "System.Net.Http")
(import '[System.Net.Http HttpClient HttpClientHandler HttpCompletionOption HttpRequestException])

(load-file "notebooks/wslc_cli.clj")
(require '[wslc-clr-lab.wslc-cli :as cli])

(defn postgres-plan [container]
  (when (or (not (string? container)) (System.String/IsNullOrWhiteSpace container)
            (.StartsWith container "-"))
    (throw (ex-info "Specify a container name or ID" {})))
  {:kind :postgres :container container :host "127.0.0.1" :port 5432
   :user "postgres" :database "postgres"
   :timeout-ms 5000 :interval-ms 250 :probe-timeout-ms 2000})

(defn http-plan [url expected-statuses]
  (when-not (and (string? url) (Uri/IsWellFormedUriString url UriKind/Absolute)
                 (contains? #{"http" "https"} (.Scheme (Uri. url)))
                 (= "" (.UserInfo (Uri. url))))
    (throw (ex-info "Specify an absolute http(s) URL without embedded credentials" {})))
  (when-not (and (set? expected-statuses) (seq expected-statuses)
                 (every? #(and (integer? %) (<= 100 % 599)) expected-statuses))
    (throw (ex-info "Specify a nonempty set of expected HTTP status codes" {})))
  {:kind :http :url url :expected-statuses expected-statuses
   :timeout-ms 5000 :interval-ms 250 :probe-timeout-ms 1000})

(defn- postgres-check! [plan pinned-id budget-ms]
  (let [timer (Stopwatch/StartNew)
        inspected (cli/read-container! (or pinned-id (:container plan)) budget-ms)
        item (first (:data inspected))
        id (get item "Id")
        remaining (- budget-ms (.ElapsedMilliseconds timer))
        base {:ready? false :retry? false
              :container {:id id :name (get item "Name")
                          :state (get-in item ["State" "Status"])}
              :precheck (select-keys inspected [:ok? :exit-code :timed-out? :stderr :parse-error])}]
    (cond
      (:timed-out? inspected) (assoc base :retry? true :reason :probe-timeout)
      (not (:ok? inspected)) (assoc base :reason :inspection-failed)
      (or (not (string? id)) (System.String/IsNullOrWhiteSpace id))
      (assoc base :reason :invalid-inspection)
      (and pinned-id (not= id pinned-id)) (assoc base :reason :target-changed)
      (not (true? (get-in item ["State" "Running"])))
      (assoc base :reason :container-not-running)
      (<= remaining 0) (assoc base :retry? true :reason :probe-timeout)
      :else
      (let [arguments ["exec" id "pg_isready" "-h" (:host plan) "-p" (str (:port plan))
                       "-U" (:user plan) "-d" (:database plan) "-t" "1"]
            result (cli/run! (assoc (cli/command arguments) :timeout-ms remaining))
            code (:exit-code result)]
        (assoc base :ready? (:ok? result)
          :retry? (or (:timed-out? result) (contains? #{1 2} code))
          :reason (cond (:timed-out? result) :probe-timeout
                        (:ok? result) :accepting-connections
                        (= 1 code) :rejecting-connections
                        (= 2 code) :no-response
                        :else :probe-failed)
          :command (:command result) :exit-code code
          :stdout (:stdout result) :stderr (:stderr result))))))

(defn- http-check! [plan budget-ms]
  (try
    (with-open [handler (HttpClientHandler.)
                client (HttpClient. handler)]
      ;; A redirect to a login page must not turn into an apparent 200 success.
      (set! (.AllowAutoRedirect handler) false)
      (set! (.UseCookies handler) false)
      (set! (.Timeout client) (TimeSpan/FromMilliseconds budget-ms))
      (let [task (.GetAsync client ^System.String (:url plan)
                            HttpCompletionOption/ResponseHeadersRead CancellationToken/None)]
        (with-open [response (.GetResult (.GetAwaiter task))]
          (let [code (System.Convert/ToInt32 ^System.Object (.StatusCode response))]
            {:ready? (contains? (:expected-statuses plan) code)
             :retry? true :reason :http-response :status-code code}))))
    (catch TaskCanceledException _
      {:ready? false :retry? true :reason :probe-timeout})
    (catch HttpRequestException error
      {:ready? false :retry? true :reason :http-request-failed :error (.Message error)})))

(defn- validate-plan [plan]
  (case (:kind plan)
    :postgres
    (do
      (postgres-plan (:container plan))
      (when-not (and (every? #(and (string? %) (not (System.String/IsNullOrWhiteSpace %))
                                   (not (.StartsWith ^System.String % "-")))
                             [(:host plan) (:user plan) (:database plan)])
                     (integer? (:port plan)) (<= 1 (:port plan) 65535))
        (throw (ex-info "Invalid PostgreSQL host, port, user or database" {}))))
    :http (http-plan (:url plan) (:expected-statuses plan))
    (throw (ex-info "Unknown readiness kind" {})))
  (when-not (every? #(and (integer? %) (<= 1 % 2147483647))
                    [(:timeout-ms plan) (:interval-ms plan) (:probe-timeout-ms plan)])
    (throw (ex-info "Timeouts and interval must be positive Int32 values" {}))))

(defn wait-ready!
  "Repeat only the declared readiness check. No start/stop, SQL or implicit login."
  [plan]
  (validate-plan plan)
  (let [timer (Stopwatch/StartNew)
        finish (fn [reason attempts observations]
                 {:plan plan :ok? (= :ready reason) :reason reason
                  :timed-out? (= :timeout reason) :attempts attempts
                  :elapsed-ms (.ElapsedMilliseconds timer)
                  :observations observations :last-check (peek observations)
                  :dropped-observations (max 0 (- attempts (count observations)))})]
    (loop [pinned-id nil attempts 0 observations []]
      (let [remaining (- (:timeout-ms plan) (.ElapsedMilliseconds timer))]
        (if (<= remaining 0)
          (finish :timeout attempts observations)
          (let [budget (min remaining (:probe-timeout-ms plan))
                check (case (:kind plan)
                        :postgres (postgres-check! plan pinned-id budget)
                        :http (http-check! plan budget))
                check (assoc check :elapsed-ms (.ElapsedMilliseconds timer))
                observations (vec (take-last 32 (conj observations check)))
                attempts (inc attempts)
                remaining (- (:timeout-ms plan) (.ElapsedMilliseconds timer))]
            (cond
              (neg? remaining) (finish :timeout attempts observations)
              (:ready? check) (finish :ready attempts observations)
              (not (:retry? check)) (finish (:reason check) attempts observations)
              :else
              (do
                (Thread/Sleep (int (max 0 (min remaining (:interval-ms plan)))))
                (recur (or pinned-id (get-in check [:container :id])) attempts observations)))))))))

(comment
  ;; CLR session clr. Load definitions; no C# build/restart required.
  (load-file "notebooks/readiness.clj")
  ;; PostgreSQL: replace the actual name, then inspect the plan before waiting.
  (def db-target "<container-name>")
  (def db-check-plan (postgres-plan db-target))
  db-check-plan
  (def db-ready (wait-ready! db-check-plan))
  (select-keys db-ready [:ok? :reason :timed-out? :attempts :elapsed-ms])
  (:last-check db-ready)
  ;; HTTP example: start this lab's Pleasanter Web on port 25180 first.
  ;; Port 25432 is PostgreSQL, not HTTP. Change the URL/statuses for another app.
  ;; Here 302 is an accepted redirect response, not a successful login check.
  ;; GET with no cookies, redirect following or response body read.
  (def web-check-plan (http-plan "http://127.0.0.1:25180/" #{200 302}))
  web-check-plan
  (def web-ready (wait-ready! web-check-plan))
  (select-keys web-ready [:ok? :reason :timed-out? :attempts :elapsed-ms])
  (:last-check web-ready)
  ;; If waiting timed out, inspect all retained attempts.
  (:observations web-ready)
  ;; Inspect the last check for the web readiness plan.
  )
