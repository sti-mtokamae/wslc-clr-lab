(ns wslc-clr-lab.session
  (:import [Microsoft.WSL.Containers Session SessionSettings VhdOptions VhdType
            PullImageOptions ContainerSettings ProcessSettings Signal]
           [System.IO Path]
           [System TimeSpan]
           [WslcClrLab Lab]))

(def image "docker.io/library/alpine:3.23")

(defn run-linux
  "Run a command in a dedicated SDK session, then stop the container/session.
  No host mounts or published ports. The small session VHD is kept for reuse."
  [& command]
  (let [settings (SessionSettings. "wslc-clr-lab" (Path/GetFullPath ".local/session"))]
    ;; WinRT projects these properties as Nullable<UInt32>, not Int64.
    (set! (.CpuCount settings) (uint 2))
    (set! (.MemorySizeInMB settings) (uint 1024))
    (set! (.VhdRequirements settings)
          (VhdOptions. "" (ulong (* 4 1024 1024 1024)) VhdType/Dynamic))
    (with-open [session (Session. settings)]
      (try
        (.Start session)
        (.PullImage session (PullImageOptions. image))
        (let [init (ProcessSettings.)
              container-settings (ContainerSettings. image)]
          (set! (.CommandLine init) (into-array System.String ["/bin/sleep" "infinity"]))
          (set! (.InitProcess container-settings) init)
          (set! (.EnableAutoRemove container-settings) true)
          (with-open [container (.CreateContainer session container-settings)]
            (try
              (.Start container)
              (Lab/Run container (into-array System.String command))
              (finally
                (.Stop container Signal/SIGTERM (TimeSpan/FromSeconds 5))))))
        (finally
          (.Terminate session))))))

(comment
  ;; Loading this file only defines the function. These forms create resources.
  (def result (run-linux "/bin/sh" "-c" "printf 'hello from Linux\\n'; uname -s"))
  (.ExitCode result)
  (.StandardOutput result)
  (.StandardError result)

  ;; A Linux failure is returned as data rather than mistaken for success.
  (def failed (run-linux "/bin/sh" "-c" "printf 'expected failure\\n' >&2; exit 7"))
  (.ExitCode failed)
  (.StandardError failed))
