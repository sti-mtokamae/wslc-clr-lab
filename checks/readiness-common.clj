(ns wslc-clr-lab.readiness-common-check
  (:require [clojure.test :refer [deftest is run-tests]])
  (:import [System.IO Path]))

(def lab-root
  (Path/GetDirectoryName (Path/GetDirectoryName (Path/GetFullPath *file*))))
(load-file (Path/Combine lab-root "notebooks/readiness.clj"))
(require '[wslc-clr-lab.readiness :as ready]
         '[wslc-clr-lab.wslc-cli :as cli])

(def running-json
  "[{\"Id\":\"fixed-id\",\"Name\":\"/fake\",\"State\":{\"Running\":true,\"Status\":\"running\"},\"Env\":[\"do-not-retain\"]}]")
(def stopped-json
  "[{\"Id\":\"fixed-id\",\"Name\":\"/fake\",\"State\":{\"Running\":false,\"Status\":\"exited\"}}]")

(defn- result-map [code stdout]
  {:exit-code code :stdout stdout :stderr "" :timed-out? false :elapsed-ms 0})

(defn- fast-plan []
  (assoc (ready/postgres-plan "alias") :timeout-ms 5000 :interval-ms 1 :probe-timeout-ms 1000))

(defn- run-fake [responder plan]
  (with-redefs [cli/run! responder]
    (ready/wait-ready! plan)))

(deftest ready-and-stopped-with-no-real-process
  (let [calls (atom [])
        ready (run-fake (fn [plan]
                          (swap! calls conj plan)
                          (if (= "inspect" (first (:arguments plan)))
                            (result-map 0 running-json)
                            (result-map 0 "accepting")))
                        (fast-plan))]
    (is (= :succeeded (:status ready)))
    (is (= :ready (:reason ready)))
    (is (:ok? ready))
    (is (= 1 (:attempts ready)))
    (is (= :accepting-connections (get-in ready [:last-check :reason])))
    (is (false? (get-in ready [:last-check :retryable?])))
    (is (false? (get-in ready [:last-check :retried?])))
    (is (= ["inspect" "exec"] (mapv #(first (:arguments %)) @calls)))
    (is (= "fixed-id" (second (:arguments (second @calls)))))
    (is (every? #(<= 1 (:timeout-ms %) 1000) @calls))
    (is (not (contains? (get-in ready [:last-check :precheck]) :stdout))))
  (let [calls (atom 0)
        result (run-fake (fn [_] (swap! calls inc) (result-map 0 stopped-json)) (fast-plan))]
    (is (= :skipped (:status result)))
    (is (= :container-not-running (:reason result)))
    (is (not (:ok? result)))
    (is (= 1 @calls))
    (is (not (contains? (:last-check result) :exit-code)))
    (is (not (contains? (:last-check result) :command)))))

(deftest terminal-inspection-and-probe-failures
  (doseq [[response reason]
          [[(result-map 1 "") :inspection-failed]
           [(result-map 0 "not-json") :invalid-inspection]
           [(result-map 0 "[]") :invalid-inspection]
           [(result-map 0 "[{},{}]") :invalid-inspection]
           [(result-map 0 "[{\"Id\":\"\",\"State\":{\"Running\":true}}]") :invalid-inspection]]]
    (let [calls (atom 0)
          result (run-fake (fn [_] (swap! calls inc) response) (fast-plan))]
      (is (= :failed (:status result)))
      (is (= reason (:reason result)))
      (is (= 1 @calls))
      (is (false? (get-in result [:last-check :retryable?])))))
  (let [result (run-fake (fn [_] (throw (System.Exception. "fake runner failure"))) (fast-plan))]
    (is (= :inspection-failed (:reason result)))
    (is (= "fake runner failure" (get-in result [:last-check :error]))))
  (let [result (run-fake (fn [plan]
                         (if (= "inspect" (first (:arguments plan)))
                           (result-map 0 running-json)
                           (result-map 127 ""))) (fast-plan))]
    (is (= :failed (:status result)))
    (is (= :probe-failed (:reason result)))
    (is (= 127 (get-in result [:last-check :exit-code])))
    (is (= 1 (:attempts result)))))

(deftest retries-pin-id-and-report-actual-continuation
  (let [targets (atom []) probes (atom 0)
        result (run-fake
                 (fn [plan]
                   (if (= "inspect" (first (:arguments plan)))
                     (do (swap! targets conj (last (:arguments plan))) (result-map 0 running-json))
                     (result-map (if (= 1 (swap! probes inc)) 2 0) "")))
                 (fast-plan))]
    (is (:ok? result))
    (is (= ["alias" "fixed-id"] @targets))
    (is (= 2 (:attempts result)))
    (is (= [true false] (mapv :retryable? (:observations result))))
    (is (= [true false] (mapv :retried? (:observations result))))
    (is (not-any? #(contains? % :retry?) (:observations result))))
  (let [inspections (atom 0)
        result (run-fake
                 (fn [plan]
                   (if (= "inspect" (first (:arguments plan)))
                     (result-map 0 (if (= 1 (swap! inspections inc)) running-json
                                      "[{\"Id\":\"changed-id\",\"State\":{\"Running\":true}}]"))
                     (result-map 2 ""))) (fast-plan))]
    (is (= :target-changed (:reason result)))
    (is (= :failed (:status result)))
    (is (= 2 (:attempts result)))))

(deftest timeout-and-retained-observation-bound
  (let [result (run-fake (fn [plan]
                         (if (= "inspect" (first (:arguments plan)))
                           (result-map 0 running-json)
                           (result-map 2 "")))
                       (assoc (fast-plan) :timeout-ms 1000))]
    (is (= :timed-out (:status result)))
    (is (= :timeout (:reason result)))
    (is (:timed-out? result))
    (is (> (:attempts result) 32))
    (is (= 32 (count (:observations result))))
    (is (= (- (:attempts result) 32) (:dropped-observations result)))
    (is (get-in result [:last-check :retryable?]))
    (is (false? (get-in result [:last-check :retried?])))))

(deftest validation-before-runner-and-no-int-truncation
  (let [calls (atom 0)]
    (doseq [plan [(assoc (fast-plan) :timeout-ms 2147483648)
                  (assoc (fast-plan) :interval-ms 0)
                  (assoc (fast-plan) :probe-timeout-ms 1.5)
                  (assoc (fast-plan) :port 65536)
                  (assoc (fast-plan) :user "-option")
                  (assoc (fast-plan) :user 123)
                  (assoc (fast-plan) :host nil)
                  (assoc (fast-plan) :database :database)
                  (assoc (fast-plan) :container 123)
                  (assoc (fast-plan) :executable nil)
                  (assoc (ready/http-plan "http://example.invalid/" #{200}) :url 123)
                  (assoc (fast-plan) :kind :unknown)]]
      (is (thrown? System.Exception
                   (run-fake (fn [_] (swap! calls inc) (result-map 0 running-json)) plan))))
    (is (zero? @calls)))
  (is (thrown? System.Exception (ready/http-plan "http://example.invalid/" #{200.5})))
  (is (thrown? System.Exception (ready/http-plan "http://example.invalid/" #{})))
  (is (thrown? System.Exception (ready/http-plan "http://user:secret@example.invalid/" #{200})))
  (is (thrown? System.Exception (ready/http-plan "file:///C:/tmp/x" #{200}))))

(defn check!
  "Only fake process results. No WSLc CLI, containers or HTTP endpoints are used."
  []
  (let [result (run-tests 'wslc-clr-lab.readiness-common-check)]
    (assert (zero? (+ (:fail result) (:error result))) (pr-str result))
    result))

(comment
  (load-file "checks/readiness-common.clj")
  (wslc-clr-lab.readiness-common-check/check!))
