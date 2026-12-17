(ns wslc-clr-lab.wslc-wait-check)

(load-file "notebooks/wslc_wait.clj")
(require '[wslc-clr-lab.wslc-cli :as cli]
         '[wslc-clr-lab.wslc-wait :as waiting])

(defn- fixture [id state]
  {:ok? true :exit-code 0 :timed-out? false :stderr ""
   :data [{"Id" id "Name" "/fixture" "State" {"Status" state}}]})

(defn check!
  "Read-only live checks, plus simulated state transitions. Explicit targets only."
  [running-target stopped-target]
  (let [matched (waiting/wait! (waiting/wait-plan running-target "running"))]
    (assert (:ok? matched))
    (assert (= :matched (:reason matched)))
    (assert (= 1 (:attempts matched)))
    (println "PASS: live running target matches immediately."))
  (let [timed (waiting/wait!
                (assoc (waiting/wait-plan stopped-target "running")
                       :timeout-ms 1200 :interval-ms 200))]
    (assert (not (:ok? timed)))
    (assert (= :timeout (:reason timed)))
    (assert (:timed-out? timed))
    (assert (<= (:elapsed-ms timed) 5000))
    (println "PASS: live stopped target times out without being started."))
  ;; Simulate transition and replacement; do not change real container state.
  (let [calls (atom [])]
    (with-redefs [cli/read-container!
                  (fn [target timeout]
                    (swap! calls conj target)
                    (fixture "first-id" (if (= 1 (count @calls)) "exited" "running")))]
      (let [result (waiting/wait! (assoc (waiting/wait-plan "alias" "running")
                                       :interval-ms 1))]
        (assert (:ok? result))
        (assert (= ["alias" "first-id"] @calls))
        (assert (= ["exited" "running"] (mapv :state (:observations result))))
        (println "PASS: simulated transition follows first ID and retains observations."))))
  (let [calls (atom 0)]
    (with-redefs [cli/read-container!
                  (fn [_ _]
                    (fixture (if (= 1 (swap! calls inc)) "first-id" "replacement")
                             (if (= 1 @calls) "exited" "running")))]
      (let [result (waiting/wait! (assoc (waiting/wait-plan "alias" "running")
                                       :interval-ms 1))]
        (assert (= :target-changed (:reason result)))
        (assert (not (:ok? result)))
        (println "PASS: simulated replacement is not mistaken for the selected target."))))
  (with-redefs [cli/read-container! (fn [_ _] {:ok? false :exit-code 1 :stderr "fixture failure"})]
    (let [result (waiting/wait! (waiting/wait-plan "alias" "running"))]
      (assert (= :inspection-failed (:reason result)))
      (assert (= 1 (:attempts result)))
      (assert (= "fixture failure" (get-in result [:last-check :stderr])))
      (println "PASS: simulated inspect failure is retained without polling retries.")))
  :wslc-wait-check-passed)
