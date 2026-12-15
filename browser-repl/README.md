# 共用 browser REPL

shadow-cljs の標準的な browser build を使い、既存ページの DOM・JavaScript を ClojureScript と Calva から扱う。
アプリに依存しない接続基盤と薄い DOM ヘルパーをここに置く。適用先の名前・DOM・API は共用コードに持ち込まない。

```text
browser-repl/                         # 共用ツール・src/browser_repl/・単独確認ページ
app-projects/<app>/browser/            # アプリ固有の設定・組込み・ラッパー・レシピ
```

アプリ側の `shadow-cljs.edn` が共用 `src/` を source-paths に加える。一方向のソース参照で、
共用側から適用先を import しない。Pleasanter の例は [専用ガイド](../app-projects/pleasanter-lab/browser/README.md)。
React・Context など既存アプリとの接続処理は、それぞれのアプリ側に置く。

## 初回準備

Windows x64、PowerShell 7、Java 21 以上が必要。確認環境は JDK 25。
ClojureScript のコンパイラーと nREPL は **JVM** 上で動く。ClojureCLR のサーバー REPL とは別プロセス・別 session。

```powershell
cd C:\dev\wslc-clr-lab
.\browser-repl\scripts\bootstrap.ps1
```

Node.js 24.24.0 の公式 zip を SHA-256 検証して `browser-repl/.local/` へ展開し、
package-lock.json に対して `npm ci` する。shadow-cljs は 3.5.14、Calva 用 cider-nrepl は 0.58.0。
システムへの Node.js インストールや PATH の恒久変更は行わない。
初回 watch 時には JVM 依存を取得する。Maven cache は標準のユーザープロファイル `.m2/` を使う。

## アプリなしで試す

```powershell
.\browser-repl\scripts\repl.ps1
```

`Build completed` を待ち、`http://127.0.0.1:29631/` を開く。
`notebooks/connection.cljs` を開き、共通 Joyride ランチャーの **ClojureScript browser (standalone)** を選ぶ。
手動起動済みの場合は二重に Jack-in せず、Calva の running REPL 接続へ下記の project root とポートを指定する。
build は `browser`。`browser-cljs` session で `(browser-repl.core/status)` を評価する。

| 対象 | 単独確認の設定 |
| --- | --- |
| project root | `C:\dev\wslc-clr-lab\browser-repl` |
| nREPL | `127.0.0.1:29001` |
| shadow HTTP／WebSocket | `127.0.0.1:29630` |
| 確認ページ | `http://127.0.0.1:29631/` |
| Calva session | JVM `browser-clj` / ブラウザー `browser-cljs` |

サーバーの待受は loopback に限定する。接続番号は `.local/shadow-cache/nrepl.port` にも出る。
コンパイル済み JS と compiler cache は `.local/`、npm の依存は `node_modules/` に生成し、Git 対象外。

## 既存アプリに適用する

アプリ配下の `browser/shadow-cljs.edn` に、共用 source-paths・アプリ固有の entry namespace・
生成物の出力先・配信 URL・重複しないポートを指定する。起動ツールは次のように共有できる。

```powershell
.\browser-repl\scripts\repl.ps1 -ProjectRoot <アプリのbrowserフォルダー>
```

アプリの開発用ページが生成 JS を読み込むと、そのページから shadow-cljs へ WebSocket 接続する。
Calva → JVM の nREPL → ブラウザー、という経路で評価する。アプリの配信サーバーにコンパイラーを埋め込まない。
既存ページへ classic script を追加する用途として `:target :browser` を使う。

JS の読込みやアプリ固有の CSP・配信方式への対応は適用側の責任。共用基盤は設定を変更しない。
アプリ別の起動では、CLI が「project に shadow-cljs が未インストール」と表示するが、
このランチャーは共用側に固定した npm パッケージを明示的に実行している。アプリ側への重複インストールは不要。

## runtime と終了

同じ build を開いた複数タブは別 runtime。Calva の runtime 選択と `(browser-repl.core/status)` の URL・page-id を確認してから操作する。
page-id はホットリロードでは保持され、ページ再読込み・遷移で変わる。サーバー側 HTML の再生成で DOM 操作は失われ得る。
残したい処理は REPL 履歴ではなくアプリのレシピへ保存する。

停止は watch の shell で Ctrl+C。別の shell からは次でも停止できる。

```powershell
.\browser-repl\scripts\repl.ps1 -Action stop
# 適用先ごとの停止は、その ProjectRoot を指定する。
```

Calva の接続解除やブラウザータブを閉じるだけでは JVM は停止しない。
Web アプリと DB の停止方法は、それぞれのアプリのガイドに従う。

## 確認範囲

2026-12-15、単独ページの配信と Calva API 経由の接続・DOM 参照を確認した。
Pleasanter 用 browser session との併存も確認した。両方の build は警告なしでコンパイルできた。
Joyride の選択画面からの一連の Jack-in 操作は未検証。Java 25 では Closure Compiler 由来の Unsafe 警告が出るが、コンパイルと評価は成功している。

標準機能の詳細は [shadow-cljs User's Guide](https://shadow-cljs.github.io/docs/UsersGuide.html)、
共通ランチャーは [Calva ガイド](../docs/CALVA_CLR.md) を参照。
