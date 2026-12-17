(ns wslc-clr-lab.wslc-wait
  (:import [System.Diagnostics Stopwatch]
           [System.Threading Thread]))

(load-file "notebooks/wslc_cli.clj")
(require '[wslc-clr-lab.wslc-cli :as cli])

(defn wait-plan
  "Describe observation of a state, without starting/stopping any container."
  [container expected-state]
  (when (or (not (string? container)) (System.String/IsNullOrWhiteSpace container)
            (.StartsWith container "-"))
    (throw (ex-info "Specify a container name or ID" {})))
  (when-not (contains? #{"running" "exited"} expected-state)
    (throw (ex-info "Expected state must be running or exited" {})))
  {:container container :expected-state expected-state
   :timeout-ms 5000 :interval-ms 250})

(defn- positive-int? [value]
  (and (integer? value) (pos? value) (<= value 2147483647)))

(defn wait!
  "Observe state within a time budget. Follow the first ID, never a replacement.
  This waits for container state, not application/database readiness."
  [{:keys [container expected-state timeout-ms interval-ms] :as plan}]
  (wait-plan container expected-state)
  (when-not (and (positive-int? timeout-ms) (positive-int? interval-ms))
    (throw (ex-info "timeout-ms and interval-ms must be positive Int32 values" {})))
  (let [timer (Stopwatch/StartNew)
        finish (fn [reason observations last-check]
                 {:plan plan :ok? (= :matched reason) :reason reason
                  :timed-out? (= :timeout reason) :elapsed-ms (.ElapsedMilliseconds timer)
                  :attempts (get last-check :attempt 0) :observations observations
                  :last-check last-check})]
    (loop [id nil observations [] last-check nil]
      (let [remaining (- timeout-ms (.ElapsedMilliseconds timer))]
        (if (<= remaining 0)
          (finish :timeout observations last-check)
          (let [result (cli/read-container! (or id container) remaining)
                check (assoc (select-keys result [:command :ok? :exit-code :timed-out? :stderr :parse-error])
                             :attempt (inc (count observations)))
                item (first (:data result))
                decoded {:id (get item "Id") :name (get item "Name")
                         :state (get-in item ["State" "Status"])}]
            (cond
              (:timed-out? result) (finish :timeout observations check)
              (not (:ok? result)) (finish :inspection-failed observations check)
              (or (not (string? (:id decoded))) (= "" (:id decoded))
                  (not (string? (:state decoded))))
              (finish :invalid-inspection observations check)
              :else
              ;; Observations retain ID/name/state, not Config.Env.
              (let [observations (conj observations (assoc decoded :elapsed-ms (.ElapsedMilliseconds timer)))
                    remaining (- timeout-ms (.ElapsedMilliseconds timer))]
                (cond
                  (and id (not= id (:id decoded))) (finish :target-changed observations check)
                  (neg? remaining) (finish :timeout observations check)
                  (= expected-state (:state decoded)) (finish :matched observations check)
                  :else
                  (do
                    (Thread/Sleep (int (min interval-ms remaining)))
                    (recur (:id decoded) observations check)))))))))))

(comment
  ;; CLR session clr. Each form is evaluated separately.
  (load-file "notebooks/wslc_wait.clj")
  ;; Replace the example with an actual container name from the CLI recipe.
  (def observed-target "<container-name>")
  (def waiting (assoc (wait-plan observed-target "running") :timeout-ms 1000))
  waiting
  (def waited (wait! waiting))
  (select-keys waited [:ok? :reason :timed-out? :elapsed-ms :attempts])
  (:observations waited)
  (:last-check waited)
  ;; Check the final status of the waited container.
  )
