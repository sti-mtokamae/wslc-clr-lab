# WSLc / .NET / ClojureCLR lab

Windows側の.NETからWSLcを操作し、ClojureCLRの同じREPLでオブジェクトと結果を保持・観察する独立した試作。
このリポジトリのソースと手順だけで準備できる構成を目指す。

まず操作と対話の接点を確かめる。GUI、Roslyn/MSBuildによるプロジェクト解析、Linux側.NETアプリは今後の候補で、まだ実装していない。

## 構成

```text
Windows: .NET host + embedded ClojureCLR REPL
  ├─ Clojureの式 → WSLc公式SDKの型・session・containerを操作
  └─ C#の小さな部品 → プロセスの出力イベント・終了コードを結果へ変換
         ↓ Microsoft.WSL.Containers（C#/WinRT）
独立したWSLc SDK session
  └─ Linux container: Alpineのコマンドを実行
```

WSLcを動かす処理は `wslc.exe` や既存PSスクリプトを呼ばず、公式SDKを直接使う。
PowerShellはローカルSDKの導入と `dotnet` 呼出しの便宜だけに使う。
SDK sessionと、普段の `wslc` CLIが使うsessionは同じものとして扱わない。

| ファイル | 役割 |
| --- | --- |
| [WslcClrLab.csproj](WslcClrLab.csproj)・[packages.lock.json](packages.lock.json) | NuGet参照と解決済み依存の固定 |
| [global.json](global.json) | Windows x64 .NET SDKの版 |
| [Program.cs](Program.cs) | ClojureCLRを組み込むhostと、出力・終了コードを集める小さなC#部品 |
| [notebooks/connection.clj](notebooks/connection.clj) | CLRとWSLcの型・前提条件を確認するレシピ |
| [notebooks/session.clj](notebooks/session.clj) | Clojureからsession・containerを作成し、Linuxコマンドを呼ぶレシピ |
| [checks/smoke.clj](checks/smoke.clj) | 正常終了と失敗終了の実接続検査 |
| [checks/nrepl-lifecycle.ps1](checks/nrepl-lifecycle.ps1) | 接続を保持した nREPL の終了と再起動の検査 |
| [scripts/start-nrepl.ps1](scripts/start-nrepl.ps1)・[dev/nrepl.clj](dev/nrepl.clj) | Calva 接続用 CLR nREPL の起動と localhost 固定 |
| [scripts/joyride/repository_repl.cljs](scripts/joyride/repository_repl.cljs) | 開いているファイルの所属リポジトリから Calva 設定を読む共通入口 |
| [scripts/install-joyride-launcher.ps1](scripts/install-joyride-launcher.ps1) | 共通入口を Joyride のユーザースクリプトとして配置 |
| [docs/CALVA_CLR.md](docs/CALVA_CLR.md) | Calva での接続手順・実測結果・未検証の範囲 |

## 初回準備

Windows x64・PowerShell 7・WSL/WSLcが必要。検証環境はWSLc 3.0.5.0。
WSL/WSLc は事前に導入する。このリポジトリの bootstrap は .NET SDK のみを準備する。
Calva を使う場合は Windows 側の VS Code と Calva 拡張を用意する。AI からの接続には別途 Backseat Driver の設定が必要。
SDK・NuGet・Alpine image の取得にはインターネット接続が必要。
Windows側にシステム全体の.NET SDKを追加せず、公式zipのSHA-512を検証して `.dotnet/` に展開する。
NuGet package、CLI設定、WSLc SDKのVHDは `.local/` に置く。これらと `bin/`・`obj/` はGit管理外。
ユーザーやマシンのPATHは書き換えない。

```powershell
git clone https://github.com/sti-mtokamae/wslc-clr-lab.git C:\dev\wslc-clr-lab
cd C:\dev\wslc-clr-lab
.\scripts\bootstrap.ps1
.\dotnet.ps1 restore --locked-mode
.\dotnet.ps1 build --no-restore
```

`C:\dev\wslc-clr-lab` は配置例。別の場所に配置する場合も、作業ディレクトリと Calva のプロジェクトルートをリポジトリのルートに揃える。
準備後は `./dotnet.ps1 run --no-build -- --probe` で WSLc 前提条件を確認できる。
不足がある場合は WSL/WSLc の導入状態を確認する。コンテナ操作を伴う検査は下記の smoke コマンドを使う。

版は .NET SDK 10.0.405 / runtime 10.0.16、ClojureCLR 1.12.6、WSLc SDK 3.0.5。
SDKの版を更新する際は `global.json` とbootstrapの配布SHA-512をセットで更新する。
`dotnet.ps1` が設定する環境変数は呼出し元のPowerShellプロセス内だけに適用する。

