(ns browser-repl.observation-checks
  (:require [browser-repl.core :as browser]
            [browser-repl.observation :as observation]))

;; Uses hidden, isolated DOM and restores all fixtures. No application selectors.
;; Loading this file defines checks only. Evaluate check! explicitly.

(defn- with-fixture [f]
  (let [host (.createElement js/document "div")
        root (.createElement js/document "section")]
    (.setAttribute host "hidden" "")
    (.setAttribute host "data-browser-repl-check" "")
    (.appendChild host root)
    (.appendChild (.-body js/document) host)
    (try
      (f host root)
      (finally (.remove host)))))

(defn- check-basic! []
  (with-fixture
    (fn [_ root]
      (let [target (observation/capture-target
                     (fn [] {:status :ready :key :sample :root root}))
            result (observation/read-target target (fn [_] {:count 3}))]
        (assert (= :current (:status (observation/target-status target))))
        (assert (= :observed (:status result)))
        (assert (= {:count 3} (:value result)))
        (assert (string? (:observation-id result)))
        (assert (string? (:observed-at result)))
        (assert (nil? (get-in result [:target :root])))
        (assert (nil? (:scope (observation/target-status target))))
        :observed))))

(defn- stale-reason [target calls]
  (:reason (observation/read-target target (fn [_] (swap! calls inc)))))

(defn- check-stale! []
  (with-fixture
    (fn [host root]
      (let [initial {:status :ready :key :sample :root root :token #js {}}
            scope (atom initial)
            target (observation/capture-target (fn [] @scope))
            calls (atom 0)
            replacement (.createElement js/document "section")]
        (reset! scope (assoc initial :token #js {}))
        (assert (= :token-changed (stale-reason target calls)))
        (reset! scope (assoc initial :key :other))
        (assert (= :scope-changed (stale-reason target calls)))
        (.appendChild host replacement)
        (reset! scope (assoc initial :root replacement))
        (assert (= :root-changed (stale-reason target calls)))
        (reset! scope initial)
        (.remove root)
        (assert (= :root-detached (stale-reason target calls)))
        (assert (zero? @calls))
        :stale-reader-skipped))))

(defn- check-page! []
  (with-fixture
    (fn [_ root]
      (let [initial (browser/status)
            page (atom initial)
            calls (atom 0)]
        (with-redefs [browser/status (fn [] @page)]
          (let [target (observation/capture-target
                         (fn [] {:status :ready :key :sample :root root}))]
            (reset! page (assoc initial :url "https://example.invalid/other"))
            (assert (= :url-changed (stale-reason target calls)))
            (reset! page (assoc initial :page-id "other-page"))
            (assert (= :page-changed (stale-reason target calls)))
            (assert (zero? @calls)))))
      :page-and-url-guarded)))

(defn- check-after-read! []
  (with-fixture
    (fn [_ root]
      (let [target (observation/capture-target
                     (fn [] {:status :ready :key :sample :root root}))
            result (observation/read-target target
                     (fn [_] (.remove root) :must-discard))]
        (assert (= :stale (:status result)))
        (assert (= :after-read (:phase result)))
        (assert (not (contains? result :value)))
        :changed-value-discarded))))

(defn- check-failures! []
  (with-fixture
    (fn [_ root]
      (let [scope (atom {:status :ready :key :sample :root root})
            target (observation/capture-target (fn [] @scope))
            calls (atom 0)]
        (reset! scope {:status :waiting :reason :loading})
        (assert (= :loading (stale-reason target calls)))
        (reset! scope {:status :unsupported :reason :screen})
        (assert (= :screen (stale-reason target calls)))
        (reset! scope {:status :ready :key :sample :root root})
        (assert (= :reader-failed
                   (:reason (observation/read-target target
                              (fn [_] (throw (js/Error. "fixture error")))))))
        (assert (= :async-reader-unsupported
                   (:reason (observation/read-target target
                              (fn [_] (js/Promise.resolve 1))))))
        (assert (= :resolver-failed
                   (:reason (observation/capture-target
                              (fn [] (throw (js/Error. "fixture error")))))))
        (assert (zero? @calls))
        :waiting-unsupported-and-errors))))

(defn check! []
  {:checks [(check-basic!)
            (check-stale!)
            (check-page!)
            (check-after-read!)
            (check-failures!)]
   :fixture-count (.-length (.querySelectorAll js/document
                                               "[data-browser-repl-check]"))})

(comment
  (browser-repl.observation-checks/check!)
  :rcf)
