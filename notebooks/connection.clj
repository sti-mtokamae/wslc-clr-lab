(ns user
  (:import [Microsoft.WSL.Containers WslcService SessionSettings]
           [System.IO Path]
           [WslcClrLab Lab]))

(comment
  ;; These calls only inspect prerequisites. They do not start a session/container.
  (clojure-version)
  (System.Runtime.InteropServices.RuntimeInformation/FrameworkDescription)
  (Lab/Probe)
  (WslcService/GetMissingComponents)

  ;; Keep an actual CLR object in this REPL and inspect it in later evaluations.
  (def settings (SessionSettings. "wslc-clr-lab" (Path/GetFullPath ".local/session")))
  (type settings))