## Git に含めないものと再作成方法

| 除外するもの | リポジトリに残す情報 | 初回の再作成方法 |
| --- | --- | --- |
| `.dotnet/` | `global.json`、`scripts/bootstrap.ps1` の取得先・SHA-512 | `./scripts/bootstrap.ps1` |
| `.local/nuget/`・`.local/dotnet-home/` | `.csproj`、`packages.lock.json`、`NuGet.Config`、`dotnet.ps1` | `./dotnet.ps1 restore --locked-mode` |
| `bin/`・`obj/` | ソースと `.csproj` | `./dotnet.ps1 build --no-restore` |
| `.local/nrepl-app/`・`.nrepl-port`・host lock | `scripts/start-nrepl.ps1`、`dev/nrepl.clj` | `./scripts/start-nrepl.ps1` |
| `.calva/repl.calva-repl`・旧形式の output window | Calva 接続ガイド | Calva の接続・画面表示で作成。共有画面の配置に関する注意はガイドを参照 |
| `.local/session/` の VHD・image cache | `notebooks/session.clj` の session 設定・image 指定 | 初回の `run-linux` または smoke 検査で作成 |
| `.local/` の個人用メモ・診断用ファイル | 利用に必要な手順は README と Calva ガイドに記載 | 通常の利用には不要 |

これらのローカルデータは公開準備のために削除する必要はない。
`.env`・`.env.*`・IDE のユーザー設定も除外する。本サンプルの基本動作に認証情報や `.env` は不要で、自動読込みもしない。
共有する Calva 設定 `.vscode/settings.json` は Git に含める。
`.gitignore` の確認には `git status --short --ignored`、公開対象の確認には `git ls-files --cached --others --exclude-standard` を使う。

## 対話する

REPL は必要なときに起動し、使い終わったら終了する。Var の値はそのプロセスでの対話中だけ保持される。
次回の作業は `notebooks/` のレシピを読み込んで再開する。

lab の起動処理・依存・レシピ・専用設定は、このリポジトリ内に置く。
複数の clone 先をまとめて開く横断 workspace に、lab 固有の設定追加や lab 用 workspace への切替は要求しない。
横断 workspace からの入口は、Joyride の共通ユーザースクリプトを使う。対象リポジトリのファイルを開き、**Joyride: Run User Script → repository_repl.cljs** を実行する。
初回だけ Joyride の導入と `./scripts/install-joyride-launcher.ps1` による配置が必要。共通スクリプトはユーザー領域に1本置き、リポジトリ固有の設定は各リポジトリ内に置く。
終了は、実行中の Linux 操作が返った後に `(WslcClrLab.Lab/Stop)` を評価する。
終了済みの Jack-in 端末は片付けてよい。表示用の Output、起動端末、REPL 画面ファイルの違いはガイドに記載している。
導入・操作・検証範囲と手動起動の代替手順は [Calva ガイド](docs/CALVA_CLR.md) を参照。lab 単体を開く場合の標準 Jack-in 設定も残している。

コンソールから対話する場合:

```powershell
.\dotnet.ps1 run --no-build
```

REPLで順に評価する。`user=>` などのプロンプトは入力しない。

```clojure
(Lab/Probe)
(load-file "notebooks/session.clj")
(in-ns 'user)
(def result (wslc-clr-lab.session/run-linux "/bin/uname" "-s"))
(.ExitCode result)
(.StandardOutput result)
(.StandardError result)
```

`result` は同じCLRプロセス内の `WslcClrLab.ProcessResult`。次の式でも保持され、単なる外部コマンドのJSON出力ではない。
`run-linux` は専用sessionを起動し、Alpine imageを取得、mount・公開portなしの一時containerで指定コマンドを実行する。
実行後にcontainerを停止・自動削除し、sessionを終了する。結果はREPLに残る。
初回の起動・image取得には時間がかかる。imageは `alpine:3.23` タグ指定で、digest固定は未対応。

sessionのストレージは `.local/session/storage.vhdx`（動的拡張、上限4GiB）。imageは次の実行で再利用する。
セッションのCPU設定は2、メモリは1024MiB。コマンド実行の待機上限は30秒。
image取得・session起動の処理全体に対するtimeout・キャンセルは今後の課題。

終了は、実行中の `run-linux` が返った後に次を評価する。

```clojure
(System.Environment/Exit 0)
```

