# Reactカウンターの実DOMを保存・比較し、ファイルから再開する（A2）

2026-12-26、CLR Star BridgeのReactカウンターで[通知観察](OBSERVATION.md)と同じA2の経路を使った。操作順はマウントして値を9に設定、外枠更新、島の削除、島の再挿入。

## 観察結果

対象は `http://127.0.0.1:5096/`、page-id `b3f53774-74d8-4797-ba17-8a8d289bfe81`、shadow-cljsの `:browser` build、runtime ID `3`。初回マウントで `checks/check!` の `:mounted` が通り、表示0と比較用のDOM要素を確認した。各段階の時刻はブラウザーの取得時刻をJSTで示す。

| 取得時刻 | 操作と完成EDN | 実DOM | runtime診断 |
| --- | --- | --- | --- |
| 10:00:36.500 | 値を9に設定して基準を取得。[baseline.edn](observations/react-counter-20261226/baseline.edn) | 外枠 `Server shell ready`、表示 `9`、マウント時と同じ `#react-root` | effectが公開する値は9、bridgeのroot数は1 |
| 10:00:53.090 | `(refresh-island-shell! "from-clr-repl")`。[patched.edn](observations/react-counter-20261226/patched.edn) | 外枠 `from-clr-repl`、表示 `9`、同じ `#react-root` | effectが公開する値は9、root数は1 |
| 10:01:08.333 | `(show-island! false)`。[removed.edn](observations/react-counter-20261226/removed.edn) | 外枠は残り、`#react-root` と `#react-count` が消えた | `@island/observation` はnil、root数は0、`:mountedSlots {}`。既存フォームのeffect解放確認が通った |
| 10:01:30.514 | `(show-island! true)`。[reinserted.edn](observations/react-counter-20261226/reinserted.edn) | 外枠は同じ文言。別の `#react-root` が現れ、表示は `0` | effectが公開する値は0、root数は1、`:mountedSlots {:main 1}` |

全段階で `:status :observed`、bridgeの `:lastError` はnil。DOM要素の同一性は `checks/original-root` との比較で確認した。bridgeの `:generation` は全段階で1だった。React内部のrootオブジェクトの同一性、cleanupの実行回数、削除直後の過渡状態は未確認。

完成EDNの隣接3組はすべて `:changed`。基準→更新では外枠テキストだけが変わり、表示9と在否フラグが共通。更新→削除ではrootとカウンターの在否がtrueからfalseに変わり、表示値の項目が消えた。削除→再挿入では在否がtrueに戻り、表示値 `"0"` が加わった。後ろ2組で共通する値は外枠テキスト `from-clr-repl`。

## 再観察するフォーム

