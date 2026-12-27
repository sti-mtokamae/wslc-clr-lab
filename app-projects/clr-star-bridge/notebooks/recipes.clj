(ns clr-star-bridge.recipes
  (:import [ClrStarBridge App Views Web]
           [System DateTime]
           [System.IO File Path]))

(defonce notice (atom {:Title "通知待ち" :Message "REPL またはボタンから通知してください。"}))
(defonce island-shell (atom {:Message "Server shell ready" :Visible true}))

(defn define-view! [id source] (Views/Define (name id) source))

(defn render-view [id data]
  (Views/Render (name id)
    (to-array (mapcat (fn [[k v]] [(name k) v]) data))))

(defn load-views! []
  ;; Use the project root, so .cshtml edits are visible without rebuilding.
  (doseq [id [:notice :islands :page :catalog-row :catalog-detail :catalog-page
              :saved-counter-page]]
    (define-view! id (File/ReadAllText (Path/Combine "views" (str (name id) ".cshtml"))))))

(defn render-notice [] (render-view :notice @notice))
(defn render-islands [] (render-view :islands @island-shell))
(defn page [] (render-view :page {:Notice (render-notice)
                                 :Islands (render-islands)
                                 :BrowserRepl Web/BrowserReplEnabled}))

(defn refresh-island-shell! [message]
  (swap! island-shell assoc :Message message)
  (Web/Publish (render-islands)))

(defn show-island! [visible]
  (swap! island-shell assoc :Visible visible)
  (Web/Publish (render-islands)))

(defn notify! [message]
  (swap! notice assoc :Message message)
  (Web/Publish (render-notice)))

(load-file (Path/Combine (Path/GetDirectoryName *file*) "catalog.clj"))
(require '[clr-star-bridge.catalog :as catalog-web])

(load-file (Path/Combine (Path/GetDirectoryName *file*) "saved_counter.clj"))
(require '[clr-star-bridge.saved-counter :as saved-counter])

(defn handle-request [context]
  ;; The C# host invokes this Var on every request, so redefining it takes effect.
  (let [method (.. context Request Method)
        path (str (.. context Request Path))]
    (cond
      (and (= method "GET") (= path "/")) (Web/Html context (page))
      (and (= method "GET") (= path "/recipes")) (catalog-web/respond context)
      (and (= method "GET") (= path "/observations/react-counter")) (saved-counter/respond context)
      (and (= method "GET") (= path "/events")) (Web/Stream context (render-notice))
      (and (= method "POST") (= path "/notify-demo"))
      (do (notify! (str "ブラウザーからの通知: " (.ToString DateTime/Now "HH:mm:ss")))
          (Web/NoContent context))
      :else (Web/NotFound context))))

(load-views!)

(comment
  ;; Evaluate these forms individually in the clr-star session.
  (in-ns 'clr-star-bridge.recipes)
  (def url (Web/Start 5091))
  url ; Open http://127.0.0.1:5091/ in a browser.
  Web/Connections
  (notify! "REPL から処理完了を通知")

  ;; Change the Razor view without restarting the server or browser connection.
  (define-view! :notice
    "<section id=\"notice\" aria-live=\"polite\"><h2>@Model.Title</h2><strong>@Model.Message</strong></section>")
  (notify! "表示を再定義した後の通知")

  ;; Edit views/*.cshtml with normal .NET tooling, then reload here.
  ;; In Razor, @@ is a literal @ (Datastar actions and CDN URLs need it).
  (load-views!)
  (notify! "ファイルの定義へ戻しました")

  ;; Stop only HTTP, or stop this whole host including nREPL.
  (Web/Stop)
  (App/StopHost)
  ;;
  )
