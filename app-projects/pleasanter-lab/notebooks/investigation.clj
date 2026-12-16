(ns pleasanter-lab.investigation
  (:require [clojure.string :as str])
  (:import [Implem.DefinitionAccessor Def Parameters]
           [Newtonsoft.Json.Linq JObject]
           [System.Data.Common DbCommand]
           [Npgsql NpgsqlConnection]))

(defn template-counts []
  {:all (.Count Def/TemplateDefinitionCollection)
   :languages (frequencies (map #(.Language %) Def/TemplateDefinitionCollection))})

(defn template-summary [id]
  (when-let [template (first (filter #(= id (.Id %)) Def/TemplateDefinitionCollection))]
    (let [settings (when-not (str/blank? (.SiteSettingsTemplate template))
                     (JObject/Parse (.SiteSettingsTemplate template)))
          columns (fn [key] (when settings (mapv str (.GetValue settings key))))]
      {:id (.Id template) :title (.Title template) :language (.Language template)
       :reference-type (when settings (str (.GetValue settings "ReferenceType")))
       :grid-columns (columns "GridColumns") :editor-columns (columns "EditorColumns")})))

(defn saved-site
  "Read one site's saved settings using the application's DB User connection."
  [site-id]
  (with-open [connection (NpgsqlConnection. (.UserConnectionString Parameters/Rds))]
    (.Open connection)
    (with-open [command (.CreateCommand connection)]
      (set! (.CommandText command)
        "SELECT \"SiteId\", \"Title\", \"ReferenceType\", \"ParentId\", \"SiteSettings\" FROM \"Implem.Pleasanter\".\"Sites\" WHERE \"SiteId\" = @site_id")
      (let [parameter (.CreateParameter ^DbCommand command)]
        (set! (.ParameterName parameter) "site_id")
        (set! (.Value parameter) (long site-id))
        (.Add (.Parameters ^DbCommand command) parameter))
      (with-open [reader (.ExecuteReader command)]
        (when (.Read reader)
          (let [settings (JObject/Parse (.GetString reader 4))
                strings (fn [key] (mapv str (.GetValue settings key)))
                editor (.GetValue settings "EditorColumnHash")]
            {:id (.GetInt64 reader 0) :title (.GetString reader 1)
             :reference-type (.GetString reader 2) :parent-id (.GetInt64 reader 3)
             :settings-version (str (.GetValue settings "Version"))
             :grid-columns (strings "GridColumns")
             :editor-columns (when editor (mapv str (.GetValue editor "General")))
             :column-labels (into {} (for [column (.GetValue settings "Columns")
                                          :let [label (.GetValue column "LabelText")]
                                          :when label]
                                      [(str (.GetValue column "ColumnName")) (str label)]))}))))))

(comment
  ;; Load this file in the CLR REPL; definitions only, no DB writes.
  (template-counts)
  (template-summary "Template30")
  ;; Use the actual site ID created through the UI; it is local to this DB.
  (saved-site 1)
  (let [template (template-summary "Template30")
        saved (saved-site 1)]
    {:grid-matches? (= (:grid-columns template) (:grid-columns saved))
     :editor-matches? (= (:editor-columns template) (:editor-columns saved))}))
