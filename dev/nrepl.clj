(ns wslc-clr-lab.nrepl
  (:require [clojure.tools.nrepl :as nrepl]
            [clojure.tools.nrepl.impl.server :as server]
            [clojure.tools.nrepl.server.middleware :as middleware])
  (:import [System Environment InvalidOperationException]
           [System.IO File]
           [System.Net IPAddress]
           [System.Net.Sockets TcpListener]))

(defonce state (atom nil))

(defn start! [port]
  (when @state
    (throw (InvalidOperationException. "This host already has an nREPL server.")))
  ;; alpha2 start-server! reverse-resolves even numeric hosts and selects the
  ;; first machine address. Bind explicitly so this REPL stays on loopback.
  (let [listener (doto (TcpListener. IPAddress/Loopback (int port)) (.Start))
        server {:socket listener
                :future (future (server/listen {:sessions (atom #{})} listener
                                               {:quiet true :xform middleware/default-xform}))}
        actual-port (-> server :socket .LocalEndpoint .Port)
        port-file (or (Environment/GetEnvironmentVariable "JACK_IN_NREPL_PORT_FILE")
                      ".nrepl-port")]
    (reset! state {:server server :port actual-port :port-file port-file})
    (spit port-file (str actual-port))
    (println (str "nREPL server started on port " actual-port " on host 127.0.0.1"))
    (println (str "CLR process: " (Environment/ProcessId)))
    actual-port))

(defn stop! []
  (when-let [{:keys [server port port-file]} @state]
    (try
      (nrepl/stop-server! server)
      (finally
        (when (and (File/Exists port-file) (= (slurp port-file) (str port)))
          (File/Delete port-file))
        (reset! state nil)))))
