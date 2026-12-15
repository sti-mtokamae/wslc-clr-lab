# Pleasanter の業務作成を紐解く計画

2026-12-16 作成・棚卸し実施。DB の作成前基準と配布定義の照合まで完了。実行中の定義の観察、画面での業務作成はこれから。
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
- [ ] 配布元の `App_Data`、実行先のコピー、実行時の定義、DB の保存内容を照合する。

ここで「初期からあるもの」と「これから作るもの」の基準を作る。初期化の再実行や DB の破棄は棚卸しに使わない。

### 2. メニューと公式ガイドの照合

- [ ] 左側のメニューから新規作成の選択肢を確認し、分類・名称・プレビューを読む。
- [ ] 公式ガイドの [テーブル作成](https://www.pleasanter.org/ja/manual/users-guide/hands-on/basics/basic-operations-table/) と対応を確認する。ガイドとローカル版の差も記録する。
- [ ] 問合せ管理を候補として、画面の選択値と `Template30` の対応をブラウザー REPL で確認する。

### 3. 業務を一つ作成

- [ ] 試験用と分かる名称を付け、ブラウザーから一度作成する。
- [ ] 操作時の送信先・アクション・テンプレート ID と、作成後のサイト ID を記録する。
- [ ] 生成された一覧・入力項目・選択肢を確認し、定義と照合する。

### 4. 作成前後の DB とソースを対応付ける

- [ ] 作成前後のサイト・共通項目・設定の差分を、取得した ID で絞って確認する。
- [ ] DB に保存された `SiteSettings` とテンプレート定義の対応、初期値や追加された設定を調べる。
- [ ] 選択 → Controller → 作成処理 → DB 保存 → 画面生成の経路をソースで追い、必要な値を CLR REPL で確認する。

REPL は既存の host・DI・DB 読取り・JavaScript 呼出しを入口にする。全メソッドの自動追跡は未整備なので、必要な観測点はこの段階で判断する。

### 5. 1件登録して保存・表示を追う

- [ ] 架空の問合せを1件登録し、一覧へ戻って表示を確認する。
- [ ] サイト ID とレコード ID を手掛かりに保存先を確認し、画面上の項目名と保存項目の対応を調べる。
- [ ] 状況を一度変更し、一覧・編集画面・DB・履歴の変化を確認する。

### 6. 発見を再現できる形に残す

- [ ] この文書のチェック欄と確認結果を更新する。
- [ ] 読取り中心の再確認フォームを `notebooks/`、ブラウザー側のフォームを `browser/notebooks/` に残す。
- [ ] 公式仕様・ソースの処理・DB の項目・画面の対応と、未解決の疑問を記録する。
- [ ] 開始時の状態に応じて Web・REPL・DB を停止する。試験データは次回の再確認用に保持する。

## 記録の扱いと次の着手点

Git に残すのは架空の例、調査手順、構造の説明、ソースの参照先、レシピ。
実際の DB のスナップショットや通信記録は必要な範囲で `.local/investigation/` に置き、認証情報・接続文字列・個人情報を文書へ転記しない。

次は Web・両 REPL を起動し、**実行時の定義と、手順2のメニューの選択肢の照合**へ進む。
最初の DB 基準は取得済みなので、業務作成前に既存の基準ファイルを上書きしない。

## 2026-12-16 の棚卸し結果

開始時の実験 DB は `exited`、専用 volume は存在。今回は DB だけを起動し、終了時に停止へ戻した。
調査用 Web／REPL は起動せず、業務・レコードの作成や初期化の再実行も行っていない。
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
実行中のコレクションと画面の候補が一致するかは、次の REPL／画面調査で確かめる。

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
