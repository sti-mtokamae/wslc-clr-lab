(ns wslc-clr-lab.wslc-exec-check
  (:require [clojure.string :as str]))

(load-file "notebooks/wslc_cli.clj")

(defn check!
  "Explicit targets required: Linux with uname and /bin/sh, and a stopped container.
  Runs read-only commands and an exit-7 fixture. Does not start or stop anything."
  [running-target stopped-target]
  (let [skipped (wslc-clr-lab.wslc-cli/exec!
                  (wslc-clr-lab.wslc-cli/exec-plan stopped-target ["uname" "-s"]))]
    (assert (not (:ok? skipped)))
    (assert (false? (:executed? skipped)))
    (assert (= :container-not-running (:reason skipped)))
    (assert (nil? (:exit-code skipped)))
    (assert (get-in skipped [:precheck :ok?]))
    (println "PASS: stopped target skipped without an exec exit code."))
  (let [missing (str "wslc-lab-missing-" (System.Guid/NewGuid))
        skipped (wslc-clr-lab.wslc-cli/exec!
                  (wslc-clr-lab.wslc-cli/exec-plan missing ["uname" "-s"]))]
    (assert (false? (:executed? skipped)))
    (assert (= :inspection-failed (:reason skipped)))
    (assert (nil? (:exit-code skipped)))
    (assert (not (zero? (get-in skipped [:precheck :exit-code]))))
    (println "PASS: nonexistent target skips exec and retains inspect failure."))
  (let [result (wslc-clr-lab.wslc-cli/exec!
                 (wslc-clr-lab.wslc-cli/exec-plan running-target ["uname" "-s"]))]
    (assert (:executed? result))
    (assert (:ok? result) (str "uname failed: " (:stderr result)))
    (assert (= "Linux" (str/trim (:stdout result))))
    (assert (= (get-in result [:container :id])
               (get-in result [:command :arguments 1])))
    (println "PASS: running target executes once by inspected ID and returns Linux."))
  (let [result (wslc-clr-lab.wslc-cli/exec!
                 (wslc-clr-lab.wslc-cli/exec-plan running-target
                   ["/bin/sh" "-c" "printf '%s' \"$1\"; printf 'expected error' >&2; exit 7"
                    "fixture" "two words; $(literal)"]))]
    (assert (:executed? result))
    (assert (not (:ok? result)))
    (assert (= 7 (:exit-code result)))
    (assert (= "two words; $(literal)" (:stdout result)))
    (assert (= "expected error" (:stderr result)))
    (println "PASS: Linux argument boundaries, stdout/stderr and exit 7 preserved."))
  :wslc-exec-check-passed)
