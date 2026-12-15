(ns clr-star-browser.checks
  (:require [browser-repl.core :as browser]
            [browser-repl.react :as bridge]
            [clr-star-browser.core :as island]))

(defonce original-root (atom nil))
(defn check! [page-id stage]
  (assert (= page-id (:page-id (browser/status))) "Wrong page/runtime")
  (assert (nil? (:lastError (bridge/status))))
  (case stage
    :mounted (do (assert (= "0" (browser/text "#react-count")))
                 (reset! original-root (browser/element "#react-root")))
    :patched (do (assert (= "from-clr-repl" (browser/text "#server-message")))
                 (assert (= "9" (browser/text "#react-count")))
                 (assert (= 9 (:count @island/observation)))
                 (assert (identical? @original-root (browser/element "#react-root"))))
    :removed (do (assert (nil? (browser/element "#react-root")))
                 (assert (nil? @island/observation))
                 (assert (zero? (:roots (bridge/status)))))
    :reinserted (do (assert (= "0" (browser/text "#react-count")))
                    (assert (not (identical? @original-root (browser/element "#react-root"))))
                    (assert (= 1 (:roots (bridge/status)))))
    (throw (js/Error. "Unknown check stage")))
  {:result :passed :stage stage :page-id page-id :bridge (bridge/status)})
