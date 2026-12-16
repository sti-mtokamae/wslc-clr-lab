# Pleasanter の業務作成を紐解く計画

2026-12-16 作成・調査実施。業務の作成 → 問合せ1件の登録 → 一覧表示 → 状況変更と旧版の履歴保存まで、公式ガイド・ソース・REPL・DB・画面を照合済み。
環境の準備・起動・停止は [README](README.md)、ブラウザー REPL は [browser/README](browser/README.md) を参照する。

## 目的と調査の軸

まず Pleasanter の標準機能を使い、一つの業務がどう構成されているかを理解する。
DB 内の業務設定を起点に、公式ガイド・定義ファイル・ソース・実行中の REPL・実画面を照合する。

追う関係は「配布された定義 → 初期化／業務作成 → DB の設定とデータ → 画面への反映」。
初期構築時に読み込んだファイルについて、メモリーへ読むもの、DB 構造の作成に使うもの、レコードとして保存するものを確認する。
ファイルを読み込んだという理由だけで、全内容が DB に投入済みとは判断しない。

最初の到達点は、一つの業務について、作成された設定と、1件の登録データの保存・表示を説明し、REPL のレシピで再確認できること。

## 現時点で確認できた手掛かり

以下はファイル・ソースを読んで確認した内容。現在の DB の実態との照合はこれから行う。
対象は README に記載した公式ソースのコミット `d54be4e20a404a2fea9a839b7649df2ff1c0f8c0`。

| 段階 | 手掛かり |
| --- | --- |
| 実験環境の準備 | [scripts/app.ps1](scripts/app.ps1) の `init-db` が公式 `App_Data` を実行先へコピーし、CodeDefiner の `_rds` を呼ぶ |
| 定義の読込み | [DefinitionAccessor の Initializer](../pleasanter/Implem.DefinitionAccessor/Initializer.cs) がパラメーター・定義を読む。`SetDefinitions` にテンプレート定義の読込みがある |
| DB 構築 | [CodeDefiner の Configurator](../pleasanter/Implem.CodeDefiner/Functions/Rds/Configurator.cs) と `TablesConfigurator` が DB・スキーマ・テーブル等を構築する |
| 初回起動 | [TenantInitializer](../pleasanter/Implem.Pleasanter/Libraries/Initializers/TenantInitializer.cs)・[UsersInitializer](../pleasanter/Implem.Pleasanter/Libraries/Initializers/UsersInitializer.cs) にテナント・管理者の初期作成処理がある |
| テンプレート選択 | [template.js](../pleasanter/Implem.PleasanterFrontend/wwwroot/src/scripts/generals/template.js) の `$p.setTemplateData` が選択した `TemplateId` 等を設定する |
| 作成要求 | [ItemsController](../pleasanter/Implem.Pleasanter/Controllers/ItemsController.cs) に `Templates`・`PreviewTemplate`・`CreateByTemplate` がある |
| 定義の適用 | [SiteUtilities](../pleasanter/Implem.Pleasanter/Models/Sites/SiteUtilities.cs) の `CreateByStandardTemplate` が設定を読み、`SiteModel.Create` を呼ぶ |
| 設定の保存 | [SiteModel](../pleasanter/Implem.Pleasanter/Models/Sites/SiteModel.cs) が `SiteSettings.RecordingJson` を保存する。列の定義は [Sites_SiteSettings.json](../pleasanter/Implem.Pleasanter/App_Data/Definitions/Definition_Column/Sites_SiteSettings.json) |

最初の候補は **問合せ管理（Template30）**。
[名前・分類の定義](../pleasanter/Implem.Pleasanter/App_Data/Definitions/Definition_Template/Template30.json) と
[画面・項目の定義](../pleasanter/Implem.Pleasanter/App_Data/Definitions/Definition_Template/Template30_SiteSettingsTemplate.json) がある。
設定には `ReferenceType: Issues`、緊急度・依頼者・対応者・問合せ種別、状況の選択肢、一覧・入力・履歴の項目が含まれる。
画面にこの候補が表示されるかは、実際のメニューで照合する。

## 進める順序

### 1. DB と定義の棚卸し

