(ns wslc-clr-lab.readiness-check
  (:import [System.IO Path]))

(def lab-root
  (Path/GetDirectoryName (Path/GetDirectoryName (Path/GetFullPath *file*))))
(load-file (Path/Combine lab-root "checks/readiness-common.clj"))
(require '[wslc-clr-lab.readiness :as ready]
         '[wslc-clr-lab.readiness-common-check :as common])

(defn synthetic-check!
  "Use only fake CLI results. Does not read or change real containers."
  []
  (common/check!))

(defn http-check!
  "Use an explicitly supplied local fixture URL; no application or DB is needed."
  [base-url]
  (let [probe #(assoc (ready/http-plan (str base-url %) #{200})
                      :timeout-ms 650 :interval-ms 75 :probe-timeout-ms 200)]
    (doseq [path ["/ready" "/headers-only"]]
      (let [result (ready/wait-ready! (assoc (probe path) :timeout-ms 5000 :probe-timeout-ms 2000))]
        (assert (:ok? result))
        (assert (= :succeeded (:status result)))
        (assert (= 200 (get-in result [:last-check :status-code])))
        (assert (false? (get-in result [:last-check :retryable?])))
        (assert (false? (get-in result [:last-check :retried?])))))
    (let [result (ready/wait-ready! (assoc (probe (str "/recover?run=" (System.Guid/NewGuid))) :timeout-ms 5000 :probe-timeout-ms 2000))]
      (assert (:ok? result))
      (assert (= [503 200] (mapv :status-code (:observations result))))
      (assert (= [true false] (mapv :retryable? (:observations result))))
      (assert (= [true false] (mapv :retried? (:observations result)))))
    (doseq [[path code] [["/unavailable" 503] ["/redirect" 302]]]
      (let [result (ready/wait-ready! (probe path))]
        (assert (= :timed-out (:status result)))
        (assert (= :timeout (:reason result)))
        (assert (some #(= code (:status-code %)) (:observations result)))
        (assert (every? #(= code %) (keep :status-code (:observations result))))
        (assert (> (:attempts result) 1))
        (assert (false? (get-in result [:last-check :retried?])))))
    ;; A 302 response is accepted only when declared, without following its Location.
    (let [result (ready/wait-ready! (assoc (probe "/redirect") :expected-statuses #{302}))]
      (assert (:ok? result))
      (assert (= 302 (get-in result [:last-check :status-code]))))
    (let [result (ready/wait-ready! (assoc (probe "/drop") :timeout-ms 3000 :probe-timeout-ms 1200))]
      (assert (= :timeout (:reason result)))
      (assert (some #(= :http-request-failed (:reason %)) (:observations result))
              (pr-str (:observations result))))
    (let [result (ready/wait-ready! (probe "/slow"))]
      (assert (= :timeout (:reason result)))
      (assert (= :probe-timeout (get-in result [:last-check :reason])))
      (assert (< (:elapsed-ms result) 3000))))
  :http-readiness-passed)

(defn postgres-check!
  "Optional real check: caller must explicitly supply running/stopped containers.
  Never called on load, or by synthetic-check!. Does not start or stop a container."
  [running-target stopped-target]
  (let [result (ready/wait-ready! (ready/postgres-plan running-target))]
    (assert (:ok? result))
    (assert (= :succeeded (:status result)))
    (assert (= :accepting-connections (get-in result [:last-check :reason]))))
  (let [result (ready/wait-ready! (ready/postgres-plan stopped-target))]
    (assert (= :skipped (:status result)))
    (assert (= :container-not-running (:reason result)))
    (assert (not (contains? (:last-check result) :exit-code))))
  :postgres-readiness-passed)

(comment
  (load-file "checks/readiness.clj")
  (synthetic-check!)
  ;; Start checks/fixtures/readiness-http.ps1 in a separate terminal first.
  (http-check! "http://127.0.0.1:<port>"))
