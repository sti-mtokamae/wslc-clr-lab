#_{:clj-kondo/ignore [:namespace-name-mismatch]}
(ns xtdb-smoke.query
  (:refer-clojure :exclude [run!])
  (:import [Npgsql GssEncryptionMode NpgsqlCommand NpgsqlConnection NpgsqlConnectionStringBuilder SslMode]))

(defn- connection [port]
  (let [settings (doto (NpgsqlConnectionStringBuilder.)
                   (.set_Host "127.0.0.1")
                   (.set_Port (int port))
                   (.set_Username "xtdb")
                   (.set_Database "xtdb")
                   (.set_Password "xtdb")
                   (.set_SslMode SslMode/Disable)
                   (.set_GssEncryptionMode GssEncryptionMode/Disable)
                   (.set_Pooling false)
                   (.set_Timeout (int 3))
                   (.set_CommandTimeout (int 5)))]
    (NpgsqlConnection. (.ConnectionString settings))))

(defn- smoke-query [^NpgsqlConnection connection]
  (with-open [command (NpgsqlCommand.
                       "SELECT 42 AS answer, current_setting('xtdb.version') AS xtdb_version"
                       connection)
              rows (.ExecuteReader command)]
    (when-not (and (.Read rows) (= 2 (.FieldCount rows)))
      (throw (ex-info "Expected one XTDB result row with two columns" {})))
    (let [answer (.GetInt32 rows (int 0))
          version (.GetString rows (int 1))]
      (when (or (.Read rows) (not= 42 answer) (not= "2.2.1" version))
        (throw (ex-info "Unexpected XTDB smoke result"
                        {:answer answer :xtdb-version version})))
      {:status :ok :answer answer :xtdb-version version})))

(defn run! [port mode]
  (with-open [conn (connection port)]
    (.Open conn)
    (case mode
      "ready" :ready
      "query" (smoke-query conn))))
