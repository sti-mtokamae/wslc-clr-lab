(ns clr-star-bridge.observations
  (:require [clojure.edn :as edn])
  (:import [System.IO Path]))

(def lab-root
  (Path/GetFullPath (Path/Combine (Path/GetDirectoryName *file*) "../../..")))
(load-file (Path/Combine lab-root "notebooks/recipe_catalog.clj"))
(load-file (Path/Combine lab-root "notebooks/observation_store.clj"))
(require '[wslc-clr-lab.observation-store :as store]
         '[wslc-clr-lab.recipe-catalog :as catalog])

(defn record-observation
  "Wrap a real browser observation and link back to the app's full workflow."
  [body provenance previous]
  (store/validate-record
    {:kind :observation :format-version 1
     :id (:observation-id body) :observed-at (:observed-at body)
     :evidence :observed :provenance provenance
     :recipe ["wslc-clr-lab" :clr-star/notice-observation]
     :links {:previous previous} :body body}))

(comment
  ;; CLR session clr (or clr-star); ../browser/OBSERVATION.md explains all steps.
  (load-file "C:/dev/wslc-clr-lab/app-projects/clr-star-bridge/notebooks/observations.clj")
  (in-ns 'clr-star-bridge.observations)
  ;; Search first; opening a reference does not execute the recipe.
  (def recipe-index (catalog/read-lab-catalog))
  (select-keys recipe-index [:ok? :errors])
  (mapv #(select-keys % [:id :description :runtime :requires])
        (catalog/search recipe-index {:tags #{:clr-star}}))
  (catalog/references recipe-index ["wslc-clr-lab" :clr-star/notify])
  (catalog/references recipe-index ["wslc-clr-lab" :clr-star/notice-observation])
  ;; Use the actual directory written by the JVM export step.
  (def data-directory "C:/dev/wslc-clr-lab/.local/observations/<run-directory>")
  (def browser-bodies
    (edn/read-string (slurp (str data-directory "/browser-observations.edn"))))
  ;; Replace commit/snapshot with the source version of the current observation.
  (def source-version
    {:repository "wslc-clr-lab"
     :revision {:commit "<git rev-parse HEAD>" :worktree :modified
                :snapshot "<local source snapshot label>"}})
  (def real-records
    [(record-observation (first browser-bodies) source-version [])
     (record-observation (second browser-bodies) source-version
       [(:observation-id (first browser-bodies))])])
  (def record-paths [(str data-directory "/before.edn") (str data-directory "/after.edn")])
  ;; Create-new only: use a fresh directory for a new capture.
  (mapv store/save! record-paths real-records)
  ;; From the next line onward, only saved files and the current catalog are needed.
  (def restored (mapv store/read-record record-paths))
  (def compared (store/compare-records (first restored) (second restored)))
  (def resumed (store/resume (catalog/read-lab-catalog) (second restored)))
  (:evidence (second restored))
  compared
  (:warnings resumed)
  :rcf)
