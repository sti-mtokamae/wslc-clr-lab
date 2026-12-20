(ns wslc-clr-lab.observation-store-check
  (:require [clojure.test :refer [deftest is run-tests]]
            [clojure.edn :as edn])
  (:import [System.IO Path Directory File]
           [System Guid]))

(def lab-root
  (Path/GetDirectoryName (Path/GetDirectoryName (Path/GetFullPath *file*))))
(load-file (Path/Combine lab-root "notebooks/observation_resume.clj"))
(require '[wslc-clr-lab.observation-store :as store]
         '[wslc-clr-lab.recipe-catalog :as catalog])

(def fixtures
  (edn/read-string (slurp (Path/Combine lab-root "observations/example.edn"))))

(def locations
  [{:repository "wslc-clr-lab" :root lab-root :catalog "recipes/catalog.edn"}])

(defn- failure [operation]
  (try (operation) nil
       (catch System.Exception error (ex-data error))))

(defn- in-temp-directory [operation]
  (let [directory (Path/Combine lab-root (str ".local/observation-check-" (Guid/NewGuid)))]
    (Directory/CreateDirectory directory)
    (try (operation directory)
         (finally
           (doseq [path (Directory/GetFiles directory)] (File/Delete path))
           (Directory/Delete directory)))))

(deftest roundtrip-and-no-overwrite
  (in-temp-directory
    (fn [directory]
      (let [path (Path/Combine directory "記録.edn")
            value {:nil nil :empty {} :nested [#{:a :b} {"日本語" [true false nil -12 2.5]}]}
            record (assoc-in (first fixtures) [:body :value] value)]
        (binding [*print-length* 1 *print-level* 1]
          (is (:ok? (store/save! path record))))
        (is (= record (store/read-record path)))
        (is (= value (get-in (store/read-record path) [:body :value])))
        (let [original (File/ReadAllText path)]
          (is (= :save-failed (:reason (failure #(store/save! path (second fixtures))))))
          (is (= original (File/ReadAllText path))))
        (is (= :absolute-path-required (:reason (failure #(store/read-record "relative.edn")))))
        (is (= :absolute-path-required (:reason (failure #(store/save! "relative.edn" record)))))
        (is (= :read-failed (:reason (failure #(store/read-record (Path/Combine directory "absent.edn"))))))))))

(deftest reject-nonportable-and-invalid-records
  (in-temp-directory
    (fn [directory]
      (let [path (Path/Combine directory "invalid.edn")
            record (first fixtures)]
        (doseq [value [(Object.) identity 'a-symbol (map identity [1 2])
                       (Guid/NewGuid) Double/NaN Double/PositiveInfinity
                       {(Object.) 1}]]
          (is (= :nonportable-value
                 (:reason (failure #(store/save! path (assoc-in record [:body :value] value))))))
          (is (not (File/Exists path))))
        (doseq [invalid [(assoc record :format-version 99)
                         (assoc record :id "wrong-id")
                         (assoc record :observed-at "2026-12-19T01:00:00+00:00")
                         (assoc record :observed-at "2026-02-31T01:00:00Z")
                         (assoc record :evidence :hypothesis)
                         (assoc record :evidence :observed)
                         (assoc-in record [:body :target] {})
                         (assoc-in record [:provenance :revision :worktree] :modified)]]
          (is (= :invalid-observation (:reason (failure #(store/save! path invalid)))))
          (is (not (File/Exists path))))
        (is (= record (store/validate-record record)))
        (is (store/validate-record
              (-> record
                  (assoc :evidence :observed)
                  (assoc-in [:provenance :revision]
                            {:commit "declared-commit" :worktree :modified :snapshot "local-change-v1"}))))))))

(deftest reject-unsafe-or-multiple-edn-values
  (in-temp-directory
    (fn [directory]
      (let [path (Path/Combine directory "untrusted.edn")
            marker (Path/Combine directory "must-not-exist.txt")]
        (doseq [text ["" "{" "nil" "{}" "#other/tag {}"
                       "#inst \"2026-12-19T01:00:00Z\""
                       "#uuid \"9ab4295d-5a73-4dcc-a5fa-790aa289cd7b\""
                       (str (pr-str (first fixtures)) " {}")
                       (str "#=(spit " (pr-str marker) " \"executed\")")]]
          (spit path text)
          (is (= :read-failed (:reason (failure #(store/read-record path)))))
          (is (not (File/Exists marker))))))))

(deftest comparisons-retain-context-and-failure-state
  (let [[before after] fixtures
        changed (store/compare-records before after)]
    (is (= :changed (:status changed)))
    (is (= 2 (get-in changed [:before-only :items])))
    (is (= 3 (get-in changed [:after-only :items])))
    (is (= :unchanged (:status (store/compare-records before before))))
    (doseq [[replacement reason]
            [[(assoc after :recipe ["other" :browser/observation]) :different-recipe]
             [(assoc-in after [:provenance :revision :label] "fixture-v2") :different-provenance]
             [(assoc-in after [:body :page :url] "https://example.invalid/other") :different-page]
             [(assoc-in after [:body :target :key] :other) :different-target]
             [(assoc-in after [:body :status] :stale) :not-observed]
             [(assoc-in after [:body :status] :error) :not-observed]
             [(update after :body dissoc :value) :missing-value]]]
      (let [result (store/compare-records before replacement)]
        (is (= :not-comparable (:status result)))
        (is (= reason (:reason result)))))
    (let [nil-value (assoc-in before [:body :value] nil)]
      (is (= :unchanged (:status (store/compare-records nil-value nil-value)))))
    (let [left (assoc-in before [:body :value] {:missing nil})
          right (assoc-in after [:body :value] {})]
      (is (= {:missing nil} (:before-only (store/compare-records left right)))))))

(deftest resume-with-current-catalog-and-warnings
  (let [record (second fixtures)
        index (catalog/read-lab-catalog)
        result (store/resume index record)
        partial (store/resume (assoc index :ok? false :errors [{:reason :read-failed}]) record)
        unknown (store/resume index (assoc record :recipe ["other" :browser/observation]))
        collided (store/resume (catalog/read-catalogs [(first locations) (first locations)]) record)]
    (is (:ok? result))
    (is (= record (:observation result)))
    (is (= [:source-version-unverified] (:warnings result)))
    (is (every? :exists? (vals (get-in result [:recipe :references]))))
    (is (:ok? partial))
    (is (= [:source-version-unverified :partial-catalog] (:warnings partial)))
    (is (= [{:reason :read-failed}] (:catalog-errors partial)))
    (is (false? (:ok? unknown)))
    (is (= :not-found (get-in unknown [:recipe :reason])))
    (is (false? (:ok? collided)))
    (is (= :id-collision (get-in collided [:recipe :reason])))))

(deftest demo-resumes-from-unified-catalog
  (in-temp-directory
    (fn [directory]
      (is (= 2 (count (:saved (wslc-clr-lab.observation-resume/save-demo! directory)))))
      (let [result (wslc-clr-lab.observation-resume/resume-demo directory)]
        (is (= fixtures (:records result)))
        (is (= :changed (get-in result [:comparison :status])))
        (is (= 2 (get-in result [:comparison :before-only :items])))
        (is (= 3 (get-in result [:comparison :after-only :items])))
        (is (true? (get-in result [:resume :ok?])))
        (is (= (Path/GetFullPath (Path/Combine lab-root "recipes/catalog.edn"))
               (get-in result [:resume :recipe :origin :catalog])))
        (is (every? :exists? (vals (get-in result [:resume :recipe :references]))))
        (is (= [:source-version-unverified] (get-in result [:resume :warnings])))))))

(defn check!
  "Run synthetic file checks only. Does not execute recipes or container operations."
  []
  (let [result (run-tests 'wslc-clr-lab.observation-store-check)]
    (assert (zero? (+ (:fail result) (:error result))) (pr-str result))
    result))

(comment
  (load-file "C:/dev/wslc-clr-lab/checks/observation-store.clj")
  (wslc-clr-lab.observation-store-check/check!))

(deftest write-failure-cleans-only-owned-file
  (in-temp-directory
    (fn [directory]
      (let [path (Path/Combine directory "strict-utf8.edn")
            record (assoc-in (first fixtures) [:body :value] (str (char 0xD800)))
            error (failure #(store/save! path record))]
        (is (= :save-failed (:reason error)))
        (is (true? (:created? error)))
        (is (not (File/Exists path)))
        (spit path "preexisting contents")
        (let [existing-error (failure #(store/save! path record))]
          (is (= :save-failed (:reason existing-error)))
          (is (false? (:created? existing-error)))
          (is (= "preexisting contents" (slurp path))))))))
