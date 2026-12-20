(ns wslc-clr-lab.observation-store
  (:require [clojure.edn :as edn]
            [clojure.string :as str]
            [clojure.data :as data]
            [wslc-clr-lab.recipe-catalog :as catalog])
  (:import [System.IO Path File FileStream FileMode FileAccess FileShare StreamWriter StringReader]
           [System.Text UTF8Encoding]
           [System DateTimeOffset Double]
           [System.Globalization CultureInfo]
           [clojure.lang PushbackTextReader]))

(defn- fail [reason details]
  (throw (ex-info (name reason) (assoc details :reason reason))))

(defn- nonblank? [s]
  (and (string? s) (not (str/blank? s))))

(defn- absolute-path [path]
  (when-not (and (nonblank? path) (Path/IsPathFullyQualified path))
    (fail :absolute-path-required {:path path}))
  (Path/GetFullPath path))

(defn portable?
  "Conservative shared EDN subset. Live handles, functions, symbols, tagged
  objects, records, lazy sequences, ratios and non-finite numbers are rejected."
  [value]
  (cond
    (or (nil? value) (boolean? value) (string? value) (keyword? value) (integer? value)) true
    (instance? Double value) (Double/IsFinite value)
    (and (map? value) (not (record? value)))
    (every? (fn [[k v]] (and (portable? k) (portable? v))) value)
    (or (vector? value) (set? value)) (every? portable? value)
    :else false))

(defn- utc-time? [value]
  (and (string? value)
       (re-matches #"\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,7})?Z" value)
       (try
         (DateTimeOffset/Parse value CultureInfo/InvariantCulture)
         true
         (catch System.FormatException _ false))))

(defn- revision? [revision evidence]
  (and (map? revision)
       (contains? #{:clean :modified :unknown} (:worktree revision))
       (if (= :observed evidence)
         (nonblank? (:commit revision))
         (or (nonblank? (:label revision)) (nonblank? (:commit revision))))
       (or (not= :modified (:worktree revision)) (nonblank? (:snapshot revision)))))

(defn- envelope? [{:keys [kind format-version id observed-at evidence provenance recipe links body]}]
  (and (= :observation kind) (= 1 format-version) (nonblank? id)
       (utc-time? observed-at) (contains? #{:synthetic :observed} evidence)
       (map? provenance) (nonblank? (:repository provenance))
       (revision? (:revision provenance) evidence)
       (vector? recipe) (= 2 (count recipe))
       (nonblank? (first recipe)) (keyword? (second recipe))
       (or (nil? links)
           (and (map? links) (vector? (:previous links))
                (every? nonblank? (:previous links))))
       (map? body) (= id (:observation-id body)) (= observed-at (:observed-at body))
       (keyword? (:status body)) (map? (:page body)) (nonblank? (get-in body [:page :url]))
       (map? (:target body)) (some? (get-in body [:target :key]))))

(defn validate-record
  "Validate an observation envelope without changing its body. Revision fields
  are caller assertions; this function does not inspect Git or the live target."
  [record]
  (when-not (portable? record) (fail :nonportable-value {}))
  (when-not (and (map? record) (envelope? record)) (fail :invalid-observation {}))
  record)

(defn- serialize [record]
  (binding [*print-length* nil *print-level* nil *print-meta* false
            *print-dup* false *print-readably* true *print-namespace-maps* false]
    (str (pr-str record) "\n")))

(defn save!
  "Create one UTF-8 EDN file at an explicit absolute path. Parent must exist.
  Existing files are never overwritten. Invalid records do not touch the path."
  [path record]
  (let [path (absolute-path path)
        text (serialize (validate-record record))
        created? (atom false)]
    (try
      (with-open [stream (FileStream. path FileMode/CreateNew FileAccess/Write FileShare/None)]
        (reset! created? true)
        (with-open [writer (StreamWriter. stream (UTF8Encoding. false true))]
          (.Write writer ^System.String text)))
      {:ok? true :path path :id (:id record)}
      (catch System.Exception error
        (when @created? (File/Delete path))
        (throw (ex-info "Observation save failed"
                        {:reason :save-failed :path path :created? @created?} error))))))

(defn- read-value [path]
  (with-open [reader (PushbackTextReader.
                      (StringReader. (File/ReadAllText path (UTF8Encoding. false true))))]
    (let [eof (Object.)
          options {:eof eof :readers {}
                   :default (fn [tag _] (fail :unsupported-tag {:tag tag}))}
          value (edn/read options reader)]
      (when (identical? eof value) (fail :empty-edn {}))
      (when-not (identical? eof (edn/read options reader)) (fail :trailing-edn {}))
      value)))

(defn read-record
  "Read exactly one EDN record. No code evaluation, custom tags or live values."
  [path]
  (let [path (absolute-path path)]
    (try
      (validate-record (read-value path))
      (catch System.Exception error
        (throw (ex-info "Observation read failed"
                        {:reason :read-failed :path path
                         :cause-reason (:reason (ex-data error))} error))))))

(defn- comparison-problem [before after]
  (cond
    (not= (:recipe before) (:recipe after)) :different-recipe
    (not= (:evidence before) (:evidence after)) :different-evidence
    (not= (:provenance before) (:provenance after)) :different-provenance
    (not= (get-in before [:body :page :url]) (get-in after [:body :page :url])) :different-page
    (not= (get-in before [:body :target :key]) (get-in after [:body :target :key])) :different-target
    (not-every? #(= :observed (get-in % [:body :status])) [before after]) :not-observed
    (not-every? #(contains? (:body %) :value) [before after]) :missing-value
    :else nil))

(defn compare-records
  "Compare values only for observations with matching declared context.
  Matching labels do not prove source identity or causality. Original records stay intact."
  [before after]
  (validate-record before)
  (validate-record after)
  (if-let [reason (comparison-problem before after)]
    {:status :not-comparable :reason reason :before-id (:id before) :after-id (:id after)}
    (let [left (get-in before [:body :value])
          right (get-in after [:body :value])
          [before-only after-only common] (data/diff left right)]
      {:status (if (= left right) :unchanged :changed)
       :before-id (:id before) :after-id (:id after)
       :before-only before-only :after-only after-only :common common})))

(defn resume
  "Retain the saved observation and find recipe references in the CURRENT
  catalog. Historical source/revision availability is explicitly unverified."
  [index record]
  (validate-record record)
  (let [references (catalog/references index (:recipe record))
        warnings (cond-> [:source-version-unverified]
                   (not (:ok? index)) (conj :partial-catalog))]
    {:ok? (:ok? references) :observation record :recipe references
     :warnings warnings :catalog-errors (:errors index)}))
