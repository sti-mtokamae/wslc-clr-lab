(ns pleasanter-browser.core
  (:require [browser-repl.core :as browser]))

(defn p [] (aget js/window "$p"))

(defn status []
  (assoc (browser/status)
         :p-present? (some? (p))
         :jquery-version (some-> (aget js/window "jQuery") (aget "fn") (aget "jquery"))))

(defn p-functions []
  (when-let [api (p)]
    (->> (js/Object.keys api)
         (array-seq)
         (filter #(fn? (aget api %)))
         (sort)
         (vec))))

(defn call!
  "Call an existing $p function with $p as this. It may update the server."
  [function-name & arguments]
  (let [api (p)
        f (when api (aget api function-name))]
    (when-not (fn? f)
      (throw (js/Error. (str "Missing $p function: " function-name))))
    (.apply f api (to-array arguments))))

(defonce marker-id "pleasanter-browser-repl-marker")

(defn unmount! []
  (when-let [node (.getElementById js/document marker-id)] (.remove node)))

(defn mount! []
  (unmount!)
  (let [node (.createElement js/document "div")]
    (set! (.-id node) marker-id)
    (set! (.-textContent node) "ClojureScript REPL connected")
    (set! (.. node -style -cssText)
          "position:fixed;bottom:12px;right:12px;z-index:99999;padding:8px;background:#153c35;color:white;font:14px sans-serif;pointer-events:none")
    (.appendChild (.-body js/document) node))
  :mounted)