これはこの試作hostのCLRプロセスを終了する。他のアプリへ組み込む場合の終了APIとしては使わない。

一式を明示的に検査する場合（container/sessionの起動・image取得を行う）:

```powershell
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/smoke.clj")'
```

nREPL の起動・終了・再起動だけを検査する場合（Linux container/session は起動しない）:

```powershell
.\checks\nrepl-lifecycle.ps1
```

検査用出力と作業ディレクトリは `.local/nrepl-check/`。独立した検査用ホストで、接続を保持したままの終了を2回確認する。

## 確認結果と次の範囲

2026-12-13、Git の公開対象のソース・設定・文書だけを別フォルダーへコピーし、生成物のない状態から再作成を確認した。
SDK の新規ダウンロード・SHA-512 検証・展開、空の NuGet 保存先からの locked restore、警告・エラー0のビルド、`--probe`、CLR 評価、smoke 検査が成功した。
新規 VHD・Alpine image から Linux 正常終了と `exit 7` の標準エラー取得まで確認し、ロックファイルも変更されなかった。
これは同じ Windows・WSL/WSLc 環境上の別フォルダーでの検証で、新しい PC への導入はまだ検証していない。

2026-12-13、Calva から CLR nREPL への Generic 接続、式の評価、CLR オブジェクトの保持、WSLc 経由の Linux 実行、例外後の評価継続まで確認した。
起動手順と custom Jack-in の設定は [Calva 接続ガイド](docs/CALVA_CLR.md) を参照。
起動スクリプト・Calva 用ポートファイルの通知・nREPL 評価・正常終了も別フォルダーで確認済み。
Joyride の Run User Script と同じコマンド入口から、横断 workspace のまま lab の `clr` REPL を起動・接続・評価・終了できた。
利用者によるメニューからの起動と、ウィンドウ再読み込み後に lab 配下の REPL ファイルが選ばれることも確認した。リポジトリごとの REPL 画面・履歴の自動分離と、補完等は未確認。
接続を保持したまま終了するとプロセスが残る問題を専用 host 側で修正し、終了コード0・ポートファイル削除・再起動を含む検査が2回連続で成功した。

2026-12-12の確認結果:

- .NET SDKを専用フォルダーへ導入し、固定版NuGet参照でビルド成功。ClojureCLRからWSLcの設定オブジェクトを直接生成できた。
- Windows側のClojureCLR REPLでVarを定義し、後続の評価でも同じプロセスID・値を確認できた。
- WSLc前提条件は不足0。Clojureから公式SDKを使い、Linux実行の終了コード0・標準出力をCLRオブジェクトで取得できた。
- `exit 7` の終了コードと標準エラーを区別して取得できた。
- 保存した `checks/smoke.clj` からの検査も成功し、終了後のsession一覧に試作sessionが残っていないことを確認。session VHDは再利用できる。
- SDKの `CpuCount` / `MemorySizeInMB` は `Nullable<UInt32>`。通常のClojure整数を代入するとcastエラーになり、`uint` 変換を明示して解決した。

まだ確認していないもの:

- 複数の実プロジェクトの同時接続、REPL 画面・履歴の分離、補完・デバッガ等の対応範囲。共通スクリプト経由の起動・接続と、Calva／Backseat Driver からの評価は確認済み。
- CLI側の既存コンテナをSDKから管理する方法、セッションの所有・再接続・異常終了時の後始末。
- 常駐運用・GUI・Roslyn/MSBuild・Linux側.NET。C#とClojureCLRの役割分担も試作を通じて見直す。

## ライセンス

このリポジトリのコードと文書は [MIT License](LICENSE)。著作権表記は `2026 sti-mtokamae`。
NuGet 依存パッケージや取得する image は、それぞれのライセンスに従う。

## 参考

- [WSLc公式API概要](https://learn.microsoft.com/en-us/windows/wsl/wsl-container/)
- [WSLc公式C#サンプル](https://github.com/microsoft/WSL/tree/master/doc/samples)
- [ClojureCLRを.NETへ組み込む](https://github.com/clojure/clojure-clr/wiki/Using-ClojureCLR-in-a-C%23-project)
- [ClojureCLRの導入](https://github.com/clojure/clojure-clr/wiki/Getting-started)
- [Microsoft.WSL.Containers 3.0.5](https://www.nuget.org/packages/Microsoft.WSL.Containers/3.0.5)
- [Clojure 1.12.6](https://www.nuget.org/packages/Clojure/1.12.6)
- [.NET 10配布情報](https://dotnet.microsoft.com/en-us/download/dotnet/10.0)
