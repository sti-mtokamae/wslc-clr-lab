(ns wslc-clr-lab.smoke
  (:import [Microsoft.WSL.Containers WslcService]
           [WslcClrLab Lab]))

(load-file "notebooks/session.clj")

(assert (= "1.12.6" (clojure-version)))
(assert (= 0 (.Count (WslcService/GetMissingComponents))))
(println (Lab/Probe))

(let [result (wslc-clr-lab.session/run-linux
               "/bin/sh" "-c" "printf 'hello from ClojureCLR\\n'; uname -s")]
  (assert (= 0 (.ExitCode result)))
  (assert (.Contains (.StandardOutput result) "hello from ClojureCLR"))
  (assert (.Contains (.StandardOutput result) "Linux"))
  (assert (= "" (.StandardError result)))
  (println "Linux stdout and successful exit: OK"))

(let [result (wslc-clr-lab.session/run-linux
               "/bin/sh" "-c" "printf 'expected failure\\n' >&2; exit 7")]
  (assert (= 7 (.ExitCode result)))
  (assert (= "" (.StandardOutput result)))
  (assert (.Contains (.StandardError result) "expected failure"))
  (println "Linux stderr and nonzero exit: OK"))

:interop-smoke-passed
