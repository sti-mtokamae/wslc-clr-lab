(ns pleasanter-lab.investigation
  (:require [clojure.string :as str])
  (:import [Implem.DefinitionAccessor Def]
           [Newtonsoft.Json.Linq JObject]))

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

(comment
  ;; Load this file in the CLR REPL; definitions only, no DB writes.
  (template-counts)
  (template-summary "Template30"))
