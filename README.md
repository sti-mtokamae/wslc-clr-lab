# WSLc / .NET / ClojureCLR / ClojureScript lab

このリポジトリは、人とAIがソフトウェアを動かしながら調べ、理解し、操作するための道具を育てる実験の場。

調査では、コードを少しずつ実行して結果を確かめる対話環境（REPL）を人とAIで共有する。
例えば、ソースから処理の定義を辿り、実行中のサーバー内の値と画面の表示を照合し、操作した前後で何が変わったかを調べる。

確認できた操作は、後から再実行できるコードと手順（レシピ）として残す。
調査結果や参照ソースと結び付けておくことで、調べ直しを減らし、前回の続きから調査を再開したり、既存の処理を組み合わせて拡張したりできるようにする。

既存アプリを題材に使い勝手を確かめ、ほかのソフトウェアの調査でも使える、操作・観察・記録の共通機能へまとめる。
現在は[CLR Star Bridge](app-projects/clr-star-bridge/README.md)を主な探索対象とし、このアプリ自身でレシピの検索・実行・観察の保存・調査再開を使いながら、共通機能の不足と使い勝手を確かめる。

全体の作業計画・確認済みの範囲・次の作業は、[探索ツールの全体計画](docs/EXPLORATION_DATA_PLAN.md)を参照する。レシピの目次、観察記録、Windows／WSLc支援をどの順で育て、XTDBの評価へ組み合わせるかをまとめている。

## 登録済みのレシピを探して使う

