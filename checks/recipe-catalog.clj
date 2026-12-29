(ns wslc-clr-lab.recipe-catalog-check
  (:require [clojure.test :refer [deftest is run-tests]]))

(def lab-root
  (System.IO.Path/GetDirectoryName
    (System.IO.Path/GetDirectoryName (System.IO.Path/GetFullPath *file*))))

(load-file (System.IO.Path/Combine lab-root "notebooks/recipe_catalog.clj"))
(require '[wslc-clr-lab.recipe-catalog :as catalog])
(def locations
  [{:repository "wslc-clr-lab" :root lab-root :catalog "recipes/catalog.edn"}])

(deftest existing-recipes
  (let [index (catalog/read-lab-catalog)]
    (is (:ok? index))
    (is (= 12 (count (:recipes index))))
    (is (= index (catalog/read-catalogs locations)))
    (is (= #{(System.IO.Path/GetFullPath (System.IO.Path/Combine lab-root "recipes/catalog.edn"))} (set (map #(get-in % [:origin :catalog]) (:recipes index)))))
    (is (= [:catalog/browse] (mapv :id (catalog/search index {:tags #{:catalog :search} :runtime :clojure-clr}))))
    (is (= 3 (count (catalog/search index {:tags #{:read} :target "BROWSER"}))))
    (is (= [:host/container-list] (mapv :id (catalog/search index {:description "一覧"}))))
    (is (= 2 (count (catalog/search index {:tags #{:read :observation} :runtime :clojurescript}))))
    (is (= [:clr-star/notify :clr-star/notice-observation :clr-star/capture-notice :clr-star/export-observations :clr-star/react-counter-review] (mapv :id (catalog/search index {:tags #{:clr-star}}))))
    (is (= [:clr-star/notice-observation] (mapv :id (catalog/search index {:tags #{:clr-star :resume} :runtime :multi-repl}))))
    (is (= "app-projects/clr-star-bridge/browser/OBSERVATION.md" (get-in (catalog/references index ["wslc-clr-lab" :clr-star/notice-observation]) [:references :example :path])))
    (is (empty? (catalog/search index {:target "no-such-target"})))
    (doseq [recipe (:recipes index)]
      (let [refs (catalog/references index (:key recipe))]
        (is (:ok? refs))
        (is (every? :exists? (vals (:references refs))))))
    (is (= :not-found (:reason (catalog/references index ["other" :host/prerequisites]))))))

(deftest explicit-locations-and-collisions
  (let [missing (assoc (first locations) :catalog "recipes/not-present.edn")
        partial (catalog/read-catalogs [(first locations) missing])
        collision (catalog/read-catalogs [(first locations) (first locations)])
        other-repo (catalog/read-catalogs [(first locations) (assoc (first locations) :repository "another-repo")])]
    (is (not (:ok? partial)))
    (is (= 12 (count (:recipes partial))))
    (is (= :read-failed (get-in partial [:errors 0 :reason])))
    (is (= missing (get-in partial [:errors 0 :location])))
    (is (not (:ok? collision)))
    (is (empty? (:recipes collision)))
    (is (= :id-collision (:reason (catalog/references collision ["wslc-clr-lab" :host/prerequisites]))))
    (is (:ok? other-repo))
    (is (= 24 (count (:recipes other-repo))))))

(deftest split-explicit-locations
  (let [relative (str ".local/recipe-catalog-split-" (System.Guid/NewGuid))
        directory (System.IO.Path/Combine lab-root relative)
        paths (mapv #(System.IO.Path/Combine directory %) ["first.edn" "second.edn"])
        data (clojure.edn/read-string (slurp (System.IO.Path/Combine lab-root "recipes/catalog.edn")))
        groups [(vec (take 2 (:recipes data))) (vec (drop 2 (:recipes data)))]]
    (System.IO.Directory/CreateDirectory directory)
    (try
      (doseq [[path recipes] (map vector paths groups)]
        (binding [*print-length* nil *print-level* nil]
          (spit path (pr-str (assoc data :recipes recipes)))))
      (let [index (catalog/read-catalogs
                    (mapv #(assoc (first locations) :catalog (str relative "/" %))
                          ["first.edn" "second.edn"]))
            default (catalog/read-lab-catalog)]
        (is (:ok? index))
        (is (= 12 (count (:recipes index))))
        (is (= (set (map :key (:recipes default))) (set (map :key (:recipes index)))))
        (is (= 2 (count (set (map #(get-in % [:origin :catalog]) (:recipes index)))))))
      (finally
        (doseq [path paths] (System.IO.File/Delete path))
        (System.IO.Directory/Delete directory)))))

(deftest untrusted-edn-and-location
  (let [relative (str ".local/recipe-catalog-check-" (System.Guid/NewGuid))
        directory (System.IO.Path/Combine lab-root relative)
        path (System.IO.Path/Combine directory "catalog.edn")
        marker (System.IO.Path/Combine directory "must-not-exist.txt")
        location {:repository "fixture" :root lab-root :catalog (str relative "/catalog.edn")}
        read! #(catalog/read-catalogs [location])]
    (System.IO.Directory/CreateDirectory directory)
    (try
      (doseq [text ["" "{" "nil" "{}" "{:kind :recipe-catalog :format-version 99 :recipes []}"
                    "{:kind :recipe-catalog :format-version 1 :recipes []} {}"
                    "#unknown/tag {}"
                    "#=(throw (System.Exception. \"must never execute\"))"]]
        (spit path text)
        (is (not (:ok? (read!))) text)
        (is (empty? (:recipes (read!))) text))
      (spit path (str "#=(spit " (pr-str marker) " \"executed\")"))
      (is (not (:ok? (read!))))
      (is (not (System.IO.File/Exists marker)))
      (let [data (clojure.edn/read-string
                   (slurp (System.IO.Path/Combine lab-root "recipes/catalog.edn")))]
        (spit path (pr-str (assoc-in data [:recipes 0 :source :path] "../outside.clj")))
        (is (= :invalid-relative-path (get-in (read!) [:errors 0 :reason])))
        (spit path (pr-str (assoc-in data [:recipes 0 :source :path] "missing-source.clj")))
        (is (:ok? (read!)))
        (is (false? (get-in (catalog/references (read!) ["fixture" :host/prerequisites])
                           [:references :source :exists?]))))
      (is (= :invalid-location
             (get-in (catalog/read-catalogs [(assoc location :root ".")]) [:errors 0 :reason])))
      ;; Both catalog entry points are independent of the REPL's working directory.
      (let [previous (System.IO.Directory/GetCurrentDirectory)]
        (try
          (System.IO.Directory/SetCurrentDirectory directory)
          (let [index (catalog/read-lab-catalog)]
            (is (:ok? index))
            (is (= 12 (count (:recipes index))))
            (is (= index (catalog/read-catalogs locations))))
          (finally (System.IO.Directory/SetCurrentDirectory previous))))
      (finally
        (System.IO.File/Delete path)
        (System.IO.File/Delete marker)
        (System.IO.Directory/Delete directory)))))

(deftest uncommitted-executable-recipes-are-in-catalog
  (let [paths (set (map #(get-in % [:source :path]) (:recipes (catalog/read-lab-catalog))))
        expected
        ["notebooks/readiness.clj"
         "notebooks/observation_resume.clj"
         "app-projects/clr-star-bridge/notebooks/observations.clj"
         "app-projects/clr-star-bridge/browser/notebooks/clr_star_browser/observation_record.cljs"
         "app-projects/clr-star-bridge/browser/notebooks/clr_star_browser/export_observations.clj"]]
    (doseq [path expected]
      (is (contains? paths path) (str "Executable recipe missing from catalog: " path)))))

(let [result (run-tests 'wslc-clr-lab.recipe-catalog-check)]
  (assert (zero? (+ (:fail result) (:error result))) (pr-str result))
  result)
