# Windows／WSLc の実行・観察パーツ

別リポジトリの開発環境から利用できる、Windows側の支援パーツを育てる記録。
共通処理の実装・確認結果はこの文書、利用先の構成・対象名・適用結果は利用先の文書に残す。

## 現在地

2026-12-17、最初の範囲として既存 `wslc.exe` の一覧・inspectをWindowsのClojureCLRから読む入口を追加した。
CLIを実行するユーザーのsessionを使い、SDKの専用sessionは作成しない。
状態確認付きの単発execも追加し、既存の共有Calva接続から検査済み。利用者も停止中の見送りと稼働中の単発実行を個別に確認した。
他リポジトリの既存スクリプトは置換せず、コンテナ起動・停止は行わない。
続く期限付き状態待機も共有Calvaで検査済み。利用者も停止中の時間切れと稼働中の即時一致を個別に確認した。

| 配置 | 責務 |
| --- | --- |
| [HostProcess.cs](../HostProcess.cs) | シェルを介さないWindowsプロセス実行。引数配列、終了コード、stdout／stderr、タイムアウト、所要時間 |
| [notebooks/wslc_cli.clj](../notebooks/wslc_cli.clj) | 実行計画・結果をClojureの値に変換し、WSLcのJSON読取りと状態確認付きexecを行う。対話用フォームもここに置く |
| [checks/host-process.ps1](../checks/host-process.ps1) | 引数・出力・失敗・タイムアウトの検査。WSLcの資源を使わない |
| [checks/wslc-cli.clj](../checks/wslc-cli.clj) | 実際のCLI sessionで一覧とinspectを照合する読取り検査 |
| [checks/wslc-exec.clj](../checks/wslc-exec.clj) | 対象を引数で明示して行う、停止中・対象不明の見送りと稼働中のexec検査 |
| [notebooks/wslc_wait.clj](../notebooks/wslc_wait.clj)・[checks/wslc-wait.clj](../checks/wslc-wait.clj) | 起動・停止を行わず、期限内に指定状態を観測できるか確認するレシピと検査 |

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

## 境界と次の範囲

- CLIのsessionはWindowsユーザーに依存する。別ユーザーのサンドボックスでは、通常ユーザーの既存sessionを参照できない場合がある。
- タイムアウト時は起動したCLIプロセスとその子を終了する。コンテナやサーバー側の操作完了・取消しを保証するものではない。
- 現在は同期呼出しで、対話中のキャンセル・ログの逐次配信・出力量の制限は未実装。
- 対象コンテナの自動起動・作り直し、SDKへの管理移行は行わない。

単発execと期限付き状態待機の最初の機能確認は一区切り。次の候補はログ・キャンセルと用途別の準備完了判定。
利用側の既存スクリプトと小さな単位で対照してから、共通処理の呼出しへ置き換える。
ブラウザー探索の計画は [browser-replの次の実験](../browser-repl/README.md#次の実験) で管理する。
