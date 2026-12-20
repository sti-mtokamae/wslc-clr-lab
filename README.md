# WSLc / .NET / ClojureCLR / ClojureScript lab

AI 駆動開発の一環として、開発者と AI が同じ REPL を使い、ソフトウェアを探索・理解・操作するための道具立てを試す lab。
ソース・ドキュメントを手掛かりに、実行中のオブジェクト・DB・ブラウザーを観察し、操作して仮説を確かめる。
確認した知識と操作をレシピに残し、再調査や既存機能の組合せ・拡張に使う。

.NET 側は ClojureCLR、ブラウザー側は ClojureScript から扱う。それぞれ別のプロセス・REPL session で、値や処理を操作する。
.NET 側の依存管理は `.csproj` + NuGet + MSBuild。ブラウザー側は shadow-cljs と npm を使う。
C# は型や非同期処理などの接続を補い、再評価する操作は Clojure のレシピへ残す。
Windows ホスト上に SDK・ツールをフォルダー配置し、Linux やコンテナが必要な用途には WSLc を使う。
各アプリで得た操作や知見を、共用基盤とアプリ固有のレシピに分けて再利用する。

## 登録済みのレシピを探して使う

「コンテナ一覧を読むコードはどこにあるか」など、調査で使いたい操作を探すときは、[notebooks/recipe_catalog.clj](notebooks/recipe_catalog.clj)を開く。

1. [Calvaガイド](docs/CALVA_CLR.md)に従い、ルートのClojureCLR（session `clr`）へ接続する。
2. 開いたファイル末尾の`comment`ブロックで、ロードと`read-lab-catalog`のフォームを順に評価する。
3. 続く一覧・検索・参照先取得のフォームで、必要なレシピの説明とコードの場所を確認する。
4. 見つかった項目の`:runtime`・`:requires`を読み、その実行先のREPLでレシピを使う。

このlabの目次は[recipes/catalog.edn](recipes/catalog.edn)の1ファイル。ホスト操作・ブラウザー操作と、目次を扱うレシピ自身の計5件を登録している。
目次を読む操作は`clr`で行い、ブラウザーのレシピを実行するときにブラウザー側のREPLへ接続する。
フォームと結果の具体例は[レシピを探して使う](docs/RECIPE_CATALOG.md)を参照する。

## 構成

