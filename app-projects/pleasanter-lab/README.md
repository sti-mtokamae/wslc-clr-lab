# Pleasanter lab

AI と開発者が REPL を共有して既存ソフトウェアを探索する、Pleasanter への適用例。
実行中の .NET オブジェクト・DB・ブラウザーを照合し、確認した知識と操作をレシピに残す。
専用の起動支援・検査・調査記録を、このフォルダーにまとめる。
Pleasanter 公式リポジトリのローカルコピーは隣の `../pleasanter/` に置き、lab の支援コードと分けて管理する。

```text
app-projects/
├─ pleasanter/          # 公式リポジトリの clone（lab の Git 対象外）
└─ pleasanter-lab/      # lab で管理する支援コード
   ├─ README.md
   ├─ PleasanterLab.csproj・Program.cs  # 同一プロセスの REPL 用ホスト
   ├─ notebooks/       # 再評価する ClojureCLR レシピ
   ├─ browser/         # ClojureScript REPL の適用・$p ラッパー・専用ガイド
   ├─ scripts/         # app.ps1・db.ps1・bootstrap-node.ps1
   ├─ checks/          # db.ps1・web.ps1・repl.ps1
   └─ .local/          # 実行環境・接続情報・Node・cache・診断記録（Git 対象外）
```

以下の `.local/` とコマンドは、この `pleasanter-lab/` を基準とする。
共用の .NET SDK と NuGet cache は lab ルートのものを使う。

Pleasanter は Windows ホスト、PostgreSQL は WSLc の専用コンテナと専用 volume で動かす構成。
公式ソースから DB 初期化と Web のビルド・起動を行う。追加の起動ホストでは、同じプロセスの ClojureCLR REPL からアプリを観察・操作する。

初回は「ソース取得 → .NET SDK 準備 → CodeDefiner で DB 初期化 → Web ビルド・起動確認 → ClojureCLR REPL」の順に進む。
ブラウザー側も操作する場合は、最後に [browser/ のガイド](browser/README.md) へ進む。
Web／ClojureCLR だけなら Java は不要。ブラウザー REPL は共用 bootstrap で JDK・Node.js を追加する。
準備済みの再開では、使う Web／REPL の起動手順へ進む。ソースや設定を変えていなければ DB 初期化・Web 再ビルドは不要。

## ソース

以下は新規取得の手順。検証済みの版に固定し、`C:\dev\wslc-clr-lab` で実行する。
既存の clone がある場合は再取得せず、`git -C app-projects/pleasanter rev-parse HEAD` で版を確認する。

```powershell
cd C:\dev\wslc-clr-lab
git clone --no-checkout --depth 1 https://github.com/Implem/Implem.Pleasanter.git app-projects/pleasanter
git -C app-projects/pleasanter fetch --depth 1 origin d54be4e20a404a2fea9a839b7649df2ff1c0f8c0
git -C app-projects/pleasanter checkout --detach d54be4e20a404a2fea9a839b7649df2ff1c0f8c0
```

