(ns wslc-clr-lab.readiness-check)
(load-file "notebooks/readiness.clj")
(require '[wslc-clr-lab.readiness :as ready]
         '[wslc-clr-lab.wslc-cli :as cli])

(defn http-check! [base-url]
  (let [probe #(assoc (ready/http-plan (str base-url %) #{200})
                      :timeout-ms 650 :interval-ms 75 :probe-timeout-ms 200)]
    (let [result (ready/wait-ready! (assoc (probe "/ready") :timeout-ms 5000 :probe-timeout-ms 2000))]
      (assert (:ok? result))
      (assert (= 200 (get-in result [:last-check :status-code]))))
    (doseq [[path code] [["/unavailable" 503] ["/redirect" 302]]]
      (let [result (ready/wait-ready! (probe path))]
        (assert (= :timeout (:reason result)))
        ;; The final remaining budget can expire before another header arrives.
        (assert (some #(= code (:status-code %)) (:observations result)))
        (assert (every? #(= code %) (keep :status-code (:observations result))))
        (assert (> (:attempts result) 1))))
    ;; HttpClient may retry a connection closed before any response headers.
    (let [result (ready/wait-ready! (assoc (probe "/drop") :timeout-ms 3000 :probe-timeout-ms 1200))]
      (assert (= :timeout (:reason result)))
      (assert (some #(= :http-request-failed (:reason %)) (:observations result))
              (pr-str (:observations result))))
    (let [result (ready/wait-ready! (probe "/slow"))]
      (assert (= :timeout (:reason result)))
      (assert (= :probe-timeout (get-in result [:last-check :reason])))
      (assert (< (:elapsed-ms result) 3000))))
  (println "PASS: HTTP readiness, status mismatch, redirects, disconnect and timeout.")
  :http-readiness-passed)

(defn postgres-check! [running-target stopped-target]
  (let [result (ready/wait-ready! (ready/postgres-plan running-target))]
    (assert (:ok? result))
    (assert (= :accepting-connections (get-in result [:last-check :reason]))))
  (let [result (ready/wait-ready! (ready/postgres-plan stopped-target))]
    (assert (= :container-not-running (:reason result))))
  ;; No real container changes: exercise retry, pinned ID and invalid command failure.
  (let [targets (atom []) calls (atom 0)]
    (with-redefs [cli/read-container! (fn [target _]
                                     (swap! targets conj target)
                                     {:ok? true :data [{"Id" "fixed-id" "State" {"Running" true}}]})
                  cli/run! (fn [plan]
                             (let [code (if (= 1 (swap! calls inc)) 2 0)]
                               {:ok? (= 0 code) :exit-code code :command plan}))]
      (let [result (ready/wait-ready! (assoc (ready/postgres-plan "alias") :interval-ms 1))]
        (assert (:ok? result))
        (assert (= ["alias" "fixed-id"] @targets)))))
  (with-redefs [cli/read-container! (fn [_ _] {:ok? true :data [{"Id" "fixed-id" "State" {"Running" true}}]})
                cli/run! (fn [_] {:ok? false :exit-code 127})]
    (let [result (ready/wait-ready! (ready/postgres-plan "alias"))]
      (assert (= :probe-failed (:reason result)))
      (assert (= 1 (:attempts result)))))
  (println "PASS: PostgreSQL acceptance, stopped target, retry/pinning and fatal probe failure.")
  :postgres-readiness-passed)
