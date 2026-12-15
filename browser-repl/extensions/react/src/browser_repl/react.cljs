(ns browser-repl.react)

(defn bridge []
  (or (aget js/window "__browserReplReact")
      (throw (js/Error. "The host has not installed the React REPL bridge"))))

(defn react [] (aget (bridge) "React"))
(defn status [] (js->clj (.status ^js (bridge)) :keywordize-keys true))
(defn mount!
  ([component] (mount! component "main"))
  ([component slot] (mount! component slot {}))
  ([component slot props] (.mount ^js (bridge) component #js {:slot slot :props (clj->js props)})))
(defn unmount!
  ([] (unmount! "main"))
  ([slot] (.unmount ^js (bridge) slot)))
