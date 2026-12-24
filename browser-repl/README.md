# 共用 browser REPL

shadow-cljs の標準的な browser build を使い、既存ページの DOM・JavaScript を ClojureScript と Calva から扱う。
開発者と AI が同じ REPL で画面の状態と既存処理を探索し、確認した操作をアプリ側のレシピに残すためのブラウザー側の道具立て。
アプリに依存しない接続基盤と薄い DOM ヘルパーをここに置く。適用先の名前・DOM・API は共用コードに持ち込まない。

登録済みのブラウザー操作レシピは、labルートの[recipes/catalog.edn](../recipes/catalog.edn)にホスト側のレシピと一緒に載せている。
探すときは[recipe_catalog.cljのcommentブロック](../notebooks/recipe_catalog.clj)をルートCLRのREPLで評価する。見つけたブラウザー操作を実行するときに、以下の手順でブラウザー側へ接続する。[目次の使い方](../docs/RECIPE_CATALOG.md)も参照。

```text
browser-repl/                         # 共用ツール・src/browser_repl/・単独確認ページ
  extensions/react/                   # 任意の React ブリッジと追加依存
app-projects/<app>/browser/            # アプリ固有の設定・組込み・ラッパー・レシピ
app-projects/clj-react-hack/           # ブラウザーだけの React 単独実験
```

アプリ側の `shadow-cljs.edn` が共用 `src/` を source-paths に加える。一方向のソース参照で、
共用側から適用先を import しない。主な探索対象の[CLR Star Bridge](../app-projects/clr-star-bridge/browser/README.md)で、[通知前後の実観察・保存・再開](../app-projects/clr-star-bridge/browser/OBSERVATION.md)を試す。Pleasanterの既存ページへの適用例は[専用ガイド](../app-projects/pleasanter-lab/browser/README.md)に残す。
任意の [React オプション](extensions/react/README.md) は、描画先の Slot と root 管理を提供する。
製品の Context・store・API の接続処理は、それぞれのアプリ側に置く。基本の browser-repl に React 依存は追加しない。
React の適用例は [Helix／UIx の単独実験](../app-projects/clj-react-hack/README.md) と
[CLR Star Bridge のアイランド](../app-projects/clr-star-bridge/browser/README.md)。前者はブラウザーだけの実験なので、アプリの直下を browser build の project root とする。

評価は Calva → JVM 上の shadow-cljs（nREPL）→ 読込み先ページ（WebSocket）と流れる。
生成 JS の配信は単独確認用サーバーか適用先アプリが担当し、ブラウザー内でフォームを実行する。
以下の PowerShell コマンドは lab ルート `C:\dev\wslc-clr-lab` で実行する。

## 初回準備

Windows x64・PowerShell 7 を使う。bootstrap が lab 共用の Temurin JDK 25 LTS と Node.js を準備する。
shadow-cljs は Java 21 以上を必要とするが、PC に Java を別途インストールする必要はない。
ClojureScript のコンパイラーと nREPL は **JVM** 上で動く。ClojureCLR のサーバー REPL とは別プロセス・別 session。

```powershell
cd C:\dev\wslc-clr-lab
.\browser-repl\scripts\bootstrap.ps1
```

