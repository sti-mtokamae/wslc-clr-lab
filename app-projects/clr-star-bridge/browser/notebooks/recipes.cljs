(ns clr-star-browser.recipes
  (:require [browser-repl.core :as browser]
            [browser-repl.react :as bridge]
            [clr-star-browser.core :as island]))

(comment
  (browser/status)
  (bridge/status)
  (island/mount!)
  @island/observation
  ((:set-count @island/observation) 9)
  ;; From the CLR session, refresh-island-shell! patches the outer section.
  ;; The React counter must survive while data-ignore-morph remains present.
  @island/observation
  (island/unmount!))
