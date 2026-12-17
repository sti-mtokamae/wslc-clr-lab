(ns wslc-clr-lab.wslc-cli-check)

(load-file "notebooks/wslc_cli.clj")

(let [listed (wslc-clr-lab.wslc-cli/read-containers!)]
  (assert (:ok? listed) (str "WSLc list failed: " (:stderr listed)))
  (assert (vector? (:data listed)))
  (when-let [container (first (:data listed))]
    (let [name (get container "Names")
          inspected (wslc-clr-lab.wslc-cli/read-container! name)
          state (first (:data inspected))]
      (assert (:ok? inspected) (str "WSLc inspect failed: " (:stderr inspected)))
      (assert (= (get container "ID") (get state "Id")))
      (assert (= (get container "State") (get-in state ["State" "Status"])))
      (println "PASS: list/inspect ID and state agree.")))
  (println "PASS: CLI JSON read via CLR; container count:" (count (:data listed))))

(let [result (wslc-clr-lab.wslc-cli/run!
               (wslc-clr-lab.wslc-cli/command ["inspect" "wslc-lab-missing-container-check"]))]
  (assert (not (:ok? result)))
  (assert (not (:timed-out? result)))
  (assert (not (zero? (:exit-code result))))
  (println "PASS: nonexistent container returns nonzero exit and captured output."))

:wslc-cli-read-check-passed
