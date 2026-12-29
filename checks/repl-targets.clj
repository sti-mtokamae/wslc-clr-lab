(require '[babashka.fs :as fs]
         '[cheshire.core :as json]
         '[clojure.test :refer [deftest is run-tests testing]])

(def clone-root
  (-> *file* fs/absolutize fs/parent fs/parent fs/real-path str))

(load-file (str (fs/path clone-root "scripts/joyride/repl_targets.clj")))
(require '[repl-targets :as targets])

(def target-id "clr-star-backend")

(deftest resolves-the-selected-clone
  (let [target (targets/resolve-target clone-root target-id)
        root (str (fs/real-path (fs/path clone-root "app-projects/clr-star-bridge")))
        settings (json/parse-string
                   (slurp (str (fs/path clone-root ".vscode/settings.json"))
                          :encoding "UTF-8") true)
        source (first (filter #(= "CLR Star Bridge (Razor + Datastar)" (:name %))
                              (:calva.replConnectSequences settings)))
        expected (assoc (select-keys source [:name :projectType :projectRootPath :cljsType
                                             :replSessionNames :menuSelections])
                        :projectType "generic" :cljsType "none" :projectRootPath [root])]
    (is (= target-id (:id target)))
    (is (= root (:project-root target)))
    (is (fs/absolute? (:project-root target)))
    (is (= expected (:connect-sequence target)))
    (is (not (contains? (:connect-sequence target) :customJackInCommandLine)))
    (is (:prepare target))
    (is (:listener target)))
  (testing "a missing clone or target does not fall back to the current checkout"
    (is (thrown? Exception
                 (targets/resolve-target (str (fs/path clone-root "absent-checkout")) target-id)))
    (is (thrown? Exception
                 (targets/resolve-target clone-root "absent-target")))))

(def probe-time "2000-01-01T00:00:00.0000000Z")

(deftest returns-connection-arguments-only-for-a-verified-listener
  (let [target (targets/resolve-target clone-root target-id)
        probe {:state "ready"
               :checkedAt probe-time
               :reason "verified-loopback-listener"
               :evidence {:projectRoot (:project-root target)
                          :hostLock "held"
                          :listenerPid 42
                          :listenerCount 1
                          :recordedPort 34001}
               :host "127.0.0.1"
               :port 34001
               :pid 42}
        result (targets/target-response target probe)]
    (is (= :ready (:state result)))
    (is (= target-id (:target-id result)))
    (is (some? (:reason result)))
    (is (map? (:evidence result)))
    (is (= {:project-root (:project-root target)
            :connect-sequence (:connect-sequence target)
            :host "127.0.0.1"
            :port 34001}
           (:connect-args result)))
    (doseq [invalid [(assoc probe :port "34001")
                     (assoc-in probe [:evidence :listenerCount] 2)
                     (assoc-in probe [:evidence :listenerPid] 43)
                     (assoc-in probe [:evidence :projectRoot] "different checkout")]]
      (let [rejected (targets/target-response target invalid)]
        (is (= :unknown (:state rejected)))
        (is (= "invalid-probe-response" (:reason rejected)))
        (is (not (contains? rejected :connect-args)))))))

(deftest distinguishes-stopped-from-unverified
  (let [target (targets/resolve-target clone-root target-id)
        probe {:state "stopped"
               :checkedAt probe-time
               :reason "idle-host-lock"
               :evidence {:projectRoot (:project-root target)
                          :hostLock "idle"
                          :portFile "absent"}}
        stopped (targets/target-response target probe)]
    (is (= :stopped (:state stopped)))
    (is (= target-id (:target-id stopped)))
    (is (some? (:reason stopped)))
    (is (map? (:evidence stopped)))
    (is (= (:prepare target) (:prepare stopped)))
    (is (not (contains? stopped :connect-args)))
    (let [rejected (targets/target-response target (assoc-in probe [:evidence :hostLock] "missing"))]
      (is (= :unknown (:state rejected)))
      (is (not (contains? rejected :connect-args))))
    (doseq [reason ["missing-host-lock" "multiple-listeners" "access-denied"
                    "listener-ownership-unverified"]]
      (testing reason
        (let [unknown (targets/target-response
                        target
                        {:state "unknown"
                         :checkedAt probe-time
                         :reason reason
                         :evidence {:scope "listener-check"}
                         :host "127.0.0.1"
                         :port 34001
                         :pid 42})]
          (is (= :unknown (:state unknown)))
          (is (= target-id (:target-id unknown)))
          (is (some? (:reason unknown)))
          (is (map? (:evidence unknown)))
          (is (not (contains? unknown :connect-args))))))))

(let [{:keys [fail error]} (run-tests)]
  (when (pos? (+ fail error))
    (System/exit 1)))
