# CLR Star Bridge のブラウザーREPL

CLR Star Bridgeの画面をClojureScript REPLから観察・操作するための準備・接続ガイド。
主な探索の一巡は[通知前後の実観察](OBSERVATION.md)。レシピを探し、通知の操作前後を取得して保存・比較し、前回の記録から再開する。

Razor／Datastarが管理する画面の一部にReactを配置して操作するアイランド実験も含む。
[共用 React オプション](../../../browser-repl/extensions/react/README.md) を直接参照する。
`app-projects/clj-react-hack` には依存しない。

Reactアイランドは同じ接続基盤を使う別の実験で、通知の観察にはReactの操作は不要。

## 準備・起動

初回は lab ルートで `.\browser-repl\extensions\react\bootstrap.ps1` を実行する。
.NET側は[親READMEの初回準備](../README.md#初回準備と起動)でSDK配置とlocked restoreまで済ませる。以下でCLR hostを起動し、HTTPは`Web/StartWithBrowser`を使う。
まず、このフォルダーで browser build を起動する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\clr-star-bridge\browser
.\start.ps1
```

コンパイル後、別の shell で親フォルダーの `start.ps1` を起動し、CLR REPL に接続する。
CLR 側 session `clr-star` の namespace `clr-star-bridge.recipes` で次を評価する。

```clojure
(in-ns 'clr-star-bridge.recipes)
(Web/StartWithBrowser 5091 (System.IO.Path/GetFullPath "browser/.local/public"))
```

既に HTTP を起動済みなら、先に `(Web/Stop)` を評価する。
`http://127.0.0.1:5091/` を開く。Kestrel が `.local/public/` を `/__browser-repl/` で配信する。
通常の `(Web/Start 5091)` では browser-repl／React の script は追加しない。

Calva の **Connect to a Running REPL Server in the Project** で shadow-cljs を選び、
project root をこの `browser` フォルダー、接続先を `127.0.0.1:29004`、build を `browser` にする。
設定済み session は JVM `clr-star-browser-clj`／ブラウザー `clr-star-browser-cljs`。shadow HTTP は `29660`。
未起動なら [Joyride](../../../docs/CALVA_CLR.md) の **CLR Star Bridge browser (React island)** からも起動できる。
この設定は shadow-cljs を起動するもので、CLR host／HTTP は別途起動する。手動 watch と重ねない。

## 2つの REPL で試す

Reactアイランドの操作とは別に、通知領域の実DOMを取得して保存・比較する[実観察の手順（A2）](OBSERVATION.md)もある。

ブラウザー側 session で [notebooks/recipes.cljs](notebooks/recipes.cljs) のフォームを評価する。

```clojure
(require '[browser-repl.core :as browser]
         '[clr-star-browser.core :as island])
(browser/status) ; URL と page-id を確認
(island/mount!)
;; 次の評価で state を読む・変更する。
@island/observation
((:set-count @island/observation) 9)
```

CLR 側 session で外枠を更新する。

```clojure
(refresh-island-shell! "from-clr-repl")
(show-island! false)
(show-island! true)
```

外枠の更新では counter の state を保持し、島を削除すると effect を解放する。
再挿入では新しい React root を作り、counter は 0 から始まる。
ブラウザー側の `(island/unmount!)` で表示だけを外せる。
反映・確認は各フォームを分けて行う。

## 所有範囲と終了

`views/islands.cshtml` の外枠は Razor／Datastar が所有する。
`#react-root` は `data-ignore-morph` と `data-ignore` で内側を React に任せる。
`host.mjs` の共用 watcher が島の追加・削除を追跡する。
この例には既存の React ツリーがないため standalone bundle を使う。

browser-repl 有効時は `openWhenHidden: true` とし、VS Code で作業中も SSE を保つ。
通常起動は Datastar の既定どおり非表示タブで接続を閉じる。
仕様は [Datastar の actions](https://data-star.dev/reference/actions#options) と
[attributes](https://data-star.dev/reference/attributes#data-ignore-morph) を参照。

CLR 側の `(ClrStarBridge.App/StopHost)` で HTTP／nREPL を終了し、
このフォルダーで `.\start.ps1 stop` を実行して shadow-cljs も終了する。
`.local/` は Git 対象外で、bootstrap と起動で再作成する。

2026-12-15、実ブラウザーと Calva 経由の評価で mount、外枠の SSE 更新後の DOM／state 維持、
島の削除後の effect 解放、再挿入時の state 初期化を確認した。
[notebooks/clr_star_browser/checks.cljs](notebooks/clr_star_browser/checks.cljs) に確認フォームを残している。
