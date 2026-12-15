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
