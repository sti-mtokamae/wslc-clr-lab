# Windows／WSLc の実行・観察パーツ

別リポジトリの開発環境から利用できる、Windows側の支援パーツを育てる記録。
共通処理の実装・確認結果はこの文書、利用先の構成・対象名・適用結果は利用先の文書に残す。

## 最初の一巡の計画

到達点は、利用側の既存PowerShellの一部分を共通パーツの呼出しへ置き換え、実際の開発環境で理解・変更・再利用しやすくなることを確認すること。
既存スクリプトの全面的な書換えは完了条件としない。下表を進捗の入口として更新し、検査の詳細は後半へ記録する。

| 段階 | 内容 | 状態・確認する区切り |
| --- | --- | --- |
| 1 | CLI実行・一覧・状態取得 | 確認済み。計画と結果を値で保持し、既存CLI／スクリプトと対照した |
| 2 | 状態確認付き単発exec | 確認済み。停止中の見送り、稼働中の実行、引数・出力・失敗終了を確認した |
| 3 | 期限付き状態待機 | 確認済み。実機の即時一致・時間切れと、模擬応答の遷移・対象変更・確認失敗を検査した |
| 4 | ログ取得、追従・キャンセル | 確認済み。末尾取得・追従・途中読取り・明示中止を利用者もCalvaで確認。回収・再開始・保持量上限は一括検査でも確認した |
| 5 | 用途別の準備完了確認 | 確認済み。利用者もCalvaでDB接続受付、HTTP期待値の不一致と302を受け入れた成功を確認した |
| 6 | 利用側の既存処理へ適用 | 最初の選択式経路を確認済み。利用側の一覧表示から共通実行部品を呼び、利用者も通常ターミナルで既存経路と対照した |

段階6の最初の利用先適用まで一巡した。常用する既定経路への切替えや適用範囲の拡大は次の判断とする。段階数は作業量の比率や固定の所要時間を表さない。
製品固有の運用判断は利用側、実行・観察の共通処理はlab側に置く。
画面・iframeの探索継続や探索結果の蓄積は、関連する別テーマとして扱う。

## 現在地

2026-12-17、最初の範囲として既存 `wslc.exe` の一覧・inspectをWindowsのClojureCLRから読む入口を追加した。
CLIを実行するユーザーのsessionを使い、SDKの専用sessionは作成しない。
状態確認付きの単発execも追加し、既存の共有Calva接続から検査済み。利用者も停止中の見送りと稼働中の単発実行を個別に確認した。
コンテナ構成や起動・停止の判断は利用側に置く。最初の適用は既存の読取り経路と選んで対照できる形にした。
続く期限付き状態待機も共有Calvaで検査済み。利用者も停止中の時間切れと稼働中の即時一致を個別に確認した。
末尾ログの一回取得を追加し、AIが共有Calvaで稼働中・停止中を検査済み。利用者も稼働中DBのログがstderr側に取得されることとCLIの正常終了を確認した。

| 配置 | 責務 |
| --- | --- |
| [HostProcess.cs](../HostProcess.cs) | シェルを介さないWindowsプロセス実行。引数配列、終了コード、stdout／stderr、タイムアウト、所要時間 |
| [scripts/invoke-host-process.ps1](../scripts/invoke-host-process.ps1) | PowerShellから同じC#実行部品を呼び、型付きの結果を返す入口 |
| [notebooks/wslc_cli.clj](../notebooks/wslc_cli.clj) | 実行計画・結果をClojureの値に変換し、WSLcのJSON読取りと状態確認付きexecを行う。対話用フォームもここに置く |
| [checks/host-process.ps1](../checks/host-process.ps1) | 引数・出力・失敗・タイムアウトの検査。WSLcの資源を使わない |
| [checks/wslc-cli.clj](../checks/wslc-cli.clj) | 実際のCLI sessionで一覧とinspectを照合する読取り検査 |
| [checks/wslc-exec.clj](../checks/wslc-exec.clj) | 対象を引数で明示して行う、停止中・対象不明の見送りと稼働中のexec検査 |
| [notebooks/wslc_wait.clj](../notebooks/wslc_wait.clj)・[checks/wslc-wait.clj](../checks/wslc-wait.clj) | 起動・停止を行わず、期限内に指定状態を観測できるか確認するレシピと検査 |
| [notebooks/wslc_logs.clj](../notebooks/wslc_logs.clj)・[checks/wslc-logs.clj](../checks/wslc-logs.clj) | 稼働中・停止中のコンテナから末尾ログを一度読むレシピと検査 |
| [HostProcessStream.cs](../HostProcessStream.cs) | 非同期のクライアントプロセス所有、上限付きの出力保持、snapshot、停止・回収 |
| [notebooks/wslc_log_follow.clj](../notebooks/wslc_log_follow.clj) | ログ追従の開始・途中読取り・明示停止のレシピ |
| [notebooks/readiness.clj](../notebooks/readiness.clj)・[checks/readiness.clj](../checks/readiness.clj) | PostgreSQLの接続受付とHTTP期待ステータスの期限付き確認・検査 |

