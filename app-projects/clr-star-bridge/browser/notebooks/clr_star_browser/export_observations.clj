(ns clr-star-browser.export-observations
  (:require [clojure.edn :as edn]
            [shadow.cljs.devtools.api :as shadow])
  (:import [java.nio.file Files Paths OpenOption StandardOpenOption]))

(defn- observation-text [response]
  (when (or (nil? response) (:read-ex response) (seq (:err response))
            (not= 1 (count (:results response))))
    (throw (ex-info "Browser observation export failed" {:response response})))
  (let [text (edn/read-string (first (:results response)))
        bodies (when (string? text) (edn/read-string text))]
    (when-not (and (vector? bodies) (= 2 (count bodies))
                   (every? #(and (map? %) (= :observed (:status %))) bodies))
      (throw (ex-info "Capture two observed browser values before exporting" {})))
    text))

(defn export!
  "Transfer the two captured notice observations through shadow's connected
  runtime. Write a NEW staging EDN file; final record validation/save runs in CLR."
  [runtime-id output-path]
  (let [path (Paths/get output-path (make-array String 0))]
    (when-not (and (integer? runtime-id) (pos? runtime-id) (.isAbsolute path))
      (throw (ex-info "Specify the current browser runtime ID and absolute path" {})))
    (let [response (shadow/cljs-eval :browser
                     "(binding [*print-length* nil *print-level* nil] (pr-str [notice-before notice-after]))"
                     {:ns 'clr-star-browser.observation-record :runtime-id runtime-id})
          text (observation-text response)]
      (Files/writeString path text
        (into-array OpenOption [StandardOpenOption/CREATE_NEW StandardOpenOption/WRITE]))
      {:path (str path)
       :ids (mapv :observation-id (edn/read-string text))})))

(comment
  ;; JVM session clr-star-browser-clj, not the browser CLJS session.
  (in-ns 'clr-star-browser.export-observations)
  ;; Create a fresh .local/observations/<run> directory and use its absolute path.
  ;; Replace 3 with the current runtime ID shown by Calva's connection listing.
  (export! 3 "C:/dev/wslc-clr-lab/.local/observations/<run>/browser-observations.edn")
  :rcf)