Webから探す場合は、[CLR Star Bridgeを起動](app-projects/clr-star-bridge/README.md#初回準備と起動)して、トップページの「レシピの目次を開く」へ進む（標準のURLは`http://127.0.0.1:5091/recipes`）。同じ目次11件を検索し、実行環境・前提条件・ソースと手順を確認できる。HTTP起動後の閲覧にはREPL接続は不要。[Webの使い方](app-projects/clr-star-bridge/README.md#webで探す)も参照する。

REPLから探す手順は次のとおり。

「CLR Star Bridgeの通知を更新・観察する手順はどこにあるか」など、調査で使いたい操作を探すときは、[notebooks/recipe_catalog.clj](notebooks/recipe_catalog.clj)を開く。
アプリの調査から始める場合は、[CLR Star Bridgeの検索・再開の入口](app-projects/clr-star-bridge/README.md#レシピを探して前回の調査から再開する)からも同じ目次を使える。

1. [Calvaガイド](docs/CALVA_CLR.md)に従い、ルートのClojureCLR（session `clr`）へ接続する。
2. 開いたファイル末尾の`comment`ブロックで、ロードと`read-lab-catalog`のフォームを順に評価する。
3. 続く一覧・検索・参照先取得のフォームで、必要なレシピの説明とコードの場所を確認する。
4. 見つかった項目の`:runtime`・`:requires`を読み、その実行先のREPLでレシピを使う。

このlabの目次は[recipes/catalog.edn](recipes/catalog.edn)の1ファイル。ホスト操作・ブラウザー操作・保存再開の実演・目次自身と、CLR Star Bridgeの通知・観察・受渡し手順の計11件を登録している。
共通の入口で目次を読む操作は`clr`で行う。アプリ側の入口は`clr-star`でも利用でき、見つけたレシピは指定されたsessionで実行する。
フォームと結果の具体例は[レシピを探して使う](docs/RECIPE_CATALOG.md)を参照する。

## 構成

| 対象 | 役割・入口 |
| --- | --- |
| ルートの [WslcClrLab.csproj](WslcClrLab.csproj) | Windows の .NET から WSLc 公式 SDK を操作する host |
| [notebooks/](notebooks/) | 目次の検索、観察記録の保存・再開、WSLcの前提確認・実行などのレシピ |
| [browser-repl/](browser-repl/README.md) | 共用の ClojureScript／shadow-cljs 基盤。既存ページの DOM・JavaScript を REPL から操作 |
| [app-projects/clr-star-bridge/](app-projects/clr-star-bridge/README.md) | 主な探索対象。Razor・Datastarの表示・通知を調べ、レシピ検索・観察の保存・再開を実際に使う |
| [app-projects/clj-react-hack/](app-projects/clj-react-hack/README.md) | 共用 React オプションの単独実験。Provider 共有・Helix／UIx を確認 |
| [app-projects/pleasanter-lab/](app-projects/pleasanter-lab/README.md) | 既存 .NET アプリの探索への適用例。Pleasanter のサーバー・DB・画面を REPL から照合 |
| [docs/CALVA_CLR.md](docs/CALVA_CLR.md) | Calva／Joyride の導入、共有 REPL の操作と制約 |

### 実行環境と使用技術

.NET 側は ClojureCLR、ブラウザー側は ClojureScript から扱う。それぞれ別のプロセス・REPL session で、値や処理を操作する。
.NET 側の依存管理は `.csproj` + NuGet + MSBuild。ブラウザー側は shadow-cljs と npm を使う。
C# は型や非同期処理などの接続を補い、再評価する操作は Clojure のレシピへ残す。
Windows ホスト上に SDK・ツールをフォルダー配置し、Linux やコンテナが必要な用途には WSLc を使う。

`app-projects/` は探索の適用先と、処理や部品を REPL から組み替える実験の置き場。.NET／ClojureCLR アプリとブラウザー実験を含む。
各適用先に依存・設定・起動処理・README を置き、.NET SDK と NuGet キャッシュを lab 内で共有する。
ルートの host はアプリ配下の C# をビルド対象に含めない。
別リポジトリを clone する場合は、配置先だけ `.gitignore` で除外し、clone 元と再作成手順を残す。

### 別の開発環境から利用する

このlabは、独立した開発環境から使えるWindows／WSLc・REPLの支援パーツを育てる場としても使う。
利用側のリポジトリとは兄弟フォルダーに配置し、利用側がパス・対象コンテナ・実行条件を指定する構成を想定する。
共通の実行・観察処理はlab側、製品固有の構成・設定・レシピは利用側に置く。親フォルダーの共通設定には依存させない。
[Windows／WSLcの実行・観察パーツ](docs/WSLC_HOST_SUPPORT.md) に既存CLIの状態取得・実行・待機・ログ観察と、DB／HTTPの準備完了判定を置く。[PowerShell用の入口](scripts/invoke-host-process.ps1) を追加し、利用側の読取り処理へ選択して適用する経路を実装・対照した。
兄弟リポジトリのWSLcステータス確認から共通実行部品を呼び、既存経路とのコンテナ・イメージ一覧の一致を確認済み。
準備完了確認は[PowerShell／REPLの共通入口](docs/WSLC_HOST_SUPPORT.md#準備完了確認の共通入口b1b2)を実装し、模擬CLI・一時HTTPに加え、専用の一時WSLcコンテナでも対照検査を確認済み。WSLc上のXTDB評価への適用はこれから行う。[支援部品の次の範囲](docs/WSLC_HOST_SUPPORT.md#次の一巡の見通し)を参照。

### レシピの目次と観察結果をEDNで共有する

EDN（Extensible Data Notation）は、マップやベクター（配列に相当）などの構造を表せるテキスト形式のデータ記法。
このlabでは、レシピの説明・前提条件・参照先をまとめた小さな目次を読み、検索して元のソースを辿る入口を実装した。観察記録の保存・再読込み・比較と、レシピへの関連付けは、架空サンプルと[CLR Star Bridgeの通知前後の実観察](app-projects/clr-star-bridge/browser/OBSERVATION.md)で確認した。ほかの実観察への適用と解析データは後続の範囲とする。
実行するレシピ本体は、既存のClojure／ClojureScriptファイルに置く。

データの正本は各リポジトリ側に保持し、labから必要なものを読み合わせる。
共有する目次や知見はコードと一緒に管理し、観察・解析の実データは利用側の`.local/`等のGit対象外へ保存する。
普段の検索や再開はファイルで行い、複雑な横断分析が必要なときにWSLc上のXTDBへ投入する想定。
EDNの作業とWSLc支援部品の整備は独立して進め、両者をXTDBの起動・投入・検索・終了の評価で組み合わせる。
[レシピを探して使う](docs/RECIPE_CATALOG.md)に、統合した目次11件の読込み・一覧・検索・参照先取得と検査を置く。入口は[recipe_catalog.clj](notebooks/recipe_catalog.clj)、説明データは[recipes/catalog.edn](recipes/catalog.edn)。WindowsのClojureCLRで目次を読み、見つけたレシピは指定された実行先で使う。
[観察を保存・比較して再開する](docs/OBSERVATION_RECORDS.md)に、保存用の共通情報と本文の区別、架空サンプルでの最小実演、実観察への適用とファイルからの再開手順への案内を置く。
XTDBの利用経路はこれから実装する。[計画と次の着手点](docs/EXPLORATION_DATA_PLAN.md)を参照。

## ガイドを読む順番

最初にこの下の「初回準備」で必要なツールを確認し、[Calva ガイド](docs/CALVA_CLR.md) で横断 workspace からの起動・接続・終了を読む。
ブラウザーを扱う場合は [共用 browser-repl](browser-repl/README.md) で仕組みと基本操作を確認し、目的に合わせて次へ進む。
すべてのアプリを順番に準備する必要はない。

| 目的 | 辿るガイド |
| --- | --- |
| 探索ツールの全体計画・現在地・次の作業を知る | [探索ツールの全体計画](docs/EXPLORATION_DATA_PLAN.md) |
| 主な題材で検索→操作・観察→保存→再開を一巡する | [CLR Star Bridgeの探索入口](app-projects/clr-star-bridge/README.md#レシピを探して前回の調査から再開する) → [通知前後の実観察](app-projects/clr-star-bridge/browser/OBSERVATION.md) |
| 登録されたレシピを一覧・検索して使う | [recipe_catalog.cljのcommentブロック](notebooks/recipe_catalog.clj) → [操作手順と結果の例](docs/RECIPE_CATALOG.md) |
| 観察記録の形式・保存・比較・再開を知る | [観察を保存・比較して再開する](docs/OBSERVATION_RECORDS.md) |
| clone先で過去の観察記録を引き継ぐ | [観察記録の引継ぎ手順](docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ) |
| Webからレシピを検索してコードと手順を確認する | [CLR Star BridgeのWeb目次](app-projects/clr-star-bridge/README.md#webで探す) |
| AIを共有REPLへ接続し、MCP呼出し用の補助を準備する | [Calva・Joyride MCPの導入と接続確認](docs/CALVA_CLR.md#aiからmcpで共有replへ接続する) |
| 既存の .NET アプリを観察・操作する | [Pleasanter lab](app-projects/pleasanter-lab/README.md) → [Pleasanter browser](app-projects/pleasanter-lab/browser/README.md) |
| Pleasanter の調査結果と再確認レシピを読む | [業務作成・保存・表示の調査](app-projects/pleasanter-lab/INVESTIGATION.md) |
| Razor／Datastar で Web を組み立てる | [CLR Star Bridge](app-projects/clr-star-bridge/README.md) |
| React を REPL から扱う | [共用 React オプション](browser-repl/extensions/react/README.md) → [単独実験](app-projects/clj-react-hack/README.md) |
| Datastar と React のアイランドを組み合わせる | [CLR Star Bridge](app-projects/clr-star-bridge/README.md) → [React アイランド](app-projects/clr-star-bridge/browser/README.md) |
| WSLc SDK から Linux を操作する | この下の「ルートの WSLc 操作用 host」→ [notebooks/connection.clj](notebooks/connection.clj)・[session.clj](notebooks/session.clj) |
| 既存の WSLc CLI 環境を Windows の REPL から調べる | [Windows／WSLc支援の手順と推進記録](docs/WSLC_HOST_SUPPORT.md) → [wslc_cli.clj](notebooks/wslc_cli.clj) |

### 現在地

主な題材はCLR Star Bridge。通知更新と通知観察のレシピを目次から探し、実DOMの観察を保存・比較し、保存した記録からアプリのソースと調査手順へ戻れる。ここで調査を続け、ほかの対象でも使える共通機能を育てる。

Pleasanterでは、定義・DB・画面の照合と業務操作の初期調査を一巡した。調査結果と再確認レシピは適用例として残してあり、DBを含む確認が必要なときに参照できる。
[共用ブラウザー観察機能](browser-repl/README.md#対象を捕捉して読む)は、ページID・URL・画面キー・DOM／状態参照による有効性確認まで実装済み。自動読込み・runtime選択補助・iframe対応などの残件は[browser-replの計画](browser-repl/README.md#次の実験)で扱う。

Windows／WSLcの準備完了確認は、PowerShell・CLRの共通入口とlab単独の検査まで整えた。詳細は[支援部品の文書](docs/WSLC_HOST_SUPPORT.md)に置く。
XTDBでの横断検索・分析は未着手。ファイルで使えるA1・A2をCLR Star Bridgeの探索に適用しながら、B1・B2を組み合わせる次段階の実証を[全体計画](docs/EXPLORATION_DATA_PLAN.md)に従って進める。

## 初回準備

Windows x64・PowerShell 7 を使い、最初にリポジトリを取得する。既存の clone があれば再取得は不要。

```powershell
git clone https://github.com/sti-mtokamae/wslc-clr-lab.git C:\dev\wslc-clr-lab
cd C:\dev\wslc-clr-lab
```

.NET／ClojureCLR 側を使う場合は、専用 SDK を準備する。
公式 zip の SHA-512 を確認して `.dotnet/` へ展開し、システムの PATH は変更しない。
SDK・NuGet の初回取得にはネットワーク接続を使う。

```powershell
.\scripts\bootstrap.ps1
```

ローカル SDK は 10.0.405（runtime 10.0.16）。版は [global.json](global.json)、取得先・SHA-512 は [bootstrap.ps1](scripts/bootstrap.ps1) で管理する。
[dotnet.ps1](dotnet.ps1) はこの SDK と `.local/nuget/` を使う呼出し口。環境変数の変更は呼出しプロセス内に限る。
JVM 側は下記の共用 JDK を使う。ブラウザー側は [共用 browser-repl の初回準備](browser-repl/README.md#初回準備) で JDK と Node.js をローカルへ配置する。
ブラウザー側だけの利用なら .NET SDK の準備は不要。
React を使う場合は [React オプションの bootstrap](browser-repl/extensions/react/README.md#準備) で共用ツールと追加依存をまとめて準備する。
WSL／WSLc が必要なのはルートの SDK 操作と Pleasanter の DB 用。CLR Star Bridge と単独 browser-repl の利用には不要。
以後は使うアプリの README に従う。

### 共用 JDK

JVM Clojure と shadow-cljs 用に、Temurin JDK 25 LTS を `.local/jdk/temurin-<version>/` へ ZIP 配置する。
配布版・取得先・SHA-256 は [java.json](java.json) に固定する。PC 側の Java のインストールは不要。

```powershell
.\scripts\bootstrap-java.ps1
.\java.ps1 -version
```

[java.ps1](java.ps1) は指定 JDK の呼出し口。起動中だけ `JAVA_HOME` と `PATH` を設定し、終了・例外時には元へ戻す。
別の起動スクリプトから JVM ツールを使う場合は、[共通処理](scripts/java-runtime.ps1) の `Invoke-WithLabJava` を使う。
shadow-cljs の起動もこの共通処理を使う。指定 JDK が未配置なら準備を案内し、PC 側の Java には切り替えない。

更新前に稼働中の JVM ツールを停止する。公式配布元の版・URL・ハッシュを確認して `java.json` を更新し、bootstrap と検査を再実行する。
新旧 JDK は別フォルダーに保持し、設定で切り替える。配置済み JDK は上書きしない。

### ルートの WSLc 操作用 host

WSL/WSLc を事前に導入する。bootstrap は WSL を導入しない。
依存は ClojureCLR 1.12.6・WSLc SDK 3.0.5。WSLc SDK の session は、普段の `wslc` CLI の session とは別に扱う。

```powershell
.\dotnet.ps1 restore --locked-mode
.\dotnet.ps1 build --no-restore
.\dotnet.ps1 run --no-build -- --probe
```

`--probe` は前提条件の確認。Linux container/session を使う検査は後述。
この節の restore・build・probe は、ルートの WSLc 操作用 host の手順。アプリのビルド手順は各 README に置く。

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
Web アプリとブラウザーの session・操作・終了方法は各 README を参照。ブラウザー側の compiler／nREPL は JVM 上で動く。

## 検査

ルートの WSLc 操作用 host の正常終了・失敗終了・結果取得を検査する。container/session の起動と、初回は Alpine image の取得を行う。

```powershell
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/smoke.clj")'
```

nREPL の終了・再起動だけを検査する場合は次を使う。専用の検査用 host を起動し、Linux は起動しない。

```powershell
.\checks\nrepl-lifecycle.ps1
```

共用 JDK の検査は `.\checks\java-runtime.ps1`。Java ソースの実行、指定 JDK の選択、環境変数の復元、未配置時の拒否を検査する。

## ローカルデータと再作成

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

観察記録は探索対象のリポジトリ内に閉じて管理する。CLR Star Bridgeはlabと同じGitなので、このlab内へ保存する。別リポジトリに適用する場合は、そのリポジトリが記録の正本と引継ぎを管理する。
初めて探索する場合は履歴が空のまま開始できる。過去の調査を続ける場合は、[観察記録のclone後の引継ぎ手順](docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)に従って記録を復元する。

## 確認範囲

ルートの host は、同じ Windows・WSL 環境上の別フォルダーで、空の SDK／NuGet／VHD からの再作成と Linux 実行を確認済み。
Calva／MCP の評価・オブジェクト保持・例外後の継続、接続保持中の host 終了と再起動も確認した。詳細は [接続ガイド](docs/CALVA_CLR.md)。

2026-12-15、共用 JDK の ZIP 配置、Java ソースの実行、環境変数の復元を確認した。
shadow-cljs の JVM Clojure から配置先・実行版を読み、共用・Pleasanter 両 build のコンパイルも確認した。

新しい PC への導入、CLI 側の既存 container の SDK 管理、異常終了時の後始末、image 取得を含む全体の timeout・キャンセルは未検証または未実装。
GUI、Roslyn/MSBuild の活用、Linux 上の .NET は今後の候補。Web 実験の確認範囲はアプリの README に置く。

## ライセンス・参考

コードと文書は [MIT License](LICENSE)。依存パッケージや image はそれぞれのライセンスに従う。

- [WSLc 公式 API 概要](https://learn.microsoft.com/en-us/windows/wsl/wsl-container/)
- [WSLc 公式 C# サンプル](https://github.com/microsoft/WSL/tree/master/doc/samples)
- [ClojureCLR を .NET へ組み込む](https://github.com/clojure/clojure-clr/wiki/Using-ClojureCLR-in-a-C%23-project)