## Calvaで試す

labのSDK・依存・ビルドを準備し、[Calvaガイド](CALVA_CLR.md)のルートhost（session `clr`）へ接続する。
追加のC#型を使うため、追加前から動いているルートhostでは現在の共有状態を確認してから再ビルド・再起動する。
別のアプリのCLR sessionやブラウザー側sessionでは評価しない。
作業場所は `C:\dev\wslc-clr-lab`。

レシピの `ns` を評価してから、`comment` 内のロード用フォームを評価する。
`ns` だけでは後続の関数は定義されない。ファイル全体のロードも実行計画の作成も、CLIを実行しない。

```clojure
(load-file "notebooks/wslc_cli.clj")
```

以降は `wslc-clr-lab.wslc-cli` 名前空間で、フォームを個別に評価する。

```clojure
(def plan (command ["list" "--all" "--format" "json"]))
plan
(def result (run! plan))
(select-keys result [:ok? :exit-code :timed-out? :elapsed-ms :stderr])
(:stdout result)
```

`plan` は `:executable`・`:arguments`・`:timeout-ms` を持つmap。既定は `wslc.exe` と30秒。
特定のCLIやsessionを選ぶ場合は、実行前に `assoc` で実行ファイルのパスや引数を変更できる。
PowerShell／Bashのコマンド文字列へ結合しないため、引数内の空白・引用符・シェル記号はそのまま渡る。
`run!` は汎用の実行入口なので、引数で指定したコマンドを実行する。下の読取り関数とは区別する。

構造化した値を使う場合：

```clojure
(def listed (read-containers!))
(select-keys listed [:ok? :exit-code :stderr :parse-error])
(mapv #(select-keys % ["ID" "Names" "Image" "State"]) (:data listed))

(def target "<一覧で確認したコンテナ名>")
(def inspected (read-container! target))
(select-keys inspected [:ok? :exit-code :stderr :parse-error])
(select-keys (first (:data inspected)) ["Id" "Name" "Image" "State"])
```

`:data` はJSONを変換したvector／mapで、キーはCLIと同じ文字列。生の出力も `:stdout` に保持する。
確認したCLIの一覧は1行1オブジェクトのJSON Lines、inspectはJSON配列だった。読取り関数はこれを吸収し、空の一覧もvectorで返す。
inspectの全出力には環境変数等が含まれるため、表示・記録する項目を選ぶ。実際の出力や対象名は公開用の検査記録へ転記しない。
CLIの非ゼロ終了・タイムアウトは `:ok? false` の結果として返す。JSONとして読めない場合も生の出力を残し、`:parse-error` を返す。
実行ファイルが存在しない場合・引数の不備・プロセス操作自体の失敗は.NETの例外となる。

## 状態を確認して単発execする

上の一覧・対象指定で設定した `target` を使い、レシピ末尾の別のコメントブロックへ進む。
既存の `clr` sessionへファイルを再ロードすれば使える。C#の再ビルド・REPL再起動は不要。

```clojure
(load-file "notebooks/wslc_cli.clj")
(def execution (exec-plan target ["uname" "-s"]))
execution
(def executed (exec! execution))
(select-keys executed [:ok? :executed? :reason :exit-code :timed-out?])
(:container executed)
(:precheck executed)
(:stdout executed)
(:stderr executed)
```

`exec-plan` は対象名・Linuxコマンドの引数配列・タイムアウトを持つ計画。作成だけではinspectもexecもしない。
`exec!` は実行時に対象をinspectし、稼働中なら名前ではなく確認したIDを使ってexecする。
別の対象への切替え・自動起動・再試行はしない。TTY・対話入力を使わず、Linuxのシェルも暗黙には介さない。
シェル構文が必要なら、`["/bin/sh" "-c" "..."]` のように明示する。

