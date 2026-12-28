# CLR Star Bridge のブラウザーREPL

CLR Star Bridgeの画面をClojureScript REPLから観察・操作するための準備・接続ガイド。
主な探索の一巡は[通知前後の実観察](OBSERVATION.md)。レシピを探し、通知の操作前後を取得して保存・比較し、前回の記録から再開する。

Razor／Datastarが管理する画面の一部にReactを配置して操作するアイランド実験も含む。
[共用 React オプション](../../../browser-repl/extensions/react/README.md) を直接参照する。
`app-projects/clj-react-hack` には依存しない。

Reactアイランドは同じ接続基盤を使う別の実験で、通知の観察にはReactの操作は不要。

## 準備・起動

最初に、利用中のCLR host・HTTP・shadow-cljs・Calva接続を確認し、今回起動するものと再利用するものを控える。稼働中のhostに`start.ps1`を重ねない。shadow-cljsが動いていれば、そのbuildと接続を再利用できる。
`.nrepl-port`や`.local/shadow-cache/server.pid`が残っていても起動中とは限らない。shadow-cljsは起動ログのnREPL待受と`Build completed`、Calvaの接続一覧でJVM・`:browser` build・runtimeまで確認する。ポートへ接続できない場合は、記録されたPIDが生存しているか確認してから起動する。生存する既存プロセスを、確認せず停止・再起動しない。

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

今回起動したHTTPのモードを切り替える場合だけ、先に`(Web/Stop)`を評価する。既存の利用中HTTPを止める手順にはしない。
既存hostを保ったまま別の通知を試す場合は、別のclone／worktreeでCLR hostを分離し、親の`start.ps1 -Port <空きnREPLポート>`と`Web/StartWithBrowser`の空きHTTPポートを指定する。同じ作業ディレクトリのhostはロックを共有するため、HTTPポートを変えるだけでは別hostを起動できない。
別checkoutの準備・Calvaのproject rootもその配置先に合わせる。shadow-cljsを再利用する場合、`Web/StartWithBrowser`の第2引数は、そのbuildが生成した`browser/.local/public`の**絶対パス**を指定する。

`Web/StartWithBrowser`が返したURL（標準は`http://127.0.0.1:5091/`）を新しい検証用タブで開く。HTTPポートを変更した場合は、[通知観察ガイド](OBSERVATION.md)のURLも読み替える。Kestrel が指定したpublicディレクトリを `/__browser-repl/` で配信する。
通常の `(Web/Start 5091)` では browser-repl／React の script は追加しない。

