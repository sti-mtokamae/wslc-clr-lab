# Windows／WSLc の実行・観察パーツ

別リポジトリの開発環境から利用できる、Windows側の支援パーツを育てる記録。
共通処理の実装・確認結果はこの文書、利用先の構成・対象名・適用結果は利用先の文書に残す。

探索データの保存・検索と、この支援部品をどう組み合わせて進めるかは、[探索ツールの全体計画](EXPLORATION_DATA_PLAN.md)を参照する。

主な探索対象は[CLR Star Bridge](../app-projects/clr-star-bridge/README.md)で、レシピの検索・観察の保存・再開を実際に使って共通機能を育てる。その通知観察にはWSLcやDBは不要。この文書のB1・B2はWindows／WSLcを必要とする用途の支援部品で、次の共通実証先は計画CのXTDBとする。後述するPleasanterのHTTP・DB確認は、既存の適用例として扱う。

| 目的 | 入口 |
| --- | --- |
| 公式SDKの専用sessionでLinuxを操作する | [ルートSDK hostの準備・実行・検査](#ルートsdk-hostの準備実行検査) |
| 既存のWSLc CLI環境を調べる・支援部品を別環境へ適用する | [Calvaで試す](#calvaで試す)／[共通部品と検証経過](#現在地) |

## ルートSDK hostの準備・実行・検査

ルートCLR hostでWSLc公式SDKを使う場合の追加手順。SDKによるLinux操作は専用sessionを使い、既存CLIを扱う後続の支援部品とは区別する。目次検索・保存済み観察の再開だけなら、[WSLc不要のルートCLR host最小手順](CALVA_CLR.md#ルートclr-hostの最小準備起動接続)だけでよい。

### SDK hostの準備

この節のPowerShellと相対パスの基準はlabルート `C:\dev\wslc-clr-lab`。

[ルートCLR hostの最小手順](CALVA_CLR.md#ルートclr-hostの最小準備起動接続)でSDK配置とlocked restoreを済ませる。以下はWSLc操作を行う場合だけ追加する。WSL/WSLcを事前に導入する（bootstrapはWSLを導入しない）。
依存は ClojureCLR 1.12.6・WSLc SDK 3.0.5。WSLc SDK の session は、普段の `wslc` CLI の session とは別に扱う。

```powershell
.\dotnet.ps1 build --no-restore
.\dotnet.ps1 run --no-build -- --probe
```

`--probe` は前提条件の確認。Linux container/session を使う検査は下の「検査」を参照。
ここでのbuildは既定の出力先へ`--probe`用の実行ファイルを作る。nREPL起動スクリプトの専用出力先とは別。アプリのビルド手順は各READMEに置く。

### SDK hostで対話する

Calvaへの起動・接続は[ルートCLR hostの最小手順](CALVA_CLR.md#ルートclr-hostの最小準備起動接続)を使う。起動済みの`clr`があればその接続を使う。

ルートの WSLc 用 session は `clr`。REPL で保持する値はそのプロセス内の状態とし、再開に必要なフォームはレシピへ残す。
[connection.clj](../notebooks/connection.clj) で前提を確認し、[session.clj](../notebooks/session.clj) で Linux を操作する。
`run-linux` は専用 session と一時 container を使い、終了後も結果オブジェクトを REPL へ残す。

```clojure
(load-file "notebooks/session.clj")
(def result (wslc-clr-lab.session/run-linux "/bin/uname" "-s"))
[(.ExitCode result) (.StandardOutput result) (.StandardError result)]
```

nREPL host の終了は、Linux 操作が返った後に `(WslcClrLab.Lab/Stop)`。
コンソール REPL は `.\dotnet.ps1 run --no-build` で起動し、終了には `(System.Environment/Exit 0)` を使う。
Web アプリとブラウザーの session・操作・終了方法は各 README を参照。ブラウザー側の compiler／nREPL は JVM 上で動く。

### SDK hostの検査

ルートの WSLc 操作用 host の正常終了・失敗終了・結果取得を検査する。container/session の起動と、初回は Alpine image の取得を行う。

```powershell
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/smoke.clj")'
```

nREPL の終了・再起動だけを検査する場合は次を使う。専用の検査用 host を起動し、Linux は起動しない。

```powershell
.\checks\nrepl-lifecycle.ps1
```

共用JDKの検査・管理は[browser-replの共用JDK管理](../browser-repl/README.md#共用-jdkの管理)を参照。

### SDK hostの再作成とローカルデータ

cloneで戻るのはGit管理された定義・コード・文書で、Git対象外の`.local/`は含まれない。依存やビルド出力の再作成と、過去の観察記録の復元を分けて扱う。

| Git 対象外のデータ | 再作成・復元方法 |
| --- | --- |
| `.dotnet/` | `scripts/bootstrap.ps1` |
| `.local/jdk/` | `java.json` と `scripts/bootstrap-java.ps1` |
| `.local/nuget/`・`.local/dotnet-home/` | 各 `.csproj` の `restore --locked-mode` |
| `bin/`・`obj/` | 各プロジェクトのビルド |
| `.local/nrepl-app/`・`.nrepl-port`・host lock | `scripts/start-nrepl.ps1` |
| `.local/session/` の VHD・image cache | WSLc レシピまたは smoke 検査の初回実行 |
| `.calva/` の REPL 出力 | Calva が生成。共有画面の制約は接続ガイドを参照 |
| 対象リポジトリ内の `.local/observations/` | 実観察の正本。過去の記録は再生成できないため、別途退避したEDNから復元する |

.NET の依存と解決結果は `.csproj`・`packages.lock.json`、SDK は `global.json`・bootstrap に残す。
共用 JDK は `java.json` と bootstrap に残す。
ブラウザー側は `shadow-cljs.edn`・`package.json`・`package-lock.json` で管理し、再開操作はそれぞれのレシピへ残す。
`browser-repl/` とアプリ配下の生成物は各 README を参照。個人設定・認証情報は Git に含めず、共有用の `.vscode/settings.json` は含める。

観察EDNの所有先・退避・復元は[観察記録のclone後の引継ぎ手順](OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)を正本とする。

### SDK hostの確認範囲

ルートの host は、同じ Windows・WSL 環境上の別フォルダーで、空の SDK／NuGet／VHD からの再作成と Linux 実行を確認済み。
Calva／MCP の評価・オブジェクト保持・例外後の継続、接続保持中の host 終了と再起動も確認した。詳細は [接続ガイド](CALVA_CLR.md)。

新しい PC への導入、CLI 側の既存 container の SDK 管理、異常終了時の後始末、image 取得を含む全体の timeout・キャンセルは未検証または未実装。このSDK経路の制約と、後続のCLI経路で確認した範囲を区別する。
GUI、Roslyn/MSBuild の活用、Linux 上の .NET は今後の候補。Web 実験の確認範囲はアプリの README に置く。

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
| [HostReadiness.cs](../HostReadiness.cs) | PowerShellとCLRで共有するHTTP／PostgreSQLの判定、期限、再試行、対象ID固定、上限付き履歴 |
| [scripts/invoke-host-process.ps1](../scripts/invoke-host-process.ps1) | PowerShellから同じC#実行部品を呼び、型付きの結果を返す入口 |
| [scripts/invoke-readiness.ps1](../scripts/invoke-readiness.ps1) | REPLやlabのSDKビルドに依存しない、準備完了確認のPowerShell入口 |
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

[notebooks/readiness.clj](../notebooks/readiness.clj) の `ns` を評価し、`comment` のロード用フォームから順番に試す。
2026-12-19に判定・待機を共通C#部品へ移した。`HostReadiness.cs`を含むhostが必要なので、追加前から動く共有REPLでは保持値を確認してから再ビルド・再接続する。新しくJoyrideから起動したhostではそのまま使える。
`postgres-plan`・`http-plan`・`wait-ready!`の引数と基本の結果キーは維持し、Clojure側は計画と結果の変換だけを行う。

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

共通部品では`:status`に`:succeeded`・`:skipped`・`:failed`・`:timed-out`を返す。
各確認の`:retryable?`は未準備時に再確認できる条件、`:retried?`は実際に次の確認を行ったかを表す。以前の`:retry?`はこの2項目へ置き換えた。
成功した確認は両方false。期限切れ直前の未準備は`:retryable? true`でも`:retried? false`となる。
期限を超えてから届いた成功応答より、全体の時間切れを優先する。最後の応答と全体の終了状態を別々に読む。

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

WSLcコンテナを動かさない準備完了確認の検査は、後述の[共通入口B1/B2](#準備完了確認の共通入口b1b2)を使う。上のCLI検査は実際の一覧・inspectを読む別の検査。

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

2026-12-19、次の範囲をlab単独での共通入口・結果・検査の整備とした。利用側への追加適用は後から追随できる。下表1〜3の最初の範囲はB1/B2として実装・検査した。4〜5は未着手。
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

### 共通化で決めたことと利用側への適用判断

- **PowerShellへの入口（採用済み）**：`invoke-readiness.ps1`を追加し、`HostReadiness.cs`の判定・待機・再試行をClojureと共有する。既存の`HostProcess`を使う実行部は呼出し側で接続する。PowerShellにはREPL・lab SDK・NuGetの準備を要求しない。同じ待機処理を二つ維持する構成を避けた。
- **結果の読み方（採用済み）**：指定条件、実際の応答、全体の終了理由、最後の確認理由を保持し、`:retryable?`と`:retried?`を分けた。成功したHTTP応答に再試行を示すtrueを残さない。
- **利用側の既存挙動との違い（追随時）**：利用先の期限・間隔・待機省略・失敗時ログ・例外の扱いは、利用側へ適用する際に対照する。既存側がinspect失敗を再試行していても、現在のレシピは即時終了するため、置換時の判断が必要。
- **確認の範囲**：コンテナ稼働、DB接続受付、HTTPの指定ステータス、認証や業務操作の成功を別の条件として扱う。今回の302成功は明示した応答条件を満たしたもの。

公開するのは共通の契約・検査・適用の要点。対象名・接続設定・個別スクリプトの対応表・実ログは利用側で管理する。
共通部品の受入れはlab単独の検査とXTDBでの最小適用で行い、利用側の採用完了と分ける。EDNの本線やブラウザー探索は独立して進められ、この表全体の完了を前提にはしない。

## 準備完了確認の共通入口（B1/B2）

`HostReadiness.cs`が検査条件の検証・HTTPとPostgreSQLの判定・対象ID固定・期限付き待機・履歴保持を担当する。
CLIの実行は型付きdelegateで受け、通常は既存`HostProcess.Run`へ接続する。模擬検査ではdelegateだけを差し替える。
PowerShellは`Add-Type`で同じソースを読み、ClojureCLRはhostに含めてビルドした同じ型を呼ぶ。Clojure側には待機や再試行の別実装を残していない。

### PowerShellから使う

```powershell
$labRoot = 'C:\dev\wslc-clr-lab'
$result = & "$labRoot\scripts\invoke-readiness.ps1" `
    -Url 'http://127.0.0.1:8080/health' -ExpectedStatuses @(200) `
    -TimeoutMs 5000 -IntervalMs 250 -ProbeTimeoutMs 1000
$result | Select-Object Status, Ok, Reason, TimedOut, Attempts, ElapsedMs
$result.LastCheck
$result.Observations
```

URLは呼出し側が決める。例の8080番でサーバーを起動する処理はない。
HTTPはリダイレクト・Cookie・既定の認証情報を使わず、応答ヘッダーまでで判定する。本文・アプリの初期化・ログインの成功は別の条件とする。

PostgreSQLは`-Container`を指定すると専用の引数セットになる。
`-DatabaseHost`・`-Port`・`-User`・`-Database`・`-Executable`で利用側の条件を渡す。
既定値は`127.0.0.1:5432`・`postgres`・`postgres`・`wslc.exe`。指定対象をinspectし、稼働中だけ確認したIDへ`pg_isready`をexecする。
自動起動、SQL実行、対象の選び直しは行わない。停止中は`Status = skipped`・`Reason = container-not-running`となり、execの終了コードを持たない。

戻り値はC#の`ReadinessResult`。CLI起動の失敗や非ゼロ終了も失敗結果として保持し、不正な計画は実行前に例外で拒否する。
初回の`Add-Type`の時間は`ElapsedMs`へ含めず、同じPowerShell内では読み込んだ型を再利用する。ソース更新後は新しいPowerShellで試す。
呼出し場所はlab外でもよく、ソースの配置はスクリプト自身から解決する。PowerShell入口から共有REPLを起動しない。

### 既存の結果と寿命の対応

既存API全体の戻り値を一度に変更せず、意味と所有する資源を揃えて読む。

| 操作 | 成功・未実行・失敗の読み方 | 期限・中止・停止対象 |
| --- | --- | --- |
| 単発Windows実行 | `ExitCode`と`TimedOut`。非ゼロも出力付きの結果 | 実行したWindowsクライアントとその子を回収。コンテナは停止しない |
| 状態確認付きexec | `executed?`と`reason`で見送りを区別し、実行時はCLIの終了コードを読む | 事前inspectとexecの期限は別。CLIの取消しはサーバー処理の取消しを保証しない |
| 状態待機 | `matched`・`timeout`・inspect失敗・対象変更を区別 | 期限付きinspectと確認間隔。対象の起動・停止はしない |
| 末尾ログ | 取得を行ったか、CLIが成功したか、空出力かを区別 | 単発クライアントのみ。ログの削除や追従はしない |
| ログ追従 | 処理中の`ok?`はnil。完了・失敗・明示中止を区別 | ハンドルを保持し、明示停止でクライアントを回収。コンテナは停止しない |
| 準備完了待機 | `succeeded`・`skipped`・`failed`・`timed-out`。最後の確認理由も別に読む | 全体期限と1回の上限。inspectとexecへ残りの予算を配分。同期APIで、外部からの中止APIは今回追加していない |

準備完了待機の履歴は32件までで、捨てた件数を保持する。正常・異常終了時ともHTTPのresponse/client/handlerを回収する。
独自delegateは渡された実行期限を守る契約とする。OSのプロセス終了・出力回収等により返却が期限を超えることはあり、期限後の成功を全体成功とはしない。
inspectのstdout全体は結果に残さず、ID・名前・状態と終了情報だけを選ぶ。実際の接続先・環境・ログは利用側で管理する。

### 検査と2026-12-19の結果

```powershell
# 新しいPowerShellで実行。模擬CLIと一時HTTPのみで、WSLcは呼ばない。
.\checks\readiness-common.ps1
# 新しい型を含むCLR hostをビルドする。
.\dotnet.ps1 build --no-restore
```

共有`clr`での模擬検査：

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/checks/readiness-common.clj")
(wslc-clr-lab.readiness-common-check/check!)
```

HTTPを個別に再確認する場合は、別のターミナルで`checks/fixtures/readiness-http.ps1`を起動し、表示されたURLを`checks/readiness.clj`の`http-check!`へ渡す。
`/recover`は最初の503から200へ回復する。検査ごとのクエリ識別子で状態を分け、再実行できる形にした。
終了後はターミナルでCtrl+C。全体のHTTP検査では遅延応答の要求が残り得るため、fixtureを再起動してから再検査する。
`postgres-check!`は実在する稼働中・終了済み対象を引数で明示した場合だけの任意検査。検査ファイルのロードだけではどの検査も実行しない。実WSLcの追加検証は次節に記録する。

- C#の模擬検査35項目が成功。停止中のexec見送り、inspect失敗・形式不備、ID固定・対象変更、exit127、実行例外、期限、履歴上限と実際の再試行、計画のsnapshot、引数検証を確認した。
- PowerShell入口をlab外の作業フォルダーから呼び、200、本文を読まないこと、503→200、503の時間切れ、302非追従・明示受入れ、切断、遅延、実行ファイル不存在を確認した。
- 復帰した共有Calvaの`clr`で模擬検査5テスト・77項目が成功。Clojure側の引数変換、範囲外の整数を切り詰めないこと、各結果への対応を確認した。
- 共有CLRでも同じ一時HTTPの対照検査を実行し、`[503 200]`・`:retried? [true false]`の回復例を保持した。単発CLRプロセスでの検査も成功している。
- ルートhostのビルドは警告・エラー0。この模擬・HTTPの検査ではWSLc CLI・コンテナ・業務DBは使わず、HTTP fixtureは検査後に回収済み。

共有Calvaの入口とhostが一時的に不在となった間は単発CLRで検証し、その後利用者が接続を復帰してから共有REPLでも確認した。
今回の部品整備中に利用側リポジトリの変更や追加適用は行っていない。次の適用先は計画CのXTDB評価とし、必要な資源と実行範囲を別に選ぶ。

### 実WSLcによる追加確認（2026-12-19）

利用者が「コンテナを停止し続ける必要はなく、必要なら起動してよい」と明示したため、B2を専用の一時コンテナでも確認した。
通常ユーザーの既存CLI sessionで、ローカルの`postgres:16` imageから2件を新規作成した。実行版はPostgreSQL 16.15で、試験に使ったローカルimage IDは`sha256:275447c94b11b151decd1f29877965301d5a77032037c46de93d990f739f00a9`。
これは当該PCの検証記録であり、可変タグ`16`やこの版を新しい環境の採用版として固定するものではない。

両方とも専用の所有ラベルを付け、ネットワークは`none`、ホスト側ポートは非公開、データ領域はtmpfs、メモリー256MiB・CPU1とした。既存のホストフォルダー・volumeを接続していない。
一方を空のPostgreSQLとして起動し、もう一方は`/bin/true`を実行して正常終了させた。認証情報は当該試験用に生成し、業務DBへの接続や業務SQLの実行は行っていない。

| 実条件 | PowerShell・共有CLRで確認した結果 |
| --- | --- |
| PostgreSQL稼働中・5432番 | `succeeded`／`ready`、最後の確認は`accepting-connections`・終了コード0。共有CLRでは1回・955ms。再試行関連の値は両方false |
| コンテナ終了済み | `skipped`／`container-not-running`。状態は`exited`で、起動やexecをせず、execの終了コードも返さない |
| 同じ専用コンテナの閉じた1番ポート | `timed-out`／`timeout`。途中の`pg_isready`終了コード2を保持し、再試行後に全体期限で終わる |
| 存在しない試験用の対象名 | `failed`／`inspection-failed`。execをせず1回で終了 |

共有CLRではレシピの結果をVarに保持してassertで照合し、実際のinspectのIDとexecの対象IDの一致も確認した。
時間に依存する試行回数は両入口で同じとは限らない。終了理由・取得した情報・未実行の区別を対照した。
最終試行がCLIの時間切れになった場合、そのクライアントの終了コードをPostgreSQL自身の判定コードとみなさず、`timed-out?`と併せて読む。

確認後は作成時のID・名前・所有ラベルを照合して今回の2件だけを停止・削除した。既存7件はID・名前・状態が検証前と一致し、検証後も全件停止中だった。
PowerShellの結果・資源台帳・照合結果はGit対象外の`.local/readiness-wslc-*/`に残した。
共有REPLの`wslc-clr-lab.readiness-demo`には`pg-live-ready`・`pg-stopped-ready`・`pg-unready`・`pg-missing`を残している。これらは検証時の記録であり、試験用コンテナはすでに削除済み。

### 未コミット変更のレビューと再検査（2026-12-20）

共通C#部品、PowerShell入口、Clojure変換、模擬・HTTP検査、ビルド対象と利用案内を、変更前の準備完了待機と照合した。
対象IDの固定、inspectとexecの予算配分、期限後の成功の扱い、停止中の見送り、失敗理由、履歴上限、引数検証を確認した。`:retry?`の置換と、共有hostの再ビルドが必要になる変更は上記の案内に明記している。
全体計画のB2も、準備完了待機には外部中止APIを追加していないことを明確にした。

- 共有REPLのバイナリを置き換えず、別の出力先で現在のソースをビルドし、警告・エラー0。
- 新しいPowerShellでC#模擬35項目とPowerShell入口のHTTP検査が成功。
- 現在のソースからビルドした別CLRプロセスと共有Calvaの`clr`で、模擬5テスト・77項目が成功。
- 共有CLRでも専用の一時HTTPに対し、200・本文非読取り・503→200・302非追従と明示受入れ・切断・遅延を再確認した。

一時HTTPは停止・回収し、共有REPLは停止していない。今回、実WSLc・業務DB・利用側リポジトリの操作は行っておらず、実WSLcの結果は前節の検証記録と区別する。
