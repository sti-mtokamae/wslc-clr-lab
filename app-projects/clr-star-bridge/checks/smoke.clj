(ns clr-star-bridge.smoke
  (:require [clojure.string :as str])
  (:import [ClrStarBridge Views Web]
           [System Exception]
           [System.IO StreamReader]
           [System.Net.Http HttpClient HttpCompletionOption]
           [System.Threading CancellationTokenSource]))

(alias 'recipe 'clr-star-bridge.recipes)

(defn result [task] (.GetResult (.GetAwaiter task)))

(defn check [label success]
  (when-not success (throw (Exception. label)))
  (println (str "PASS " label)))

(defn read-event [reader]
  (with-open [timeout (CancellationTokenSource. 10000)]
    (loop [lines []]
      (let [line (result (.ReadLineAsync reader (.Token timeout)))]
        (cond
          (nil? line) (throw (Exception. "SSE closed before an event completed"))
          (= "" line) (str/join "\n" lines)
          :else (recur (conj lines line)))))))

(defn catalog-response [client url query]
  (with-open [response (result (.GetAsync client (str url "/recipes" query)))]
    {:status (int (.StatusCode response))
     :body (result (.ReadAsStringAsync (.Content response)))}))

(defn check-catalog-http [client url]
  (doseq [[query status cards]
          [["" 200 11]
           ["?tag=clr-star" 200 4]
           ["?q=%E9%80%9A%E7%9F%A5&tag=clr-star&runtime=clojure-clr" 200 1]
           ["?q=no-such-description" 200 0]
           ["?tag=unknown" 400 0]
           ["?runtime=unknown" 400 0]
           ["?recipe=unknown" 404 11]]]
    (let [response (catalog-response client url query)]
      (check (str "catalog HTTP status and result count " query)
        (and (= status (:status response))
             (= cards (count (re-seq #"data-recipe-id=" (:body response))))))))
  (let [response (catalog-response client url "?tag=clr-star&recipe=clr-star%2Fnotify")]
    (check "catalog detail and preserved search links"
      (and (= 200 (:status response))
           (.Contains (:body response) "is-selected")
           (.Contains (:body response) "vscode://file/")
           (.Contains (:body response) "notebooks/recipes.clj")
           (.Contains (:body response) "tag=clr-star&amp;runtime="))))
  (let [response (catalog-response client url "?q=%3Cscript%3Ealert%281%29%3C%2Fscript%3E")]
    (check "catalog query HTML escaping"
      (and (= 200 (:status response))
           (.Contains (:body response) "&lt;script&gt;")
           (not (.Contains (:body response) "<script>")))))
  (with-redefs [wslc-clr-lab.recipe-catalog/read-lab-catalog
                (fn [] {:ok? false :recipes [] :errors [{:reason :read-failed}]})]
    (let [response (catalog-response client url "")]
      (check "unreadable catalog is HTTP 503, not empty success"
        (and (= 503 (:status response)) (.Contains (:body response) "role=\"alert\""))))))

(let [index (wslc-clr-lab.recipe-catalog/read-lab-catalog)
      state (clr-star-bridge.catalog/browse index {:tag "catalog" :recipe "clr-star/notify"})]
  (check "selection outside search remains visible with an explanation"
    (and (= 200 (:status state)) (= :clr-star/notify (get-in state [:selected :id]))
         (seq (:selection-message state)))))

(let [url (Web/Start 0)]
  (try
    (with-open [client (HttpClient.)]
      (check "home links to catalog"
        (.Contains (result (.GetStringAsync client (str url "/"))) "href=\"/recipes\""))
      (check-catalog-http client url))
    (finally (Web/Stop))))

(let [before @recipe/notice
      original-handler recipe/handle-request
      url (Web/Start 0)]
  (try
    (with-open [client (HttpClient.)]
      (let [page (result (.GetStringAsync client (str url "/")))]
        (check "Razor page and literal Datastar actions"
          (and (.Contains page "data-init=\"@get('/events', {openWhenHidden: false})\"")
               (.Contains page "datastar@v1.0.3")
               (.Contains page "id=\"react-root\"")))
        (check "default start excludes React and browser REPL scripts"
          (and (not Web/BrowserReplEnabled)
               (not (.Contains page "/__browser-repl/")))))
      (with-open [response-a (result (.GetAsync client (str url "/events") HttpCompletionOption/ResponseHeadersRead))
                  reader-a (StreamReader. (result (.ReadAsStreamAsync (.Content response-a))))
                  response-b (result (.GetAsync client (str url "/events") HttpCompletionOption/ResponseHeadersRead))
                  reader-b (StreamReader. (result (.ReadAsStreamAsync (.Content response-b))))]
        (check "SDK starts two SSE streams"
          (and (.Contains (read-event reader-a) "event: datastar-patch-elements")
               (.Contains (read-event reader-b) "event: datastar-patch-elements")
               (= Web/Connections 2)))
        (check "REPL publish fans out" (= 2 (recipe/notify! "<done> & ready")))
        (doseq [reader [reader-a reader-b]]
          (check "Razor escaping reaches SDK SSE"
            (.Contains (read-event reader) "&lt;done&gt; &amp; ready")))
        (let [compiled (Views/CompiledIdentity "notice")]
          (recipe/render-notice)
          (check "compiled Razor reused" (= compiled (Views/CompiledIdentity "notice")))
          (recipe/define-view! :notice "<article id=\"notice\"><strong>@Model.Message</strong></article>")
          (check "new definition compiled" (not= compiled (Views/CompiledIdentity "notice"))))
        (recipe/notify! "changed")
        (doseq [reader [reader-a reader-b]]
          (check "new view reaches existing connections"
            (.Contains (read-event reader) "<article id=\"notice\"><strong>changed</strong></article>")))
        (check "compile error rejected"
          (try (recipe/define-view! :notice "@{ var broken = ; }") false (catch Exception _ true)))
        (check "last good template preserved"
          (.Contains (recipe/render-notice) "<strong>changed</strong>"))
        (alter-var-root #'recipe/handle-request
          (constantly (fn [context]
            (if (= (str (.. context Request Path)) "/redefined")
              (Web/Html context "new handler")
              (original-handler context)))))
        (check "Clojure Var redefinition changes live HTTP handler"
          (= "new handler" (result (.GetStringAsync client (str url "/redefined")))))
        ;; Stop with live streams: shutdown must cancel and release subscribers.
        (Web/Stop)
        (check "HTTP stop releases subscribers" (= Web/Connections 0)))
      (check "server restarts in same process" (.StartsWith (Web/Start 0) "http://127.0.0.1:")))
    (finally
      (Web/Stop)
      (alter-var-root #'recipe/handle-request (constantly original-handler))
      (reset! recipe/notice before)
      (recipe/load-views!))))

(println "CLR Star Bridge smoke checks completed")

(load-file "checks/catalog.clj")
(clr-star-bridge.catalog-check/check!)
