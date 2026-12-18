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
  ;; シナリオA：テンプレートのプレビュー（作成・保存はしない）。
  ;; B・Cの画面からも、このブロックの先頭からやり直せる。
  ;; comment全体ではなく、中の各フォーム末尾でCtrl+Enterして順に個別評価する。
  ;; まずトップ画面へ移動する。
  (.assign js/location "http://127.0.0.1:25180/")
  ;; 画面の読み込みとブラウザーREPLの再接続を待ってから、以下を個別に評価する。
  ;; require :reload-all、p/status、新しいpage-idの定義、open-menu!の順に進める。
  ;; Load these recipes in the pleasanter-browser-cljs REPL.
  (require 'pleasanter-browser.investigation :reload-all)
  ;; 1. トップ画面で接続先を確認し、ページIDを保持する。
  ;; ページ遷移・再読み込み後は require とこの定義を再評価する。
  (p/status)
  (def page-id (:page-id (p/status)))
  page-id

  ;; 2. 新規作成メニューを開く。応答で画面が表示されてから次を評価する。
  ;; メニュー表示・プレビューはリクエストを送るが、サイトは作成しない。
  (open-menu! page-id)
  (count (:entries (template-menu)))
  ;; メニューの応答を待ち、画面が表示されてからプレビューを評価する。
  (preview-inquiry! page-id)
  (inquiry-preview)
  ;; ここでテンプレートのプレビューを確認できる。
  :rcf)

(comment
  ;; シナリオB：既存サイトの一覧画面を読む。Aとは別に実行できる。
  ;; comment全体ではなく、中の各フォーム末尾でCtrl+Enterして順に評価する。
  ;; まず一覧画面へ移動する（ブラウザーで同じURLを直接開いてもよい）。
  (.assign js/location "http://127.0.0.1:25180/items/1/index")
  ;; 画面の読み込みとブラウザーREPLの再接続を待ってから、以下を個別に評価する。
  ;; 1はこのDBの調査用サイトID。新しいサイトを作成する必要はない。
  (require 'pleasanter-browser.investigation :reload-all)
  (p/status)
  (site-screen 1)
  ;; ここでサイトの一覧を確認できる。
  )

(comment
  ;; シナリオC：既存問合せの編集画面を読む。A・Bとは別に実行できる。
  ;; 中の各フォームを個別に評価する。編集・保存は不要。
  (.assign js/location "http://127.0.0.1:25180/items/2/edit")
  ;; 画面の読み込みとブラウザーREPLの再接続を待ってから、以下を評価する。
  ;; 問合せID（2）とサイトID（1）は別。
  (require 'pleasanter-browser.investigation :reload-all)
  (p/status)
  ;; 履歴も読む場合は、画面の変更履歴タブを開いてから評価する。
  (record-screen 2)
  ;; Add any additional REPL commands for investigation here.
  )
