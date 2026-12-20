(ns clr-star-bridge.catalog-check
  (:require [clojure.string :as str]
            [clojure.test :refer [deftest is run-tests]]
            [clr-star-bridge.catalog :as web]
            [clr-star-bridge.recipes :as recipe]
            [wslc-clr-lab.recipe-catalog :as catalog])
  (:import [System.IO MemoryStream StreamReader]
           [System.Net WebUtility]
           [Microsoft.AspNetCore.Http DefaultHttpContext]))

(deftest shared-search-and-reference-agreement
  (let [index (catalog/read-lab-catalog)
        cases [[{} {}]
               [{:q "通知"} {:description "通知"}]
               [{:tag "clr-star"} {:tags #{:clr-star}}]
               [{:runtime "clojure-jvm"} {:runtime :clojure-jvm}]
               [{:q "EDN" :tag "clr-star" :runtime "clojure-jvm"} {:description "EDN" :tags #{:clr-star} :runtime :clojure-jvm}]]]
    (doseq [[params query] cases]
      (is (= (catalog/search index query) (:recipes (web/browse index params)))))
    (is (= (catalog/references index ["wslc-clr-lab" :clr-star/notice-observation])
           (:references (web/browse index {:recipe "clr-star/notice-observation"}))))))

(deftest error-and-empty-result-distinction
  (let [index (catalog/read-lab-catalog)]
    (is (= 400 (:status (web/browse index {:tag "unknown-tag"}))))
    (is (= 400 (:status (web/browse index {:runtime "unknown-runtime"}))))
    (is (= 404 (:status (web/browse index {:recipe "unknown-recipe"}))))
    (is (= 503 (:status (web/browse (assoc index :ok? false) {}))))
    (is (= 200 (:status (web/browse index {:q "no-such-description-941"}))))
    (is (empty? (:recipes (web/browse index {:q "no-such-description-941"}))))))

(deftest html-escaping-and-no-notice-execution
  (let [index (catalog/read-lab-catalog)
        unsafe "<script>alert(1)</script> & fixture"
        record (assoc (first (:recipes index)) :description unsafe :requires [unsafe])
        record (assoc-in record [:source :locator] unsafe)
        fixture (assoc index :recipes [record])
        before @recipe/notice
        html (web/render-page (web/browse fixture {:recipe "host/prerequisites"}))
        query-html (web/render-page (web/browse index {:q "<script>alert(2)</script>"}))]
    (is (not (str/includes? html "<script>")))
    (is (str/includes? html "&lt;script&gt;"))
    (is (str/includes? (WebUtility/HtmlDecode html) unsafe))
    (is (str/includes? html "vscode://file/"))
    (is (not (str/includes? query-html "<script>")))
    (is (str/includes? query-html "&lt;script&gt;"))
    (is (= before @recipe/notice))))

(defn- respond-body []
  (with-open [stream (MemoryStream.)]
    (let [context (DefaultHttpContext.)]
      (set! (.. context Response Body) stream)
      (.GetResult (.GetAwaiter (web/respond context)))
      (set! (.Position stream) 0)
      (with-open [reader (StreamReader. stream)]
        {:status (.. context Response StatusCode) :body (.ReadToEnd reader)}))))

(deftest each-request-rereads-catalog
  (let [index (catalog/read-lab-catalog)
        reads (atom 0)]
    (with-redefs [catalog/read-lab-catalog (fn [] (if (= 1 (swap! reads inc)) index (assoc index :recipes [])))]
      (let [before (respond-body)
            after (respond-body)]
        (is (= 200 (:status before)))
        (is (= 200 (:status after)))
        (is (= (count (:recipes index)) (count (re-seq #"data-recipe-id=" (:body before)))))
        (is (zero? (count (re-seq #"data-recipe-id=" (:body after)))))
        (is (= 2 @reads))))))

(defn check!
  "Run in a dedicated app process; catalog read substitutions are process-wide."
  []
  (let [summary (run-tests 'clr-star-bridge.catalog-check)]
    (assert (zero? (+ (:fail summary) (:error summary))) (pr-str summary))
    summary))
