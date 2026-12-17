(ns wslc-clr-lab.wslc-logs-check)

(load-file "notebooks/wslc_logs.clj")
(require '[wslc-clr-lab.wslc-cli :as cli]
         '[wslc-clr-lab.wslc-logs :as logs])

(defn check!
  "Read existing logs only. Explicit running and stopped targets required."
  [running-target stopped-target]
  (doseq [[target expected-state] [[running-target "running"] [stopped-target "exited"]]]
    (let [result (logs/read-logs! (logs/logs-plan target 3))]
      (assert (:ok? result) "CLI log-tail read failed; inspect the held result privately")
      (assert (:executed? result))
      (assert (= expected-state (get-in result [:container :state])))
      (assert (= (get-in result [:container :id]) (last (get-in result [:command :arguments]))))
      (assert (string? (:stdout result)))
      (assert (string? (:stderr result)))
      (assert (not (some #{"--follow" "-f"} (get-in result [:command :arguments]))))
      ;; The helper must not change state as a side effect of reading a tail.
      (let [after (cli/read-container! (get-in result [:container :id]))]
        (assert (:ok? after))
        (assert (= expected-state (get-in (first (:data after)) ["State" "Status"]))))
      (println "PASS: one-shot log tail by ID; state preserved:" expected-state)))
  (let [missing (str "wslc-lab-missing-" (System.Guid/NewGuid))
        result (logs/read-logs! (logs/logs-plan missing 3))]
    (assert (false? (:executed? result)))
    (assert (= :inspection-failed (:reason result)))
    (assert (nil? (:exit-code result)))
    (assert (not (get-in result [:precheck :ok?])))
    (println "PASS: unknown target preserves inspection failure, without running logs."))
  ;; An empty log and application stderr are legitimate successful outcomes.
  (with-redefs [cli/read-container! (fn [_] {:ok? true :exit-code 0
                                           :data [{"Id" "fixture" "State" {"Status" "exited"}}]})
                cli/run! (fn [plan] {:command plan :ok? true :exit-code 0
                                    :stdout "" :stderr "application log" :timed-out? false})]
    (let [result (logs/read-logs! (assoc (logs/logs-plan "alias" 1) :timestamps? false))]
      (assert (:ok? result))
      (assert (= "" (:stdout result)))
      (assert (= "application log" (:stderr result)))
      (assert (= ["logs" "--tail" "1" "fixture"] (get-in result [:command :arguments])))
      (println "PASS: application stderr is retained as output, without forcing failure.")))
  :wslc-logs-check-passed)
