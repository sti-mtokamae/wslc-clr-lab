(ns browser-repl.observation
  (:require [browser-repl.core :as browser]))

;; Resolvers and readers are synchronous, read-only callbacks.
;; A scope is {:status :ready :key <data> :root <connected element>}.
;; Optional :token guards an additional application-owned reference lifetime.
;; Handles contain live references. Records omit them; the reader owns :value's shape.

(defn- failure [status reason]
  {:status status :reason reason})

(defn- resolve-scope [resolver]
  (try
    (let [scope (resolver)
          root (:root scope)]
      (cond
        (not (map? scope)) (failure :error :invalid-scope)
        (#{:waiting :unsupported :error} (:status scope))
        (select-keys scope [:status :reason :message])
        (not= :ready (:status scope)) (failure :error :invalid-scope-status)
        (nil? (:key scope)) (failure :error :missing-scope-key)
        (nil? root) (failure :waiting :root-unavailable)
        (not (identical? js/document (.-ownerDocument root)))
        (failure :unsupported :foreign-document)
        (not (.-isConnected root)) (failure :waiting :root-detached)
        :else scope))
    (catch :default error
      {:status :error :reason :resolver-failed :message (.-message error)})))

(defn capture-target
  "Capture a synchronous resolver's ready scope. Keep this handle in the runtime."
  [resolver]
  (let [page (browser/status)
        scope (resolve-scope resolver)]
    (if (= :ready (:status scope))
      {:status :captured
       :capture-id (str (random-uuid))
       :page page
       :key (:key scope)
       :root (:root scope)
       :token (or (:token scope) (:root scope))
       :resolver resolver}
      (assoc scope :page page))))

(defn- check-scope [target scope]
  (cond
    (not= :ready (:status scope)) scope
    (not= (:key target) (:key scope)) (failure :stale :scope-changed)
    (not (identical? (:root target) (:root scope))) (failure :stale :root-changed)
    (not (identical? (:token target) (or (:token scope) (:root scope))))
    (failure :stale :token-changed)
    :else {:status :current :scope scope}))

(defn- check-target [target page]
  (cond
    (not= :captured (:status target)) (failure :error :target-not-captured)
    (not= (get-in target [:page :page-id]) (:page-id page))
    (failure :stale :page-changed)
    (not= (get-in target [:page :url]) (:url page)) (failure :stale :url-changed)
    (not (.-isConnected (:root target))) (failure :stale :root-detached)
    :else (check-scope target (resolve-scope (:resolver target)))))

(defn- target-summary [target]
  {:capture-id (:capture-id target)
   :key (:key target)
   :page-id (get-in target [:page :page-id])
   :url (get-in target [:page :url])})

(defn target-status
  "Check a captured scope without calling its reader. Returns no live references."
  [target]
  (let [page (browser/status)
        checked (check-target target page)]
    (merge {:page page :target (target-summary target)}
           (dissoc checked :scope))))

(defn- observation [target page result]
  (merge {:observation-id (str (random-uuid))
          :observed-at (.toISOString (js/Date.))
          :page page
          :target (target-summary target)}
         result))

(defn- read-current [target reader scope]
  (try
    (let [value (reader scope)
          page (browser/status)
          checked (check-target target page)]
      (cond
        (and (some? value) (fn? (.-then value)))
        (observation target page (failure :error :async-reader-unsupported))
        (= :current (:status checked))
        (observation target page {:status :observed :value value})
        :else
        (observation target page (assoc checked :phase :after-read))))
    (catch :default error
      (observation target (browser/status)
                   {:status :error :reason :reader-failed :message (.-message error)}))))

(defn read-target
  "Run a synchronous reader only while its captured scope is current.
  The reader receives the freshly resolved scope. A changed scope discards its value."
  [target reader]
  (let [page (browser/status)
        checked (check-target target page)]
    (if (= :current (:status checked))
      (read-current target reader (:scope checked))
      (observation target page (assoc checked :phase :before-read)))))