| 結果 | 意味 |
| --- | --- |
| `:executed? false`、`:reason :container-not-running` | 停止中なのでexecしなかった。対象は起動しない |
| `:executed? false`、`:reason :inspection-failed` | inspectが失敗した。詳細は `:precheck` にある |
| `:executed? false`、`:reason :invalid-inspection` | ID・稼働状態が判別できず、execを見送った |
| `:executed? true` | execのCLI呼出しを行った。成功判定は `:ok?`・`:exit-code`・出力で確認する |

未実行の `:exit-code` は `nil`。`:precheck` の終了コードはinspect、exec結果の終了コードはコマンド実行の結果を表す。
`:executed? true` でも、CLI自体の失敗ならLinuxプロセスの開始は保証しない。
inspectとexecの間にコンテナが停止した場合はCLIの失敗を返す。状態確認を排他ロックや実行完了の保証とは扱わない。
`:timeout-ms` はexec呼出しに適用し、事前のinspectには読取り関数の既定30秒を使う。

## 状態を期限付きで待つ

[wslc_wait.clj](../notebooks/wslc_wait.clj) を開き、CLR session `clr` で冒頭の `ns`、コメントブロックのロード用フォームを順に評価する。
その後、各フォームを個別に評価する。名前空間は `wslc-clr-lab.wslc-wait`。

```clojure
(load-file "notebooks/wslc_wait.clj")
(def observed-target "<一覧で確認した実際のコンテナ名>")
(def waiting (assoc (wait-plan observed-target "running") :timeout-ms 1000))
waiting
(def waited (wait! waiting))
(select-keys waited [:ok? :reason :timed-out? :elapsed-ms :attempts])
(:observations waited)
(:last-check waited)
```

`wait-plan` は期待する状態（`"running"` または `"exited"`）、全体の期限、確認間隔を指定する計画。
既定は5秒・250ms間隔。`:timeout-ms`・`:interval-ms` を変更できる。
実行時は最初に確認したIDを追い、同名の別コンテナを自動で選び直さない。
各inspectの期限も残り時間へ縮める。実行・回収処理によって返却には期限を少し超える時間がかかり得る。

結果の `:reason` は `:matched`（一致）、`:timeout`（時間切れ）、`:inspection-failed`（inspect失敗）、
`:invalid-inspection`（状態不明）、`:target-changed`（ID不一致）を区別する。
確認したID・名前・状態・経過時間を `:observations`、最後のinspectの結果概要を `:last-check` に残す。
待機は観察だけであり、コンテナを起動・停止しない。`running` はDBやWebの接続受付・初期化完了を意味しない。

## 末尾ログを一度読む

[wslc_logs.clj](../notebooks/wslc_logs.clj) を開き、`clr` sessionで `ns` とコメント内のロード用フォームを評価する。
以降は `wslc-clr-lab.wslc-logs` 名前空間で、各フォームを個別に評価する。

```clojure
(load-file "notebooks/wslc_logs.clj")
(def log-target "<一覧で確認した実際のコンテナ名>")
(def log-plan (logs-plan log-target 20))
log-plan
(def log-result (read-logs! log-plan))
(select-keys log-result [:ok? :executed? :reason :exit-code :timed-out? :elapsed-ms])
(:container log-result)
(:stdout log-result)
(:stderr log-result)
```

`logs-plan` は末尾の要求行数（1〜10000）、タイムスタンプ有無、タイムアウトを持つ。計画作成だけでは実行しない。
`read-logs!` はinspectで対象IDを取得し、`wslc logs --tail N --timestamps ID` を一度呼ぶ。
停止中でも実行でき、起動・停止やログ削除、追従はしない。`:timestamps? false` なら時刻を付加しない。
`:timeout-ms` はlogs呼出しに適用する。事前inspectは既定30秒。
対象不明・ID不明の場合は `:executed? false` と理由・`:precheck` を返し、logsを実行しない。

ログは文字列のまま `:stdout`・`:stderr` に保持する。アプリがstderrへ出したログも正常な出力であり、成否は `:ok?`・終了コード・タイムアウトで確認する。
成功しても出力が空の場合がある。stdoutとstderrを別々に保持するため、両ストリームをまたぐ行の完全な順序は保証しない。
行数指定はCLIへの要求で、バイト数制限ではない。大きな1行や実データ・認証情報を含む可能性があるため、実ログは公開記録に載せない。

