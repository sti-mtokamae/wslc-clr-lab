# WSLc上の専用XTDBをWindowsのClojureCLRから確認する

公開可能な定数1行で、コンテナ稼働、XTDB起動完了、PostgreSQL接続、SQL応答を順に確認する。専用の単発ClojureCLRプロセスを使うため、既存のCalva hostへの依存追加や再起動は不要。

## 採用構成

公式安定版XTDB **2.2.1** のstandalone構成を1コンテナで使う。公式タグ `ghcr.io/xtdb/xtdb:2.2.1` の取得時digestは `sha256:9d16fd47d212872de8da490830a0943079c2cf415222af2585ac4d8019f8368c`。起動スクリプトはLinux amd64のイメージIDを照合してから `--pull never` で作成する。PostgreSQL互換サーバーは5432、備え付けのヘルスチェックは8080を使い、ホスト側は両方ともIPv4 loopbackに限定する。別のDBやbrokerは不要。

上限はCPU 2、メモリ3 GiB、JVM heap 1 GiB、direct memory 1 GiB。これは定数問合せ用の設定であり、製品の最低要件や本投入時のサイジングとしては扱わない。Windows側はlabの.NET SDK、ClojureCLR 1.12.6、専用プロジェクトに固定したNpgsql 10.0.4を使う。SQLの読取りと今後の書込みを同じPostgreSQL互換接続で扱える。Flight SQLはArrow転送やバルク投入の候補で、この1行には追加の経路を必要としない。