| 対象 | 役割・入口 |
| --- | --- |
| ルートの [WslcClrLab.csproj](WslcClrLab.csproj) | Windows の .NET から WSLc 公式 SDK を操作する host |
| [notebooks/](notebooks/) | 目次の検索と、WSLc の前提確認・session・Linux 実行のレシピ |
| [browser-repl/](browser-repl/README.md) | 共用の ClojureScript／shadow-cljs 基盤。既存ページの DOM・JavaScript を REPL から操作 |
| [app-projects/clr-star-bridge/](app-projects/clr-star-bridge/README.md) | Razor・Datastar の表示・通知処理を REPL から探索・組合せる Web 実験 |
| [app-projects/clj-react-hack/](app-projects/clj-react-hack/README.md) | 共用 React オプションの単独実験。Provider 共有・Helix／UIx を確認 |
| [app-projects/pleasanter-lab/](app-projects/pleasanter-lab/README.md) | 既存 .NET アプリの探索への適用例。Pleasanter のサーバー・DB・画面を REPL から照合 |
| [docs/CALVA_CLR.md](docs/CALVA_CLR.md) | Calva／Joyride の導入、共有 REPL の操作と制約 |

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
次は利用側の追随を待たず、lab単独でPowerShell／REPLの入口・結果・検査を整え、WSLc上のXTDB評価にも使う。[支援部品の次の範囲](docs/WSLC_HOST_SUPPORT.md#次の一巡の見通し)を参照。

### レシピの目次と観察結果をEDNで共有する

EDN（Extensible Data Notation）は、マップやベクター（配列に相当）などの構造を表せるテキスト形式のデータ記法。
このlabでは、レシピの説明・前提条件・参照先をまとめた目次の読込み・検索を実装した。観察・解析の結果の保存・比較・調査再開は後続の範囲とする。
実行するレシピ本体は、既存のClojure／ClojureScriptファイルに置く。

データの正本は各リポジトリ側に保持し、labから必要なものを読み合わせる。
共有する目次や知見はコードと一緒に管理し、観察・解析の実データは利用側の`.local/`等のGit対象外へ保存する。
普段の検索や再開はファイルで行い、複雑な横断分析が必要なときにWSLc上のXTDBへ投入する想定。
EDNの作業とWSLc支援部品の整備は独立して進め、両者をXTDBの起動・投入・検索・終了の評価で組み合わせる。
[レシピを探して使う](docs/RECIPE_CATALOG.md)に、統合した目次5件の読込み・一覧・検索・参照先取得と検査を置く。入口は[recipe_catalog.clj](notebooks/recipe_catalog.clj)、説明データは[recipes/catalog.edn](recipes/catalog.edn)。WindowsのClojureCLRで目次を読み、見つけたレシピは指定された実行先で使う。
観察記録の保存・再開とXTDBの利用経路は後続の範囲とする。[計画と次の着手点](docs/EXPLORATION_DATA_PLAN.md)を参照。

## ガイドを読む順番

最初にこの下の「初回準備」で必要なツールを確認し、[Calva ガイド](docs/CALVA_CLR.md) で横断 workspace からの起動・接続・終了を読む。
ブラウザーを扱う場合は [共用 browser-repl](browser-repl/README.md) で仕組みと基本操作を確認し、目的に合わせて次へ進む。
すべてのアプリを順番に準備する必要はない。

| 目的 | 辿るガイド |
| --- | --- |
| 登録されたレシピを一覧・検索して使う | [recipe_catalog.cljのcommentブロック](notebooks/recipe_catalog.clj) → [操作手順と結果の例](docs/RECIPE_CATALOG.md) |
| 既存の .NET アプリを観察・操作する | [Pleasanter lab](app-projects/pleasanter-lab/README.md) → [Pleasanter browser](app-projects/pleasanter-lab/browser/README.md) |
| Pleasanter の調査結果と再確認レシピを読む | [業務作成・保存・表示の調査](app-projects/pleasanter-lab/INVESTIGATION.md) |
| Razor／Datastar で Web を組み立てる | [CLR Star Bridge](app-projects/clr-star-bridge/README.md) |
| React を REPL から扱う | [共用 React オプション](browser-repl/extensions/react/README.md) → [単独実験](app-projects/clj-react-hack/README.md) |
| Datastar と React のアイランドを組み合わせる | [CLR Star Bridge](app-projects/clr-star-bridge/README.md) → [React アイランド](app-projects/clr-star-bridge/browser/README.md) |
| WSLc SDK から Linux を操作する | この下の「ルートの WSLc 操作用 host」→ [notebooks/connection.clj](notebooks/connection.clj)・[session.clj](notebooks/session.clj) |
| 既存の WSLc CLI 環境を Windows の REPL から調べる | [Windows／WSLc支援の手順と推進記録](docs/WSLC_HOST_SUPPORT.md) → [wslc_cli.clj](notebooks/wslc_cli.clj) |

### 現在地

Pleasanter を題材に、ソフトウェア探索の一巡を確認した。同一プロセスの ClojureCLR とブラウザーの ClojureScript から、定義・DB・画面を照合し、業務作成から問合せの登録・更新・履歴保存まで確認した。
結果と再確認手順は上の調査文書・レシピに残してあり、必要なときに再開できる。
Windows側では、[WSLc CLIの状態取得をREPLで扱う支援パーツ](docs/WSLC_HOST_SUPPORT.md)の整備を開始した。実装・検査結果・次の範囲は同文書へ集約する。
Pleasanter の初期調査は一区切り。[共用ブラウザー観察機能](browser-repl/README.md#対象を捕捉して読む)の最初の実装として、ページID・URL・画面キー・DOM／状態参照で対象の有効性を照合し、観察結果を共通形式で返す入口を追加した。独立DOMの検査と外部SPAでの適用を確認済み。続く範囲は、[画面・iframeを移っても探索を続け、操作前後の観察結果を関連付けて残す足場の整備](browser-repl/README.md#次の実験)に置く。
探索対象・アプリの題材は、共通機能を確かめる目的に応じて選ぶ。既存アプリの観察と Razor／Datastar・React の組合せは、この道具立てを確かめる適用例として置く。
次のデータ活用は[探索データ・分散レシピとXTDBの計画](docs/EXPLORATION_DATA_PLAN.md)に置く。各リポジトリのEDNを正本に、まず保存・検索・調査再開を試し、必要な分析でWSLc上のXTDBを利用する方針。計画段階で、次の着手点は業務DBに依存しない小さなレシピ目次と観察記録の一巡。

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

| Git 対象外のデータ | 再作成方法 |
| --- | --- |
| `.dotnet/` | `scripts/bootstrap.ps1` |
| `.local/jdk/` | `java.json` と `scripts/bootstrap-java.ps1` |
| `.local/nuget/`・`.local/dotnet-home/` | 各 `.csproj` の `restore --locked-mode` |
| `bin/`・`obj/` | 各プロジェクトのビルド |
| `.local/nrepl-app/`・`.nrepl-port`・host lock | `scripts/start-nrepl.ps1` |
| `.local/session/` の VHD・image cache | WSLc レシピまたは smoke 検査の初回実行 |
| `.calva/` の REPL 出力 | Calva が生成。共有画面の制約は接続ガイドを参照 |

.NET の依存と解決結果は `.csproj`・`packages.lock.json`、SDK は `global.json`・bootstrap に残す。
共用 JDK は `java.json` と bootstrap に残す。
ブラウザー側は `shadow-cljs.edn`・`package.json`・`package-lock.json` で管理し、再開操作はそれぞれのレシピへ残す。
`browser-repl/` とアプリ配下の生成物は各 README を参照。個人設定・認証情報は Git に含めず、共有用の `.vscode/settings.json` は含める。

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
