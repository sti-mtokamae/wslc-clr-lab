(ns pleasanter-browser.investigation
  (:require [browser-repl.core :as browser]
            [pleasanter-browser.core :as p]))

(defn- nodes [selector] (array-seq (.querySelectorAll js/document selector)))

(defn assert-page! [page-id]
  (assert (= "http://127.0.0.1:25180/" (:url (p/status))) "Wrong URL")
  (assert (= page-id (:page-id (p/status))) "Wrong runtime or reloaded page"))

(defn template-menu []
  {:page (p/status)
   :tabs (mapv (fn [e] {:text (.-textContent e) :target (.getAttribute e "href")})
               (nodes "#TemplateTabsContainer > ul a"))
   :entries (mapv (fn [e] {:id (.getAttribute e "data-value") :title (.-textContent e)})
                  (nodes ".template-selectable li[data-value]"))})

(defn open-menu! [page-id]
  (assert-page! page-id)
  (let [link (first (filter #(= "新規作成" (.-textContent %)) (nodes "nav a")))]
    (assert link "New menu is unavailable; check login/permissions")
    (.click link)))

(defn preview-inquiry! [page-id]
  (assert-page! page-id)
  (let [tab (browser/element "#TemplateTabsContainer a[href=\"#FieldSetCustomer\"]")
        target (browser/element "li[data-value=Template30]")
        selector (some-> target (.closest ".control-selectable"))]
    (assert (and tab selector) "Open template menu first")
    (.click tab)
    (.removeClass (.siblings (js/jQuery target)) "ui-selected")
    (.addClass (js/jQuery target) "ui-selected")
    (p/call! "setTemplateData" (js/jQuery selector))))

(defn inquiry-preview []
  {:page (p/status)
   :selected-id (some-> (browser/element "#TemplateId") .-value)
   :title (some-> (browser/element "#SiteTitle") .-value)
   :labels (mapv #(.-textContent %) (nodes "#CustomerTemplatesViewer label"))})

(defn site-screen
  "Read a created site's grid/form. Choice lists exclude user selectors."
  [site-id]
  (assert (.startsWith (:url (p/status))
                       (str "http://127.0.0.1:25180/items/" site-id "/")) "Wrong site")
  (let [options (fn [selector]
                  (when-let [select (browser/element selector)]
                    (mapv (fn [option] {:value (.-value option) :text (.-textContent option)})
                          (array-seq (.-options select)))))]
    {:page (p/status)
     :grid-headers (mapv #(.-textContent %) (nodes "#Grid th"))
     :labels (vec (remove #(or (= "" %) (.includes % "imagesmode"))
                         (map #(.trim (.-textContent %)) (nodes "#MainForm label"))))
     :choices {:urgency (options "#Issues_ClassA")
               :type (options "#Issues_ClassB")
               :product (options "#Issues_ClassC")
               :status (options "#Issues_Status")}}))

(defn record-screen
  "Read one inquiry's edit form and history rows. Does not submit changes."
  [issue-id]
  (assert (.startsWith (:url (p/status))
                       (str "http://127.0.0.1:25180/items/" issue-id "/edit")) "Wrong record")
  (let [value (fn [selector] (some-> (browser/element selector) .-value))]
    {:page (p/status) :title (value "#Issues_Title") :status (value "#Issues_Status")
     :urgency (value "#Issues_ClassA") :type (value "#Issues_ClassB")
     :product (value "#Issues_ClassC")
     :save-new-version? (some-> (browser/element "#VerUp") .-checked)
     :history-rows (mapv (fn [row]
                          (mapv #(.trim (.-textContent %)) (array-seq (.querySelectorAll row "td"))))
                        (nodes "#FieldSetHistories tbody tr"))}))

(comment
  ;; Read status first and replace this example with the current page-id.
  ;; Opening/previewing sends requests, but does not create a site.
  (p/status)
  (open-menu! "<page-id>")
  ;; Evaluate separately after the response arrives.
  (count (:entries (template-menu)))
  (preview-inquiry! "<page-id>")
  (inquiry-preview)
  ;; After opening the created site's index or new form, require this namespace
  ;; again if navigation reloaded the page, then use its actual site ID.
  (site-screen 1)
  ;; The record's ID (2) differs from the site's ID (1).
  ;; Open the history tab first if history rows are needed.
  (record-screen 2))
