(ns clr-star-bridge.catalog
  (:require [clojure.string :as str])
  (:import [ClrStarBridge Views Web]
           [System.IO Path]))

(def ^:private lab-root
  (Path/GetFullPath (Path/Combine (Path/GetDirectoryName *file*) "../../..")))
(load-file (Path/Combine lab-root "notebooks/recipe_catalog.clj"))
(require '[wslc-clr-lab.recipe-catalog :as catalog])

(defn- label [value]
  (subs (str value) 1))

(defn- query-values [params]
  (into {} (map (fn [key] [key (str/trim (str (get params key "")))])
                [:q :tag :runtime :recipe])))

(defn- choices [values]
  (into (sorted-map) (map (fn [value] [(label value) value]) values)))

(defn- filter-problem [query tags runtimes]
  (cond
    (and (seq (:tag query)) (not (contains? tags (:tag query))))
    {:reason :unknown-tag :message "指定したタグは目次にありません。"}
    (and (seq (:runtime query)) (not (contains? runtimes (:runtime query))))
    {:reason :unknown-runtime :message "指定したruntimeは目次にありません。"}
    :else nil))

(defn- selection-message [query selected recipes]
  (cond
    (str/blank? (:recipe query)) "レシピを選ぶと、前提条件と参照先を表示します。"
    (nil? selected) "指定したレシピが見つかりません。"
    (not-any? #(= (:key selected) (:key %)) recipes) "選択したレシピは現在の検索条件に含まれていません。"
    :else ""))

(defn- select-recipes [index query tag runtime]
  (let [filters (cond-> {:description (:q query)} tag (assoc :tags #{tag}) runtime (assoc :runtime runtime))
        recipes (catalog/search index filters)
        selected (first (filter #(= (:recipe query) (label (:id %))) (:recipes index)))
        references (when selected (catalog/references index (:key selected)))
        unknown? (and (seq (:recipe query)) (nil? selected))]
    {:recipes recipes :selected selected :references references
     :status (cond unknown? 404 (and references (not (:ok? references))) 503 :else 200)
     :error (if (and references (not (:ok? references))) "参照先を取得できません。" "")
     :selection-message (selection-message query selected recipes)}))

(defn browse
  "Search only supplied catalog data. Unknown filters are 400, unknown IDs 404,
  unreadable catalogs 503; an empty successful search remains 200."
  [index params]
  (let [query (query-values params)
        tags (choices (mapcat :tags (:recipes index)))
        runtimes (choices (map :runtime (:recipes index)))
        problem (filter-problem query tags runtimes)
        base {:query query :total (count (:recipes index)) :recipes [] :selected nil
              :references nil :tag-options (vec (keys tags)) :runtime-options (vec (keys runtimes))
              :status 200 :errors (vec (:errors index)) :error "" :selection-message ""}]
    (cond
      (not (:ok? index))
      (assoc base :status 503 :total 0 :tag-options [] :runtime-options []
                  :error "目次を読み込めません。")
      problem
      (assoc base :status 400 :errors [problem] :error (:message problem))
      :else
      (merge base (select-recipes index query (get tags (:tag query)) (get runtimes (:runtime query)))))))

(defn- string-array [values]
  (into-array System.String values))

(defn- render-view [id data]
  (Views/Render (name id) (to-array (mapcat (fn [[key value]] [(name key) value]) data))))

(defn- recipe-href [query id]
  (str "/recipes?"
       (str/join "&"
                 (map (fn [[key value]] (str (name key) "=" (System.Uri/EscapeDataString ^System.String value)))
                      [[:q (:q query)] [:tag (:tag query)] [:runtime (:runtime query)] [:recipe id]]))))

(defn- render-row [state recipe]
  (render-view :catalog-row
               {:Id (label (:id recipe)) :Description (:description recipe) :Runtime (label (:runtime recipe))
                :Tags (string-array (sort (map label (:tags recipe))))
                :Href (recipe-href (:query state) (label (:id recipe)))
                :Selected (= (:key recipe) (get-in state [:selected :key]))}))

(defn- detail-model [recipe references]
  (let [source (get-in references [:references :source])
        example (get-in references [:references :example])]
    {:Id (label (:id recipe)) :Description (:description recipe) :Runtime (label (:runtime recipe))
     :Tags (string-array (sort (map label (:tags recipe)))) :Requires (string-array (:requires recipe))
     :Effect (label (:effect recipe))
     :SourcePath (:path source) :SourceAbsolutePath (:absolute-path source) :SourceLocator (:locator source)
     :SourceExists (true? (:exists? source))
     :ExamplePath (:path example) :ExampleAbsolutePath (:absolute-path example) :ExampleLocator (:locator example)
     :ExampleExists (true? (:exists? example))}))

(defn- render-detail [state]
  (if (and (:selected state) (get-in state [:references :ok?]))
    (render-view :catalog-detail (detail-model (:selected state) (:references state)))
    ""))

(defn render-page [state]
  (render-view :catalog-page
               {:Count (int (count (:recipes state))) :Total (int (:total state))
                :Query (get-in state [:query :q]) :Tag (get-in state [:query :tag])
                :Runtime (get-in state [:query :runtime])
                :TagOptions (string-array (:tag-options state)) :RuntimeOptions (string-array (:runtime-options state))
                :Rows (apply str (map #(render-row state %) (:recipes state))) :Detail (render-detail state)
                :Error (:error state) :SelectionMessage (:selection-message state)}))

(defn- request-params [context]
  (into {} (map (fn [key] [key (.ToString (.get_Item (.. context Request Query) (name key)))])
                [:q :tag :runtime :recipe])))

(defn respond [context]
  (let [state (browse (catalog/read-lab-catalog) (request-params context))]
    (set! (.. context Response StatusCode) (int (:status state)))
    (Web/Html context (render-page state))))
