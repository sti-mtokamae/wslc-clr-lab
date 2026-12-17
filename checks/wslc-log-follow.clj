(ns wslc-clr-lab.wslc-log-follow-check
  (:import [System.Diagnostics Stopwatch]
           [System.Threading Thread]
           [WslcClrLab HostProcessStream]))

(load-file "notebooks/wslc_log_follow.clj")
(require '[wslc-clr-lab.wslc-cli :as cli]
         '[wslc-clr-lab.wslc-log-follow :as logs])

(defn check! [running-target]
  (let [before (cli/read-container! running-target)
        id (get (first (:data before)) "Id")
        baseline HostProcessStream/ActiveCount]
    (assert (:ok? before))
    (assert (true? (get-in (first (:data before)) ["State" "Running"])))
    (dotimes [_ 2]
      (let [follow (logs/start-follow! (assoc (logs/follow-plan running-target 1) :max-chars 4096))]
        (assert (:started? follow))
        (try
          (let [timer (Stopwatch/StartNew)
                current (loop []
                          (let [value (logs/snapshot follow)]
                            (if (or (:completed? value) (seq (:stdout value)) (seq (:stderr value))
                                    (> (.ElapsedMilliseconds timer) 10000))
                              value
                              (do (Thread/Sleep (int 25)) (recur)))))]
            (assert (= :following (:status current)) "Log client did not remain attached")
            (assert (or (seq (:stdout current)) (seq (:stderr current))) "No initial log received")
            (assert (<= (count (:stdout current)) 4096))
            (assert (<= (count (:stderr current)) 4096)))
          (let [stopped (logs/stop-follow! follow)
                again (logs/stop-follow! follow)]
            (assert (= :cancelled (:status stopped)))
            (assert (:completed? stopped))
            (assert (= (:stdout stopped) (:stdout again)))
            (assert (= (:stderr stopped) (:stderr again)))
            (assert (= baseline HostProcessStream/ActiveCount)))
          (finally (logs/stop-follow! follow)))))
    (let [after (cli/read-container! id)]
      (assert (:ok? after))
      (assert (true? (get-in (first (:data after)) ["State" "Running"])))))
  (println "PASS: live WSLc follow, snapshots, bounded buffers, stop/restart, no active clients; container still running.")
  :wslc-log-follow-check-passed)