- [x] 起動前の DB・Web・REPL の状態と、ソース／実行先の版を記録する。
- [x] DB を起動し、テーブル構造・件数を読み取りで調べる。`Sites`・`Items`・`Issues`・`Results`・`Tenants`・`Users` を入口にする。
- [x] `Sites` の識別子・タイトル・種別・親子関係と `SiteSettings` の構造を調べ、既存の業務や設定の有無を確認する。
- [x] 配布元の `App_Data`、実行先のコピー、実行時の定義、DB の保存内容を照合する。

ここで「初期からあるもの」と「これから作るもの」の基準を作る。初期化の再実行や DB の破棄は棚卸しに使わない。

### 2. メニューと公式ガイドの照合

- [x] 左側のメニューから新規作成の選択肢を確認し、分類・名称・プレビューを読む。
- [x] 公式ガイドの [テーブル作成](https://www.pleasanter.org/ja/manual/users-guide/hands-on/basics/basic-operations-table/) と対応を確認する。ガイドとローカル版の差も記録する。
- [x] 問合せ管理を候補として、画面の選択値と `Template30` の対応をブラウザー REPL で確認する。

### 3. 業務を一つ作成

- [x] 試験用と分かる名称を付け、ブラウザーから一度作成する。
- [x] 操作時の送信先・アクション・テンプレート ID と、作成後のサイト ID を記録する。
- [x] 生成された一覧・入力項目・選択肢を確認し、定義と照合する。

### 4. 作成前後の DB とソースを対応付ける

- [x] 作成前後のサイト・共通項目・設定の差分を、取得した ID で絞って確認する。
- [x] DB に保存された `SiteSettings` とテンプレート定義の対応、初期値や追加された設定を調べる。
- [x] 選択 → Controller → 作成処理 → DB 保存 → 画面生成の経路をソースで追い、必要な値を CLR REPL で確認する。

REPL は既存の host・DI・DB 読取り・JavaScript 呼出しを入口にする。全メソッドの自動追跡は未整備なので、必要な観測点はこの段階で判断する。

### 5. 1件登録して保存・表示を追う

- [x] 架空の問合せを1件登録し、一覧へ戻って表示を確認する。
- [x] サイト ID とレコード ID を手掛かりに保存先を確認し、画面上の項目名と保存項目の対応を調べる。
- [x] 状況を一度変更し、一覧・編集画面・DB・履歴の変化を確認する。

### 6. 発見を再現できる形に残す

- [x] この文書のチェック欄と確認結果を更新する。
- [x] 読取り中心の再確認フォームを `notebooks/`、ブラウザー側のフォームを `browser/notebooks/` に残す。
- [x] 公式仕様・ソースの処理・DB の項目・画面の対応と、未解決の疑問を記録する。
- [x] 開始時の稼働状態に応じて Web・REPL・DB を停止または維持する。今回は起動中の状態と試験データを保持する。

## 記録の扱いと次の着手点

Git に残すのは架空の例、調査手順、構造の説明、ソースの参照先、レシピ。
実際の DB のスナップショットや通信記録は必要な範囲で `.local/investigation/` に置き、認証情報・接続文字列・個人情報を文書へ転記しない。

最初の6段階は一巡した。再開時は、作成済みの **サイト ID `1`・問合せ ID `2`** を読み取りで再確認する。
最新の問合せは `Ver = 2`・`Status = 200`（対応中）、旧版は `Ver = 1`・`Status = 100`（起票）。
作成を繰り返さず、この基準データを使って次の機能調査・拡張の題材を決める。
初期状態、サイト作成後、レコード作成前・版更新後の DB 基準は取得済みなので上書きしない。

## 2026-12-16 の棚卸し結果

開始時の実験 DB は `exited`、専用 volume は存在。今回は DB だけを起動し、終了時に停止へ戻した。
この棚卸しでは Web／REPL は起動せず、業務・レコードの作成や初期化の再実行も行っていない。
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
作成済み業務や `Sites.SiteSettings` の実例は、現在の DB には存在しなかった。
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
同名のスナップショットには上書きしない。作成後の取得では `-Name after-business` など別名を使う。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\pleasanter-lab
.\scripts\inventory-db.ps1 -Name before-business
```

[inventory-db.ps1](scripts/inventory-db.ps1) と [db-inventory.sql](notebooks/db-inventory.sql) が構造・主要件数・サイト設定・全テーブルの件数を取得する。
構造／サイト設定と全件数は別々の読取り専用トランザクションなので、厳密な前後比較では Web を停止して取得する。
今回の基準は `.local/investigation/baseline-before-business.json`。実データを含み得るため Git 対象外。

## 2026-12-16 の実行時定義・メニューの照合

browser watch と `scripts/app.ps1 run-repl -BrowserRepl` で起動した。
Calva で CLR の `pleasanter` とブラウザーの `pleasanter-browser-cljs` の両 session へ接続・評価できた。
Web と CLR REPL は同じプロセスで、HTTP は `http://127.0.0.1:25180/`。
既存 Edge プロファイルの認証済みページを利用し、認証情報は読み出していない。

ブラウザー操作ツールは内部 Node runtime が見つからず起動できなかったため、今回はブラウザー REPL から DOM と既存 JavaScript 関数を操作した。
画面画像の目視検査は行っていない。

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

公式の「テーブル作成」は、新規作成 → ひな形選択 → 作成 → タイトル入力という手順で、現在の画面にも対応するコントロールがある。
ガイドの例は標準の期限付き／記録テーブル。この調査では業務用の標準テンプレート `Template30` を選んだ。
[カスタムアプリのガイド](https://www.pleasanter.org/ja/manual/users-guide/site/site-custom-apps-new/) は複数サイト等の取込みを扱う別の経路なので、今回の単一テンプレートの経路と区別する。
作成ダイアログ以降は、次の段階で実際に照合する。

ソース上の対応は `ItemsController.Templates` → `SiteUtilities.Templates` → `TemplateTabsContainer`。
ここで `context.Language` に合う定義を抽出するため、今回の日本語候補数は CLR の日本語定義数と一致した。
プレビューは `ItemsController.PreviewTemplate` → `SiteUtilities.PreviewTemplate` → `IssueUtilities.PreviewTemplate`。
`Template30` の設定をメモリー上で初期化し、画面のプレビューを生成する。

### 保存したレシピで再確認する

CLR session で [notebooks/investigation.clj](notebooks/investigation.clj) をロードしてから評価する。
ファイルのロードだけでは DB の更新や業務作成を行わない。

```clojure
(load-file (System.IO.Path/Combine PleasanterLab.App/ProjectRoot "notebooks/investigation.clj"))
(pleasanter-lab.investigation/template-counts)
(pleasanter-lab.investigation/template-summary "Template30")
```

ブラウザー session では [browser/notebooks/pleasanter_browser/investigation.cljs](browser/notebooks/pleasanter_browser/investigation.cljs) を使う。
ページ再読込みで page-id は変わる。下の例の値は、その都度取得した値へ置き換える。
通信の完了を待ち、各フォームを別々に評価する。

```clojure
(require '[pleasanter-browser.core :as p]
         '[pleasanter-browser.investigation :as i])
(p/status)
(i/open-menu! "<現在の page-id>")
(count (:entries (i/template-menu)))
(i/preview-inquiry! "<現在の page-id>")
(i/inquiry-preview)
```

両レシピのロードと、ブラウザーページ再読込み後の候補取得・プレビュー再現を確認した。
作成処理は、このレシピには含めていない。以下のサイト作成は実画面の作成ボタンを一度だけ呼び出して行った。

## 2026-12-16 のサイト作成・設定保存の照合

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
作成後の記録は `.local/investigation/after-inquiry-site.json`。構造のテーブル名一覧にも作成前との差異はなかった。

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
3. [SiteSettingsUtilities](../pleasanter/Implem.Pleasanter/Libraries/Settings/SiteSettingsUtilities.cs) が旧形式を migrate して `Init` する。
4. [Version1_017](../pleasanter/Implem.Pleasanter/Libraries/Migrators/SiteSettings/Version1_017.cs) が旧 `EditorColumns` を新しい編集列の構造へ移す。[SiteSettings.Init](../pleasanter/Implem.Pleasanter/Libraries/Settings/SiteSettings.cs) が設定版を `1.017` にする。
5. `SiteModel.Create` が `Items`・`Sites` を保存し、`SiteSettings.RecordingJson` を設定本文に使う。続いて作成者の権限を保存する。

CLR レシピの `saved-site` は、アプリ自身の DB User 接続とパラメーター付き SELECT で指定サイトを読む。
`saved-site 1` と `template-summary "Template30"` を比較し、一覧・編集列の一致を実 REPL の assertion で確認した。
Npgsql の `Parameters` プロパティは派生型／基底型で曖昧になるため、このレシピでは ADO.NET の `DbCommand` 型を明示している。

### 作成された画面

一覧 `/items/1/index` では、タイトル／内容・コメント・緊急度・問合せ種別・状況・依頼者・対応者などの見出しを確認した。データ行は0件。
そこから実際の「新規作成」リンク `/items/1/new` を開き、入力フォームの項目を確認した。レコード作成ボタンは押していない。
緊急度は `100 = 高`・`200 = 中`・`300 = 低`、問合せ種別は問合せ・作業依頼・トラブル・その他。
状況は `100 = 起票`・`150 = 受け付け`・`200 = 対応中`・`300 = 応答待ち`・`900 = 完了`・`910 = 保留` で、先頭に空欄の選択肢もある。
ここまでの確認は DOM と既存 JavaScript によるもので、画面画像の目視検査はしていない。

ブラウザーのレシピを更新した後や画面遷移後は、対象ページの runtime を確認して再ロードする。

```clojure
(require '[pleasanter-browser.investigation :as i] :reload)
(i/site-screen 1)
```

`site-screen` は作成済みサイトの一覧／入力画面を読む。ユーザー選択肢の内容は取得しない。
検査で緊急度・問合せ種別の一致を確認し、状況の値と表示名も読み取った。
この段階では入力画面まで確認し、続くレコード登録・更新の結果は次の節に記録する。

## 2026-12-16 の問合せ登録・状況変更・履歴の照合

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
[IssueModel.SetByFormData](../pleasanter/Implem.Pleasanter/Models/Issues/IssueModel.cs) がフォームの `Issues_Body`・`Issues_Status`・`VerUp` 等をモデルへ適用する。
作成では `Items` の索引と `Issues` の本体を保存する。
更新では [Versions.VerUp](../pleasanter/Implem.Pleasanter/Libraries/Models/Versions.cs) が版を上げるか判断し、`IssueModel.UpdateStatements` が旧行を履歴へコピーして `Ver++` を行う。
ソースの呼出し関係を、実要求・フォーム値・保存結果に照らして確認した。全メソッドの実行トレースを取得したわけではない。

CLR の [調査レシピ](notebooks/investigation.clj) をロードし、次で現在と履歴を読み取れる。

```clojure
(pleasanter-lab.investigation/saved-inquiry 1 2)
```

ブラウザー側は `/items/2/edit` で次を評価する。履歴行を読む場合は先に「変更履歴の一覧」タブを開く。

```clojure
(require '[pleasanter-browser.investigation :as i] :reload)
(i/record-screen 2)
```

画面遷移で runtime・page-id が変わる。Calva MCP は `clojure_list_sessions` の一覧で対象を確認し、必要に応じて `targetRuntimeId` を明示する。
途中でブラウザーの接続が切れたため編集画面を開き直したが、保存要求の再送はしていない。
ブラウザーを開く起動元の shell session を保持して更新と履歴表示を確認したが、その後の一覧遷移でも再接続待ちが必要だった。
接続が消える根本原因は断定しておらず、遷移後の接続待ちと runtime 再選択には改善の余地がある。
再接続の待機で繰り返したのは読取り評価だけで、作成・更新要求はそれぞれ一度だけ送信した。

ローカル記録は `.local/investigation/before-first-inquiry.json`、`first-inquiry-created.json`、`after-first-inquiry-update.json`、`first-inquiry-count-diff.json`。
これらの実データを含み得るファイルは Git 対象外。文書には今回作った架空の例と検証結果だけを残す。
Web・DB・両 REPL は今回の開始時と同じ起動状態を維持し、試験データを次回の再確認用に保持している。
