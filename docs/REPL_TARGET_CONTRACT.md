# 観察用REPLの対象・接続規約（案）

人・Codex・Copilotは、対象を選び、稼働を確認し、同じVS CodeウィンドウのJoyride入口からCalva接続を取得する。観察用REPLの準備と稼働確認は、そのREPLを所有するリポジトリが担う。この案が揃えるのは対象の識別、確認結果の受け渡し、接続操作の意味。ClojureCLR・JVM・shadow-cljsなどの実装、依存関係、起動方法は所有側で決める。自動起動・停止はこの案の範囲外。

## 対象一覧

実際に選んだcloneのGitルートから、所有側の案内と接続定義を読む。候補を一意に指す組は「選んだclone・リポジトリ内の対象ID」。各候補は、対象ID、表示名、観察の用途、バックエンド／フロントエンドなどの役割、clone相対のProject Root、Calva接続定義への参照、準備手順と稼働確認手順への参照を示す。接続定義の参照では、ファイル内のどの定義を使うかも指定する。

開いているソースや設定ファイルはcloneと候補を絞る手がかりになる。人はメニューなどで対象を選び、Codex・Copilotは選んだcloneと対象IDを明示する。候補が複数あれば選択を確認する。作業場全体とCalvaのProject Rootは別に扱い、固定の作業場やcloneの位置、現在表示中のREPLを前提にしない。

### 見つけ方の最小案

選んだcloneのREADMEから、既存のCalva定義・準備手順・待受確認に辿る。機械可読な一覧の試行として、cloneルートの [`.vscode/repl-targets.edn`](../.vscode/repl-targets.edn) にCLR Star Bridgeのバックエンドとフロントエンドを1件ずつ登録した。接続定義や起動手順の正本は既存ファイルに置き、一覧には複製しない。共通形式としての採用や他の対象への展開は今後の範囲。

例えば、ある観察用アプリのREADMEから次の1件が案内されているとする。パスと名前は架空の例。

| 項目 | 値 |
| --- | --- |
| 対象ID・表示名 | `app-backend` ／ アプリのバックエンド |
| 役割・用途 | バックエンド ／ アプリの共有状態を観察 |
| Project Root | 選んだcloneからの相対パス `app/repl` |
| 接続定義 | `.vscode/settings.json` の `calva.replConnectSequences` にある `App backend (running nREPL)` |
| 準備・稼働確認 | `app/README.md` の準備節と待受確認節。待受確認節が既存の確認コマンドと照合項目を案内する |

呼び出し側は、選んだcloneからProject Rootを絶対パスに解決し、指名した定義1件を読む。所有側の手順で実際に確認したホスト・ポートを受け取り、同じ対象のProject Rootと組にしてJoyrideへ渡す。

## 稼働確認

所有側の確認手順を指定対象に対して用いる。結果は対象IDと、次のいずれかの状態および根拠を含む。手順を人が行う場合も、この区別で呼び出し側に伝える。

| 状態 | 判断と扱い |
| --- | --- |
| 接続可能 | 対象の実行環境と、Calvaを使う側から到達する実際のnREPL待受を一意に対応付けられた。確認済みの絶対Project Root、ホスト、整数ポート、確認時刻と根拠を渡す。根拠には確認手段、待受の所有者、対象との対応を含める。 |
| 停止中 | 観測できる範囲が揃い、対象のREPLが稼働していないことを所有側の手順で確認した。所有側の準備手順を参照する。 |
| 照合できない | 候補が複数、設定と実態が不一致、照会の拒否や失敗、観測範囲が不足などで対象を特定できない。理由と確認できた範囲を返し、対象や権限の確認まで接続を保留する。 |

ポートファイル、設定値、ログの起動時表示は候補を得る手がかり。現在の待受と所有者を別に確認し、対象のプロセス・実行環境と照合する。ポートファイルがない、一覧照会が拒否された、Calva一覧に接続がない、という事実だけでは停止中と判断できない。転送がある構成では、実行環境内のnREPL待受と、Calva側の公開アドレス・転送経路を照合する。引き渡す接続先はCalva側で使う値。実行環境やホスト側の候補を取り違えた場合は、別の候補へ自動で切り替えない。

## Joyrideへの受け渡し

