# Calva + ClojureCLR / ClojureScript

`C:\dev` を横断 workspace として開いたまま、リポジトリ内の設定から専用 REPL を起動・接続するためのガイド。
共用 SDK・JDK の準備は [lab の README](../README.md#共通の準備) を参照。
アプリの起動・レシピ・DB は各アプリのガイドに置き、この文書では Calva 共通の操作を扱う。

主な題材で探索を始める場合は、[CLR Star Bridgeの検索・再開の入口](../app-projects/clr-star-bridge/README.md#レシピを探して前回の調査から再開する)へ進む。通知の操作は`clr-star`、実DOMの取得は`clr-star-browser-cljs`、本文のファイル受渡しは`clr-star-browser-clj`を使う。目次検索・保存・再開は`clr`または`clr-star`で行え、保存済み記録の再開だけならブラウザーやHTTPの起動は不要。

## 接続先

### ClojureCLR（.NET）

| 用途 | Joyride で選ぶ設定 | session | project root |
| --- | --- | --- | --- |
| 目次検索・保存済み観察の再開・WSLc操作 | ClojureCLR (.NET host, experimental) | `clr` | `C:\dev\wslc-clr-lab` |
| 主な探索対象のアプリ操作 | CLR Star Bridge (Razor + Datastar) | `clr-star` | `C:\dev\wslc-clr-lab\app-projects\clr-star-bridge` |
| Pleasanter 観察・操作 | Pleasanter (ClojureCLR + Web) | `pleasanter` | `C:\dev\wslc-clr-lab\app-projects\pleasanter-lab` |

この表の session は .NET プロセスへ接続する。アプリ固有の手順は
[CLR Star Bridge](../app-projects/clr-star-bridge/README.md) と
[Pleasanter lab](../app-projects/pleasanter-lab/README.md#同一プロセスの-clojureclr-repl) を参照。

### ClojureScript（ブラウザー）

| Joyride で選ぶ設定 | session（JVM / ブラウザー） | project root |
| --- | --- | --- |
| ClojureScript browser (standalone) | `browser-clj` / `browser-cljs` | `C:\dev\wslc-clr-lab\browser-repl` |
| CLR Star Bridge browser (React island) | `clr-star-browser-clj` / `clr-star-browser-cljs` | `C:\dev\wslc-clr-lab\app-projects\clr-star-bridge\browser` |
| React option lab (Helix + UIx) | `react-lab-clj` / `react-lab-cljs` | `C:\dev\wslc-clr-lab\app-projects\clj-react-hack` |
| Pleasanter browser (ClojureScript) | `pleasanter-browser-clj` / `pleasanter-browser-cljs` | `C:\dev\wslc-clr-lab\app-projects\pleasanter-lab\browser` |

shadow-cljs は共用 JDK 上で動き、ブラウザーで評価するための接続を提供する。
DOM・JavaScript を操作するときは **ブラウザー側の session** を選ぶ。JVM 側・ClojureCLR 側とは別の評価先。
主な題材の準備・ページの開き方は[CLR Star Bridge browser](../app-projects/clr-star-bridge/browser/README.md)と[通知の実観察](../app-projects/clr-star-bridge/browser/OBSERVATION.md)を参照。
共通の仕組みは[共用browser-repl](../browser-repl/README.md)、ほかの適用例は[Pleasanter browser](../app-projects/pleasanter-lab/browser/README.md)に置く。
任意のReact実験は[単独実験](../app-projects/clj-react-hack/README.md)とCLR Star Bridge browserにまとめている。

session 名は Calva 上の識別名。手動の Generic 接続では既定名 `clj` になる場合がある。
人と AI は project root・namespace・session key を確認して対象を明示する。
ブラウザーでは runtime 選択と、レシピの `status` が返す URL・page-id も確認する。

## 初回導入

VS Code に Calva が必要。共通ランチャーは Joyride のユーザースクリプトとして一度だけ配置する。
検証構成は Joyride 0.0.93 / Calva 2.0.614。VS Code CLI `code` が使える PowerShell で実行する。

```powershell
code --install-extension betterthantomorrow.calva@2.0.614
code --install-extension betterthantomorrow.joyride@0.0.93
cd C:\dev\wslc-clr-lab
.\scripts\install-joyride-launcher.ps1
```

配置先は `~/.config/joyride/scripts/repository_repl.cljs`。
起動コマンドやプロジェクトのパスは埋め込まず、対象 repository の [.vscode/settings.json](../.vscode/settings.json) から読む。
既存のユーザースクリプトと内容が異なる場合は上書きしない。更新内容を確認したうえで installer の `-Force` を使う。

## 親作業場へConnect用定義を導入する（任意）

clone後、親フォルダーをVS Codeで開いたまま標準の **Calva: Connect to a Running REPL Server in the Project** を使う場合は、次をlabルートで実行できる。PowerShell 7.4以降とGitを使う。`$workspace`は実際に開く単一folder workspaceへ変更する。

```powershell
$lab = (Resolve-Path .).Path
$workspace = 'C:\dev'
# 既定は予定表示だけ。設定・バックアップを作らない。
.\scripts\install-calva-connect.ps1 -RepositoryRoot $lab -WorkspaceRoot $workspace
# 予定を確認して適用する。
.\scripts\install-calva-connect.ps1 -RepositoryRoot $lab -WorkspaceRoot $workspace `
  -BackupDirectory (Join-Path $lab '.local/calva-settings-backups') -Apply
```

正本は[.vscode/calva-connect.json](../.vscode/calva-connect.json)。今回の反映対象は**ルートCLRの既存nREPLへの接続1件だけ**で、アプリ・ブラウザー用定義は同期しない。各repositoryが同じ形式のファイルを所有し、汎用スクリプトへ`-RepositoryRoot`を明示する。隣接repositoryは走査しない。

既存の[.vscode/settings.json](../.vscode/settings.json)は単独利用とJoyrideのJack-in用に保持する。起動指定を含む既存設定からの一括コピーを避けるため、Connect専用の小さな正本を分けている。両者のroot/sessionを変更するときは用途の違いも確認する。Joyrideランチャーは従来どおりsettings.jsonだけを読む。作業場への導入は任意で、単独利用の必須条件ではない。

導入先は`-WorkspaceRoot`の`.vscode/settings.json`。正本のProject Rootはrepository相対で、実在する配置からworkspace相対へ変換する。workspace外のcloneには絶対パスを使う。`.nrepl-port`は変換後もProject Root相対で、ファイルやhostの存在を導入処理では調べない。symlink/junction経由のProject Rootは拒否する。multi-root workspaceは対象外で、第一folderのパスを指定するだけでは全folderを管理できない。

`Plan`の`Add`/`Reuse`を確認する。同等なら書込み・バックアップなしで再利用する。同名または同じProject Rootで内容が異なる場合や候補が複数ある場合は、異なるフィールド等を示して全件無変更で停止する。ユーザーの追加項目も差異として扱う。自動上書き・削除・Force更新はない。更新時は既存を残すか、正本/ローカル定義のどちらを変更するかを差分確認して決め、再プレビューする。

追加時だけ既存JSONへマージし、他キー・他定義の値を保持して整形し直す。JSONCコメント・末尾カンマ・重複キー・不正UTF-8は**無変更で拒否**する。自動でコメントを消さない。対応が必要なら別途、所有者が編集方法を決める。書込み前に全体を検証し、同じディレクトリの一時ファイルから置換する。読取り後に設定が変わっていれば拒否する。

既存ファイルを変更する`-Apply`には、指定repository内で既存Git除外規則が適用される`-BackupDirectory`が必要。結果の`BackupPath`に元のバイト列を保存する。設定全文は出力しない。復元時は後続編集がないことを比較し、`Copy-Item -LiteralPath <BackupPath> -Destination <結果のSettingsPath>`で戻す。後続編集があれば全体を上書きせず、今回の追加だけを見直す。バックアップには個人設定が含まれ得るため共有・コミットしない。

導入は起動・接続・生存確認を行わない。host準備後、標準Connectでworkspace root等を選び、追加定義を選ぶと、その定義のProject Rootが優先される。portファイルの現在値とhostのloopback待受を確認して接続する。既存接続があれば再接続せず再利用する。Jack-inや自動接続設定は追加しない。

隔離検査は`.\checks\calva-connect-install.ps1`。一時配置とGit除外済みバックアップを使い、実設定・REPLには触れない。実際の別PCへのclone確認は別途必要。

## ルートCLR hostの最小準備・起動・接続

目次検索・保存済み観察の再開に使う`clr`の開始手順。新規clone後はWindows x64・PowerShell 7と、接続用のVS Code／Calvaを使う。SDK・NuGet依存の初回取得にはネットワークが必要。
この用途ではWSL/WSLcの導入、`--probe`、Linuxの起動は不要。hostはWSLc SDKのアセンブリーを読み込むが、通常のnREPL起動では前提確認やWSLc sessionの作成を呼ばない。JDK・Node.js・ブラウザー・HTTP・DBも不要。

既に使える`clr`または`clr-star`があれば、その接続で[目次のロード](RECIPE_CATALOG.md#1-目次を読み登録されたレシピを一覧にする)や観察再開へ進む。目次検索のために両方のhostを起動しない。

### 1. SDKと依存を準備する

以下はlabルートで実行する。配置先が異なる場合はパスを読み替える。

```powershell
cd C:\dev\wslc-clr-lab
.\scripts\bootstrap.ps1
.\dotnet.ps1 restore --locked-mode
```

bootstrapは[global.json](../global.json)のSDKを`.dotnet/`へ配置する（配置済みなら版を表示して終了）。[dotnet.ps1](../dotnet.ps1)はこのSDKとlab内のNuGetキャッシュを使う。SDKの版表示とlocked restoreの正常終了を確認する。

### 2. hostを起動してCalvaで接続する

Calvaを用意し、次のどちらか一方を使う。Joyride経由の場合は[初回導入](#初回導入)でJoyrideと共通ランチャーも準備する。手動経路ではJoyride・共通ランチャーは不要。

- **Joyrideから起動・接続**：`notebooks/recipe_catalog.clj`を開き、**Joyride: Run User Script → repository_repl.cljs → ClojureCLR (.NET host, experimental)** を選ぶ。この操作ではLinuxを起動しない。専用session名は`clr`。
- **PowerShellから手動起動して接続**：labルートで次を実行する。起動済みなら再実行せず、Calvaの接続だけを行う。

```powershell
.\scripts\start-nrepl.ps1
```

どちらも[start-nrepl.ps1](../scripts/start-nrepl.ps1)を使い、`--no-restore`で`.local/nrepl-app/`へビルドしてから、`127.0.0.1`の空きポートでnREPLを起動する。別途のbuildコマンドは不要。起動メッセージの`nREPL server started on port ... on host 127.0.0.1`が目印で、labルートの`.nrepl-port`にもポートを出力する。

手動起動ではCalvaの **Connect to a Running REPL Server in the Project** でproject rootを`C:\dev\wslc-clr-lab`、**Project Type/Connect Sequence**を **Generic**、接続先を`127.0.0.1:表示されたポート番号`にする。Generic接続ではsession名が`clj`になる場合があるため、名前だけでなくproject rootも確認する。手動起動後にJoyrideのJack-inを重ねない。

接続したCLRで次を1フォームずつ評価し、`:connected`とプロセスIDが返れば接続できている。

```clojure
(in-ns 'user)
[:connected (System.Environment/ProcessId)]
```

続けて[目次のロード・一覧](RECIPE_CATALOG.md#1-目次を読み登録されたレシピを一覧にする) → [検索・参照先取得](RECIPE_CATALOG.md#2-やりたいことから探しコードと使い方を開く)へ進む。保存済み観察を読む場合は、[引継ぎ・復元](OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)または[CLR Star Bridgeの再開フォーム](../app-projects/clr-star-bridge/browser/OBSERVATION.md#5-保存したファイルから再開する)へ進む。

### 3. 終了する

このルートhostでの作業を終えるときは、同じCLR接続で`(WslcClrLab.Lab/Stop)`を評価する。nREPL・プロセスが終了し、ポートファイルを片付ける。Calvaの切断だけではhostは終了しない。人とAIが共有中なら、利用状況を確認してから終了する。`clr-star`を再利用した場合は[そのアプリの停止手順](../app-projects/clr-star-bridge/README.md#停止)に従う。

WSLc操作を行うときだけ、[WSL/WSLc導入・probe・Linux操作の追加手順](WSLC_HOST_SUPPORT.md#sdk-hostの準備)へ進む。

## 普段の起動・接続

1. 使う対象の初回準備を済ませる。.NET 側は各プロジェクトの locked restore、ブラウザー側は共用 browser-repl の bootstrap を使う。React を扱う場合は [React オプションの bootstrap](../browser-repl/extensions/react/README.md#準備) を使う。
2. 対象のソースを開く。例：WSLc 操作は `notebooks/connection.clj`、単独ブラウザーは `browser-repl/notebooks/connection.cljs`。アプリ固有のレシピは各ガイドを参照。
3. **Ctrl＋Shift＋P → Joyride: Run User Script → repository_repl.cljs** を実行する。
4. 上の表から用途に合う設定を選ぶ。起動済みの CLR Star Bridge は下の接続専用項目を使う。他の起動済み host には手動接続を使う。
5. 接続先の session を確認する。ブラウザー側はコンパイル完了後に対象ページを開き、build `browser` と runtime を確認してから評価する。

ブラウザー用の設定が起動するのは shadow-cljs。Pleasanter の Web は `-BrowserRepl` 付き手順、CLR Star Bridge の HTTP は `Web/StartWithBrowser` で別途起動する。具体的な順序は各適用ガイドに従う。
アプリのガイドに従って手動起動済みの場合は、この Jack-in 手順を繰り返さず、次の手動接続を使う。

[共通スクリプト](../scripts/joyride/repository_repl.cljs) は最も近い `.git` を探し、その repository の設定から絶対 project root を解決して Calva の `jackIn` に渡す。
子の設定を VS Code が親 workspace 用として自動で読む仕組みではない。親 `C:\dev` の設定変更や、workspace の切替は不要。
REPL 出力ファイルからの起動、設定不足、別の Git ルートを起動先にする設定は拒否する。
設定ファイルは厳密な JSON のみ対応し、JSONC のコメント・末尾カンマは未対応。

### Joyride から稼働済みの CLR Star Bridge に接続する

対象 clone 内のファイルを開き、**Joyride: Run User Script → repository_repl.cljs** で **Connect to running CLR Star Bridge backend** または **Connect to running CLR Star Bridge frontend** を選ぶ。複数の clone がある場合も、開いたファイルが属する Git ルートが対象になる。ソースの種類にかかわらず接続先はメニューで選ぶ。既存の起動項目は引き続き Jack-in 用。配置済みランチャーを更新する場合は、[初回導入](#初回導入)の差分確認と更新手順を使う。

配置済みのコピーを維持する場合は、対象 clone のファイルを開いたまま **Joyride: Run Clojure Code** で clone 内のランチャーを読み込んでメニューを開ける。

```clojure
(do
  (require '[joyride.core :as joyride])
  (.then (joyride/load-file "<cloneの絶対パス>/scripts/joyride/repository_repl.cljs")
         (fn [_] ((resolve 'repository-repl/launch!)))))
```

接続専用項目は Windows 上でポートファイルと実際の IPv4 loopback 待受を照合する。バックエンドは lab の .NET 実行ファイルとアプリの host lock、フロントは shadow-cljs の PID ファイルと lab の Java 実行ファイルも確認する。これはローカルの起動情報による確認なので、評価前に CLR の PID・作業ディレクトリやブラウザーの runtime・URL も確認する。Calva に同じ Project Root・接続先・接続 ID を確認できる接続があれば再利用する。待受や接続を一意に確認できない場合は、表示された理由を読み、[バックエンドの準備](../app-projects/clr-star-bridge/README.md#初回準備と起動)または[フロントの準備](../app-projects/clr-star-bridge/browser/README.md#準備起動)で照合する。

#### 接続先を明示して呼び出す

複数リポジトリで対象一覧・稼働確認・接続情報を揃える案は、[観察用REPLの対象・接続規約](REPL_TARGET_CONTRACT.md)を参照。

Joyrideでclone内の `scripts/joyride/repository_repl.cljs` を `joyride/load-file` で読み込むと、`repository-repl/connect-to-running!` を呼び出せる。引数は `:project-root`（実際の絶対ディレクトリ）、`:connect-sequence`（既存Calva定義1件をキーワードキーのmapにしたもの）、`:host`、`:port`（整数）。hostとportは対象の既存手順で待受を確認して渡す。定義内の `projectRootPath` は呼び出し時のProject Rootで置き換える。

戻り値のPromiseから `:action`（`"reused"` または `"connected"`）、`:clientKey`、`:replSessionKeys` を取得する。IDとキーはCalva一覧の実値。定義にshadow-cljsの既定buildがあれば、その接続IDのCLJSセッションも照合する。競合や照合失敗は理由付きのエラーで通知する。評価時は取得したキーと名前空間を明示し、ブラウザーでは対象タブのruntimeも選ぶ。

接続後はCalva一覧のProject Rootとセッションを照合し、REPLで評価先のプロセスも確認する。DBを使う場合は、所有側の手順で実際の接続先と読取りを別途確認する。[新PCでの新規接続・再利用とDB確認の例](EXPLORATION_DATA_PLAN.md#新pcでの共有replと通常構成でのdb接続の確認)

### 手動起動と接続

ルートhostの準備・起動・接続は[最小手順](#ルートclr-hostの最小準備起動接続)にまとめる。Web用hostの起動は各アプリのREADMEを参照。手動起動したCLR hostへの接続は、Calvaの
**Connect to a Running REPL Server in the Project** で先に表の project root を選び、次の **Project Type/Connect Sequence** で Generic を選択し、`127.0.0.1:ポート番号` を指定する。

ブラウザー用は同コマンドで先にブラウザー用の project root を選び、次に **shadow-cljs** を選ぶ。
ポートはそのフォルダーの `.local/shadow-cache/nrepl.port` にあり、単独用は `29001`、Pleasanter 用は `29002`、React 単独実験は `29003`、CLR Star Bridge browser は `29004`。
build `browser` を選び、対象ページの runtime へ接続する。ブラウザー用にも Generic を使う手順ではない。
JVM側に接続したところで止まる場合は **Calva: Select CLJS Build Connection** から `:browser` を選ぶ。runtime待ちの場合は対象Webページを開くか再読み込みする。

lab 単体を開く場合は、標準の **Calva: Start a Project REPL and Connect (aka Jack-In)** と専用設定も利用できる構成。
この標準メニューからの起動操作は未確認。横断 workspace では上記の Joyride 入口を使う。

## AIからMCPで共有REPLへ接続する

人がCalvaでREPLを操作する初回導入に加えて、以下を行う。AIとVS Codeは同じPC上で動く構成を扱う。
2026-12-21に確認した構成はCalva 2.0.614、Calva Backseat Driver 0.0.45、Joyride 0.0.93、Babashka 1.12.213、stdio接続用Node.js 24.24.0。拡張の版で設定や発見方法が変わる場合は、そのPCのレジストリに生成された案内とライブ情報を優先する。

### 1. 接続の役割を区別する

| 入口 | 役割 |
| --- | --- |
| CalvaのREPL接続 | CLR／JVM／ブラウザーの実行先へ接続する。上の起動・接続手順を使う |
| Calva Backseat Driver MCP | そのVS CodeウィンドウのCalva接続をAIへ公開する。`clojure_list_sessions`・`clojure_evaluate_code`等を使う |
| Joyride MCP | VS Code Extension Host内のSCI ClojureScriptを評価し、エディターAPIを扱う。`joyride_evaluate_code`を使う |

MCPサーバーの起動と、CalvaのREPL接続は別の操作。MCPに接続できても、REPL一覧が空なら実行先にはまだ接続していない。Joyride MCPの評価先も、アプリのCLRやページ内のClojureScriptとは異なる。

### 2. 拡張と接続用ツールを準備する

上の初回導入でCalva・Joyrideを配置し、Calva Backseat Driverも導入する。

```powershell
code --install-extension betterthantomorrow.calva-backseat-driver@0.0.45
```

CLI経由の発見・呼出しには、[Babashkaの導入案内](https://github.com/babashka/babashka#installation)に従ってWindows用の`bb`を用意し、`bb --version`を確認する。`bb`はこの手順の接続補助用で、アプリのCLR REPLではない。
通常のMCPクライアントへstdio登録する場合は、Node.jsも必要。`node --version`で確認し、PATHから見つからなければ`node.exe`の絶対パスを使う。このlabのbrowser bootstrapを済ませた環境では、`browser-repl/.local/node-v24.24.0-win-x64/node.exe`も利用できる。後述の`bb mcp`呼出しはNodeのPATH設定に依存しない。

### 3. 対象のVS CodeウィンドウでMCPサーバーを起動する

対象のソースを開いているウィンドウで、Ctrl＋Shift＋Pから次を実行する。

1. **Calva Backseat Driver: Start the MCP socket server**
2. **Joyride: Start MCP Server**

Joyrideの**Run User Script**はレシピ用REPLの起動・接続、**Start MCP Server**はAI向け入口の起動で、役割が異なる。
サーバー起動時に、その拡張がユーザーフォルダーへ接続用wrapperとレジストリを生成する。通常のレジストリは`~/.config/vscode-mcp/registry`にある。cloneからこのフォルダーをコピーする手順にはしない。

PowerShellからライブ情報を取得する。

```powershell
$registryHome = Join-Path $HOME '.config/vscode-mcp/registry'
Push-Location -LiteralPath $registryHome -ErrorAction Stop
try {
    bb list --all
    $liveServers = @(bb list --all --json | ConvertFrom-Json)
    $liveServers | Select-Object serverName, windowId, appId, workspaceRoot
} finally {
    Pop-Location
}
```

`serverName`が`calva-backseat-driver`と`joyride`の行を確認する。`workspaceRoot`等から対象ウィンドウを選び、その`windowId`を控える。`C:\dev`を開いている場合、ここにはlabのパスではなく`C:\dev`が表示される。ウィンドウと、その中にある各REPLのproject rootを分けて確認する。
window ID・数値ポート・port file名を別PCや別ウィンドウから流用しない。再起動後は再発見する。

レジストリ内の`README.md`・`AGENTS.md`・`bb-mcp.md`が、その版の接続案内。ここは拡張が再生成するため、自作スクリプトや手編集する設定を置かない。

### 4. AIのMCPクライアントへ登録する場合

`$liveServers`の選択した行にある`mcp.wrapperPath`・`mcp.portFilePath`・`mcp.host`を使う。Nodeのstdioプロセスをクライアントに登録し、wrapperがVS Code内のソケットへ接続する。ソケットの`host:port`をHTTP URLとして登録する方式ではない。

VS Codeの外で動くクライアント用の設定例。`command`と`args`の値を、そのPCで確認した絶対パス・ライブ情報へ置き換える。外側の設定形式や登録操作は利用クライアントに合わせる。

```json
{
  "mcpServers": {
    "calva-backseat-driver": {
      "command": "<node.exeの絶対パス>",
      "args": ["<CalvaのwrapperPath>", "<CalvaのportFilePath>", "127.0.0.1"]
    },
    "joyride": {
      "command": "<node.exeの絶対パス>",
      "args": ["<JoyrideのwrapperPath>", "<JoyrideのportFilePath>", "127.0.0.1"]
    }
  }
}
```

同じVS Codeウィンドウ内で動くクライアントでは、レジストリの案内に従い、`args`を`["<wrapperPath>"]`だけにすると現在のウィンドウを解決できる。外部プロセスから接続する場合は上の明示指定を使う。
AIクライアントで接続後、Calva側の`clojure_list_sessions`とJoyride側の`joyride_evaluate_code`が見えることを確認する。ユーザーごとの絶対パスを含む登録情報は、新PCで生成し直すユーザー設定として扱う。

### 5. CLIだけで接続と評価を確認する場合

MCPコネクターが使えない環境でも、レジストリに付属する`bb mcp`で同じサーバーを呼べる。以下はPowerShellの例。まずレジストリへ移動し、選んだwindow IDを指定する。

```powershell
Set-Location -LiteralPath $registryHome
$windowId = '<bb list --allで選んだwindowId>'
bb mcp --readme --server-name calva-backseat-driver --window-id $windowId
bb mcp --readme --server-name joyride --window-id $windowId
```

AIは初回に`--readme`の案内を読み、必要な公開スキルと実スキーマを取得する。

```powershell
bb mcp resources/read --server-name calva-backseat-driver --window-id $windowId --uri skill://backseat-driver/SKILL.md
bb mcp resources/read --server-name joyride --window-id $windowId --uri skill://joyride/SKILL.md
bb mcp --readme-tool clojure_evaluate_code --server-name calva-backseat-driver --window-id $windowId
bb mcp --readme-tool joyride_evaluate_code --server-name joyride --window-id $windowId
bb mcp tools/call --server-name calva-backseat-driver --window-id $windowId --name clojure_list_sessions
```

一覧の`projectRoot`・`replSessionKey`を確認してから評価する。以下の`clr-star`は、このlabのアプリへ接続済みの場合の例で、一覧にないsession名を推測して使わない。

```powershell
$evaluation = @{
    code = '(+ 1 2)'
    namespace = 'user'
    replSessionKey = 'clr-star'
    who = 'mcp-setup-check'
    description = '共有REPLへの接続確認'
}
$evaluation | ConvertTo-Json -Compress |
    bb mcp tools/call --server-name calva-backseat-driver --window-id $windowId --name clojure_evaluate_code --args -
```

Joyride側も確認する。

```powershell
@{code='(+ 1 2)'; namespace='user'; who='mcp-setup-check'; awaitResult=$true} |
    ConvertTo-Json -Compress |
    bb mcp tools/call --server-name joyride --window-id $windowId --name joyride_evaluate_code --args -
```

両方で評価結果`3`が返れば、Calva経由のアプリ評価とJoyride経由のExtension Host評価を確認できる。`bb mcp`の外側の`ok: true`だけで判断せず、`result`内のツールの`isError`、評価結果、`error`・`stderr`も読む。返った`content`のtextがJSON文字列である場合は、その内側も読む。
ブラウザーの評価へ進む際は、改めて`clojure_list_sessions`でbuild・runtimeを取得し、必要なら現在の`targetRuntimeId`を指定する。

### 6. PowerShell補助スクリプトを組み立てる

作業中の`.local/calva.ps1`・`.local/joyride.ps1`は、そのPCのNodeとwrapper・port fileの位置を埋め込んだ臨時の呼出し口だった。以下の関数を自分の補助`.ps1`へ保存してdot-sourceすれば、同じ用途を再構成できる。サーバーへの接続処理は`bb mcp`へ任せるため、独自の`calva-mcp.mjs`を再作成する必要はない。

```powershell
function Invoke-EditorMcp {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][ValidateSet('calva-backseat-driver', 'joyride')][string]$ServerName,
        [Parameter(Mandatory)][string]$WindowId,
        [Parameter(Mandatory)][string]$ToolName,
        [hashtable]$ToolArguments = @{}
    )
    Get-Command bb -ErrorAction Stop | Out-Null
    $registryHome = Join-Path $HOME '.config/vscode-mcp/registry'
    Push-Location -LiteralPath $registryHome -ErrorAction Stop
    try {
        $argumentsJson = ConvertTo-Json -InputObject $ToolArguments -Depth 20 -Compress
        $responseLines = $argumentsJson |
            bb mcp tools/call --server-name $ServerName --window-id $WindowId --name $ToolName --args -
        $mcpExitCode = $LASTEXITCODE
        $responseText = $responseLines -join [Environment]::NewLine
        $envelope = $responseText | ConvertFrom-Json -ErrorAction Stop
        if ($mcpExitCode -ne 0 -or -not $envelope.ok) { throw $responseText }
        $envelope
    } finally {
        Pop-Location
    }
}
```

関数のブロックをPowerShellで評価するか、例えば`C:/dev/wslc-clr-lab/.local/editor-mcp.ps1`へ保存し、`. 'C:/dev/wslc-clr-lab/.local/editor-mcp.ps1'`でdot-sourceする。保存しただけでは関数は呼出し元に定義されない。
その後は任意の作業フォルダーから次のように使える。`$windowId`は手順3で再発見した値を使う。

```powershell
Invoke-EditorMcp -ServerName calva-backseat-driver -WindowId $windowId -ToolName clojure_list_sessions
Invoke-EditorMcp -ServerName calva-backseat-driver -WindowId $windowId -ToolName clojure_evaluate_code -ToolArguments $evaluation
Invoke-EditorMcp -ServerName joyride -WindowId $windowId -ToolName joyride_evaluate_code -ToolArguments @{
    code='(+ 1 2)'; namespace='user'; who='mcp-setup-check'; awaitResult=$true
}
```

既存のJSON要求ファイルを使うなら、`Get-Content -Raw <要求ファイル> | ConvertFrom-Json -AsHashtable`で読み、`name`を`ToolName`、`arguments`を`ToolArguments`へ渡す。このJSONの形は`{"name":"clojure_list_sessions","arguments":{}}`。
`$registryHome`・wrapper・port fileは拡張が生成するユーザー側の情報、`.local`の補助スクリプトはこの手順から再作成できる作業用ファイル、観察EDNは各リポジトリが保管する正本として区別する。

### つまずいた場合

| 状態 | 確認すること |
| --- | --- |
| レジストリがない、サーバーが一覧に出ない | 対象ウィンドウの拡張の有効化とMCP起動を確認する。`calva-backseat-driver.enableMcpRegistry`・`joyride.mcp.enableRegistry`が無効なら、設定を確認してMCPを再起動する |
| `bb`がない | Babashkaを導入する。既にstdio接続済みなら、そのクライアントのMCPツールから同じ確認ができる |
| `bb mcp`がない | そのPCのレジストリのREADMEと拡張の版を確認する。生成されたレジストリを手で書き換えて補わない |
| `unknown-id`・`window-gone` | `bb list --all`で再発見し、対象ウィンドウとサーバーの起動状態を確認する |
| `node`を起動できない | stdio登録の`command`を実在する`node.exe`の絶対パスへ直す。CLI確認は`bb mcp`でも行える |
| REPL一覧が空 | MCP接続とREPL接続を分け、上の手順でCalvaを対象hostへ接続する |
| 評価ツールが公開されていない | `calva-backseat-driver.enableMcpReplEvaluation`の設定と、実際の`tools/list`を確認する |
| ブラウザーruntimeが0件 | 対象HTTP・browser build・対象ページの読込みを確認する。MCP起動だけではブラウザーruntimeは生成されない |
| レジストリ読取りやローカル接続が拒否される | AI実行環境のファイル／ローカル接続権限を確認する。ポートの推測や別ウィンドウへの切替えで補わない |
| 呼出しが`ok: true`でも結果がエラー | 外側はMCP応答の受信結果。内側のツールエラーを確認し、接続成功と処理成功を分ける |

2026-12-21、既存の`.local/calva.ps1`等を使わず、ライブ発見・両サーバーの案内とスキーマ取得・CalvaのREPL一覧・両評価結果`3`を確認した。文書の関数からも同じ結果を取得し、不明なwindow IDの拒否と、成功・失敗後の作業フォルダー復帰を確認した。Node stdio経路でも両サーバーの初期化・ツール一覧取得が成功した。これは現在のPCでの再接続確認で、新PCへの拡張の新規導入やAIクライアントへの登録操作そのものを検証したものではない。

## 終了と端末の片付け

Calva の接続解除だけでは host や shadow-cljs は終了しない。
次のフォームは **ClojureCLR の該当 session** で評価する。

| host | 終了フォーム |
| --- | --- |
| ルートCLR host | `(WslcClrLab.Lab/Stop)`。Linux操作中なら、その操作が返ってから評価する |
| Web 実験用 | `(ClrStarBridge.App/StopHost)` |
| Pleasanter 用 | `(PleasanterLab.App/Stop)` |

これらは専用 host の終了 API。待受・ポートファイル・host lock を片付け、接続中のクライアントも終了する。
終了フォームへの応答より先に Calva が切断を表示する場合がある。強制終了時はポートファイルが残り得るため、その存在だけで起動中とは判断しない。

ブラウザー用の shadow-cljs は watch を起動した shell の Ctrl+C、または lab ルートで次を実行して停止する。

```powershell
# 単独の共用 browser-repl
.\browser-repl\scripts\repl.ps1 -Action stop
# Pleasanter 用 browser-repl
.\app-projects\pleasanter-lab\browser\start.ps1 stop
# React 単独実験
.\app-projects\clj-react-hack\start.ps1 stop
# CLR Star Bridge の browser-repl
.\app-projects\clr-star-bridge\browser\start.ps1 stop
```

ブラウザータブを閉じるだけでは shadow-cljs は停止しない。Web／ClojureCLR と、Pleasanter の DB の終了は、ブラウザー側と別に行う。

| 表示・端末 | 扱い |
| --- | --- |
| Calva Output / Joyride Output | 表示用。閉じても REPL 本体は止まらず、次の出力で再表示される場合がある |
| Calva Jack-in / host・watch 起動用 PowerShell | 動作中に閉じると実行プロセスに影響する。上記の方法で停止してから閉じる |
| `.calva/repl.calva-repl` のタブ | REPL 画面。閉じることと host 終了は別 |

同名の起動端末が複数ある場合は、終了済みのものだけ片付ける。

## REPL 画面の場所

Calva の REPL 出力ファイルはウィンドウ内で共有され、最初に決まったパスが再接続後も残る。
**出力ファイルのパスと、実際の接続先 project root は別**。複数プロジェクトの画面・履歴が自動で分離されるとは扱わない。

保存先を初期化する必要がある場合は、利用中の接続を終了してから **Developer: Reload Window** を行い、lab のソースから共通ランチャーを最初に実行する。
この方法で `C:\dev\wslc-clr-lab\.calva\repl.calva-repl` が選ばれることを確認した。
**Calva: Show/Open REPL Window** は表示用コマンド。パスはタブのパンくず、またはコンテキストメニューのパスコピーで確認する。
再開したいフォームは生成された出力ファイルではなく、通常のソース・レシピに残す。

## 確認範囲と制約

2026-12-21、目次検索用の最小手順を整理した。配置済みSDKのbootstrap（版表示）とlocked restore、専用出力先への`--no-restore`ビルドを実行した。独立した作業フォルダー・ポートの専用nREPLで接続・目次ロード・11件の読取り・タグ検索4件・ソース／手順の参照先・終了コード0・ポートファイルの削除を確認した。`--probe`・WSLcの操作・Linux起動は行っていない。
起動スクリプト・host実装・Calva設定は静的に照合した。実行確認は専用プロセスへ直接`--nrepl 0`を渡す方法で、共有hostを使う`start-nrepl.ps1`の実行やCalva UIでの新しい接続操作は今回行っていない。既存SDK・NuGetキャッシュを利用しており、新規PCやWSL未導入環境での検証ではない。restore・buildは成功したが、NuGetの脆弱性情報取得は通信エラー（NU1900）のため未確認。共有REPL・既存アプリは停止・再起動していない。

- WSLc 用 host：Joyride のメニューから起動・接続・評価・終了、CLR オブジェクトの保持、Linux 実行、例外後の評価継続を確認。
- Web 用 host：手動起動と Calva API 経由の接続、`clr` との併存、MCP 評価を確認。Joyride の選択画面からの一連の Jack-in 操作は未確認。詳細はアプリの README に記載。
- Pleasanter 用 host：手動起動、Calva API 経由の接続、`pleasanter` session の MCP 評価を確認。専用フォルダーへの出力ファイル配置も確認。Joyride の選択画面からの Jack-in は未確認。
- ブラウザー用：共用・Pleasanter・React 単独実験・CLR Star Bridge browser で手動起動と Calva API 経由の接続・評価を確認。アプリ用では ClojureCLR session との併存も確認。Joyride の選択画面からの Jack-in は未確認。検査内容は各適用ガイドに記載。
- ClojureCLR の補完・定義ジャンプ・デバッガ・interrupt・複数クライアント間の状態分離は未検証。JVM 用 cider-nrepl と同等の機能は前提にしない。例外メッセージは取得できたが、MCP の詳細 stacktrace は空だった。

ClojureCLR 側の `clojure.tools.nrepl` は 0.1.0-alpha2。この版の host 名解決を避け、[dev/nrepl.clj](../dev/nrepl.clj) で IPv4 loopback へ明示的に bind している。
listener 停止後もクライアントの future が残るため、専用 host 側でプロセス終了まで完結させる。
内部 API を使うアダプターなので、パッケージ更新時は再検証する。接続保持中の終了・再起動は [checks/nrepl-lifecycle.ps1](../checks/nrepl-lifecycle.ps1) で検査できる。

AIのREPL評価とエディター操作の準備・接続確認・補助スクリプトの再構成は、[AIからMCPで共有REPLへ接続する](#aiからmcpで共有replへ接続する)を参照する。手動のCalva利用にMCPは不要。

## 参考

- [Calva の custom 接続・Jack-in](https://calva.io/connect-sequences/)
- [Calva + ClojureCLR starter](https://github.com/PEZ/clojure-clr-starter)
- [CLR nREPL](https://github.com/clojure/clr.tools.nrepl)
- [Backseat DriverのMCP構成](https://github.com/BetterThanTomorrow/calva-backseat-driver/blob/master/MCP-CONFIGURATION.md)（実際のwrapper・port fileは、その版のライブレジストリで確認する）
