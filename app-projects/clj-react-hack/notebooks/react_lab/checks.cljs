(ns react-lab.checks
  (:require [browser-repl.core :as browser]
            [browser-repl.react :as bridge]
            [react-lab.core :as lab]
            ["react" :as react]))

(defn check! [page-id stage]
  (assert (= page-id (:page-id (browser/status))) "Wrong page/runtime")
  (assert (= "http://127.0.0.1:29651/" (:url (browser/status))))
  (assert (identical? react (bridge/react)) "A different React instance was imported")
  (assert (nil? (:lastError (bridge/status))))
  (case stage
    :mounted (do (assert (= "0" (browser/text "#counter-value")))
                 (assert (= "host-provider" (:context @lab/observation)))
                 (assert (= "UIx inside Helix" (browser/text "#uix-badge"))))
    :updated (do (assert (= "7" (browser/text "#counter-value")))
                 (assert (= "updated-provider" (:context @lab/observation)))
                 (assert (= "outside-provider" (browser/text "#isolated-context"))))
    :unmounted (do (assert (nil? @lab/observation))
                   (assert (nil? (browser/element "#helix-counter")))
                   (assert (nil? (browser/element "#isolated-context"))))
    (throw (js/Error. "Unknown check stage")))
  {:result :passed :stage stage :page-id page-id :bridge (bridge/status)})
