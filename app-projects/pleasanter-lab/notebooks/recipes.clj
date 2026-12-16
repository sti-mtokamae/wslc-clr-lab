(ns pleasanter-lab.recipes
  (:import [PleasanterLab App]
           [System.IO Path]
           [Microsoft.Extensions.Hosting IHostEnvironment]
           [Microsoft.AspNetCore.Authorization IAuthorizationService]
           [Implem.DefinitionAccessor Parameters]
           [Npgsql NpgsqlConnection]))

(defonce response-tag (atom nil))

(defn before-request
  "Synchronous hook before the original ASP.NET Core request pipeline."
  [context]
  (when-let [value @response-tag]
    (App/ResponseHeader context "X-Pleasanter-Lab" value)))

(defn status []
  (let [environment (App/Service IHostEnvironment)]
    {:pid App/ProcessId
     :host-type (.FullName (.GetType App/Host))
     :environment (.EnvironmentName environment)
     :content-root (.ContentRootPath environment)
     :addresses (vec App/Addresses)
     :service-name (.Name Parameters/Service)}))

(defn authorization-service-type []
  (with-open [scope (App/CreateScope)]
    (.FullName (.GetType (App/Service (.ServiceProvider scope) IAuthorizationService)))))

(defn user-count
  "Read using the application's initialized DB User connection, not the SA."
  []
  (with-open [connection (NpgsqlConnection. (.UserConnectionString Parameters/Rds))]
    (.Open connection)
    (with-open [command (.CreateCommand connection)]
      (set! (.CommandText command) "SELECT count(*) FROM \"Implem.Pleasanter\".\"Users\"")
      (.ExecuteScalar command))))

(defn reload! []
  (load-file (Path/Combine App/ProjectRoot "notebooks" "recipes.clj")))

(comment
  ;; Load these recipes in the CLR REPL.
  (load-file
    (System.IO.Path/Combine
      PleasanterLab.App/ProjectRoot
      "notebooks/recipes.clj"))

  ;; Same-process host and live DI instances. Do not print connection strings.
  (status)
  (authorization-service-type)
  (user-count)

  ;; Subsequent HTTP responses get this header without a restart.
  (reset! response-tag "from-clojureclr")
  ;; Redefine before-request above, evaluate it, then reload the browser/request.
  (reset! response-tag nil)
  (reload!)

  ;; Stops both Web and nREPL; the launcher restores the prior DB state.
  (App/Stop))