2026-12-25 JST確認。[公式リリース](https://github.com/xtdb/xtdb/releases/tag/v2.2.1)、[公式イメージとDocker手順](https://docs.xtdb.com/intro/installation-via-docker.html)、[構成](https://docs.xtdb.com/ops/config.html)、[監視とヘルスチェック](https://docs.xtdb.com/ops/config/monitoring.html)、[公式Npgsql例](https://docs.xtdb.com/drivers/csharp.html)、[SQLの版取得関数](https://docs.xtdb.com/reference/main/stdlib/other.html)、[Npgsqlパッケージ](https://www.nuget.org/packages/Npgsql/10.0.4)。

## 起動と確認

labルートのPowerShell 7で実行する。SDK未配置なら[既存のSDK準備手順](../../docs/CALVA_CLR.md#ルートclr-hostの最小準備起動接続)を参照する。WSLcの一覧から利用を許可されたセッションの表示名を選ぶ。既存サービスの公開ポートと競合しない2ポートを指定する。所有GUIDは初回に生成してローカルに控え、後のStatus、停止、再開にも同じ値を用いる。

```powershell
wslc system session list --verbose
$session = Read-Host '対象WSLcセッションの表示名'
wslc --session $session list --all
wslc --session $session pull ghcr.io/xtdb/xtdb:2.2.1

# 初回に生成し、再実行には同じ値を使う。
$owner = [guid]::NewGuid()
$target = @{
    Session = $session
    Name = 'wslc-clr-lab-xtdb-smoke'
    Owner = $owner
    SqlPort = 15432
    HealthPort = 18081
}
$recipe = '.\app-projects\xtdb-smoke\xtdb.ps1'
$client = '.\app-projects\xtdb-smoke\XtdbSmoke.csproj'

.\dotnet.ps1 restore $client --locked-mode
.\dotnet.ps1 build $client --no-restore
& $recipe -Action Start @target
& $recipe -Action Wait @target
.\dotnet.ps1 run --project $client --no-build -- ready $target.SqlPort
.\dotnet.ps1 run --project $client --no-build -- query $target.SqlPort
```

`$session` は一覧から選んだ表示名、`$owner` は初回の `[guid]::NewGuid()` で得た値。イメージ取得は初回に行う。既存コンテナは所有ラベル、イメージID、構成ハッシュが一致する場合に再利用する。異なる所有・構成や、読取りエラーがあれば停止し、別名での作成や失敗原因の確認に進む。

各段階の成功は、順に `Running = True`、`/healthz/started` のHTTP 200、PostgreSQL接続開始の `:ready`、SQL結果の `{:status :ok, :answer 42, :xtdb-version "2.2.1"}`。SQLは `SELECT 42 AS answer, current_setting('xtdb.version') AS xtdb_version`。ClojureCLRの [query.clj](query.clj) がNpgsqlで送信し、列値と1行だけであることを確認する。準備待ちの期限は60秒。接続先不在や期待値不一致でCLRクライアントは標準エラーを出し、終了コード1を返す。

## 保存・診断・終了

- `& $recipe -Action Status @target` で稼働状態、イメージ、資源上限、マウントを確認する。公開設定は作成後・起動前にも検査する。CLIの一覧失敗を対象なしと扱わない。
- `& $recipe -Action Logs @target` で所有コンテナの末尾100行を得る。`-LogPath` に呼出し側の保存先を指定でき、既存ファイルは上書きしない。詳細ログの保存先には各利用側のGit対象外領域を指定する。
- 省略時は公式イメージが `/var/lib/xtdb` に割り当てる匿名ボリュームを使う。公式構成はトランザクションログを `log/`、保存データを `buffers/` に置く。呼出し側で管理する場合は、新規作成時に `-DataDirectory` で準備済みの絶対ディレクトリを指定する。WSLcから書込み可能で、イメージの非rootユーザー（UID 20000）が書き込める場所を用意する。既存のデータや業務接続をこのsmoke用に割り当てない。
- `& $recipe -Action Stop @target` は所有ラベルとイメージIDを検査し、対象IDを指定して停止する。停止してもコンテナ、ボリューム、ローカルに保存したログは保持される。匿名ボリュームは別コンテナで自動再利用されない。削除を伴う復旧やデータ置換は別操作として扱う。

## 2026-12-25の実機確認

WSLc 3.0.5で所有付きの専用コンテナを稼働させ、WindowsのSQL・ヘルスチェック待受がloopbackに限られることを確認した。起動直後のヘルスチェックは再試行してHTTP 200に到達。単発のWindows ClojureCLRで `:ready`、続いて値42とXTDBの版2.2.1を1行受け取った。空きloopbackポートへの接続は拒否され、クライアントは終了コード1を返した。異なる所有GUIDで既存コンテナの操作入口が拒否されることと、指定先への診断ログ保存も確認した。

初回のサンドボックス内WSLc照会はVHDへのアクセス拒否。通常ユーザー側のセッション照会・イメージ取得・起動とループバック実機検査は承認付きで実施した。コンテナは次回用に稼働状態で残した。データ投入、停止・再開後のデータ照合、呼出し側データディレクトリの書込み、別PCでの再現は未検証。後続のデータ検証では、先に保存先と接続の公開範囲を決め、対象データの版を識別できる最小の投入と取得を追加する。

## ローカル共通XTDBでの公開サンプル

[WSLcの状態待機レシピ](../../notebooks/wslc_wait.clj) を正本とし、`ExplorationSample.cs` の投入処理が種類・名称・正本へのリポジトリ相対パス・正本ファイルのSHA-256を記録する。依存は既存のlocked restoreを使用する。上のビルド手順を済ませてから、起動済みの共通インスタンスを明示指定する。接続プロファイルはGit対象外に置き、Session・Name・Owner・SqlPort・HealthPort・DataDirectoryを記載する。

```powershell
& .\app-projects\xtdb-smoke\invoke-sample.ps1 -Action Put -TargetFile $localProfile
& .\app-projects\xtdb-smoke\invoke-sample.ps1 -Action Get -TargetFile $localProfile
```

投入先は今回割り当てた `lab_exploration_sample` に固定し、キーに所有元 `wslc-clr-lab` とローカルIDを含める。新規のときだけ書き込み、同一内容は `unchanged`、同じキーで異なる内容はエラーにする。テーブル分離は今回の既存データを移行せず同居を検証するための選択。所有元と正本は取得結果から識別できる。共有テーブルの設計や横断検索は次の検討とする。

2026-12-25に、別の所有元のデータがある同一インスタンスで投入・取得・再投入を確認した。衝突試験では別の所有元と同じローカルIDを `-LocalId` に指定し、既存回答と投入記録が一致した。未登録キーは `not-found`、接続拒否はエラーになった。接続プロファイル、混在DB、非公開結果、詳細ログはローカルに保存する。loopbackとテーブルの分離は、同じインスタンスに接続できる利用者間の閲覧制限にはならない。
