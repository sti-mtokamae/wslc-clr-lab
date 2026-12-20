(ns wslc-clr-lab.observation-resume
  (:require [clojure.edn :as edn])
  (:import [System.IO Path Directory File]
           [System Guid]))

(def lab-root
  (Path/GetDirectoryName (Path/GetDirectoryName (Path/GetFullPath *file*))))

(load-file (Path/Combine lab-root "notebooks/recipe_catalog.clj"))
(load-file (Path/Combine lab-root "notebooks/observation_store.clj"))
(require '[wslc-clr-lab.recipe-catalog :as catalog]
         '[wslc-clr-lab.observation-store :as store])

(defn- directory-path [directory]
  (when-not (and (string? directory) (Path/IsPathFullyQualified directory))
    (throw (ex-info "Specify an absolute observation directory"
                    {:reason :absolute-path-required :path directory})))
  (Path/GetFullPath directory))

(defn save-demo!
  "Save the two trusted synthetic fixtures once. Loading this notebook writes nothing."
  [directory]
  (let [directory (directory-path directory)
        records (edn/read-string (slurp (Path/Combine lab-root "observations/example.edn")))
        paths (mapv #(Path/Combine directory %) ["before.edn" "after.edn"])]
    (when-not (and (vector? records) (= 2 (count records)))
      (throw (ex-info "Expected two synthetic observations" {:reason :invalid-fixtures})))
    (doseq [record records] (store/validate-record record))
    (when (some #(File/Exists %) paths)
      (throw (ex-info "Choose a new directory; demo records already exist"
                      {:reason :demo-file-exists :directory directory})))
    (Directory/CreateDirectory directory)
    {:directory directory :saved (mapv store/save! paths records)}))

(defn resume-demo
  "Rebuild the result only from saved files and this lab's current fixed catalog."
  [directory]
  (let [directory (directory-path directory)
        before (store/read-record (Path/Combine directory "before.edn"))
        after (store/read-record (Path/Combine directory "after.edn"))
        index (catalog/read-lab-catalog)]
    {:records [before after]
     :comparison (store/compare-records before after)
     :resume (store/resume index after)}))

(comment
  (load-file "C:/dev/wslc-clr-lab/notebooks/observation_resume.clj")
  (in-ns 'wslc-clr-lab.observation-resume)
  (def demo-directory
    (Path/Combine lab-root (str ".local/observations/a2-" (Guid/NewGuid))))
  (save-demo! demo-directory)
  (def resumed (resume-demo demo-directory))
  (mapv :id (:records resumed))
  (:comparison resumed)
  (get-in resumed [:resume :recipe :references])
  (get-in resumed [:resume :warnings]))
