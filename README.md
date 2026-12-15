# WSLc / .NET / ClojureCLR lab

.NET の既存機能を ClojureCLR から使い、開発者と AI が同じ REPL で値・オブジェクト・処理を観察しながら組み立てる実験環境。
依存管理は `.csproj` + NuGet + MSBuild。C# は型や非同期処理などの接続を補う。

## 構成

| 対象 | 役割・入口 |
| --- | --- |
| ルートの [WslcClrLab.csproj](WslcClrLab.csproj) | Windows の .NET から WSLc 公式 SDK を操作する host |
| [notebooks/](notebooks/) | WSLc の前提確認・session・Linux 実行のレシピ |
| [browser-repl/](browser-repl/README.md) | 共用の ClojureScript／shadow-cljs 基盤。既存ページの DOM・JavaScript を REPL から操作 |
| [app-projects/clr-star-bridge/](app-projects/clr-star-bridge/README.md) | Razor・Datastar を使う Web 実験。固有の準備・起動・レシピ・検査はアプリの README に記載 |
| [app-projects/pleasanter-lab/](app-projects/pleasanter-lab/README.md) | Pleasanter の調査・起動支援と同一プロセスの ClojureCLR REPL。専用ファイル・実行環境を集約 |
| [docs/CALVA_CLR.md](docs/CALVA_CLR.md) | Calva／Joyride の導入、共有 REPL の操作と制約 |

`app-projects/` は .NET／ClojureCLR アプリの置き場。各アプリに依存・ロックファイル・起動処理・README を置き、SDK と NuGet キャッシュを lab 内で共有する。
ルートの host はアプリ配下の C# をビルド対象に含めない。
別リポジトリを clone する場合は、配置先だけ `.gitignore` で除外し、clone 元と再作成手順を残す。

## 初回準備

Windows x64・PowerShell 7 が必要。SDK・NuGet の初回取得にはネットワーク接続を使う。
公式 zip の SHA-512 を確認して専用 `.dotnet/` へ展開し、システムの PATH は変更しない。

```powershell
git clone https://github.com/sti-mtokamae/wslc-clr-lab.git C:\dev\wslc-clr-lab
cd C:\dev\wslc-clr-lab
.\scripts\bootstrap.ps1
```

ローカル SDK は 10.0.405（runtime 10.0.16）。版は [global.json](global.json)、取得先・SHA-512 は [bootstrap.ps1](scripts/bootstrap.ps1) で管理する。
[dotnet.ps1](dotnet.ps1) はこの SDK と `.local/nuget/` を使う呼出し口。環境変数の変更は呼出しプロセス内に限る。
以後のアプリ固有の準備は各 README に従う。

### ルートの WSLc 操作用 host

WSL/WSLc を事前に導入する。bootstrap は WSL を導入しない。
依存は ClojureCLR 1.12.6・WSLc SDK 3.0.5。WSLc SDK の session は、普段の `wslc` CLI の session とは別に扱う。

```powershell
.\dotnet.ps1 restore --locked-mode
.\dotnet.ps1 build --no-restore
.\dotnet.ps1 run --no-build -- --probe
```

`--probe` は前提条件の確認。Linux container/session を使う検査は後述。
Web アプリの準備は [CLR Star Bridge の README](app-projects/clr-star-bridge/README.md#初回準備と起動) を参照。

## 対話する

Calva の入口は [接続ガイド](docs/CALVA_CLR.md)。`C:\dev` を開いたまま、対象ソースから
**Joyride: Run User Script → repository_repl.cljs** を実行し、用途に合う接続を選ぶ。
リポジトリ固有の設定は lab 内に置き、親 workspace の設定変更は要求しない。

ルートの WSLc 用 session は `clr`。REPL で保持する値はそのプロセス内の状態とし、再開に必要なフォームはレシピへ残す。
[connection.clj](notebooks/connection.clj) で前提を確認し、[session.clj](notebooks/session.clj) で Linux を操作する。
`run-linux` は専用 session と一時 container を使い、終了後も結果オブジェクトを REPL へ残す。

```clojure
(load-file "notebooks/session.clj")
(def result (wslc-clr-lab.session/run-linux "/bin/uname" "-s"))
[(.ExitCode result) (.StandardOutput result) (.StandardError result)]
```

nREPL host の終了は、Linux 操作が返った後に `(WslcClrLab.Lab/Stop)`。
コンソール REPL は `.\dotnet.ps1 run --no-build` で起動し、終了には `(System.Environment/Exit 0)` を使う。
Web アプリの session・操作・終了方法はアプリの README を参照。

## 検査

WSLc の正常終了・失敗終了・結果取得を検査する。container/session の起動と、初回は Alpine image の取得を行う。

```powershell
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/smoke.clj")'
```

nREPL の終了・再起動だけを検査する場合は次を使う。専用の検査用 host を起動し、Linux は起動しない。

```powershell
.\checks\nrepl-lifecycle.ps1
```

## ローカルデータと再作成

| Git 対象外のデータ | 再作成方法 |
| --- | --- |
| `.dotnet/` | `scripts/bootstrap.ps1` |
| `.local/nuget/`・`.local/dotnet-home/` | 各 `.csproj` の `restore --locked-mode` |
| `bin/`・`obj/` | 各プロジェクトのビルド |
| `.local/nrepl-app/`・`.nrepl-port`・host lock | `scripts/start-nrepl.ps1` |
| `.local/session/` の VHD・image cache | WSLc レシピまたは smoke 検査の初回実行 |
| `.calva/` の REPL 出力 | Calva が生成。共有画面の制約は接続ガイドを参照 |

依存と解決結果は `.csproj`・`packages.lock.json`、SDK は `global.json`・bootstrap、再開操作はレシピに残す。
アプリ配下の生成物は各 README を参照。個人設定・認証情報は Git に含めず、共有用の `.vscode/settings.json` は含める。

## 確認範囲

ルートの host は、同じ Windows・WSL 環境上の別フォルダーで、空の SDK／NuGet／VHD からの再作成と Linux 実行を確認済み。
Calva／MCP の評価・オブジェクト保持・例外後の継続、接続保持中の host 終了と再起動も確認した。詳細は [接続ガイド](docs/CALVA_CLR.md)。

新しい PC への導入、CLI 側の既存 container の SDK 管理、異常終了時の後始末、image 取得を含む全体の timeout・キャンセルは未検証または未実装。
GUI、Roslyn/MSBuild の活用、Linux 上の .NET は今後の候補。Web 実験の確認範囲はアプリの README に置く。

## ライセンス・参考

コードと文書は [MIT License](LICENSE)。依存パッケージや image はそれぞれのライセンスに従う。

- [WSLc 公式 API 概要](https://learn.microsoft.com/en-us/windows/wsl/wsl-container/)
- [WSLc 公式 C# サンプル](https://github.com/microsoft/WSL/tree/master/doc/samples)
- [ClojureCLR を .NET へ組み込む](https://github.com/clojure/clojure-clr/wiki/Using-ClojureCLR-in-a-C%23-project)
