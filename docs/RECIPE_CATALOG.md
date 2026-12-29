# レシピを探して使う（EDN目次）

[探索ツールの全体計画](EXPLORATION_DATA_PLAN.md)の「レシピの目次と検索」に対応する使い方と契約を説明する。
主な題材のCLR Star Bridgeで「通知を更新・観察する手順はどこにあるか」を探し、該当するコードと実行例へ辿る。共通の仕組みでコンテナ一覧などのレシピも検索できる。

## Webから一覧・検索・詳細を見る

[CLR Star Bridgeの起動手順](../app-projects/clr-star-bridge/README.md#初回準備と起動)でHTTPを起動し、`/recipes`を開く。標準ポートなら`http://127.0.0.1:5091/recipes`。アプリのトップページからも辿れる。
説明・タグ・実行環境の条件で検索し、一覧のレシピを選ぶと前提条件・ソース・実行例の参照先が表示される。`q`は説明の部分一致、`tag`・`runtime`は一覧から選ぶ絞り込み、`recipe`は詳細に表示するIDで、検索条件はANDで扱う。

Webも`read-lab-catalog`・`search`・`references`を使い、リクエストごとに同じ固定目次を読む。目次の読込み失敗はエラーとして表示し、検索結果0件と区別する。不明なフィルター値・レシピIDも区別する。
Webはファイルの場所と実行手順を探す入口。見つけたフォームは指定されたREPLで評価する。HTTP起動後に目次を閲覧するだけなら、ブラウザーREPLやCalva接続は不要。

## 最初に開くレシピ

REPLの入口は [notebooks/recipe_catalog.clj](../notebooks/recipe_catalog.clj)。末尾の`comment`ブロックに、読込み・一覧・検索・参照先取得のフォームを置いている。
READMEの[目的から選ぶ](../README.md#目的から選ぶ)から、このガイドへ進める。新規cloneでは[ルートCLR hostの最小準備・起動・接続](CALVA_CLR.md#ルートclr-hostの最小準備起動接続)でSDK配置・locked restore・`clr`への接続まで済ませ、下の「1. 目次を読み…」へ戻る。WSL/WSLcの導入やprobeは不要。
既に`clr-star`へ接続していれば、そのCLRで以下のフォームを使える。目次検索のために別の`clr`を起動する必要はない。

このlabの目次ファイルは **[recipes/catalog.edn](../recipes/catalog.edn) に固定**する。ホスト側・ブラウザー側の登録をこの1ファイルへまとめている。
`read-lab-catalog`がこの場所を読むので、利用者が目次の場所を探したり、複数のファイルを組み立てたりする必要はない。

| 役割 | ファイル |
| --- | --- |
| 利用者が開き、REPLで評価する入口 | `notebooks/recipe_catalog.clj`の`comment`ブロック |
| レシピの説明・タグ・実行先・参照先を保存する目次 | `recipes/catalog.edn` |
| 目次から見つけて開く操作手順やコード | 各項目の`:source`・`:example`が指すファイル |

以下の共通入口は`clr`で評価する。アプリの[observations.clj](../app-projects/clr-star-bridge/notebooks/observations.clj)からは、`clr`または`clr-star`で同じ固定目次を検索できる。業務DB・XTDB・Linuxコンテナ・ブラウザーの起動は、目次の閲覧には不要。

## 1. 目次を読み、登録されたレシピを一覧にする

以下は入口の`comment`ブロックと同じ操作。パスはlabの配置先に合わせる。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/notebooks/recipe_catalog.clj")
(in-ns 'wslc-clr-lab.recipe-catalog)

(def recipe-index (read-lab-catalog))
(select-keys recipe-index [:ok? :errors])
;; => {:ok? true :errors []}

(mapv #(select-keys % [:id :description :runtime]) (:recipes recipe-index))
```

最後のフォームで、次の12件のID・説明・実行先が返る。

| ID | 内容 | レシピを実行する環境 |
| --- | --- | --- |
| `:host/prerequisites` | Windowsホストの前提確認 | ClojureCLR |
| `:host/container-list` | WSLcコンテナ一覧を読む | ClojureCLR |
| `:browser/dom-read` | ページのURL・タイトル・DOMを読む | ブラウザーのClojureScript |
| `:browser/observation` | 観察対象を捕捉し、有効性を確かめて読む | ブラウザーのClojureScript |
| `:catalog/browse` | この目次からレシピと参照先を探す | ClojureCLR |
| `:clr-star/notify` | CLR Star Bridgeの通知を更新する | アプリのClojureCLR（`clr-star`） |
| `:clr-star/notice-observation` | 通知前後を観察・保存・比較して再開する | 取得・受渡し・保存は複数REPL。保存済み記録の再開はCLR |
| `:host/readiness` | HTTP／PostgreSQLの準備完了を確認する | ルートのClojureCLR |
| `:observation/demo` | 架空サンプルで保存・比較・再開を実演する | ClojureCLR |
| `:clr-star/capture-notice` | 通知領域の実DOMを取得する | ブラウザーのClojureScript |
| `:clr-star/export-observations` | 取得済みの観察を新規EDNファイルへ渡す | shadow-cljsのJVM Clojure |
| `:clr-star/react-counter-review` | Reactカウンターの保存済み観察を見返す | アプリのClojureCLR（`clr-star`） |

`recipe-index`はEDNを読み込んだ時点の値。目次を編集した後は`(def recipe-index (read-lab-catalog))`を再評価して更新する。
目次を扱うこの入口自身も、通常のレシピとして登録している。最初の入口はREADMEから直接辿り、以後は一覧にも表示される。

## 2. やりたいことから探し、コードと使い方を開く

「通知を調べたい」という場合は、アプリのタグで操作と観察のレシピを探す。

```clojure
(in-ns 'wslc-clr-lab.recipe-catalog)
(mapv :id (search recipe-index {:tags #{:clr-star}}))
;; => [:clr-star/notify :clr-star/notice-observation
;;     :clr-star/capture-notice :clr-star/export-observations
;;     :clr-star/react-counter-review]

(references recipe-index ["wslc-clr-lab" :clr-star/notice-observation])
```

参照先には、次の情報が入る。

- `:source`：`app-projects/clr-star-bridge/notebooks/observations.clj`の記録作成・保存・比較のフォーム
- `:example`：`app-projects/clr-star-bridge/browser/OBSERVATION.md`の準備から再開までの手順
- `:absolute-path`：エディターで開くための絶対パス
- `:exists?`：参照するファイルが現在あるか

返ったファイルを開き、`:locator`の関数名や見出しを手掛かりに使い方を確認する。
`search`は全指定条件のANDで絞る。`:tags`は全タグ一致、`:description`・`:target`は大文字小文字を区別しない部分一致、`:runtime`はkeywordの一致。空の条件は全件、該当なしは空vector。
先に読込みの`:ok?`・`:errors`を確認し、読めなかった目次がある状態を「該当なし」と混同しない。

## 3. 見つけたレシピを、その実行先で使う

CLR Star Bridgeの調査では、`(search recipe-index {:tags #{:clr-star}})`で5件を探す。
`:clr-star/notice-observation`の参照先から[通知前後の実観察](../app-projects/clr-star-bridge/browser/OBSERVATION.md)へ進むと、取得・保存・比較・再開を一巡できる。
この項目の`:runtime :multi-repl`は複数の実行先を順に使う手順で、`:requires`と実行例のsession表に従う。目次を評価しても各sessionへの接続や通知の更新は自動実行しない。
個別の取得・受渡しから始める場合も、それぞれの項目からコードと実行手順を取得できる。`:clojure-jvm`はshadow-cljsのJVM sessionを指し、ClojureCLRやブラウザーとは別の実行先。
アプリ配下の[observations.clj](../app-projects/clr-star-bridge/notebooks/observations.clj)にも、同じ固定目次から検索するフォームがある。

コンテナ一覧のレシピは`:runtime :clojure-clr`なので、そのまま`clr`で実行する。例えば次のフォームで、名前と状態を読める。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/notebooks/wslc_cli.clj")
(def containers-result (wslc-clr-lab.wslc-cli/read-containers!))
(select-keys containers-result [:ok? :exit-code :timed-out? :parse-error])
(mapv #(select-keys % ["Names" "State"]) (:data containers-result))
```

この操作には呼出しユーザーが使える`wslc.exe`が必要。目次を探す操作と、見つけたレシピを実行する操作は別々のフォームになっている。

ブラウザー操作は、目次の`:runtime :clojurescript`を確認してから[共用browser-replの手順](../browser-repl/README.md)へ進み、対象ページへ接続したブラウザー側のREPLで実行する。
目次の置き場を実行先ごとに分ける必要はない。`recipes/catalog.edn`に両方を登録し、各項目の`:runtime`と`:requires`で実行先と前提を確認する。

`:effect`やタグは説明情報であり、レシピやcallbackの副作用・権限を保証するものではない。ブラウザー観察の実行例は検査用DOMを作成する。

## 目次の管理と、複数リポジトリからの読込み

このlabへの追加・修正は`recipes/catalog.edn`で行う。共通ブラウザー操作の2件もここへ移し、`browser-repl/recipes/`に別の目次は持たない。
今回整備した実行レシピはすべて登録する。一巡の手順に加え、ブラウザー取得・JVM受渡し・準備完了確認・架空サンプルの実演も個別に検索できる。共通関数だけの実装ファイルと自動検査コードは、レシピを支える部品として扱う。
全レシピの自動収集や、登録情報からの自動実行は今回の範囲に含めない。

複数リポジトリで使うための低水準APIとして`read-catalogs`も残している。
呼出し側が`:repository`（リポジトリ識別文字列）、`:root`（絶対ルート）、`:catalog`（ルートからの相対パス）を明示した置場だけを読む。
利用側の目次・レシピ・知見・作業記録の正本は利用側が所有する。外部目次の配置は利用側が選び、labと同じ配置を必須にしない。目次内の参照パスは次節の契約どおりリポジトリルート基準なので、レシピや既存記録を目次と同じフォルダーへ移す必要はない。
これは、このlabの通常の入口`read-lab-catalog`とは別の、複数置場を組み合わせるためのAPI。外部目次を`read-catalogs`へ渡しても、`read-lab-catalog`と現在のWeb画面が読むlabの固定目次は変わらない。
親workspace設定や自動走査には依存しない。複数置場の読込みは検査用の一時ファイルでも確かめる。

## データと結果の契約

目次は1ファイル1個のEDN map。`:kind :recipe-catalog`、`:format-version 1`、`:recipes` vectorを持つ。
各項目は`:id` keyword、`:description`・`:target`文字列、`:tags` keyword set、`:runtime` keyword、`:requires`文字列vector、`:effect` keyword、`:source`・`:example`を持つ。
参照先は`:path`と、人が辿るための`:locator`文字列。パスはリポジトリルートからの相対パスで、目次ファイルの配置フォルダーからは解決しない。

読込み結果は`:ok?`・`:errors`・`:recipes`。各項目に`:key [repository id]`と`:origin`（リポジトリ識別子・絶対ルート・目次の絶対パス）を付ける。
同じリポジトリとIDが複数回現れたら、内容が同じでも`:id-collision`として全候補を除外し、出所を返す。別のリポジトリ識別子で同じIDがあっても混同しない。
読取り失敗は`:errors`に残し、他の読めた置場を保持する。部分結果を完全な検索結果として扱わない。

空ファイル・不正EDN・複数のトップレベル値・未対応の形式版・項目不備・独自タグ・`#=`は失敗になる。
`clojure.edn/read`で読み、目次からコードを評価しない。絶対参照パス・`..`を含むパスは拒否する。
ファイルサイズの制限やシンボリックリンクの隔離は行わない。

`references`は不明IDと衝突を区別し、見つかった項目では参照ファイルごとに`:exists?`を返す。
locatorの正しさや対象版との一致は自動検証しない。[観察記録の保存・再開](OBSERVATION_RECORDS.md)では対象版を呼出し側が記録し、保存済み観察からこの目次へ関連付ける。Gitの自動照合と、JVM／ブラウザーでの目次読取りは今回の範囲に含めない。

## 検査と見直しの記録

```powershell
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/recipe-catalog.clj")'
```

2026-12-19の初回検査は既存4件・2か所で3テスト・47項目が成功した。
2026-12-20、利用者の操作順を見直し、labの目次を1ファイルへ統合した。入口のレシピ自身を追加して5件とし、`read-lab-catalog`・一覧・検索・参照先取得をREADMEと同じ順に揃えた。
見直し後は共有CLRと別のCLRプロセスで4テスト・58項目が成功した。5件の検索・参照、入口自身の検索、作業フォルダーから独立した通常の入口、複数置場・別リポジトリ・部分失敗・ID衝突・不正EDNを検査した。
観察記録の検査も7テスト・106項目が成功し、統合した目次からの再開を確認した。共有REPLで保存した2件を、作業フォルダー`C:\dev`の別CLRプロセスで読み戻し、ID・2→3の比較・参照先・警告をassertで照合した。一時検査ファイルは回収し、共有REPLは停止していない。

同日、CLR Star Bridgeの通知更新と通知前後の観察手順を加えて7件とし、共有CLRで4テスト・65項目が成功した。アプリ用タグ・複数REPLの実行先による検索と、アプリ固有の手順への参照を確認した。
取得済みの実観察の本文・ID・取得元情報を保ち、アプリ用レシピキーで別フォルダーへ保存した2件は、別CLRプロセスからも比較・再開できた。過去の共通キーの記録は変更していない。共通A2の7テスト・106項目も成功した。

今回整備した実行レシピをすべて目次へ反映し、11件とした。共有CLRで5テスト・78項目が成功し、実行レシピ5ファイルの登録、検索結果、全項目のコード・実行例への参照を確認した。共通A2の7テスト・106項目も再検査で成功した。

CLR Star Bridgeに同じ11件を読むWeb画面を追加した。専用プロセスのHTTP検査で一覧・日本語検索・AND条件・詳細・検索条件の保持・0件・不明な指定・読込み失敗を確認した。Webアダプターの4テスト・24項目で共通検索・参照取得との一致、表示内容のエスケープ、目次の再読込みを確認した。手順は[アプリの検査案内](../app-projects/clr-star-bridge/README.md#検査と確認範囲)に置く。

### 利用側1例の確認

2026-12-24、利用側リポジトリが所有する既存契約の1件目次を、利用側の呼出しフォームから`read-catalogs`へ明示して読んだ。既存CLRで説明の部分一致とruntime条件による検索、`references`からソースと使い方文書の実在参照を取得できた。検索するCLRと対象レシピの実行先となる別runtimeを、目次の実行条件から区別した。正常読込みの検索0件と、存在しない目次を指定した読込み失敗も区別できた。

使い方文書のリンクから別形式の作業EDNへ進み、対象・採用版・関連資産を記録上で識別できた。実物の再取得・ハッシュ照合・対象レシピ実行は行っていない。目次は発見と実行条件、作業EDNは対象・版・状態の参照束として保持し、作業EDNの変換や共通スキーマ拡張は不要だった。A2の保存形式への適合や、その共通部品による保存・比較を確認した結果ではない。

実行先・前提条件・作用・参照先をまとめて得られる一方、説明・実行条件・パス・locator等は既存資産との手動の整合維持が必要になる。既存APIに同義語展開やMD・EDN本文、`requires`の検索はない。参照枠は`source`/`example`の2つなので、今回の作業EDNへは使い方文書経由で辿った。`exists?`はファイル存在だけを確認し、locatorの見出し・内容・対象版の一致は保証しない。

利用側への適用1例であり、全利用側への適用完了や、ファイル検索より常に優れるという結論にはしない。既知の文書を直接開く方が短い場合もあり、検索時間・更新工数は比較していない。多数件・複数リポジトリの統合検索、自動収集、Web画面への外部目次統合は未確認。
