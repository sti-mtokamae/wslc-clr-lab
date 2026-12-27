(ns clr-star-bridge.saved-counter
  (:require [clojure.string :as str])
  (:import [ClrStarBridge Views Web]
           [System DateTimeOffset]
           [System.Globalization CultureInfo]
           [System.IO Path]))

(load-file (Path/Combine (Path/GetDirectoryName *file*) "observations.clj"))
(require '[wslc-clr-lab.observation-store :as store])

(def ^:private record-directory
  (Path/GetFullPath
    (Path/Combine (Path/GetDirectoryName *file*)
                  "../browser/observations/react-counter-20261226")))

(def ^:private stage-order [:baseline :patched :removed :reinserted])

(def ^:private stage-labels
  {:baseline "基準" :patched "外枠更新" :removed "島の削除" :reinserted "再挿入"})

(defn- observation-context [{:keys [body]}]
  [(select-keys (:page body) [:url :page-id])
   (select-keys (:execution body) [:build :runtime-id])])

(defn- validate-series! [records]
  (let [ids (mapv :id records)
        times (mapv #(DateTimeOffset/Parse (:observed-at %) CultureInfo/InvariantCulture)
                    records)
        [[page execution] :as contexts] (mapv observation-context records)]
    (when-not (and (= stage-order (mapv #(get-in % [:body :stage]) records))
                   (apply distinct? ids)
                   (every? not-empty (vals page))
                   (string? (:page-id page))
                   (= :browser (:build execution))
                   (integer? (:runtime-id execution))
                   (apply = contexts)
                   (every? (fn [[before after]] (neg? (compare before after)))
                           (partition 2 1 times))
                   (= (into [[]] (map vector (butlast ids)))
                      (mapv #(get-in % [:links :previous]) records)))
      (throw (ex-info "Saved counter series is inconsistent" {:reason :invalid-series})))))

(defn read-review
  "Read the four saved counter observations and compare their DOM values."
  []
  (let [records (mapv #(store/read-record (Path/Combine record-directory (str (name %) ".edn")))
                      stage-order)
        _ (validate-series! records)
        comparisons (mapv (fn [[before after]] (store/compare-records before after))
                          (partition 2 1 records))]
    (when (some #(= :not-comparable (:status %)) comparisons)
      (throw (ex-info "Saved counter values cannot be compared" {:reason :not-comparable})))
    {:stages (mapv (fn [{:keys [observed-at body]}]
                     {:stage (:stage body) :observed-at observed-at :value (:value body)})
                   records)
     :comparisons comparisons}))

(defn- presence [present?]
  (if present? "あり" "なし"))

(defn- stage-row [{:keys [stage observed-at value]}]
  [(stage-labels stage) observed-at (:shell-text value)
   (presence (:react-root-present? value)) (presence (:counter-present? value))
   (if (contains? value :counter-text) (pr-str (:counter-text value)) "要素なし")])

(defn- diff-text [values]
  (let [fields [[:shell-text "外枠" identity]
                [:react-root-present? "島" presence]
                [:counter-present? "カウンター" presence]
                [:counter-text "表示値" pr-str]]
        lines (for [[key label render] fields
                    :when (contains? values key)]
                (str label ": " (render (get values key))))]
    (if (seq lines) (str/join "\n" lines) "—")))

(defn- comparison-row [[before after] {:keys [before-only after-only common]}]
  [(str (stage-labels (:stage before)) " → " (stage-labels (:stage after)))
   (diff-text before-only) (diff-text after-only) (diff-text common)])

(defn- rows-array [rows]
  (into-array (class (make-array System.String 0))
              (map #(into-array System.String %) rows)))

(defn page-model
  "Project the saved values and differences into Razor's display fields."
  [{:keys [stages comparisons]}]
  {:Stages (rows-array (map stage-row stages))
   :Comparisons (rows-array (map comparison-row (partition 2 1 stages) comparisons))
   :Error ""})

(defn respond [context]
  (let [model (try
                (page-model (read-review))
                (catch clojure.lang.ExceptionInfo _
                  (set! (.. context Response StatusCode) 503)
                  (assoc (page-model nil) :Error "保存済みの観察記録を読み込めませんでした。")))]
    (Web/Html context
              (Views/Render "saved-counter-page"
                            (to-array (mapcat (fn [[key value]] [(name key) value]) model))))))
