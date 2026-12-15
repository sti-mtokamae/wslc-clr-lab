(ns pleasanter-browser.checks
  (:refer-clojure :exclude [run!])
  (:require [browser-repl.core :as browser]
            [pleasanter-browser.core :as p]))

(defn run! [expected-page-id]
  (let [before (p/status)]
    (assert (= expected-page-id (:page-id before)) "Wrong browser runtime")
    (assert (= "http://127.0.0.1:25180/" (:url before)))
    (assert (:p-present? before))
    (assert (seq (:jquery-version before)))
    (assert (seq (p/p-functions)))
    (assert (= "2026/12/15" (p/call! "shortDateString" (js/Date. 2026 11 15))))
    (assert (try (p/call! "__browser_repl_missing_function") false
                 (catch js/Error _ true)))
    (assert (nil? (browser/element (str "#" p/marker-id))) "An experiment is already mounted")
    (try
      (p/mount!)
      (assert (= "ClojureScript REPL connected" (browser/text (str "#" p/marker-id))))
      (assert (= expected-page-id (:page-id (p/status))))
      (finally (p/unmount!)))
    (assert (nil? (browser/element (str "#" p/marker-id))))
    {:result :passed :page-id expected-page-id
     :p-functions (count (p/p-functions))
     :checked [:existing-js-call :missing-function-error :dom-mount :dom-cleanup]}))
