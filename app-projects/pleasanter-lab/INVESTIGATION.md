# Pleasanter の業務作成・保存・表示の調査

2026-12-16、問合せ管理を題材に、公式ガイド・ソース・CLR／ブラウザー REPL・DB・画面を照合した。
初期定義の棚卸しから、サイト作成、問合せ1件の登録、状況変更と旧版の履歴保存まで、当初の6段階の調査は完了している。

ソースリンクは[公式リポジトリの検証対象commit](https://github.com/Implem/Implem.Pleasanter/tree/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0)へのpermalinkを使う。ローカルでは同じ版を別cloneの `app-projects/pleasanter/` に配置する（[取得手順](README.md#ソース)）。このcloneはlabのGit管理外。

## 到達点と基準データ

業務テンプレートはアプリがファイルから読み込む定義であり、業務作成時にサイト設定として DB へ保存される。
今回の業務作成では物理テーブルは増えず、既存テーブルの汎用列を設定に応じた項目名で表示していた。
画面の変更履歴は、最新レコードと履歴テーブルの旧版を合わせて表示する。

| 対象 | 調査で作成・確認した値 |
| --- | --- |
| テンプレート | `Template30`（問合せ管理）。「＋」→新規作成→「顧客・サービス」で選択 |
| サイト | ID `1`、`REPL調査用_問合せ管理_20261216`、種別 `Issues` |
| 問合せ | ID `2`、サイトID `1`、`REPL調査_配送予定日の確認（架空）` |
| 最新版 | `Ver = 2`、`Status = 200`（対応中） |
| 旧版 | `Ver = 1`、`Status = 100`（起票）が履歴テーブルに1件 |

サイトIDは業務の入れ物、問合せIDはその中の1件を識別する。これらの値はこの実験DBのものなので、別のDBでは実際のIDを使う。
PC再起動後にも基準データの保持を確認した。再確認のために作成・更新を繰り返す必要はない。

## 再確認の入口

初回準備・Web／DB／CLR REPL の操作は [README](README.md)、ブラウザー watch と Calva の接続は [browser/README](browser/README.md) を参照する。
準備済みなら、labルート `C:\dev\wslc-clr-lab` で以下を別々の PowerShell から実行する。

```powershell
.\app-projects\pleasanter-lab\browser\start.ps1
# 上の Build completed を待ち、別の PowerShell で実行する。
.\app-projects\pleasanter-lab\scripts\app.ps1 run-repl -BrowserRepl
```

Web の `Now listening on` と nREPL 起動完了を待ち、Calva の `pleasanter`（CLR）と `pleasanter-browser-cljs`（ブラウザー）へ接続する。
CLR のポートは更新された `.nrepl-port` を使う。古いファイルが残っているだけでは起動中とは判断できない。
以下のレシピで基準データを読み、値が異なる場合は現在の保存内容を確認する。

### CLR：定義・保存済みデータの読取り

CLR session で [notebooks/investigation.clj](notebooks/investigation.clj) をロードしてから評価する。
コメントブロック先頭にもロード用フォームがある。ファイルのロードだけでは DB の更新や業務作成を行わない。

```clojure
(load-file (System.IO.Path/Combine PleasanterLab.App/ProjectRoot "notebooks/investigation.clj"))
(pleasanter-lab.investigation/template-counts)
(pleasanter-lab.investigation/template-summary "Template30")
(pleasanter-lab.investigation/saved-site 1)
(pleasanter-lab.investigation/saved-inquiry 1 2)
```

`saved-site`・`saved-inquiry` は保存処理ではなく、保存済みデータを SELECT で読む関数。
レシピの比較フォームで、テンプレートとサイト1の一覧・編集列が順序も含めて一致することを確認できる。

### ブラウザー：画面の読取り

ブラウザー session では [browser/notebooks/pleasanter_browser/investigation.cljs](browser/notebooks/pleasanter_browser/investigation.cljs) を使う。
接続先は `pleasanter-browser-cljs`。レシピは以下の独立した3つのコメントブロックに分けた。
**`(comment ...)` 全体の評価では中身は実行されない。各フォームの末尾で Ctrl+Enter して個別に評価する。**
特に画面遷移後は、ページの読み込みとブラウザー REPL の再接続を待ってから次のフォームへ進む。

#### A：テンプレートのプレビュー

シナリオAもB・Cと同様に、先頭のフォームで対象画面へ移動する。Cの編集画面からAをやり直す場合も、Aの先頭から始める。
画面遷移の後は読込みとブラウザーREPLの再接続を待ち、続くフォームを一つずつ評価する。以下はレシピと同じ名前空間で評価する例。

```clojure
(.assign js/location "http://127.0.0.1:25180/")
;; 読み込み・再接続を待ってから、以下を個別に評価する。
(require 'pleasanter-browser.investigation :reload-all)
(p/status)
(def page-id (:page-id (p/status)))
(open-menu! page-id)
;; メニューが表示されてから、以下を個別に評価する。
(count (:entries (template-menu)))
(preview-inquiry! page-id)
(inquiry-preview)
```

page-id のコピー・貼付けは不要。画面遷移で調査用関数と保持値が失われるため、移動後に require と def を再評価する。
require は画面を移動しない。編集画面のままrequireから始めると `open-menu!` のトップ画面検査で `Wrong URL` になる。
期待する結果は候補202件、選択ID `Template30`、仮タイトル `問合せ管理`。プレビュー内容の照合結果は後述する。
2026-12-18、C→Aのやり直しと、A→B→Cの連続実行を共有Calvaで確認した。画面遷移ごとにブラウザーREPLの再接続とレシピの再ロードを行い、候補202件・`Template30` のプレビュー、サイト1の一覧見出し、問合せ2の状況・緊急度ともに200を取得した。最後は問合せ2の編集画面を表示し、作成・保存は行っていない。
同日、関係者向けの一通りのデモも完了した。画面を並べた状態では、Computer Useを使わず共有REPLだけでA→B→Cを繰り返し実行できた。

#### B：既存サイトの一覧を読む

```clojure
(.assign js/location "http://127.0.0.1:25180/items/1/index")
;; 読み込み・再接続を待ってから、以下を個別に評価する。
(require 'pleasanter-browser.investigation :reload-all)
(p/status)
(site-screen 1)
```

URL `/items/1/index` と、一覧の見出し・フィルターのラベルが返ることを確認済み。
`site-screen` は読取りであり、表示やデータを変更しない。先頭の空の見出しは選択チェックボックスの列に対応する。
一覧では編集フォーム用の `#Issues_ClassA` 等が存在しないため、`:choices` の値はすべて `nil`。選択肢が未設定という意味ではない。

#### C：既存問合せの編集画面を読む

```clojure
(.assign js/location "http://127.0.0.1:25180/items/2/edit")
;; 読み込み・再接続を待ってから、以下を個別に評価する。
(require 'pleasanter-browser.investigation :reload-all)
(p/status)
(record-screen 2)
```

タイトル `REPL調査_配送予定日の確認（架空）`、状況 `"200"`、緊急度 `"200"`、問合せ種別 `問合せ`、商品・サービス `商品・サービス1` を取得できることを確認した。
「新バージョンとして保存」は未チェック（`:save-new-version? false`）。編集・保存は行っていない。
`record-screen` の再実行では `:history-rows []` だった。DOMから行を取得できていない状態なので、DBに履歴がないとは判断しない。
履歴も再確認する場合は、画面の「変更履歴の一覧」タブを開き、`record-screen` を再評価する。以前の履歴表示と DB の照合結果は後述する。

画面と REPL の URL が食い違う場合は別タブを操作している可能性がある。Calva の **Select Shadow CLJS Runtime** で対象タブの runtime を選ぶ。
対象タブと `(p/status)` の URL を照合する。`nil` だけでは読込み・接続の成功と判断せず、続く読取り結果を確認する。

画面遷移後は調査用関数も失われるため、`:reload-all` で依存先を含めて読み直す。
`:reload` の後も `site-screen` が未定義で `Cannot read properties of undefined (reading 'call')` になる状態を確認し、`:reload-all` で復元できた。
これらのレシピには作成・保存処理を含めていない。以下は、初回調査で実際に作成・更新した際の結果。

## 対象ソースと参照先

調査対象のソースと、定義の読込み・DB初期化・サイト作成の入口を以下に示す。
対象は README に記載した公式ソースのコミット `d54be4e20a404a2fea9a839b7649df2ff1c0f8c0`。

| 段階 | 参照先・対応する処理 |
| --- | --- |
| 実験環境の準備 | [scripts/app.ps1](scripts/app.ps1) の `init-db` が公式 `App_Data` を実行先へコピーし、CodeDefiner の `_rds` を呼ぶ |
| 定義の読込み | [DefinitionAccessor の Initializer](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.DefinitionAccessor/Initializer.cs) がパラメーター・定義を読む。`SetDefinitions` にテンプレート定義の読込みがある |
| DB 構築 | [CodeDefiner の Configurator](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.CodeDefiner/Functions/Rds/Configurator.cs) と `TablesConfigurator` が DB・スキーマ・テーブル等を構築する |
| 初回起動 | [TenantInitializer](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Libraries/Initializers/TenantInitializer.cs)・[UsersInitializer](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Libraries/Initializers/UsersInitializer.cs) にテナント・管理者の初期作成処理がある |
| テンプレート選択 | [template.js](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.PleasanterFrontend/wwwroot/src/scripts/generals/template.js) の `$p.setTemplateData` が選択した `TemplateId` 等を設定する |
| 作成要求 | [ItemsController](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Controllers/ItemsController.cs) に `Templates`・`PreviewTemplate`・`CreateByTemplate` がある |
| 定義の適用 | [SiteUtilities](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Models/Sites/SiteUtilities.cs) の `CreateByStandardTemplate` が設定を読み、`SiteModel.Create` を呼ぶ |
| 設定の保存 | [SiteModel](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Models/Sites/SiteModel.cs) が `SiteSettings.RecordingJson` を保存する。列の定義は [Sites_SiteSettings.json](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/App_Data/Definitions/Definition_Column/Sites_SiteSettings.json) |

最初の題材は **問合せ管理（Template30）**。
[名前・分類の定義](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/App_Data/Definitions/Definition_Template/Template30.json) と
[画面・項目の定義](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/App_Data/Definitions/Definition_Template/Template30_SiteSettingsTemplate.json) がある。
設定には `ReferenceType: Issues`、緊急度・依頼者・対応者・問合せ種別、状況の選択肢、一覧・入力・履歴の項目が含まれる。
実際のメニューでの表示と定義の対応も確認した（後述）。

## 業務作成前のDBと定義

公式 clone は上記コミット、実行先 DLL の ProductVersion も `1.5.11.0+d54be4e20a404a2fea9a839b7649df2ff1c0f8c0` で一致。

DB は PostgreSQL 16.15、`Implem.Pleasanter` スキーマの物理テーブルは99個。
全99テーブルの正確な件数を読み取り専用トランザクションで取得し、非空は以下の5個だった。
ログやセッションの件数は、この取得時点の値。

| テーブル | 件数 | 解釈・対応する実装 |
| --- | --- | --- |
| `Tenants` | 1 | テナントの初期化処理がある |
| `Users` | 1 | 管理者の初期作成処理がある |
| `Statuses` | 5 | ID は `(TenantId, StatusId)` で `(0,100)` と `(1,210/220/230/240)`。`StatusUtilities.Types` の版・部門／グループ／ユーザー／権限の更新監視と対応 |
| `Sessions` | 57 | Pleasanter 側のセッション記録。Calva の REPL session とは別 |
| `SysLogs` | 65 | システムログ。内容そのものは今回調べていない |

`Sites`・`Items`・`Issues`・`Results`・`Extensions` はすべて0件。
この作成前の時点では、業務や `Sites.SiteSettings` の実例は存在しなかった。
`Sites.SiteSettings` は `text`、`Sites.SiteId`・`ParentId` と `Issues/Results.SiteId` は `bigint`。
`Issues/Results` には汎用の `ClassA`（character varying）・`DescriptionA`（text）等が既にあり、業務作成前に物理的な格納先が用意されている。

配布元と実行先の `App_Data/Definitions/Definition_Template/` をファイル単位の SHA-256 で照合した。
JSON は双方809ファイルで、欠落・差異は0。設定本文用 JSON を除いた日本語のテンプレート項目は202件。
これはファイル中の項目数で、権限・設定・表示条件を反映した画面上の選択肢数ではない。
実行先にも `Template30`（問合せ管理）があり、`ReferenceType: Issues` と項目・選択肢を確認した。

この結果は、業務テンプレートの候補が DB の作成済みサイトとは別に存在することを裏付ける。
ソース上では `Initializer.DefinitionFile("Template")` → `Def.SetTemplateDefinition` → `TemplateDefinitionCollection` が読込みの入口。
業務作成時に、その定義から設定を適用して `Sites.SiteSettings` へ保存する経路と結び付く。
実行中のコレクションと画面の候補の照合結果は、下の調査記録を参照。

### 再取得する

このフォルダーを作業場所として実行する。スクリプトは必要なら DB を起動し、開始前に停止していた場合は終了時に停止へ戻す。
同名のスナップショットには上書きしない。`-Name` には未使用の名前を指定する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\pleasanter-lab
.\scripts\inventory-db.ps1 -Name observation-01
```

[inventory-db.ps1](scripts/inventory-db.ps1) と [db-inventory.sql](notebooks/db-inventory.sql) が構造・主要件数・サイト設定・全テーブルの件数を取得する。
構造／サイト設定と全件数は別々の読取り専用トランザクションなので、厳密な前後比較では Web を停止して取得する。
結果は `.local/investigation/` に保存され、Git 対象外。調査の結論はこの文書へ記録する。

## テンプレートとメニューの対応

| 照合点 | 実行時・実ページで確認した結果 |
| --- | --- |
| CLR の定義 | `Def.TemplateDefinitionCollection` は404件。日本語202件・英語202件 |
| メニュー取得 | 実 DOM の「新規作成」リンクをクリックすると `POST /items/0/templates` |
| 画面の候補 | テンプレート選択 DOM の項目は202件。複数タブ内の項目を合計した数で、同時に見える件数ではない |
| 分類 | 標準・プロジェクト・営業・顧客／サービス等の13タブを確認 |
| 対象の対応 | 「顧客・サービス」の「問合せ管理」が `Template30`。CLR の ID・名称・言語とも一致 |
| 選択操作 | 既存の `$p.setTemplateData` で選択を反映。`TemplateId` は `Template30`、仮タイトルは `問合せ管理` |
| プレビュー取得 | `POST /items/0/previewtemplate`。タブの切替時にもプレビュー要求が発生する |
| プレビュー項目 | 問合せ・回答・緊急度・問合せ種別・商品／サービス・状況・依頼者・対応者・添付資料等のラベルを確認 |
| CLR の設定本文 | `ReferenceType: Issues`、一覧13項目・編集15項目。これは設定内の列数で、DOM のラベル数との一致を判定条件にはしていない |
| 作成前の DB | 観察後も `Sites`・`Items`・`Issues`・`Results` は0件。作成要求は送信していない |

公式の [テーブル作成ガイド](https://www.pleasanter.org/ja/manual/users-guide/hands-on/basics/basic-operations-table/) は、新規作成 → ひな形選択 → 作成 → タイトル入力という手順で、調査対象の画面にも対応するコントロールがある。
ガイドの例は標準の期限付き／記録テーブル。この調査では業務用の標準テンプレート `Template30` を選んだ。
[カスタムアプリのガイド](https://www.pleasanter.org/ja/manual/users-guide/site/site-custom-apps-new/) は複数サイト等の取込みを扱う別の経路なので、今回の単一テンプレートの経路と区別する。
作成後の保存内容は次節に示す。

ソース上の対応は `ItemsController.Templates` → `SiteUtilities.Templates` → `TemplateTabsContainer`。
ここで `context.Language` に合う定義を抽出するため、今回の日本語候補数は CLR の日本語定義数と一致した。
プレビューは `ItemsController.PreviewTemplate` → `SiteUtilities.PreviewTemplate` → `IssueUtilities.PreviewTemplate`。
`Template30` の設定をメモリー上で初期化し、画面のプレビューを生成する。

## サイト作成と設定保存

名称 **REPL調査用_問合せ管理_20261216**、テンプレート `Template30` でサイトを作成した。
作成前に `Sites = 0` と同名サイトの不存在を確認したうえで、実 DOM の `OpenSiteTitleDialog` をクリックし、タイトルを入力して `CreateByTemplate` を一度だけクリックした。
ブラウザー REPL で記録した送信は **`POST /items/0/createbytemplate` の1回**。戻ったメニューに `/items/1/index` のリンクが現れた。

| 保存先・状態 | 作成前 → 作成後 | 確認した意味 |
| --- | --- | --- |
| 物理テーブル | 99 → 99 | 今回の業務作成では、新しい物理テーブルは作られなかった |
| `Sites` | 0 → 1 | `SiteId = 1`、`ParentId = 0`、`ReferenceType = Issues`。サイトの構成を保存 |
| `Items` | 0 → 1 | `ReferenceId = SiteId = 1`、`ReferenceType = Sites`。サイト自体の共通索引 |
| `Permissions` | 0 → 1 | `ReferenceId = 1`、作成者 `UserId = 1`、`PermissionType = 511` |
| `Issues`／`Results` | 0 → 0 | 業務の入れ物だけを作成し、問合せレコードはまだない |

`Sites.ReferenceType` はそのサイトが扱うデータ種別、今回の `Items.ReferenceType` は索引対象がサイトそのものであることを表す。
ログ・セッションの件数にも増減があるが、起動・画面操作・通常の保守処理を含むため、業務作成だけの差分とは扱わない。
構造のテーブル名一覧にも作成前との差異はなかった。

### テンプレートと保存済み設定

`Sites.SiteSettings` に保存された JSON を、元のテンプレートと照合した。

| 項目 | 配布テンプレート | 保存済み設定 |
| --- | --- | --- |
| 設定形式の版 | `1.011` | `1.017` |
| データ種別 | `Issues` | `Issues` |
| 一覧の列 | `GridColumns` 13項目 | 順序・内容が一致 |
| 編集の列 | `EditorColumns` 15項目 | `EditorColumnHash.General` に移り、順序・内容が一致 |
| 履歴の列 | 9項目 | 順序・内容が一致 |
| リンクの列 | 8項目 | 順序・内容が一致 |
| 項目名・選択肢 | 緊急度・問合せ種別・状況等 | `Columns` に保存され、入力画面にも反映 |

保存時には標準ビューなどの設定も含まれている。初期化と保存用の整形を経ており、配布 JSON の単純コピーではない。
ソースの経路は次のとおり。メソッド呼出しを自動トレースした結果ではなく、実際の要求・入出力とソースの呼出し関係を照合したもの。

1. `ItemsController.CreateByTemplate` → `ItemModel.CreateByTemplate` → `SiteUtilities.CreateByTemplate`。
2. `CreateByStandardTemplate` がテンプレートの `SiteSettingsTemplate` を `DeserializeSiteSettings` で読む。
3. [SiteSettingsUtilities](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Libraries/Settings/SiteSettingsUtilities.cs) が旧形式を migrate して `Init` する。
4. [Version1_017](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Libraries/Migrators/SiteSettings/Version1_017.cs) が旧 `EditorColumns` を新しい編集列の構造へ移す。[SiteSettings.Init](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Libraries/Settings/SiteSettings.cs) が設定版を `1.017` にする。
5. `SiteModel.Create` が `Items`・`Sites` を保存し、`SiteSettings.RecordingJson` を設定本文に使う。続いて作成者の権限を保存する。

CLR レシピの `saved-site` は、アプリ自身の DB User 接続とパラメーター付き SELECT で指定サイトを読む。
`saved-site 1` と `template-summary "Template30"` を比較し、一覧・編集列の一致を実 REPL の assertion で確認した。
Npgsql の `Parameters` プロパティは派生型／基底型で曖昧になるため、このレシピでは ADO.NET の `DbCommand` 型を明示している。

### 作成された画面

一覧 `/items/1/index` では、タイトル／内容・コメント・緊急度・問合せ種別・状況・依頼者・対応者などの見出しを確認した。サイト作成直後のデータ行は0件だった。
そこから実際の「新規作成」リンク `/items/1/new` を開き、入力フォームの項目を確認した。レコード作成ボタンは押していない。
緊急度は `100 = 高`・`200 = 中`・`300 = 低`、問合せ種別は問合せ・作業依頼・トラブル・その他。
状況は `100 = 起票`・`150 = 受け付け`・`200 = 対応中`・`300 = 応答待ち`・`900 = 完了`・`910 = 保留` で、先頭に空欄の選択肢もある。
入力画面の観察には `site-screen` を使った。ユーザー選択肢の内容は取得しない。
一覧画面の再確認は前述のシナリオBを使う。続くレコード登録・更新の結果は次節に示す。

## 問合せ登録・状況変更・履歴

サイト ID `1` へ、**REPL調査_配送予定日の確認（架空）** を1件登録した。作成された `IssueId` は `2`。
UI の実コントロールと既存の `$p.set` で入力し、フォーム検証の成功後に `CreateCommand` を一度だけクリックした。
送信は **`POST /items/1/create`**、作成後は `/items/2/edit?new=1` に遷移した。
今回は実在の個人・企業・案件の情報は使っていない。

| 画面の項目 | 保存先（`Issues`） | 登録した値 |
| --- | --- | --- |
| タイトル | `Title` | REPL調査_配送予定日の確認（架空） |
| 問合せ | `Body` | 調査用の架空データです。配送予定日の確認を依頼します。 |
| 回答 | `DescriptionA` | 未回答（調査用） |
| 緊急度 | `ClassA` | `200`（中） |
| 問合せ種別 | `ClassB` | 問合せ |
| 商品・サービス | `ClassC` | 商品・サービス1 |
| 状況 | `Status` | 登録時は `100`（起票） |

開始・完了日時は入力画面の初期値を使用し、この調査では日時変換の検証までは行っていない。
登録直後の DB は `Issues` が1件、`Items` が2件、`Issues_history` が0件。
共通索引には、サイト自身の `ReferenceId = 1 / ReferenceType = Sites` と、問合せの `ReferenceId = 2 / ReferenceType = Issues` が並ぶ。
問合せの `Items.SiteId` と `Issues.SiteId` はどちらも `1`。サイト ID とレコード ID は用途が異なる。

一覧 `/items/1/index` に戻り、データ行が1件であること、登録したタイトル・本文・選択肢の表示名を確認した。
レコードのリンクは `/items/2/edit` で、そこから編集画面を開いた。

### 状況と版を一度更新

画面の「新バージョンとして保存」（`VerUp`）は初期表示でオフだった。
今回の履歴検証では明示的にオンにし、状況だけを `100`（起票）から `200`（対応中）へ変更して `UpdateCommand` を一度クリックした。
送信は **`PUT /items/2/update`**。

| 保存先 | 登録直後 | 版更新後 |
| --- | --- | --- |
| `Issues` の対象レコード | `IssueId = 2, Ver = 1, Status = 100` | `IssueId = 2, Ver = 2, Status = 200` |
| `Issues_history` | 0件 | 旧版 `IssueId = 2, Ver = 1, Status = 100` が1件 |
| `Items` | サイトと問合せの2件 | 2件のまま |
| 物理テーブル | 99個 | 99個のまま |

CLR レシピからアプリの DB User 接続で最新・履歴を読み、この版・状況の組合せを assertion で確認した。
画面の「変更履歴の一覧」タブには最新の Ver 2 と旧版の Ver 1 の2行が表示された。
一覧へ戻ってもデータ行は1件のままで、状況の略称は「起」から「対」に変わっていた。
画面の2行は、DB の履歴テーブル2件という意味ではなく、最新行と履歴行を合わせた表示だった。
チェックなしの更新や、自動で版を上げる設定での挙動は今回の実操作では検証していない。

### ソースとの対応と再確認

入口は `ItemsController.Create/Update` → `ItemModel` → `IssueUtilities.Create/Update` → `IssueModel`。
[IssueModel.SetByFormData](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Models/Issues/IssueModel.cs) がフォームの `Issues_Body`・`Issues_Status`・`VerUp` 等をモデルへ適用する。
作成では `Items` の索引と `Issues` の本体を保存する。
更新では [Versions.VerUp](https://github.com/Implem/Implem.Pleasanter/blob/d54be4e20a404a2fea9a839b7649df2ff1c0f8c0/Implem.Pleasanter/Libraries/Models/Versions.cs) が版を上げるか判断し、`IssueModel.UpdateStatements` が旧行を履歴へコピーして `Ver++` を行う。
ソースの呼出し関係を、実要求・フォーム値・保存結果に照らして確認した。全メソッドの実行トレースを取得したわけではない。

保存済みデータは前述の CLR レシピ、編集画面はシナリオCで再確認できる。

## 確認範囲と次の課題

テンプレート選択、サイト作成、問合せ登録、状況変更・履歴保存までを確認し、PC再起動後も保存内容と画面表示を再確認した。
ソースの対応は要求・入出力と呼出し関係の照合であり、全メソッドの自動トレースではない。

ブラウザーREPLには画面遷移後の再接続待ちと再ロードが必要。調査用名前空間の自動読込みと、対象タブの選択を分かりやすくする余地がある。
A〜Cは個別に確認しているが、最新の通し操作ではAの最終読取りとCの履歴行取得までは再確認していない。
日時変換、チェックなしの版更新、自動で版を上げる設定は未検証。

次の業務機能を調べる際は、基準データを使って題材を決める。通常の再開にはDB初期化や破棄は不要。
DBスナップショット・通信記録・個人環境の接続補助は `.local/` 内の参考資料とし、再開手順の前提にしない。
作成・更新要求の一時ファイルを再実行せず、Git管理のスクリプトとレシピを使う。