## ログ追従・途中読取り・中止

新しい `HostProcessStream` 型を含むC#ビルドを使う。追加前から動いているルートCLR hostでは型を参照できないため、共有値と利用者の作業を確認してから再起動する。
Pleasanter等の別host・ブラウザー・DBの再起動は不要。

[wslc_log_follow.clj](../notebooks/wslc_log_follow.clj) を `clr` で開き、`ns` → ロード用フォーム → 各フォームの順に評価する。

```clojure
(load-file "notebooks/wslc_log_follow.clj")
(def follow-target "<実際のコンテナ名>")
(def following-plan (follow-plan follow-target 20))
following-plan
(def following (start-follow! following-plan))
(def current-log (snapshot following))
(select-keys current-log [:status :completed? :cancelled? :exit-code :error
                          :dropped-stdout-chars :dropped-stderr-chars])
(:stdout current-log)
(:stderr current-log)
;; 後から読むときはsnapshotを再評価する。
(def current-log (snapshot following))
;; クライアントだけを停止・回収する。
(def stopped-log (stop-follow! following))
```

`start-follow!` はinspectしたIDに `wslc logs --follow` を実行し、処理中のハンドルを返す。
`:started? true` はクライアントを起動した意味で、接続成功や完了はsnapshotで確認する。
REPLへ自動でログを流さず、`snapshot` でその時点の保持値を読む。開始時の `:container` は開始前inspectの状態であり、現在状態を再取得した値ではない。

stdout／stderrは各65536文字を既定の上限として保持する。`:max-chars` で1〜1000000へ変更可能。
超過分は先頭から捨て、捨てた文字数をsnapshotへ返す。行途中から始まる場合がある。ファイルへの永続保存は行わない。
両ストリームをまたぐ厳密な出力順序は保証しない。

状態は `:following`・`:draining`・`:completed`・`:failed`・`:cancelled`・`:not-started` を区別する。
処理中の `:ok?` は `nil`、自然終了時は終了コードと読取りエラーで判定する。利用者の中止は `:cancelled` で、成功終了とは区別する。
`stop-follow!` は起動したWindowsログクライアントとその子だけを停止・回収し、コンテナ・DBは止めない。
停止後のsnapshotも保持し、再度の停止も可能。回収が `:stop-timeout-ms`（既定5秒）を超える場合は例外を返すので、ハンドルを残して状態を確認する。

新しい追従を始める前に、既存ハンドルを明示停止する。上書きして失った場合は、同じhostの他の利用者と調整し、`WslcClrLab.HostProcessStream/StopAll` でそのhostの追従クライアントを一括回収できる。
通常のhost終了時にも回収を試みるが、異常終了時まで保証するものではない。

## DB・HTTPの準備完了を待つ

[notebooks/readiness.clj](../notebooks/readiness.clj) の `ns` を評価し、`comment` のロード用フォームから順番に試す。既存のルートCLR session `clr` を利用でき、今回の追加に伴う再ビルド・再起動は不要。

```clojure
(load-file "notebooks/readiness.clj")
(def db-target "<稼働中のPostgreSQLコンテナ名>")
(def db-check-plan (postgres-plan db-target))
db-check-plan
(def db-ready (wait-ready! db-check-plan))
(select-keys db-ready [:ok? :reason :timed-out? :attempts :elapsed-ms])
(:last-check db-ready)
```

`postgres-plan` はコンテナ内の `pg_isready` で接続受付を判定する。既定は `127.0.0.1:5432`、ユーザー・DB名は `postgres`。実際の構成に応じて計画を `assoc` で変更する。
inspectで得たIDを後続の確認でも使い、停止中は `:container-not-running` で終える。起動待ちは別の状態待機レシピで行う。
SQLや認証済みの接続検査は行わないため、業務用ユーザーでのログイン成功・スキーマ準備完了までは示さない。

```clojure
(def web-check-plan (http-plan "http://127.0.0.1:8080/health" #{200}))
web-check-plan
(def web-ready (wait-ready! web-check-plan))
(select-keys web-ready [:ok? :reason :timed-out? :attempts :elapsed-ms])
(:last-check web-ready)
```

