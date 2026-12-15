# Pleasanter browser REPL

[共用 browser-repl](../../../browser-repl/README.md) を、Pleasanter の既存ページへ適用する。
`src/pleasanter_browser/core.cljs` に `$p` の薄いラッパー、`notebooks/recipes.cljs` に試行用フォームを置く。
C# の `BrowserReplStartupFilter.cs` は実験用ホストの HTML へ script を追加し、生成 JS を配信する。
公式 clone のソースや設定済みの実行用ファイルには書き込まない。

## 起動

共用基盤の bootstrap と、親の [DB・Web 初回準備](../README.md) を済ませる。
次の2つを別の PowerShell で実行する。どちらも lab ルートを作業場所にできる。

```powershell
cd C:\dev\wslc-clr-lab
.\app-projects\pleasanter-lab\browser\start.ps1
```

`Build completed` を待ってから、別の shell で起動する。

```powershell
cd C:\dev\wslc-clr-lab
.\app-projects\pleasanter-lab\scripts\start-repl.ps1 -BrowserRepl
# ビルド済みなら scripts/app.ps1 run-repl -BrowserRepl でもよい。
```

Edge などで `http://127.0.0.1:25180/` を開く。ログインページでも接続確認できる。
`-BrowserRepl` を付けた実験用 host だけが、HTML に `/__browser-repl/js/main.js` を追加する。
通常の `run-web` と、オプションなしの `run-repl` には追加しない。
開発用 JS は生成物から直接配信するので、watch の変更を .NET 側へ毎回コピーする必要はない。

## Calva

`notebooks/recipes.cljs` を開き、共通 Joyride ランチャーから **Pleasanter browser (ClojureScript)** を選ぶ。
手動起動済みなら二重に Jack-in せず、running REPL 接続に下記の project root・ポートを指定する。
build は `browser`。親 `C:\dev` の設定変更は不要。

| 対象 | 設定 |
| --- | --- |
| project root | `C:\dev\wslc-clr-lab\app-projects\pleasanter-lab\browser` |
| nREPL | `127.0.0.1:29002` |
| shadow HTTP／WebSocket | `127.0.0.1:29640` |
| JVM session | `pleasanter-browser-clj` |
| ブラウザー session | `pleasanter-browser-cljs` |
| ClojureCLR session | 従来の `pleasanter`。接続先は親フォルダーの `.nrepl-port` |

ブラウザー session で `(pleasanter-browser.core/status)` を評価し、URL・page-id・`$p` の存在を確認する。
複数タブがある場合は Calva の **Select Shadow CLJS Runtime** で対象を選ぶ。
出力ファイルは VS Code ウィンドウ内で共有されるため、保存場所だけで評価先を判断しない。

`p-functions` は既存 `$p` の関数名を一覧化する。`call!` は名前と引数から既存関数を呼び出す。
通信・保存を伴う関数もあるので、用途を確認してから使う。初期レシピは読取りと DOM の追加・削除だけで、DB を更新しない。
`mount!` で小さな接続表示を追加し、`unmount!` で削除できる。ファイルのロードだけでは表示や API 呼出しを実行しない。

## 検査・停止

起動中に `checks/http.ps1` で HTML の組込みと JS 配信を検査できる。
ブラウザー session では `pleasanter-browser.checks` を require し、`run!` に確認済み page-id を渡すと、
既存 `$p` の日付整形、存在しない関数の例外、DOM 表示と復元を検査する。フォームや認証情報は読み取らない。

Web は Ctrl+C または ClojureCLR session の `(PleasanterLab.App/Stop)` で終了し、起動前の DB 状態へ戻す。
ブラウザー session にはこの CLR API はない。shadow-cljs は別途 watch の Ctrl+C、または次で停止する。

```powershell
.\app-projects\pleasanter-lab\browser\start.ps1 stop
```

再起動で shadow の接続 token が変わった場合はページを再読込みし、Calva の接続先と runtime を再確認する。
画面遷移・再読込みで DOM 上の試行結果は消える。保存する変更はサーバー側の生成処理か元の JS／TS／CSS へ戻す。
CSP を強制する設定・圧縮済み HTML・大量の HTML 配信・業務画面全般は検証対象外。既存の CSP は変更しない。

2026-12-15、Calva API 経由で実際のページの URL・page-id・jQuery・`$p` を読み、
既存関数の日付整形、DOM 表示の追加と削除、HTTP の script 組込み・配信を確認した。
共用の単独 browser session と ClojureCLR の `pleasanter` session を同時に接続・評価できた。
既存の Web 検査とサーバー REPL の再評価・正常終了検査も通った。
オプションなしの起動で script が追加されないことと、終了後の DB 停止・データ volume 保持も確認した。
Joyride の選択画面からの一連の Jack-in 操作は未検証。
