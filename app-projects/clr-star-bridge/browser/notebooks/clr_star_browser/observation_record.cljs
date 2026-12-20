(ns clr-star-browser.observation-record
  (:require [browser-repl.core :as browser]
            [browser-repl.observation :as observation]))

(defn notice-scope []
  (if-let [root (browser/element "#notice")]
    {:status :ready :key :clr-star/notice :root root}
    {:status :waiting :reason :notice-missing}))

(defn capture-notice []
  (observation/capture-target notice-scope))

(defn read-notice [target]
  (observation/read-target target
    (fn [{:keys [root]}]
      {:title (some-> (.querySelector root "h2") .-textContent)
       :message (some-> (.querySelector root "p") .-textContent)})))

(comment
  ;; Browser session clr-star-browser-cljs; first prepare the app/browser README.
  (in-ns 'clr-star-browser.observation-record)
  (browser/status)
  (def notice-target-before (capture-notice))
  (def notice-before (read-notice notice-target-before))
  notice-before
  ;; In clr-star: (clr-star-bridge.recipes/notify! "A2実観察: REPLから更新した通知です")
  ;; Return here after the UI update. Re-capture if the old root became stale.
  (def notice-old-target-status (observation/target-status notice-target-before))
  (def notice-target-after
    (if (= :current (:status notice-old-target-status))
      notice-target-before
      (capture-notice)))
  (def notice-after (read-notice notice-target-after))
  notice-after
  ;; The data above has no DOM/function references; the handles stay in this REPL.
  ;; Next use browser/notebooks/clr_star_browser/export_observations.clj in the JVM session.
  :rcf)