HTTPは実際のURLと期待するステータスのsetを指定する。GETのヘッダーまでを読み、本文は読まない。Cookie・リダイレクト追従・暗黙のログインは使わない。例えば302からログイン画面の200へ転送されても成功とは判定しない。
200自体が業務処理の準備完了を意味するかは、利用側で選んだエンドポイントの契約による。

レシピの `comment` には、このlabのPleasanterで試す実例を置く。先に [Pleasanterの起動手順](../app-projects/pleasanter-lab/README.md) でWebを起動する。
URLは `http://127.0.0.1:25180/`、期待値は `#{200 302}`。未認証で302が返る場合も、ここではWebの応答確認として受け入れる。ログイン成功を意味しない。
25432番はPostgreSQL用なのでHTTPの確認先にしない。別アプリへ使う場合はURL・期待値を変更し、その `def web-check-plan` 自体を評価してから `def web-ready` を実行する。

両方とも既定の全体期限は5秒、間隔250ms。`:timeout-ms`・`:interval-ms`・`:probe-timeout-ms` を変更できる。
1回の上限はDBが2秒、HTTPが1秒で、残りの全体期限を超えない予算を渡す。DBコマンド自体にも `pg_isready -t 1` を指定する。
OSやプロセス終了処理による超過はあり得る。CLIの中止がコンテナ内プロセスの即時中止まで保証するものではない。

| 結果 | 読み方 |
| --- | --- |
| `:reason :ready`・`:ok? true` | 期限内に指定条件を満たした |
| `:reason :timeout` | 条件を満たさず期限切れ。最後の判定は `:last-check` で読む |
| `:container-not-running`・`:inspection-failed`・`:probe-failed` など | 対象停止・確認失敗・判定コマンドの異常。再試行せず終了する |

DBの終了コード1・2、HTTPの期待外ステータス・通信失敗・1回の時間切れは期限内で再確認する。
結果は試行回数と直近32件の `:observations`、`:last-check`、捨てた件数 `:dropped-observations` を保持する。
コンテナ状態・DB接続受付・HTTP応答はそれぞれ別の観測値として読む。

## PowerShellから共通部品を呼ぶ

最初の利用先への適用は、既存の一覧表示コマンドからこの入口を選択して呼ぶ形にした。呼出し例は次のとおり。

```powershell
$labRoot = 'C:\dev\wslc-clr-lab'
$result = & "$labRoot\scripts\invoke-host-process.ps1" `
    -Executable wslc.exe -ArgumentList @('list', '--all') -TimeoutMs 30000
