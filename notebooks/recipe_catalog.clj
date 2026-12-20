(ns wslc-clr-lab.recipe-catalog
  (:require [clojure.edn :as edn]
            [clojure.string :as str])
  (:import [System.IO Path File StringReader]
           [clojure.lang PushbackTextReader]))

(def ^:private lab-root
  (Path/GetDirectoryName (Path/GetDirectoryName (Path/GetFullPath *file*))))

(defn- fail [reason data]
  (throw (ex-info (name reason) (assoc data :reason reason))))

(defn- nonblank? [s] (and (string? s) (not (str/blank? s))))

(defn- resolve-path [root relative]
  (when-not (and (nonblank? relative)
                (not (Path/IsPathRooted relative))
                (not (some #{".."} (str/split relative #"[/\\]"))))
    (fail :invalid-relative-path {:path relative}))
  (Path/GetFullPath (Path/Combine root relative)))

(defn- read-edn [path]
  ;; Read exactly one EDN value. Never use the Clojure code reader/load-file here.
  (with-open [reader (PushbackTextReader. (StringReader. (slurp path)))]
    (let [eof (Object.)
          options {:eof eof :readers {} :default (fn [tag _]
                                                 (fail :unsupported-tag {:tag tag}))}
          value (edn/read options reader)]
      (when (identical? eof value) (fail :empty-edn {}))
      (when-not (identical? eof (edn/read options reader))
        (fail :trailing-edn {}))
      value)))

(defn- valid-ref? [reference]
  (and (map? reference) (nonblank? (:path reference))
       (nonblank? (:locator reference))))

(defn- validate-catalog [catalog]
  (when-not (and (map? catalog) (= :recipe-catalog (:kind catalog))
                (= 1 (:format-version catalog))
                (vector? (:recipes catalog))
                (every? (fn [recipe]
                          (and (map? recipe) (keyword? (:id recipe))
                               (every? nonblank? ((juxt :description :target) recipe))
                               (set? (:tags recipe)) (every? keyword? (:tags recipe))
                               (keyword? (:runtime recipe))
                               (vector? (:requires recipe)) (every? nonblank? (:requires recipe))
                               (keyword? (:effect recipe))
                               (valid-ref? (:source recipe))
                               (valid-ref? (:example recipe))))
                        (:recipes catalog)))
    (fail :invalid-catalog {}))
  catalog)

(defn- read-location [{:keys [repository root catalog] :as location}]
  (try
    (when-not (and (nonblank? repository) (nonblank? root)
                  (Path/IsPathFullyQualified root))
      (fail :invalid-location {}))
    (let [root (Path/GetFullPath root)
          path (resolve-path root catalog)
          data (validate-catalog (read-edn path))]
      ;; Validate reference paths while retaining references as data.
      (doseq [recipe (:recipes data) reference ((juxt :source :example) recipe)]
        (resolve-path root (:path reference)))
      {:recipes (mapv #(assoc % :key [repository (:id %)]
                               :origin {:repository repository :root root :catalog path})
                      (:recipes data))})
    (catch System.Exception error
      {:error {:reason (or (:reason (ex-data error)) :read-failed)
               :location location :message (.Message error)}})))

(defn read-catalogs
  "Read only explicitly supplied locations. Failures remain visible; colliding
  [repository id] entries are excluded, never silently selected or overwritten."
  [locations]
  (let [results (mapv read-location locations)
        recipes (vec (mapcat :recipes results))
        collisions (filter #(> (count (val %)) 1) (group-by :key recipes))
        conflicts (set (map key collisions))
        errors (into (vec (keep :error results))
                     (map (fn [[key entries]]
                            {:reason :id-collision :key key :origins (mapv :origin entries)})
                          collisions))]
    {:ok? (empty? errors) :errors errors
     :recipes (filterv #(not (contains? conflicts (:key %))) recipes)}))

(defn read-lab-catalog
  "Read this lab's fixed recipes/catalog.edn, independently of the REPL's cwd."
  []
  (read-catalogs [{:repository "wslc-clr-lab" :root lab-root
                   :catalog "recipes/catalog.edn"}]))

(defn search
  "AND filters: all tags, description substring, target substring, runtime.
  Text matches ignore case. Empty query returns all unambiguous recipes."
  [catalog {:keys [tags description target runtime]}]
  (let [includes? (fn [text query]
                    (or (nil? query)
                        (str/includes? (str/lower-case text) (str/lower-case query))))]
    (filterv (fn [recipe]
               (and (every? (:tags recipe) tags)
                    (includes? (:description recipe) description)
                    (includes? (:target recipe) target)
                    (or (nil? runtime) (= runtime (:runtime recipe)))))
             (:recipes catalog))))

(defn references
  "Resolve source/example for one unambiguous key, without reading/evaluating code.
  exists? reports current file presence; locators are human-readable hints."
  [catalog key]
  (if-let [recipe (first (filter #(= key (:key %)) (:recipes catalog)))]
    {:ok? true :key key :origin (:origin recipe)
     :references (into {}
                       (for [kind [:source :example]
                             :let [reference (get recipe kind)
                                   path (resolve-path (get-in recipe [:origin :root])
                                                      (:path reference))]]
                         [kind (assoc reference :absolute-path path :exists? (File/Exists path))]))}
    {:ok? false :reason (if (some #(and (= :id-collision (:reason %)) (= key (:key %)))
                                (:errors catalog))
                         :id-collision :not-found)
     :key key}))

(comment
  (load-file "C:/dev/wslc-clr-lab/notebooks/recipe_catalog.clj")
  (in-ns 'wslc-clr-lab.recipe-catalog)
  ;; Read this lab's fixed catalog; choosing catalog locations is unnecessary.
  (def recipe-index (read-lab-catalog))
  (select-keys recipe-index [:ok? :errors])
  ;; See what can be explored and which runtime executes each recipe.
  (mapv #(select-keys % [:id :description :runtime]) (:recipes recipe-index))
  (search recipe-index {:description "一覧"})
  (references recipe-index ["wslc-clr-lab" :host/container-list])
  ;; Optional: browser recipes can be found here without a browser REPL.
  (search recipe-index {:tags #{:read} :target "browser"})
  (references recipe-index ["wslc-clr-lab" :browser/observation])
  ;; Follow the references, then run the chosen recipe in its declared :runtime.
  ;; Catalog search and reference lookup do not execute the recipe itself.
  :rcf)