Node.js 24.24.0 の公式 zip を SHA-256 検証して `browser-repl/.local/` へ展開し、
package-lock.json に対して `npm ci` する。shadow-cljs は 3.5.14、Calva 用 cider-nrepl は 0.58.0。
JDK は [java.json](../java.json) の版と SHA-256 で検証し、lab ルートの `.local/jdk/` に配置する。
システムへの Node.js インストールや PATH の恒久変更は行わない。
初回 watch 時には JVM 依存を取得する。Maven cache は標準のユーザープロファイル `.m2/` を使う。
watch・compile・stop は共用 JDK を選び、終了時に `JAVA_HOME`・`PATH` を復元する。
JDK が未配置なら `scripts/bootstrap-java.ps1` の実行を案内する。共用 JDK の更新方法は [共用JDKの管理](#共用-jdkの管理) を参照。

## アプリなしで試す

初回準備後、PowerShell で watch を起動する。この shell は起動したまま使う。

```powershell
.\browser-repl\scripts\repl.ps1
```

1. `Build completed` を待ち、ブラウザーで `http://127.0.0.1:29631/` を開く。
2. VS Code で `browser-repl/notebooks/connection.cljs` を開く。
3. **Calva: Connect to a Running REPL Server in the Project** で **shadow-cljs** を選び、下表の project root と `127.0.0.1:29001` に接続する。
4. build `browser` を選ぶ。設定済みの **ClojureScript browser (standalone)** を使った接続では、ブラウザー側 session は `browser-cljs`。
5. `(browser-repl.core/status)` を評価し、URL が単独確認ページであることと page-id を確認する。

標準の shadow-cljs 接続で session 名が表と異なる場合は、Calva の接続一覧から実際のブラウザー側 session を確認する。

サーバー未起動なら、[共通 Joyride ランチャー](../docs/CALVA_CLR.md) から
**ClojureScript browser (standalone)** を選ぶ起動経路も設定している。その場合は上記の手動 watch 起動を重ねない。
本ガイドで動作確認したのは、手動起動と Calva API 経由の接続（確認範囲は末尾）。

| 対象 | 単独確認の設定 |
| --- | --- |
| project root | `C:\dev\wslc-clr-lab\browser-repl` |
| nREPL | `127.0.0.1:29001` |
| shadow HTTP／WebSocket | `127.0.0.1:29630` |
| 確認ページ | `http://127.0.0.1:29631/` |
| Calva session | JVM `browser-clj` / ブラウザー `browser-cljs` |

サーバーの待受は loopback に限定する。接続番号は `.local/shadow-cache/nrepl.port` にも出る。
単独確認用の生成物は次のとおり。すべて Git 対象外で、編集元のソースと設定から再作成する。

| 生成先（このフォルダー基準） | 作成元・操作 |
| --- | --- |
| `.local/public/index.html` | `index.html` を起動ツールがコピー |
| `.local/public/js/` | `shadow-cljs.edn` に従って ClojureScript をコンパイル |
| `.local/shadow-cache/` | コンパイル cache・接続ポートなどを shadow-cljs が生成 |
| `.local/node-v24.24.0-win-x64/`・`node_modules/` | 共用 bootstrap |

## 既存アプリに適用する

アプリ配下の `browser/shadow-cljs.edn` に、共用 source-paths・アプリ固有の entry namespace・
生成物の出力先・配信 URL・重複しないポートを指定する。
`-ProjectRoot` で選ぶ適用先の設定が使われ、共用側の `shadow-cljs.edn` は自動継承されない。
Calva 用の `cider/cider-nrepl` も適用先の設定に記載する。起動ツールは次のように共有できる。

```powershell
.\browser-repl\scripts\repl.ps1 -ProjectRoot '<アプリの browser フォルダーの絶対パス>'
```

パスは対象の実在するフォルダーへ置き換える。既定の build 名は `browser`、別の名前を使う場合は `-Build` で指定する。
適用先が生成 JS をページに読み込ませると、そのページが runtime として接続する。
既存ページへ classic script を追加する用途として `:target :browser` を使う。適用先の Web 起動は、shadow-cljs 起動とは別に行う。

JS の読込みやアプリ固有の CSP・配信方式への対応は適用側の責任。共用基盤は設定を変更しない。
アプリ別の起動では、CLI が「project に shadow-cljs が未インストール」と表示するが、
このランチャーは共用側に固定した npm パッケージを明示的に実行している。アプリ側への重複インストールは不要。

## runtime と終了

runtime は、ここでは評価を実行するブラウザーページ。同じ build を開いた複数タブは別 runtime。
**Calva: Select Shadow CLJS Runtime** と `(browser-repl.core/status)` の URL・page-id で対象を確認してから操作する。
page-id はホットリロードでは保持され、ページ再読込み・遷移で変わる。サーバー側 HTML の再生成で DOM 操作は失われ得る。
残したい処理は REPL 履歴ではなくアプリのレシピへ保存する。

停止は watch の shell で Ctrl+C。別の shell からは次でも停止できる。

```powershell
.\browser-repl\scripts\repl.ps1 -Action stop
# 適用先の停止（パスは起動時と同じものへ置き換える）
.\browser-repl\scripts\repl.ps1 -Action stop -ProjectRoot '<アプリの browser フォルダーの絶対パス>'
```

Calva の接続解除やブラウザータブを閉じるだけでは JVM は停止しない。
Web アプリと DB の停止方法は、それぞれのアプリのガイドに従う。

## 対象を捕捉して読む

[observation.cljs](src/browser_repl/observation.cljs) に、ページ内の観察対象を捕捉し、有効性を確認してから読む共通機能を置く。React・特定アプリ・WSLcには依存しない。単独buildはこの名前空間の定義も読み込む。適用先では共用`src/`をsource-pathsへ加え、開発用entryやレシピからrequireする。

適用側は、現在の画面を解決する同期関数を渡す。準備済みなら`{:status :ready :key <画面を識別するデータ> :root <対象DOM要素>}`、準備中なら`:waiting`、未対応なら`:unsupported`を返す。`:reason`も付けられる。`:root`は現在のdocumentに接続している要素とし、フォーム等の別の参照の寿命も確認する場合は`:token`へその既存オブジェクトを渡す。アプリ固有のURL解釈・DOM・store・準備完了判定は適用側に置く。

次はページ全体を対象にした最小例。Calvaのブラウザー側sessionでフォームを一つずつ評価する。

```clojure
(in-ns 'cljs.user)
(require '[browser-repl.observation :as observation])
(def target
  (observation/capture-target
    (fn [] {:status :ready :key :document-body :root (.-body js/document)})))
(:status target)
(observation/target-status target)
(observation/read-target target
  (fn [{:keys [root]}]
    {:input-count (.-length (.querySelectorAll root "input"))}))
```

実際の画面探索では、`:root`を対象コンポーネントの境界に絞る。URLが変わらないタブ切替え等は`:key`、同じDOM内でのフォーム等の作り直しは`:token`で区別する。共通側が業務画面の意味や参照の寿命を自動推定するものではない。

| 入口 | 結果・役割 |
| --- | --- |
| `capture-target` | 解決関数を呼び、準備済みなら`:captured`のhandleを返す。未準備等ではその状態を返すので、捕捉結果を確認する |
| `target-status` | 捕捉したページID・URL・画面キー・DOM参照・tokenが現在も一致するか確認する。readerは呼ばない |
| `read-target` | 有効なhandleに対して同期readerを呼び、観察ID・取得時刻・ページ・対象概要・値を返す。readerにはその時点で解決したscopeを渡す |

`read-target`の成功は`:observed`。対象不一致は`:stale`、適用側の準備中・未対応は`:waiting`・`:unsupported`、例外等は`:error`になる。読取り前に不一致ならreaderを呼ばず、読取り後の再確認で変化していれば値を破棄する。`:phase`は`:before-read`／`:after-read`、`:reason`は`:url-changed`・`:scope-changed`・`:root-detached`等で理由を示す。切替先の自動選択やreaderの再実行はしない。`:stale`を見たら、現在の画面を確認して対象を明示的に捕捉し直す。

状態確認は呼出し時点の照合であり、画面遷移の常時監視や世代の自動追跡ではない。途中の変化を観察せず、同じURL・キー・参照へ戻った場合は検出できない。必要な世代情報は適用側のtokenで表す。解決関数とreaderは同期の読取り専用とし、Promiseを返すreaderは`:async-reader-unsupported`になる。

handleにはDOM・token・関数の参照があるので、そのruntime内だけで保持する。観察結果の共通メタデータはこれらの参照を含めない。readerが返す`:value`も、必要なデータだけに絞る。保存先・ファイルへの書込み・再読込みはまだ追加していない。

### 検査と最初の適用確認

[observation_checks.cljs](notebooks/browser_repl/observation_checks.cljs)は非表示の独立DOMを作り、通常読取り、対象のキー・参照・tokenの差替え、DOMの切離し、ページID・URLの不一致、読取り中の対象変化、準備中・未対応・例外を検査する。製品固有のselectorやAPIは使わず、検査後にDOMを回収する。ロードだけでは検査を実行しない。

```clojure
(in-ns 'cljs.user)
(require '[browser-repl.observation-checks :as observation-checks])
(observation-checks/check!)
```

2026-12-18、保存済みソースをWindowsブラウザーの既存共有runtimeで再評価し、5グループの検査が成功、残存fixtureは0件だった。単独buildも49ファイル・ClojureScript警告0件でコンパイルできた。既知のJava 25のUnsafe警告は出る。外部SPAの適用側readerでも共通機能を確認した。同じページ内の表示切替えで、捕捉済み対象は`:stale / :url-changed`となりreader呼出し0回、新しい対象を捕捉すると`:observed`になった。確認後は元の表示へ戻した。適用側のソースやサーバー設定は変更せず、labの保存済みソース本文をMCPで評価した一時的な接続確認である。常設の依存設定への組込みは未実施。

現在はトップページのdocument内の要素が対象。iframe内の要素は`:foreign-document`で未対応とする。別タブのruntime選択・接続切断の判定はCalva／MCP側で行う。ブラウザー内のこの関数だけで、接続が切れたことを返せるとは扱わない。

## 次の実験

この節はブラウザー固有の改善計画。探索全体の優先順位・依存関係・次の作業の正本は[全体計画](../docs/EXPLORATION_DATA_PLAN.md)とし、保存・検索・XTDBとの関係はそちらで判断する。

**画面を普通に操作しながら、Calva で探索を続け、観察結果をソース・サーバー・DBの調査へ結び付けられる状態**を目指す。
主な題材はCLR Star Bridge。このアプリ自身で通知の操作・観察・保存・再開を使い、その調査で必要になる共通機能を育てる。対象捕捉・有効性確認・共通形式に加え、通知前後の実観察の保存・比較・別CLRプロセスからの再開まで確認済み。
自動読込み・runtime選択補助・iframe対応・関連観察の自動探索などは残件で、以下はその改善方針を示す。現在の通知観察だけで、画面遷移・iframe・DBとの照合まで確認したとは扱わない。
Pleasanter の探索では、画面遷移後の定義の再読込みと、表示中のタブ・評価先 runtime の食い違いが操作を中断させた。
この既存調査で見つかった課題も保持し、CLR Star Bridgeと小さな確認用画面で必要な共通機能を試す。既存アプリやSPAでの追加検証は、機能上必要になったときに選ぶ。

### 目指す操作感

1. 最初に探索対象のブラウザータブを選ぶ。
2. 人がブラウザーでトップ・一覧・編集画面を普通に行き来する。
3. Calva のレシピで「現在の画面を読む」を評価すると、URL・ページID・対象iframe・画面の種類と、その画面で取得できる値が返る。
4. 必要な操作の前後を記録し、人と AI がソース・サーバー・DBの調査結果を同じ調査IDで関連付ける。
5. 確認した操作をレシピへ残し、保存した観察結果を読み直して比較する。

レシピの読込みを画面遷移のたびに手動でやり直す手間を減らす。
自動で読み込むのは定義・観察用コードとし、レシピのクリック・送信・保存フォームは個別に明示して評価する。

### 実装する場所と責務

| 場所 | 実装するもの |
| --- | --- |
| `browser-repl/src/browser_repl/` | ページ・対象の識別と有効性確認、観察結果の共通形式。タブ・runtime選択はCalva側、保存値の前後比較はA2の共通部品で行う。iframe対応は残件 |
| `browser-repl/` の確認ページ・レシピ・検査 | 同一オリジンのiframeを追加・切替え・再読込みできる小さな確認用画面と、共通部品の検査 |
| `app-projects/clr-star-bridge/browser/` | 主な題材のDOM・JavaScriptの読取りと、JVMへの本文受渡し。通知の取得は実装済み。自動読込みやほかの対象の読取りは必要に応じて追加する |
| `scripts/joyride/`・[Calva ガイド](../docs/CALVA_CLR.md) | 対象runtimeの選択・再接続に必要な補助と操作手順。既存Calva機能を確認してから補助の範囲を決める |
| labの `notebooks/observation_store.clj` とアプリの `notebooks/observations.clj` | 共通の保存・再読込み・比較・レシピ参照と、アプリ固有の記録作成・実行手順。この実演では出力を指定した `.local/observations/` へ保存する |

ブラウザー内のコードが任意のローカルファイルへ書き込む設計にはせず、保存はCalva側から呼べるホスト処理を使う。
アプリ固有の前面iframe取得・読込み完了判定は適用先のアダプターとする。共用側は対象の `window` / `document` を受け取って観察する。
同一オリジンのiframeを最初の範囲とし、別オリジンで参照できない場合は未対応であることを返す。
特定の非公開システムの名称・DOM・API・コードを共用実装や公開ガイドへ持ち込まない。

### 今後の実装・検証の段階

| 段階 | 実装・検証 | その段階で確かめること |
| --- | --- | --- |
| 1 | CLR Star Bridgeの通知観察を基準に、手動読込みと受渡しの手数を減らす | 既存の保存・比較・再開を保ちながら、減らせる操作を確認する |
| 2 | 2タブ・再読込み・遷移後のruntime選択と接続状態を試す | ページの世代とshadow runtimeを区別し、暗黙に別タブを操作しない |
| 3 | 小さなiframe確認画面と共通読取りを作る | 同一オリジンのiframe切替え・再読込み後に古いDOM参照を使わない |
| 4 | CLR Star Bridgeの調査で必要な対象の判定・読取りを増やす | 通知以外でも、接続待ち・対象不明・未対応を区別する。未実装の画面構成を前提にしない |
| 5 | 必要に応じて遷移をまたぐ観察とソース参照の関連付けを拡張する | 保存済み記録と現在の参照先を区別し、一つの調査として辿れる |
| 6 | 人の操作とAIからの評価、切断からの復帰を一巡する | 操作を自動再実行せず再開でき、ほかの適用先にも使える共通部分を確認する |

runtimeの自動追従は実現方法を先に検証する。自動化できない部分があれば、明示的な対象選択を一操作で行う経路を先に用意し、制約を記録する。
接続が切れた場合は状態を返す。別タブへの暗黙の切替えや、直前に評価した操作の自動再実行はしない。

### 観察結果の最小形式

現在の保存形式と必須項目は[A2の契約](../docs/OBSERVATION_RECORDS.md)に従う。観察ID・取得時刻・前の観察ID・ページ・対象・取得元・値を保持する。調査ID・操作ID・対象タブ・iframeの明示的な関連付けは拡張時に検討する項目で、すべてを実装済みの必須項目とはしない。
ソースを参照する際はリポジトリの版・パス・シンボルを、DB側を参照する際は対象環境・オブジェクト名を付けられる形にする。
実際に観測した事実、人やAIの仮説、後から確認した関連を区別し、ブラウザーの操作IDだけでDB更新の因果関係を断定しない。

まず一つの操作前後について、画面の観察と、既存CLRレシピの読取り結果またはソース上の位置を関連付けて保存・再読込みする。
保存・再読込みはEDNから試し、XTDBは必要な横断検索・分析で使う。保存形式と保存先の実装を分け、通常の保存・検索・再開は特定DBの起動を前提にしない。
段階的な実装順とエンジン／正本データ／検索用データの扱いは[探索データの計画](../docs/EXPLORATION_DATA_PLAN.md)を参照する。WindowsのClojureCLRで目次の検索と、観察記録の保存・比較・再開を実装した。
[CLR Star Bridgeの通知前後](../app-projects/clr-star-bridge/browser/OBSERVATION.md)では、実DOMから明示して取得した見出し・通知文をブラウザー→JVM→CLRで受け渡し、EDNへ保存して別CLRプロセスから比較・再開できることを確認した。
ほかの実観察への適用、対応する値域全体のランタイム間往復検査、受渡しの操作負担の改善と、XTDB用の起動・投入経路は後続の範囲とする。
記録は必要な項目を明示して取得する。再利用・検索・再開に必要な事実・判断・根拠は既存のMD・EDN・レシピ等に取り出し、探索記録を所有するリポジトリのGitで管理する。共有レシピには項目定義と架空の例を残す。実演の `.local/observations/` はGit対象外の出力先。cloneで引き継ぐ記録と、必要に応じて復元するローカル記録の扱いは[観察記録の引継ぎ手順](../docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)を参照。

### 完了の目安

CLR Star Bridgeの通知で使えている検索・操作・観察・保存・比較・再開を基準とする。追加する対象でも同じ流れを使え、読込みの自動化後は対象画面で手動の`require`を繰り返さずに済むこと。
2タブを開いた場合も対象が明確で、接続が切れた場合には切断・待機状態が分かること。
iframeの切替え・再読込みを共用の確認画面で扱え、一つの操作の前後と関連する調査結果を保存・再読込み・比較できること。
必要な手順と確認用フォームを保存し、人と AI の両方から再現できること。自動追従の制約がある場合は対象選択手順を明記する。

その後の候補は、クリック・通信のハンドラー、C#の呼出し関係、プロシージャ・テーブルの依存、実行時のDB観測を接続すること。
.NET Framework側へのREPL組込みや、サーバーからSQL Serverまでの自動追跡は別途互換性・観測方法を検証する。

## 確認範囲

2026-12-15、単独ページの配信と Calva API 経由の接続・DOM 参照を確認した。
Pleasanter 用 browser session との併存も確認した。両方の build は警告なしでコンパイルできた。
同日、PC の Java に代わって lab 共用の Temurin 25.0.5.1+2 を使う構成へ変更し、
JVM Clojure から `java.home`・実行版・`JAVA_HOME` の一致と、両 build のコンパイルを確認した。
React オプションの描画・Provider 共有と、Datastar とのアイランド連携も確認した。内容と制約は各適用例のガイドを参照。
Joyride の選択画面からの一連の Jack-in 操作は未検証。Java 25 では Closure Compiler 由来の Unsafe 警告が出るが、コンパイルと評価は成功している。

標準機能の詳細は [shadow-cljs User's Guide](https://shadow-cljs.github.io/docs/UsersGuide.html)、
共通ランチャーは [Calva ガイド](../docs/CALVA_CLR.md) を参照。

## 共用 JDKの管理

以下のパス・コマンドの基準はlabルート `C:\dev\wslc-clr-lab`。
JVM Clojure と shadow-cljs 用に、Temurin JDK 25 LTS をlabルートの `.local/jdk/temurin-<version>/` へ ZIP 配置する。
配布版・取得先・SHA-256 は [java.json](../java.json) に固定する。PC 側の Java のインストールは不要。

```powershell
.\scripts\bootstrap-java.ps1
.\java.ps1 -version
```

[java.ps1](../java.ps1) は指定 JDK の呼出し口。起動中だけ `JAVA_HOME` と `PATH` を設定し、終了・例外時には元へ戻す。
別の起動スクリプトから JVM ツールを使う場合は、[共通処理](../scripts/java-runtime.ps1) の `Invoke-WithLabJava` を使う。
shadow-cljs の起動もこの共通処理を使う。指定 JDK が未配置なら準備を案内し、PC 側の Java には切り替えない。

更新前に稼働中の JVM ツールを停止する。公式配布元の版・URL・ハッシュを確認して `java.json` を更新し、bootstrap と検査を再実行する。
新旧 JDK は別フォルダーに保持し、設定で切り替える。配置済み JDK は上書きしない。

検査はlabルートで `.\checks\java-runtime.ps1` を実行する。Javaソースの実行、指定JDKの選択、環境変数の復元、未配置時の拒否を検査する。

2026-12-15、ZIP配置・Javaソースの実行・環境変数の復元、shadow-cljsのJVMからの配置先・実行版の読取り、共用・Pleasanter両buildのコンパイルを確認した。