2026-12-14 の調査対象は `d54be4e20a404a2fea9a839b7649df2ff1c0f8c0`（プロジェクト版 1.5.11.0）。
取得後はそのコミットを直接選択した状態になる。別の版へ更新するときは、後述の起動ホストとの接続箇所も再検証する。
clone は独立した Git リポジトリで、lab 側ではこの配置先だけを ignore する。
Pleasanter 自体は公式リポジトリの [AGPL-3.0](https://github.com/Implem/Implem.Pleasanter/blob/main/LICENSE) に従う。

構成の入口は clone 先の `README.md`、`Implem.Pleasanter/Program.cs`、`Startup.cs`。
.NET 10 と DB が必要で、通常のソースビルドは Node.js／npm でフロントエンドも生成する。
サーバー側 JavaScript の拡張と、既定では無効の MCP 機能がある。

## PostgreSQL の操作

WSL／WSLc 導入済みの Windows と PowerShell 7 を使う。DB の操作だけなら .NET のビルドや REPL は不要。
既定の CLI session を共有するが、コンテナとデータ volume はこの実験専用に分ける。
実験用コンテナと volume は lab 独自の名前と所有ラベルで管理する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\pleasanter-lab
.\scripts\db.ps1 start
.\scripts\db.ps1 status
.\scripts\db.ps1 sql -Sql 'SELECT version()'

# データを残して停止。次回の start で再利用する。
.\scripts\db.ps1 stop
```

`discard` は、評価データも含めて作り直すときだけ使う。通常の停止・再開には不要。

```powershell
# 専用コンテナ・DB データ・接続情報を削除する。
.\scripts\db.ps1 discard
# この後の start は、空の DB と新しい認証情報から作り直す。
```

このスクリプトは WSLc CLI の呼出しをまとめたもの。名前と所有ラベルを照合して操作する。
`db.ps1 start` で単独起動した DB は shell を閉じても終了しないため、不要なときは `stop` する。
`app.ps1 run-web`／`run-repl` は、起動前の DB 状態へ戻す終了処理を持つ（後述）。
並行操作は専用 lock で防ぐ。

| 対象 | 固定の場所・名前 |
| --- | --- |
| session | 通常ユーザーの既定 CLI session。他のコンテナと共有 |
| container | `wslc-clr-lab-pleasanter-db` |
| DB volume | `wslc-clr-lab-pleasanter-db-data`。WSLc が管理する Linux 側の保存先 |
| image | `postgres:16`。既存 image があれば利用し、無ければ取得 |
| Windows 接続先 | `127.0.0.1:25432` → container `5432` |
| 接続情報 | `.local/db/connection.json`。初回に生成したパスワードを含むため Git 対象外 |
| container の環境変数 | 同じフォルダーの `postgres.env`。これも Git 対象外 |

`discard` は専用コンテナ・専用 volume・接続情報を削除する。clone 先や他の DB・WSLc session は削除しない。
共有の PostgreSQL image cache は残す。`postgres:16` はタグのため、別の時点で新規取得すると版が変わり得る。

## CodeDefiner で DB を初期化する

lab の [初回準備](../../README.md#共通の準備) で .NET SDK を用意してから、次を実行する。
CodeDefiner は、Pleasanter 公式が提供する DB 作成・更新用のコマンドラインツール。
Web 本体と別のプロジェクトなので、この段階では Node.js／npm は使わない。
lab のスクリプトが実験用 DB 接続や言語・時刻設定を渡し、公式ツール本体をビルドして実行する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\pleasanter-lab
.\scripts\app.ps1 build-codedefiner
.\scripts\app.ps1 init-db
```

`init-db` は専用 PostgreSQL を起動し、公式 CodeDefiner の `_rds /l ja /z "Tokyo Standard Time" /y` を実行する。
最初に DB が停止していた場合、成功・失敗のどちらでも最後に停止へ戻す。すでに稼働中なら稼働状態を維持する。
再実行時は保存した接続情報とローカル設定を再利用する。

| ローカル生成物 | 役割・再作成 |
| --- | --- |
| `.local/app/Implem.CodeDefiner/` | `build-codedefiner` の出力 |
| `.local/app/Implem.Pleasanter/App_Data/` | 初回 `init-db` でコピーする定義・設定。日本語・日本時間への設定変更はこのコピーに行う |
| `.local/db/pleasanter-accounts.json` | DB の Owner／User 用パスワード。初回に別々に生成し、DB の `discard` と一緒に削除 |
| `.local/app/codedefiner-last.log` | 直近の初期化ログ。詳細ログは CodeDefiner 出力先の `logs/` |
| `.local/node-v24.24.0-win-x64/`・`.local/npm-cache/` | `scripts/bootstrap-node.ps1` と `scripts/app.ps1 build-web` で再作成 |

元の clone の設定には書き込まない。コピー側 `Rds.json` の接続文字列は空にし、
子プロセスの環境変数で専用 DB への接続情報を渡す。パスワードをコマンドラインや通常出力に含めない。
上記生成物は Git 管理対象外。接続情報を失った場合は復元するか、実験 DB を明示的に `discard` して作り直す。

作成対象は DB `Implem.Pleasanter`、同名のスキーマと、DB ロール `Implem.Pleasanter_Owner`／`Implem.Pleasanter_User`。
アプリの初期テナントと Administrator は、Web の初回起動処理が作るため、この段階では未作成で正常。

任意の読み取り SQL は、DB 名とスキーマ名を明示できる。

```powershell
.\scripts\db.ps1 start
.\scripts\db.ps1 sql -Database 'Implem.Pleasanter' -Sql 'SELECT count(*) FROM "Implem.Pleasanter"."Users"'
.\scripts\db.ps1 stop
```

## Web のビルド・起動

初回に lab 専用の Node.js 24.24.0 を用意する。公式 Windows x64 zip の SHA-256 を検証して `.local/` に展開する。
システムへのインストールや PATH の恒久変更は行わない。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\pleasanter-lab
.\scripts\bootstrap-node.ps1
.\scripts\app.ps1 build-web
.\scripts\app.ps1 run-web
```

`build-web` は公式ソースの lockfile に対する `npm ci`、フロントエンドの生成、Windows x64 用の framework-dependent publish を行う。
出力を `.local/app/web-build/` から実行用フォルダーへ配置し、設定済みの `App_Data/` は保持する。
Node.js と npm cache も lab 内に置く。Web の実行中はビルド・DB 初期化を lock で拒否する。

ブラウザー側の編集元は `../pleasanter/Implem.PleasanterFrontend/wwwroot/src/` の JS／TS・SCSS。
生成した JS・CSS を `.local/app/Implem.Pleasanter/wwwroot/` から配信する。この配信先はビルド成果物で、編集元ではない。

`run-web` は専用 DB を起動し、DB 接続情報を環境変数で渡して Kestrel を foreground で動かす。
ブラウザーで **http://127.0.0.1:25180** を開く。接続は Windows の loopback に限定する。

初期ログイン ID は `Administrator`、標準の初期パスワードは `pleasanter`。
既定設定では初回にパスワード変更が求められる。変更後のパスワードは DB 側に保存される。

停止は起動した shell で **Ctrl+C**。起動前に DB が停止していた場合は、DB も停止に戻す。
すでに DB が稼働中だった場合は稼働状態を保つため、不要なら `scripts/db.ps1 stop` で停止する。
DB を `discard` する前には Web を終了しておく。

Web が稼働中なら、別の PowerShell から読み取り検査もできる。

```powershell
.\checks\web.ps1
```

ログインページの HTTP 200、JavaScript／CSS の応答、ユーザー／テナントの存在を確認する。

## 同一プロセスの ClojureCLR REPL

上記の DB 初期化と `build-web` を済ませ、通常の Web を停止してから実行する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\pleasanter-lab
.\scripts\start-repl.ps1
```

`start-repl.ps1` は `app.ps1 build-repl` → `run-repl` を行う。
ビルド済みなら `scripts/app.ps1 run-repl` だけでもよい。Web は同じ `http://127.0.0.1:25180`、
nREPL は loopback の空きポートで待ち受け、番号をこのフォルダーの `.nrepl-port` に書く。
標準の `run-web` は REPL を組み込まない起動方法として残す。

上記の手動起動後は、[共通ガイド](../../docs/CALVA_CLR.md) の手動接続を使う。
サーバー未起動なら `notebooks/recipes.clj` を開き、Joyride のランチャーから **Pleasanter (ClojureCLR + Web)** を選ぶ起動経路もある。
この専用設定での session 名は `pleasanter`。標準の Generic 接続では名前が異なる場合があるため、Calva の接続一覧で確認する。
親 `C:\dev` の設定変更は不要。手動起動と Jack-in は重ねて実行しない。

レシピの `pleasanter-lab.recipes` namespace で `(status)`、`(authorization-service-type)`、`(user-count)` を評価できる。
`response-tag` に文字列を設定すると HTTP 応答へ `X-Pleasanter-Lab` ヘッダーを付ける。
`before-request` の再評価は次のリクエストに反映される。`(reload!)` で保存済みレシピを読み直せる。
これは同期ミドルウェアの実験用フックであり、既存メソッドすべての置換機能ではない。
DB の例はアプリの DB User 接続で件数を読む。接続文字列やパスワードを REPL 出力へ表示しない。

停止は **Ctrl+C** または `(PleasanterLab.App/Stop)`。Web と nREPL を終了し、ポートファイルを削除する。
起動前に停止していた DB は停止へ戻し、すでに動いていた DB は稼働状態を保つ。
Calva の接続解除だけでは停止しない。プロセス強制終了時は、この後処理の完了を保証しない。

起動中の検査は `checks/repl.ps1`。HTTP と REPL の PID 一致、DI、DB 読取り、関数の再定義を検査する。
検査中は一時的にヘッダーフックを書き換え、最後に保存済みレシピへ戻すため、レシピ編集中には実行しない。
`checks/repl.ps1 -StopHost` は、接続を保持した状態での終了とポートファイル削除も検査する。

薄い C# ホストは公式ソースの `CreateHostBuilder` と通常の初期化を再利用する。
MVC のアプリケーション名も公式アプリに合わせる。1.5.11.0 の private な
`ClearRestartScheduledTime` を reflection で呼ぶため、公式ソースを更新するときは起動処理の再確認が必要。
生成物は `.local/app/repl-build/` から通常の実行フォルダーへ配置し、設定済み `App_Data/` と静的ファイルは保持する。
独立 clone の追跡ソースは変更しない。

## ブラウザー側の ClojureScript REPL

共用の `browser-repl/` を使い、Pleasanter 固有の組込み・`$p` ラッパー・レシピは [browser/](browser/README.md) にまとめる。
`-BrowserRepl` オプション付きの実験ホストでのみ有効にする。通常の起動方法は維持する。
起動・Calva の接続先・runtime の確認・終了手順は同ガイドを参照。

## 確認範囲

2026-12-14、CLI 構成の PostgreSQL 16.15 で SQL の実行、停止・再起動後の行の保持、
`discard` 後のコンテナ・volume・接続情報の不在、再作成後の旧テーブルの不在を確認した。
公開ポートは Windows の loopback に限定している。
Windows 上の CodeDefiner から公開ポート経由の認証・DB 作成・テーブル作成を確認した。
主要 4 テーブルと DB ロール 2 件の存在を検査する。
2026-12-15、Web 本体の publish と起動、HTTP 200、JavaScript 3 件・CSS 3 件の配信、
ユーザー／テナント各 1 件の作成、Edge での日本語ログイン画面、Ctrl+C 後の Web／DB 停止を確認した。
支援ファイルと通常のローカル実行環境をこのフォルダーに集約した後も、同じ HTTP・静的ファイル・既存データの検査が通った。
PC 再起動後にも同じ検査が通り、ユーザー／テナント各 1 件を保持していることを確認した。
ユーザー側では Administrator でのログインとトップ画面への到達を確認済み。

同日、追加ホストで Web／nREPL の PID 一致、ホスト情報・scoped DI・DB User 接続での読取り、
レシピ関数の再定義による次の HTTP 応答の変更、変更後もログイン画面と静的ファイルの配信を確認した。
Calva Backseat Driver MCP でも `pleasanter` session からホスト・DI・ユーザー数を評価できた。
接続先 project root と出力ファイルは、ともにこの `pleasanter-lab` 配下だった。
Calva と待機中クライアントを接続したまま終了フォームを評価し、プロセス終了コード 0、ポートファイル削除、DB の停止への復帰を確認した。
Joyride の選択メニューからの一連の Jack-in は未検証で、手動起動と Calva API 経由の接続を検証した。

再検査は `checks/db.ps1`。**DB を全破棄する検査**のため、既定 DB 以外やユーザーテーブルがあれば拒否する。
既存の評価データがあるときは日常操作の `start`／`stop` を使う。

WSLc SDK の専用 session 方式も試したが、終了後に VM と VHD の保持が残ったため、日常手順には CLI 方式を採用した。
2026-12-15 の PC 再起動後に解放を確認し、古い SDK 試験環境は削除済み。現在の CLI DB とデータは保持している。
診断記録は `.local/sdk-investigation/` に残す。SDK 方式の終了処理は未再検証で、SDK 一般の不具合とは断定していない。

## 業務機能の調査結果と再利用

2026-12-16、問合せ管理の作成、架空の問合せ1件の登録・一覧表示、状況変更と旧版の履歴保存まで照合し、初期調査は一区切りとした。業務機能全般を検証したものではない。
[業務作成・保存・表示の調査](INVESTIGATION.md) に、DB・ソース・画面の対応、基準データ、CLR とブラウザーの再確認レシピをまとめている。
必要なときは作成済みのサイトとレコードを読み取りで再確認する。起動・接続はこの README と [browser/README](browser/README.md)、調査操作は同文書から辿れる。
Pleasanter 固有の機能調査・拡張は、具体的な目的ができた時点で再開する。

## 参考

- [WSLc SDK の概要](https://learn.microsoft.com/en-us/windows/wsl/wsl-container)
- [CodeDefiner とは](https://pleasanter.org/ja/manual/FAQ/system-requirements-and-setup/faq-codedefiner-about/)
- [CodeDefiner のコマンド一覧](https://pleasanter.org/ja/manual/setup/codedefiner/codedefiner-command/)
- [Node.js 配布ファイルの SHA-256](https://nodejs.org/dist/v24.24.0/SHASUMS256.txt)