`repository-repl/connect-to-running!` は、同じVS Codeウィンドウで照合済みの稼働先に対してCalva接続を取得する。所有側で接続可能と判断した後、次の4項目を渡す。対象の識別情報と待受確認の根拠は呼び出し側で保持する。現行関数はそれらの全体を引数に取らず、対象一覧の探索や待受の証明も行わない。[明示呼び出しの手順](CALVA_CLR.md#接続先を明示して呼び出す) · [Joyrideの実装](../scripts/joyride/repository_repl.cljs)

| 引数 | 渡す値 |
| --- | --- |
| `:project-root` | 選んだcloneの相対位置から利用時に解決した、実在する絶対Project Root |
| `:connect-sequence` | 所有側が案内する既存のCalva定義1件をキーワードキーのmapにしたもの。名前、project type、必要なCLJS設定やセッション名を含む。定義中の `projectRootPath` は呼び出し時のProject Rootで置き換わる。 |
| `:host` ／ `:port` | 所有側が利用時に照合したCalva側のホストと整数ポート。定義中の既定値で補完しない。 |

関数はCalva一覧でProject Rootと接続先を照合し、一意に一致する既存接続を再利用する。競合や照合失敗がなければ、既存接続がない場合に稼働済みのnREPLへ新規にCalvaを接続する。対象を特定できない場合は理由を返し、接続を置き換えない。戻り値のPromiseには、`:action`（`"reused"`／`"connected"`）、実際のCalva接続ID `:clientKey`、セッションキー `:replSessionKeys`、解決済みの `:project-root`・`:host`・`:port`、Calva一覧の接続情報 `:connection` が入る。呼び出し側は同じウィンドウの最新のCalva一覧でこれらを照合し、評価では対象セッションと名前空間を明示する。

ブラウザーではnREPLへのCalva接続とCLJS buildを先に照合する。現行関数はshadow-cljsの既定buildが定義にある場合、その接続IDに属するCLJSセッションを確認する。評価時は別途、最新のruntime一覧から対象を選び、ページのURLとタブ固有の識別情報を照合する。runtimeが0件、古い、または対象タブが曖昧なら、ブラウザー評価を保留する。Calvaの接続成功やbuildの一致だけではページまで照合できたことにならない。

## CLR Star Bridgeへの当てはめ

| 対象 | 一覧・定義・準備 | 稼働確認と受け渡し |
| --- | --- | --- |
| バックエンド（CLR） | 選んだcloneの `.vscode/settings.json` とJoyrideメニューのバックエンド項目。Project Rootはアプリのディレクトリ。接続専用の項目では既存定義をGeneric・CLJSなしにして使う。 [.NET側の準備手順](../app-projects/clr-star-bridge/README.md#初回準備と起動) | アプリの `.nrepl-port` とWindowsのIPv4 loopback待受を照合し、PID・labの.NET実行ファイル・アプリのhost lockを確認する。接続後はCalva一覧とCLR自身のPID・作業ディレクトリを照合する。 |
| フロントエンド（shadow-cljs） | 同じ設定ファイルとJoyrideメニューのフロントエンド項目。Project Rootはアプリの `browser`、CLJS buildは `:browser`。 [ブラウザー側の準備手順](../app-projects/clr-star-bridge/browser/README.md#準備起動) | shadow-cljsのポートファイル・PIDファイルをWindowsのIPv4 loopback待受と照合し、labのJava実行ファイルも確認する。Calvaの接続・buildを照合した後、評価側がruntimeを選び、対象タブのURL・page-idを確認する。 |

現行メニューは開いたファイルからcloneを求め、接続専用項目では専用スクリプトにProject Rootと前後端の区別を渡す。従来の呼び出しでは成功時にホスト・ポート・PIDを返し、失敗時は理由付きで停止する。接続専用項目は前後端の照合に使え、起動用のJack-inは別の既存操作。前後端とも、同じスクリプトの `-ReportStatus` で3状態と根拠を取得できる。[Calvaガイド](CALVA_CLR.md#joyride-から稼働済みの-clr-star-bridge-に接続する) · [待受確認スクリプト](../scripts/joyride/inspect-clr-star-listener.ps1)

### cloneと対象IDを明示する試行

選んだcloneのルートで、BabashkaとPowerShell 7を使う。別の作業ディレクトリから呼び出す場合は、スクリプトとcloneのパスの両方を明示する。

```powershell
bb scripts/joyride/repl_targets.clj (Get-Location).Path clr-star-backend
bb scripts/joyride/repl_targets.clj (Get-Location).Path clr-star-frontend
```

この[読取り専用の入口](../scripts/joyride/repl_targets.clj)は、対象IDに対応する既存のCalva定義を選び、実在する絶対Project Rootに解決する。clone・対象・定義・パスを一意に解決できない場合は理由付きで終了する。稼働確認まで進んだ場合はEDNで `:target-id`、`:state`、`:checked-at`、`:reason`、`:evidence` を返す。

- `:ready`（接続可能）は実待受と所有者を照合できた状態。結果の `:connect-args` が既存の `repository-repl/connect-to-running!` に渡す4項目。
- `:stopped`（停止中）は、バックエンドでは既存のホストロックが非保持でポートファイルも存在しない状態。フロントでは、ポート・PIDファイルを読めたうえで、記録された待受とPID、および候補となるWindows上のJavaプロセスが存在しないことを繰り返し確認した状態。準備手順を `:prepare` で返す。
- `:unknown`（照合できない）は根拠が不足または矛盾する状態。ロックやポートファイルの欠落だけでは停止中と判定しない。

`:stopped` と `:unknown` には `:connect-args` がない。この入口自体はCalvaに接続しない。

フロントでは既存のshadow-cljs定義の既定build `:browser` を渡す。待受が照合できれば、タブのruntimeが未登録でも `:ready` になる。接続側はJoyrideで接続IDに属する `:browser` のCLJSセッションを確認する。評価側は最新のruntime一覧から対象を選び、実際のタブのURL・page-idを照合する。runtime・URL・page-idは接続引数に含めない。

バックエンドの試行では、稼働中の実環境から接続引数を取得し、停止中と照合不能は検査データで確認した。フロントの試行では、3状態と接続引数をオフライン検査で確認した。実環境ではポート・PIDファイルがなく、判定は `:unknown` だった。実環境のフロントでの `:ready` と `:stopped` は未確認。

保存済みの実機試行では、旧メニューでバックエンドの再利用とフロントエンドの新規接続・再利用を確認した。明示入口ではバックエンドの再利用と、フロントエンドの新規接続、Calva一覧との照合、URL・page-idが一致するruntimeでの読み取りまで確認した。明示入口でのフロントエンド再利用は未確認。[既存の試行記録](EXPLORATION_DATA_PLAN.md#joyrideの確認範囲)