$result | Select-Object ExitCode, TimedOut, ElapsedMs
$result.StandardOutput
$result.StandardError
```

PowerShellの `Add-Type` で `HostProcess.cs` を読み、ClojureCLRレシピと同じ `HostProcess.Run`・`HostProcessResult` を使う。
この経路にはlabのSDK準備・ビルド・REPL起動は不要。PowerShell 7.5.5で検査した。WSLcの利用には、呼出しユーザー側で使える `wslc.exe` が必要。
入口は引数をシェル文字列にせず配列のまま渡し、作業フォルダーに依存せず自身の配置からソースを見つける。
実行ファイル・引数・期限は利用側が決める。非ゼロ終了・stderr・時間切れをどう表示／扱うかも利用側に置く。入口は非ゼロ終了を結果で返し、起動自体の失敗は例外を送出する。

同じPowerShellプロセスでは読み込んだ型を再利用する。`HostProcess.cs` を更新して試す際は新しいPowerShellを使う。
利用側のパス指定・選択方法・対象名・適用記録は、利用側リポジトリの手順を参照する。

## 検査と対照

```powershell
cd C:\dev\wslc-clr-lab
.\dotnet.ps1 build --no-restore
.\checks\host-process.ps1
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/wslc-cli.clj")'
```

`host-process.ps1` は検査用PowerShellプロセスを起動する。
空文字・空白・日本語・引用符・シェル記号を含む引数、両ストリーム各256KiB、終了コード7、タイムアウト、存在しない実行ファイルを確認する。
CLI検査は一覧が空でも成功を判定でき、既存コンテナがあれば1件のID・状態をinspectと照合する。存在しない名前のinspectも失敗結果として確認する。

利用側との対照では、同じユーザー・CLI sessionで既存スクリプトとこの入口を実行し、一覧のID・名前・状態、inspectの必要項目を比較する。
観察の間に状態が変わり得るので、一覧とinspectを一つの原子的なsnapshotとは扱わない。
APIの結果を空の一覧や成功結果で代替せず、CLIの失敗を先に確認する。

### 2026-12-17 の確認結果

- ルートhostをビルドし、警告・エラーとも0件。
- ホストプロセスの検査で、引数の保持、両ストリームの取得、失敗終了、タイムアウト、実行ファイル不存在を確認した。
- ClojureCLR経由で実際の一覧・inspectを読み、ID・状態の一致と、存在しないコンテナの失敗結果を確認した。
- 利用側の既存状態確認スクリプトも実行し、一覧への対象の掲載と、直接のCLI／CLR経由のinspectでID・名前・状態が一致することを確認した。
- 一括確認用の `--eval` に加え、利用者がCalvaの `clr` sessionでロード・計画確認・実行・結果の読取り・対象指定のinspectを順に評価し、機能を確認した。
- 対象名の見本をそのまま使った際も、非ゼロ終了と「対象がない」旨の出力を保持した。実在名へ変更すると成功し、CLI実行の終了コードとコンテナ自身の終了状態を別々に読めた。
- 既存コンテナの起動・停止・再作成や、既存スクリプトの置換は行っていない。

一覧・状態取得の最初の機能確認は一区切り。日常向けの結果表示や起動・停止の運用判断は、今回の完了条件には含めていない。

### 単発execの追加確認

AIが既存Calvaの `clr` session・namespace・保持値を確認してから追加関数をロードし、以下を検査した。
利用者の `target`・計画・読取り結果のVarは保持したまま。対象名はGit管理外の実行要求だけへ指定した。

- 停止中は `:container-not-running` で見送り、execの終了コードを返さない。
- 対象不明は `:inspection-failed` で見送り、inspectの失敗情報を保持する。
- 稼働中のLinuxで `uname -s` を実行し、`Linux` と正常終了を取得する。
- 空白・シェル記号を含む引数をそのまま渡し、stdout・stderrと意図した終了コード7を取得する。
- execにはinspectしたIDを使う。コンテナの起動・停止やDB操作は行わない。

利用者も同じCalva接続で、停止中はinspect成功後にexecを見送ること、稼働中は `uname -s` が終了コード0・出力 `Linux` で完了することを確認した。
コンテナの稼働状態と、そこで実行した単発コマンドの終了状態は別であり、コマンド終了後も結果をREPLの値として保持できる。

再検査する場合は `checks/wslc-exec.clj` をロードし、`wslc-clr-lab.wslc-exec-check/check!` に
稼働中・停止中の対象名を順に明示する。稼働中の対象には `uname` と `/bin/sh` が必要。
ファイルのロードだけでは検査は始まらない。

### 期限付き待機の追加確認

既存の共有Calva接続で、稼働中の即時一致と、停止中を起動せず期限切れになることを実機で確認した。
状態遷移・対象IDの変更・inspect失敗は模擬応答で確認した。実コンテナの状態を検査のために変えてはいない。
`checks/wslc-wait.clj` をロードし、`wslc-clr-lab.wslc-wait-check/check!` に稼働中・停止中の対象名を渡すと再確認できる。
新しい待機の引数で使う期限付きinspectを、既存の読取り関数の追加arityとして実装した。従来の1引数呼出しは既定30秒のまま。
利用者のCalva操作でも、停止中を `running` として待つと約1秒・3回の確認で時間切れ、稼働中は1回・約219msで一致することを確認した。
最後のinspect自体の成功と、待機全体で期待状態に到達したかを別々に読めることも確認した。

### 末尾ログ取得の追加確認

AIが既存の `clr` sessionと保持値を確認し、同じ接続で以下を検査した。C#の再ビルド・共有REPLの再起動は不要だった。

- 稼働中・停止中の既存対象で末尾3行を一度取得し、終了コード0・出力文字列・対象IDを確認した。実際のログ本文は検査出力へ表示していない。
- 読取り後も対象の状態が稼働中／停止中のままであることを確認した。
- 対象不明はinspectの失敗情報を保持し、logsを実行しない。
- 空のstdoutとアプリstderrを伴う成功、時刻なしの引数構成は模擬応答で検査した。

`checks/wslc-logs.clj` をロードし、`wslc-clr-lab.wslc-logs-check/check!` に稼働中・停止中の対象名を渡すと再確認できる。
ロードだけでは検査しない。利用者もCalvaから末尾20行の計画・取得・結果確認を実行し、終了コード0でstdoutは空、stderrにDBログが取得されることを確認した。

### 追従用プロセスの検査

`checks/host-process-stream.ps1` は検査用PowerShellプロセスで、終了前の読取り、改行なし大量出力の上限、中止・回収、停止の再評価、再開始、自然な終了コード7を検査する。
実WSLcの検査は `checks/wslc-log-follow.clj` をロードし、`wslc-clr-lab.wslc-log-follow-check/check!` に稼働中の明示した対象を渡す。
新しい型を含むhostが必要。検査対象には過去のログが1行以上必要で、本文を検査出力へ表示しない。
2026-12-17、プロセス単体の全検査と、別の検査hostでの実WSLc追従・途中読取り・停止・再開始が成功した。
検査終了時のクライアント登録は0件で、対象DBコンテナは稼働中を維持した。
その後、利用者がルートCLR hostを停止してJoyrideから再ビルド・再接続し、新しい型とレシピをロードした。
利用者のCalva操作でも、`:following` の間にsnapshotとDBログを読み、`stop-follow!` で `:cancelled`・`:completed? true`・`:error nil` となることを確認した。
この実行での終了コード `-1` は明示中止したWindowsクライアントのもので、コンテナの終了やDB停止を示さない。実ログ本文は公開記録へ転記していない。

### 準備完了確認の検査

2026-12-17、既存Calvaの `clr` sessionで、実DBの接続受付成功と停止中コンテナの見送りをAIが確認した。
模擬CLI応答では、準備中から成功への再試行・対象IDの固定・終了コード127での即時終了を確認した。
ループバック専用の一時HTTPサーバーで、200の成功、503の期限切れ、302を追従しないこと、接続切断・応答遅延での期限切れも確認した。一時サーバーは検査後に回収した。
この一括検査ではコンテナの起動・停止やSQL実行は行っていない。

利用者のCalva操作で、実DBは1回・630msで接続受付成功。HTTPは期待値200に対して実応答302のため期限切れとなり、条件の不一致を確認した。
AIも同じ共有REPLの保持値を照合し、期待値を `#{200 302}` にした計画では302を1回・4msで成功判定することを確認した。
レシピには起動前提と実例を反映した。利用者も修正後のフォームを個別に評価し、302を1回・11msで `:ready` と判定し、観測履歴が1件で終了することを確認した。
HTTPの確認範囲は指定ステータスの応答までで、転送先やログイン成功は検査していない。

