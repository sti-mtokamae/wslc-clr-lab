(ns react-lab.core
  (:require [browser-repl.react :as bridge]
            [helix.core :refer [defnc]]
            [helix.hooks :as hooks]
            [uix.core :as uix :refer [defui]]
            ["react" :as react]))

(defonce observation (atom nil))

(defui Badge []
  (uix/$ :span {:id "uix-badge"} "UIx inside Helix"))

(defnc Counter []
  (let [[count set-count] (hooks/use-state 0)
        context (react/useContext (aget (aget js/window "__reactLabHost") "Context"))]
    (hooks/use-effect [count context]
      (reset! observation {:count count :set-count set-count :context context})
      (fn [] (reset! observation nil)))
    (react/createElement "section" #js {:id "helix-counter"}
      (react/createElement "p" #js {:id "counter-context"} context)
      (react/createElement "output" #js {:id "counter-value"} (str count))
      (react/createElement "button" #js {:id "counter-inc" :onClick #(set-count inc)} "+1")
      (uix/$ Badge))))

(defn mount! [] (bridge/mount! Counter))
(defn unmount! [] (bridge/unmount!))
(defn set-host-context! [value] ((aget (aget js/window "__reactLabHost") "setValue") value))

(defn ContextProbe []
  (react/createElement "p" #js {:id "isolated-context"}
    (react/useContext (aget (aget js/window "__reactLabHost") "Context"))))