実行前に[ブラウザーREADME](README.md#準備起動)で接続と分離を確認する。外枠更新と島の在否を変えるフォームはCLR側のアプリ共有atomを書き換えてSSE配信するため、同じHTTPの別タブも影響を受ける。利用中のHTTPがある場合は専用のCLR・HTTPを用意する。

| 実行先 | 参照するフォーム |
| --- | --- |
| 対象ブラウザーのClojureScript | [recipes.cljs](notebooks/recipes.cljs) の `browser/status`、`island/mount!`、`((:set-count @island/observation) 9)`。マウント完了を確認してから値を変更する |
| アプリのClojureCLR | [recipes.clj](../notebooks/recipes.clj) の `refresh-island-shell!`、`show-island!`。上の表の順に一つずつ実行する |
| 同じブラウザーruntime | [checks.cljs](notebooks/clr_star_browser/checks.cljs) の `check!` を確認したpage-idで呼ぶ。マウント直後は `:mounted`、操作後は `:patched`、`:removed`、`:reinserted`。基準は表示とeffectの値が9になってから取得する |
| 同じブラウザーruntime | [共通の取得フォーム](../../../browser-repl/src/browser_repl/observation.cljs) の `capture-target` と `read-target`。各段階で `#island-shell` を捕捉し、`#server-message` の文言、`#react-root` と `#react-count` の在否、存在時のカウンターの文字列を読む |
| shadow-cljsのJVM | [export_observations.clj](notebooks/clr_star_browser/export_observations.clj) の `export!` にある `shadow/cljs-eval`、`pr-str`、`CREATE_NEW` の経路を使う。runtime IDを指定し、今回取得した4段階の値を順にベクター化して、ID・件数・各 `:observed` を確認してから新規EDNに書く |
| ClojureCLR | [observations.clj](../notebooks/observations.clj) の包み方と `store/save!`、`store/read-record`、`store/compare-records`、`store/resume` のフォームを参照する。本文と取得ID・UTC時刻を保ち、後続記録の `:links :previous` に直前のIDを入れる |

削除時にも残る `#island-shell` を対象キー `:clr-star/react-island-shell` で読む。二つの在否フラグをfalseとし、`:counter-text` は要素があるときだけ記録する。resolverが外枠を発見できなかった場合は `:waiting`、読取り失敗は理由付きの失敗として扱う。外枠の取得が成功し、子要素の不在を実測した場合は `:observed` になる。

## 通知観察から補った手順

- 通知前後の2件から4段階に増えた。通知専用の `export!` は変数名と2件に固定されるため、同じshadow JVM経路と新規作成指定で4件を渡す評価フォームを用意した。CLRでも通知専用の包み関数を参照し、共通の形式と保存APIで4件を1本の前後リンクにした。
- 通知では見出しと本文の比較で足りた。今回は削除も比較可能にするため対象を残る外枠に置き、在否の真偽を明示した。比較部品が扱う `:body :value` は実DOMの値とし、要素の同一性は `:dom-check`、effectとbridgeは `:runtime-diagnostics` に同じ取得IDで併記した。診断の遷移は読戻した値から別途確認した。
- 通知には全体を指す目次キーがある。今回は既存の共通キー `:browser/observation` を使い、各EDNの `:procedure` に操作・確認・取得・受渡し・保存のパスとフォームを補った。runtime ID・build・段階は本文の補足に記録した。目次による自動解決は共通取得フォームまでで、追加参照は記録から手で辿る。React用の取得から保存までを通しで実行するレシピは、必要になった時点で整備する。

## ファイルだけで再開する

完成EDNを上の表の順で `store/read-record` に渡す。比較前に、全件のURL・page-id・build・runtime IDが一致し、先頭の `:links :previous` が空で、後続の各記録が直前のIDを参照することを確かめる。同じ観察系列であることを確認してから、隣接組に `store/compare-records`、各記録に `store/resume` を呼ぶ。読戻した `:links :previous`、`:body`、`:procedure` から操作順、実DOMと診断、次のフォームの実行先を復元できる。JVM受渡し用 `browser-observations.edn` は再開に不要。別プロセスの起動は[通知観察の再開手順](OBSERVATION.md#新しいclrプロセスでファイルだけを読む)と同じ独立ビルドを使える。

観察用のChrome・CLR・shadow JVMを終了した後、専用出力から別CLR（PID 27464）を起動した。完成EDN4件だけを観察入力に使い、ID・取得時刻・ページ・runtime・操作順・実DOM・診断・3組の差分を照合した。既存の共通レシピの参照2件と、各EDNの追加参照のファイルが現在も存在することを確認し、終了コードは0だった。

取得時の版は `a9cb4f0374fc5c9f75791aca847f167417625572`。取得用コピーのshadow設定ではnREPLとHTTPのポートを変えたため、`:worktree :modified` とsnapshotラベルで記録した。操作・取得・保存フォームの現在の追跡ファイルは取得時のcommitから差分がないことをGitで確認した。再開APIが返す `:source-version-unverified` は、ローカル設定差分を含む観察時の環境との版照合をAPIが行わないことを示す。

## 使用した環境

開始時に見つかったCalva接続は別プロジェクトの `clj`（client 6）のみ。対象のCLR・HTTP・shadow-cljsの稼働は確認できなかった。SDK、NuGet、JDK、Node.js、shadowの既存クラスパスとMavenキャッシュを再利用した。取得用コピーで専用CLR（PID 16412、nREPL 55746、HTTP 5096）と専用shadow JVM（PID 6880、nREPL 29146、HTTP 29746）を起動し、Calvaへ接続を追加せず、両nREPLを直接使った。Chromeは専用プロファイルのヘッドレスページ。通常の配信元に接続できなかったため、同じCDNから取得したDatastar v1.0.3のバイト列を専用タブのそのリクエストに返した。SSE接続1件を確認した。

作業用コピー、JVM受渡しEDN、評価ログ、ビルド生成物は `.local/observations/react-counter-20261226/` に置いた。完成EDNは上記のGit管理対象ディレクトリにも同一バイト列を残した。

専用の待受とCLRのポートファイルが消えたことを確認した。既存のCalva接続はclient 6のままで、先に存在した観察EDN14件のSHA-256は変わらなかった。