再検査は `checks/readiness.clj` をロードし、`wslc-clr-lab.readiness-check/postgres-check!` に稼働中PostgreSQLと停止中の対象名を順に渡す。
HTTPは別ターミナルで `.\checks\fixtures\readiness-http.ps1` を起動し、表示されたURLを `wslc-clr-lab.readiness-check/http-check!` に渡す。終了後はターミナルでCtrl+C。ロードだけでは検査を開始しない。

### PowerShell入口と最初の利用先適用の検査

2026-12-17、`checks/host-process-entry.ps1` で別の作業フォルダーからの呼出し、空白・空文字・引用符・シェル記号を含む引数、繰返し呼出し、終了コード7と両出力、時間切れを検査した。
実際の利用先では、既存経路と共通部品を選択した経路でコンテナ・イメージの一覧を対照した。CLIの行順・経過時間に依存しないID等の列は一致し、対象コンテナのIDと停止状態も維持された。
兄弟フォルダーの既定パス、明示したlabパス、別の作業フォルダー、lab不在時の明示エラーも確認した。起動・停止やDB操作は行っていない。
利用者も通常のPowerShellで既存経路と共通部品経由の一覧を対照し、コンテナ・イメージのIDと状態の一致を確認した。表示の省略幅には差があるが、同じ対象を取得できている。

## 境界と次の範囲

- CLIのsessionはWindowsユーザーに依存する。別ユーザーのサンドボックスでは、通常ユーザーの既存sessionを参照できない場合がある。
- タイムアウト時は起動したCLIプロセスとその子を終了する。コンテナやサーバー側の操作完了・取消しを保証するものではない。
- 単発実行と状態待機は同期呼出し。追従クライアントは非同期で、上限付きsnapshotと明示停止を使う。
- 対象コンテナの自動起動・作り直し、SDKへの管理移行は行わない。

