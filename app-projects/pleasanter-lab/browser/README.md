# Pleasanter browser REPL

[共用 browser-repl](../../../browser-repl/README.md) を、Pleasanter の既存ページへ適用する。
[src/pleasanter_browser/core.cljs](src/pleasanter_browser/core.cljs) に `$p` の薄いラッパー、
[notebooks/recipes.cljs](notebooks/recipes.cljs) に試行用フォームを置く。
`$p` は Pleasanter 独自の JavaScript オブジェクト `window.$p` で、既存の画面処理や通信関数をまとめている。
C# の [BrowserReplStartupFilter.cs](BrowserReplStartupFilter.cs) が HTTP 応答時に script を追加し、生成 JS を配信する。
追加する JS は専用の生成フォルダーに置く。公式 clone のソースや `App_Data` の設定へ script を書き足す方式ではない。
業務画面の調査結果と、テンプレートのプレビュー・既存サイト・問合せを読むレシピは [業務作成・保存・表示の調査](../INVESTIGATION.md) を参照する。

## 起動

[共用基盤の初回準備](../../../browser-repl/README.md#初回準備) と、親の [DB・Web 初回準備](../README.md) を済ませる。
共用 bootstrap が固定 JDK・Node.js・npm 依存を用意する。通常の Web または ClojureCLR host が動いていれば、先に終了する。
次の2つを別の PowerShell で実行する。以下の PowerShell コマンドの作業場所はすべて lab ルート `C:\dev\wslc-clr-lab`。

```powershell
cd C:\dev\wslc-clr-lab
.\app-projects\pleasanter-lab\browser\start.ps1
```

これは shadow-cljs の JVM プロセス。`Build completed` を待ってから、別の shell で Web と ClojureCLR を起動する。

```powershell
cd C:\dev\wslc-clr-lab
.\app-projects\pleasanter-lab\scripts\start-repl.ps1 -BrowserRepl
# ビルド済みなら、上の start-repl.ps1 の代わりに次を実行できる。
# .\app-projects\pleasanter-lab\scripts\app.ps1 run-repl -BrowserRepl
```

Web の待受開始後、Edge などで `http://127.0.0.1:25180/` を開く。ログインページでも接続確認できる。
`-BrowserRepl` を付けた実験用 host だけが、HTML に `/__browser-repl/js/main.js` を追加する。
通常の `run-web` と、オプションなしの `run-repl` には追加しない。
追加する ClojureScript の生成先は `browser/.local/public/js/`（親の `pleasanter-lab/` 基準）。
Kestrel がこれを `/__browser-repl/js/` から直接配信するので、watch の変更を .NET 側へ毎回コピーする必要はない。
Pleasanter 本来の JS・CSS の配信先 `wwwroot/` とは別の配置になる。

## Calva

前項で手動起動したサーバーへ接続する手順：

1. VS Code で `app-projects/pleasanter-lab/browser/notebooks/recipes.cljs` を開く。
2. **Calva: Connect to a Running REPL Server in the Project** を実行し、先に下表の browser 用 project root を選ぶ。
3. 次の **Project Type/Connect Sequence** で **shadow-cljs** を選び、`127.0.0.1:29002` に接続する。
4. build `browser`（選択画面では `:browser`）と、Pleasanter ページの runtime を選ぶ。JVM側のプロンプトで止まる場合は **Calva: Select CLJS Build Connection** から `:browser` を選ぶ。

`Waiting for shadow-cljs runtimes...` はブラウザーの接続待ち。`-BrowserRepl` 付きのWebが起動した状態で対象ページを開く。すでに開いている場合は再読み込みし、そのページのruntimeを選ぶ。
`clj`／`clj:2` などのJVM側プロンプトだけでは、ブラウザーで評価できる状態とは判断しない。
buildの候補にある **`browser-repl`** はshadow-cljsの単独テストページ用。この適用例では **`:browser`** を選ぶ。
`(p/status)` のURLが `http://localhost:29640/repl-js/browser-repl`、`:p-present? false` なら、そのテストページを評価している。
**Calva: Select CLJS Build Connection** で `:browser` に切り替え、URLがPleasanterの25180番、`:p-present? true` であることを確認してからレシピを進める。

親 `C:\dev` の設定変更は不要。リポジトリの **Pleasanter browser (ClojureScript)** 接続設定では、下表の session 名を使う。
標準の shadow-cljs 接続で名前が異なる場合は、Calva の接続一覧から実際のブラウザー側 session を確認する。
shadow-cljs 未起動なら、[共通 Joyride ランチャー](../../../docs/CALVA_CLR.md) からこの設定で起動する経路もある。
前項の手動 watch と Jack-in は重ねて実行しない。Web の `-BrowserRepl` 付き起動は別途必要。

| 対象 | 設定 |
| --- | --- |
| project root | `C:\dev\wslc-clr-lab\app-projects\pleasanter-lab\browser` |
| nREPL | `127.0.0.1:29002` |
| shadow HTTP／WebSocket | `127.0.0.1:29640` |
| JVM session | `pleasanter-browser-clj` |
| ブラウザー session | `pleasanter-browser-cljs` |
| ClojureCLR session | 従来の `pleasanter`。接続先は親フォルダーの `.nrepl-port` |

サーバー側も Calva から扱う場合は、親の `pleasanter-lab/` を project root とする ClojureCLR 接続を別途追加する。
ブラウザー session で `(pleasanter-browser.core/status)` を評価し、URL・page-id・`$p` の存在を確認する。
複数タブがある場合は Calva の **Select Shadow CLJS Runtime** で対象を選ぶ。
出力ファイルは VS Code ウィンドウ内で共有されるため、保存場所だけで評価先を判断しない。

レシピを Calva からロードして `pleasanter-browser.recipes` namespace を読み込み、`comment` 内のフォームを一つずつ評価する。
レシピ内の `pleasanter` はラッパーの別名。`p-functions` は既存 `$p` の関数名を一覧化し、`call!` は名前と引数から既存関数を呼び出す。
通信・保存を伴う関数もあるので、用途を確認してから使う。初期レシピは読取りと DOM の追加・削除だけで、DB を更新しない。
`mount!` で小さな接続表示を追加し、`unmount!` で削除できる。ファイルのロードだけでは表示や API 呼出しを実行しない。

## 検査

`-BrowserRepl` 付きで起動中に、別の PowerShell で HTML の組込みと JS 配信を検査できる。

```powershell
.\app-projects\pleasanter-lab\browser\checks\http.ps1
```

オプションなしの通常起動を検査する場合は、同スクリプトに `-Disabled` を付け、script が追加されないことを確認する。

ブラウザー側の [checks.cljs](notebooks/pleasanter_browser/checks.cljs) はルート URL `http://127.0.0.1:25180/` が対象。
`status` で URL と page-id を確認し、表示実験中なら先に `unmount!` してから、ブラウザー session で評価する。

```clojure
(require '[pleasanter-browser.checks :as checks])
(checks/run! "<status で確認した page-id>")
```

既存 `$p` の日付整形、存在しない関数の例外、DOM 表示と復元を検査する。フォームや認証情報は読み取らない。

## 停止・再開

Web の shell で Ctrl+C、または ClojureCLR session の `(PleasanterLab.App/Stop)` で Web とサーバー側 REPL を終了する。
起動前に DB が停止していれば停止へ戻し、すでに稼働中だった場合は稼働状態を保つ。データ用 volume は保持する。
ブラウザー session にはこの CLR API はない。shadow-cljs は別途 watch の Ctrl+C、または次で停止する。

```powershell
.\app-projects\pleasanter-lab\browser\start.ps1 stop
```

再起動で shadow の接続 token が変わった場合はページを再読込みし、Calva の接続先と runtime を再確認する。
画面遷移・再読込みで DOM 上の試行結果は消える。保存する変更はサーバー側の生成処理か元の JS／TS／CSS へ戻す。
CSP を強制する設定・圧縮済み HTML・大量の HTML 配信・業務画面全般は検証対象外。既存の CSP は変更しない。

## 確認範囲

2026-12-15、Calva API 経由で実際のページの URL・page-id・jQuery・`$p` を読み、
既存関数の日付整形、DOM 表示の追加と削除、HTTP の script 組込み・配信を確認した。
共用の単独 browser session と ClojureCLR の `pleasanter` session を同時に接続・評価できた。
既存の Web 検査とサーバー REPL の再評価・正常終了検査も通った。
オプションなしの起動で script が追加されないことと、終了後の DB 停止・データ volume 保持も確認した。
Joyride の選択画面からの一連の Jack-in 操作は未検証。
