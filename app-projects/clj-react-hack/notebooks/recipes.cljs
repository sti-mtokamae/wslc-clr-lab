(ns react-lab.recipes
  (:require [browser-repl.core :as browser]
            [browser-repl.react :as bridge]
            [react-lab.core :as lab]))

(comment
  (browser/status)
  (bridge/status)
  (lab/mount!)
  ;; Read effects in a subsequent evaluation.
  @lab/observation
  ((:set-count @lab/observation) 7)
  (lab/set-host-context! "changed-from-repl")
  (lab/unmount!)
  @lab/observation)
