(ns browser-repl.connection
  (:require [browser-repl.core :as browser]))

(comment
  (browser/status)
  (browser/text "title")
  (count (browser/elements "input")))
