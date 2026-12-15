(ns clr-star-browser.core
  (:require [browser-repl.react :as bridge]))

(defonce observation (atom nil))

(defn Counter []
  (let [react (bridge/react)
        [count set-count] (.useState ^js react 0)]
    (.useEffect ^js react
      (fn []
        (reset! observation {:count count :set-count set-count})
        (fn [] (reset! observation nil)))
      #js [count set-count])
    (.createElement ^js react "section" #js {:id "react-counter"}
      (.createElement ^js react "output" #js {:id "react-count"} (str count))
      (.createElement ^js react "button" #js {:id "react-increment" :onClick #(set-count inc)} "+1"))))

(defn mount! [] (bridge/mount! Counter))
(defn unmount! [] (bridge/unmount!))
