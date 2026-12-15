(ns browser-repl.core)

;; A page identity survives hot reload, but changes on a page navigation/reload.
(defonce page-id (str (random-uuid)))

(defn status []
  {:page-id page-id
   :url (.-href js/location)
   :title (.-title js/document)
   :ready-state (.-readyState js/document)})

(defn element [selector]
  (.querySelector js/document selector))

(defn elements [selector]
  (vec (array-seq (.querySelectorAll js/document selector))))

(defn text [selector]
  (some-> (element selector) .-textContent))
