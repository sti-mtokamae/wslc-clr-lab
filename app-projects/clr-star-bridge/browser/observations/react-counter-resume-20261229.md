# CLR Star BridgeのReactカウンターを記録から再開する

2026-12-29に検索前に選んだ問いは「Reactカウンターは外枠更新と島の再挿入でどう変わり、次に同じ状態を確かめるならどのフォームをどこで評価するか」。

## 目次から根拠まで

[全体計画](../../../../docs/EXPLORATION_DATA_PLAN.md)、[目次ガイド](../../../../docs/RECIPE_CATALOG.md#最初に開くレシピ)、[観察記録の保存方針](../../../../docs/OBSERVATION_RECORDS.md#正本と保存先)を入口とした。既存のアプリ専用ClojureCLRで `read-lab-catalog` が成功したことを確認し、固定目次を検索した。

- 説明の部分一致 `React` は0件。アプリのタグ `:clr-star` は通知関連4件で、`:clr-star/notice-observation` の参照先は[通知観察](../OBSERVATION.md)。この通知レシピの実行先は複数REPL。
- 説明の部分一致 `観察対象` で `:browser/observation` が1件。参照先は[共用の取得フォーム](../../../../browser-repl/src/browser_repl/observation.cljs)と[検査例](../../../../browser-repl/notebooks/browser_repl/observation_checks.cljs)。実行先はブラウザーのClojureScript。検査例は検査用DOMを作るため、今回は実行していない。
- 目次にReact固有の手順と完成EDNへの直接参照がなかったため、[アプリのブラウザーREADME](../README.md#準備起動)の「2つの REPL で試す」から[Reactカウンターの観察MD](../REACT_COUNTER_OBSERVATION.md)へ進み、結果表から完成EDN4件を開いた。各EDNの `:recipe` は共用の `:browser/observation` を指し、React固有のフォームは `:procedure` にある。

## 記録で確認したこと

| 段階 | 保存済みの実DOMと診断 |
| --- | --- |
| [基準](react-counter-20261226/baseline.edn) | 外枠は `Server shell ready`。表示・effectは9で、bridgeのroot数は1 |
| [外枠更新](react-counter-20261226/patched.edn) | 外枠だけが `from-clr-repl` に変化。同じDOMの `#react-root` を保ち、表示・effectは9、root数は1 |
| [島の削除](react-counter-20261226/removed.edn) | 外枠は残り、rootとカウンターは不在。表示値の項目はなく、effectはnil、root数は0 |
| [再挿入](react-counter-20261226/reinserted.edn) | 外枠は変わらず、別のDOMの `#react-root` が現れた。表示・effectは0、root数は1 |

全件が `:observed` で、ページとbuild・runtimeの記録が一致した。取得時刻は昇順で、先頭の前後リンクは空、後続は直前の記録を参照する。隣接3組にDOM値の変化があり、外枠更新で変わった項目は外枠文言だけだった。

取得時のソースは `a9cb4f0374fc5c9f75791aca847f167417625572`。EDNの `:worktree :modified` について、観察MDは取得用コピーのshadow設定でポートを変更したと記録している。取得時のcommitと現在の版をGitで比較したところ、ブラウザーの操作・検査フォームと共用の取得・保存フォームに差分はなく、CLRの `recipes.clj` の差分は保存済み結果の閲覧機能の追加だった。

問いは保存済みの値と手順で回答できた。現行ブラウザーでの再現、React内部のrootの同一性、cleanupの実行回数、削除直後の過渡状態は未確認。追加観察・接続・EDN保存は行っていない。

## 別チャットでの再開確認

同じVS Codeウィンドウの新規Codexチャットに、冒頭の問いとこのMarkdownのパスだけを渡した。新規チャットの報告では、記録から辿れる完成EDN4件、観察ガイド、フォームのソースを読み、外枠更新で表示とeffectの値が9に保たれ、島の再挿入で0に戻ったことを根拠付きで整理できた。確認済みの範囲と未確認事項に加え、次に評価するフォーム、実行先、実行前の条件も特定できた。

保存済み結果の読み返しでは、ファイルを直接読む手順と、対象cloneのアプリ用ClojureCLRで `clr-star-bridge.recipes` の `(saved-counter/read-review)` を評価する場合の前提を確認した。現行環境で再現する場合については、専用CLR・HTTPの分離と評価先の照合、アプリCLRでの操作、同じブラウザーCLJS runtimeでの段階別検査とDOM取得の順を整理した。

元の会話やREPL変数を使わず、再接続・REPL評価・再観察を行わずに、次の作業を具体化できた。参照先の読取りは記録に沿って行い、参照切れを補うためのファイル検索や利用者への追加確認は報告されていない。

## 次に参照するフォームと実行前の条件

- **記録だけで再開する。** [ファイルだけで再開する手順](../REACT_COUNTER_OBSERVATION.md#ファイルだけで再開する)に沿って4件を読む。CLRでまとめて見返す場合は、対象cloneの `clr-star-bridge.recipes` がロード済みで4件のEDNが読めることを確認し、同名前空間で `(saved-counter/read-review)` を参照する。HTTPやブラウザーREPLは不要。実装と共用の読取り・比較手順も参照できる。 [saved_counter.clj](../../notebooks/saved_counter.clj) · [観察記録の読取り・比較フォーム](../../notebooks/observations.clj)
- **現行環境での再現が必要になった場合。** [ブラウザーの準備・起動](../README.md#準備起動)と[Calvaの明示接続手順](../../../../docs/CALVA_CLR.md#接続先を明示して呼び出す)に従う。CLRのProject Root・PID・作業ディレクトリと、ブラウザーCLJSの `:browser` build・現在のruntime・専用タブのURLとpage-idを事前に照合する。EDNに記録された接続先やruntime IDは当時の値。外枠更新と島の在否変更は共有atomとSSEを通じて同じHTTPの別タブにも届くので、操作は分離した専用CLR・HTTPで行う。
- 照合後はブラウザーCLJSの `browser/status`、`island/mount!`、マウント確認の `check!` の `:mounted`、`((:set-count @island/observation) 9)` の順で基準を作る。アプリCLRの `clr-star-bridge.recipes` で `(refresh-island-shell! "from-clr-repl")`、`(show-island! false)`、`(show-island! true)` を1段階ずつ評価する。各段階で同じブラウザーruntimeの `clr-star-browser.checks/check!` に確認したpage-idと段階を渡し、共用の `capture-target`・`read-target` で残る `#island-shell` を読む。 [ブラウザーのフォーム](../notebooks/recipes.cljs) · [CLRのフォーム](../../notebooks/recipes.clj) · [段階別の検査フォーム](../notebooks/clr_star_browser/checks.cljs) · [再観察の手順](../REACT_COUNTER_OBSERVATION.md#再観察するフォーム)