Calva の **Connect to a Running REPL Server in the Project** で shadow-cljs を選び、
project root をこの `browser` フォルダー、接続先を `127.0.0.1:29004`、build を `browser` にする。
設定済み session は JVM `clr-star-browser-clj`／ブラウザー `clr-star-browser-cljs`。shadow HTTP は `29660`。
JVM側だけで止まっている場合は[Calvaの手動接続](../../../docs/CALVA_CLR.md#手動起動と接続)から`:browser` buildを選ぶ。対象タブを開いた後にruntimeが現れたら、[通知観察ガイドのnamespace・require・状態確認フォーム](OBSERVATION.md#ブラウザーの状態確認)へ進む。そのruntimeでURL・page-idを確認できれば準備完了。タブを開く前のruntime 0件と、JVMへの接続失敗を区別する。

shadow-cljs が稼働済みなら、対象 clone のファイルを開き、**Joyride: Run User Script → repository_repl.cljs → Connect to running CLR Star Bridge frontend** でも接続できる。入口は `:browser` を指定する。評価時は対象タブに対応する runtime を指定する。入口が停止した場合は、表示された理由と[準備・起動](#準備起動)の待受・ポートファイルを確認する。
未起動なら [Joyride](../../../docs/CALVA_CLR.md) の **CLR Star Bridge browser (React island)** からも起動できる。
この設定は shadow-cljs を起動するもので、CLR host／HTTP は別途起動する。手動 watch と重ねない。

## 2つの REPL で試す

Reactアイランドの操作とは別に、通知領域の実DOMを取得して保存・比較する[実観察の手順（A2）](OBSERVATION.md)もある。
ReactカウンターでA2を一巡した結果と再開手順は[Reactカウンターの実観察](REACT_COUNTER_OBSERVATION.md)を参照。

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

## 保存済みカウンター観察を画面で見返す

[Reactカウンターの実観察](REACT_COUNTER_OBSERVATION.md#ファイルだけで再開する)で保存した完成EDN4件を、読み取りページ `/observations/react-counter` で見返せる。確認には既存のHTTPとは別のCLR hostと空きポートを使う。今回の検証では専用hostにnREPLで接続し、次のフォームを個別に評価した。

```clojure
(in-ns 'clr-star-bridge.recipes)
(saved-counter/read-review)
(Web/Start 5098)
```

`read-review` は固定の4ファイルを `store/read-record` で読み、順序、ページとruntime、取得時刻、前後リンクを照合する。各段階の実DOMの値を `:body :value` から取り出し、隣接3組を `store/compare-records` で比較する。実装は[saved_counter.clj](../notebooks/saved_counter.clj)。

`http://127.0.0.1:5098/observations/react-counter` を開くと、GET処理が同じ読取りと比較を行う。`page-model` は表示項目だけを[Razorテンプレート](../views/saved-counter-page.cshtml)に渡す。ページには実DOMの観察値を表示し、runtime診断は[観察記録](REACT_COUNTER_OBSERVATION.md#観察結果)から辿れる。通常の `Web/Start` を使い、shadow-cljsやブラウザーREPLは起動しない。

2026-12-26、専用Chromeで開いて、4段階と隣接3組の表示をCLR REPLの出力と照合した。外枠更新では表示 `"9"` が共通で、削除では「要素なし」、再挿入では `"0"` と表示された。検査出力はGit対象外の `.local/saved-counter-view-20261226/` に置いた。確認後、専用タブを閉じ、専用CLRで `(App/StopHost)` を評価してHTTPとnREPLを終了した。

`5098` は実験時のHTTPポート。次回は実際のHTTP URLと、接続に使うnREPLの待受先をそれぞれ確認する。HTTPが稼働中なら `Web/Start` の再評価は不要。名前空間の切替は選択済みのREPL内で行う操作で、REPL接続先の選択とは別に行う。

### Calvaで手動評価する場合

1. ステータスバーの **REPL Sessions** で、起動済みの専用CLRのnREPL待受先と接続一覧のホスト・ポートを照合する。ソースを開くと自動ルーティングが共有CLRを選ぶことがあるため、評価前に専用CLRの接続を明示して選ぶ。
2. **REPL Window** のセッション表示を確認し、`(clr-star-bridge.saved-counter/read-review)` を評価する。今回の結果は式の直下に出る。**Calva Output** に残っている以前のメッセージとは区別して読む。
3. 履歴を見返すときは、REPL Windowや `.calva/repl.calva-repl` で式・結果とセッション表示を対にして確認する。履歴ファイルが別リポジトリ配下にある場合も、評価先はセッション表示と待受先の対応で判断する。

### MCPから評価する場合

1. 使用するツールの接続一覧から専用CLRを特定し、評価時にセッションと名前空間を仕様に沿って明示する。セッション表示名やProject Rootで判別しにくければ、`{:pid System.Environment/ProcessId :cwd System.Environment/CurrentDirectory}` のような読み取り式で、専用CLRのプロセスと作業ディレクトリに照合する。
2. `read-review` の結果はMCPの応答で確認し、報告には選んだ接続先も添える。MCP経由の確認は応答で行えるため、REPL Windowのプロンプト表示は確認手順に含めない。

## 所有範囲と終了

`views/islands.cshtml` の外枠は Razor／Datastar が所有する。
`#react-root` は `data-ignore-morph` と `data-ignore` で内側を React に任せる。
`host.mjs` の共用 watcher が島の追加・削除を追跡する。
この例には既存の React ツリーがないため standalone bundle を使う。

browser-repl 有効時は `openWhenHidden: true` とし、VS Code で作業中も SSE を保つ。
通常起動は Datastar の既定どおり非表示タブで接続を閉じる。
仕様は [Datastar の actions](https://data-star.dev/reference/actions#options) と
[attributes](https://data-star.dev/reference/attributes#data-ignore-morph) を参照。

今回開いた検証用タブを閉じ、今回起動したCLR hostだけを`(ClrStarBridge.App/StopHost)`で終了する。HTTPとnREPLが終了し、専用の`.nrepl-port`が削除されることを確認する。
shadow-cljsも**今回起動した場合だけ**、このフォルダーで`.\start.ps1 stop`を実行する。再利用した既存のshadow-cljsや共有CLRには終了フォームを送らない。控えたPIDと待受がなくなり、既存アプリが引き続き応答することを確かめる。
`.local/` は Git 対象外で、bootstrap と起動で再作成する。

2026-12-15、実ブラウザーと Calva 経由の評価で mount、外枠の SSE 更新後の DOM／state 維持、
島の削除後の effect 解放、再挿入時の state 初期化を確認した。
[notebooks/clr_star_browser/checks.cljs](notebooks/clr_star_browser/checks.cljs) に確認フォームを残している。
