(ns pleasanter-browser.recipes
  (:require [browser-repl.core :as browser]
            [pleasanter-browser.core :as pleasanter]))

(comment
  ;; Load these recipes in the pleasanter-browser-cljs REPL.
  (require 'pleasanter-browser.recipes :reload-all)

  ;; Confirm URL and page-id before operating on a runtime.
  (pleasanter/status)
  (pleasanter/p-functions)
  (count (browser/elements "input"))
  ;; Reversible DOM-only experiment; no API call or password/form reading.
  (pleasanter/mount!)
  (browser/text "#pleasanter-browser-repl-marker")
  (pleasanter/unmount!)
  ;; call! is for deliberate use of inspected $p functions, not auto execution.
  )