単発exec・期限付き状態待機・末尾ログ取得・追従と中止・用途別の準備完了判定は、利用者のCalva操作を含め最初の機能確認が一区切り。
最初の利用先適用も、読取り処理の選択式経路で利用者の通常ターミナル確認まで一巡した。常用経路への切替えや利用側の追加適用は、この初回確認とは分けて判断する。
ブラウザー探索の計画は [browser-replの次の実験](../browser-repl/README.md#次の実験) で管理する。

## 次の一巡の見通し

2026-12-19、次の範囲をlab単独での共通入口・結果・検査の整備とした。利用側への追加適用は後から追随できる。実装済みの範囲とは区別し、以下は未着手の計画。
当面の到達点は、準備完了確認をPowerShellとREPLから使い、準備中・対象停止・確認失敗・時間切れを共通の契約で読み分けること。利用側のDB待機の置換は、この到達点の完了条件にしない。

本線となるEDNの保存・検索・調査再開と、支援部品整備の合流点は[探索データ計画のA〜D](EXPLORATION_DATA_PLAN.md#本線支援部品合流点)で管理する。この文書は作業列Bの詳細の正本とし、この整備をlab自身で使う適用先をWSLc上のXTDB評価Cに置く。

| 順序 | 取り組むこと・配置 | 次へ進める区切り |
| --- | --- | --- |
| 1 | 既存の実行・待機・準備完了確認・ログの結果と寿命を整理。成功、見送り、失敗、時間切れ、中止、期限、停止対象を共通契約にする | 単発実行用の既存PowerShell入口と、Clojure側だけにある判定・追従入口の差が分かる |
| 2 | 準備完了確認のPowerShell入口を整備。判定・再試行の実装をREPL側と共有する構成を選ぶ | 共有REPLの常時起動を前提にせず呼べる。対象・条件・期限は呼出し側が指定する。既存Clojureレシピの扱いも決まる |
| 3 | 模擬応答、検査用プロセス、一時HTTPサーバーで対照検査。必要な実WSLc検査はlab専用資源を使う | PowerShellとREPLで正常・未準備・停止・確認失敗・時間切れの結果が対応し、後始末と再実行を確認できる。利用側の変更は不要 |
| 4 | XTDBの最小稼働へ共通部品を適用し、必要なログ取得・追従・中止の入口を追加する | コンテナ稼働、XTDBの問合せ受付、対象データの投入完了を別々に判定し、失敗時のログと終了処理を確認できる。全WSLc操作の共通化は前提にしない |
| 5 | 利用側が必要に応じ追随。DB待機一箇所等への選択式適用と、既存処理との差を利用側で判断する | 利用先の期限・再試行・ログ・例外・終了状態を対照できる。既定経路への変更は適用結果から判断する |

最初の利用先適用の保存・確認実績は上の検査記録に残す。利用側の表示・例外変換に関する追加検査は追随時に扱い、lab側の入口整備を待たせる条件にしない。

### 次の実装で先に決めること

- **PowerShellへの入口**：現在の `invoke-host-process.ps1` は単発実行だけを共有する。`readiness.clj` の待機・再試行・判定処理はPowerShellへ公開していない。小さなC#部品へ判定を移し両方から呼ぶ形を第一候補とし、二つの実装で同じ待機ロジックを維持する負担と比べて判断する。PowerShellの日常操作から共有REPLの常時起動へ依存させない。
- **結果の読み方**：指定条件、実際の応答、全体の終了理由、最後の確認理由を揃えて見せる。成功結果に `:retry? true` が残る現在のHTTP応答は、次の入口設計で再試行条件と実際の継続状態を混同しない表現へ見直す候補。
- **利用側の既存挙動との違い（追随時）**：利用先の期限・間隔・待機省略・失敗時ログ・例外の扱いは、利用側へ適用する際に対照する。既存側がinspect失敗を再試行していても、現在のレシピは即時終了するため、置換時の判断が必要。
- **確認の範囲**：コンテナ稼働、DB接続受付、HTTPの指定ステータス、認証や業務操作の成功を別の条件として扱う。今回の302成功は明示した応答条件を満たしたもの。

公開するのは共通の契約・検査・適用の要点。対象名・接続設定・個別スクリプトの対応表・実ログは利用側で管理する。
共通部品の受入れはlab単独の検査とXTDBでの最小適用で行い、利用側の採用完了と分ける。EDNの本線やブラウザー探索は独立して進められ、この表全体の完了を前提にはしない。
