# Calva + ClojureCLR / ClojureScript

`C:\dev` を横断 workspace として開いたまま、リポジトリ内の設定から専用 REPL を起動・接続するためのガイド。
共用 SDK・JDK の準備は [lab の README](../README.md#初回準備) を参照。
アプリの起動・レシピ・DB は各アプリのガイドに置き、この文書では Calva 共通の操作を扱う。

主な題材で探索を始める場合は、[CLR Star Bridgeの検索・再開の入口](../app-projects/clr-star-bridge/README.md#レシピを探して前回の調査から再開する)へ進む。通知の操作は`clr-star`、実DOMの取得は`clr-star-browser-cljs`、本文のファイル受渡しは`clr-star-browser-clj`を使う。目次検索・保存・再開は`clr`または`clr-star`で行え、保存済み記録の再開だけならブラウザーやHTTPの起動は不要。

## 接続先

### ClojureCLR（.NET）

| 用途 | Joyride で選ぶ設定 | session | project root |
| --- | --- | --- | --- |
| WSLc 操作 | ClojureCLR (.NET host, experimental) | `clr` | `C:\dev\wslc-clr-lab` |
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

## 普段の起動・接続

1. 使う対象の初回準備を済ませる。.NET 側は各プロジェクトの locked restore、ブラウザー側は共用 browser-repl の bootstrap を使う。React を扱う場合は [React オプションの bootstrap](../browser-repl/extensions/react/README.md#準備) を使う。
2. 対象のソースを開く。例：WSLc 操作は `notebooks/connection.clj`、単独ブラウザーは `browser-repl/notebooks/connection.cljs`。アプリ固有のレシピは各ガイドを参照。
3. **Ctrl＋Shift＋P → Joyride: Run User Script → repository_repl.cljs** を実行する。
4. 上の表から用途に合う設定を選ぶ。起動済みの同じ host へ接続する場合は、下の手動接続を使い、二重起動しない。
5. 接続先の session を確認する。ブラウザー側はコンパイル完了後に対象ページを開き、build `browser` と runtime を確認してから評価する。

ブラウザー用の設定が起動するのは shadow-cljs。Pleasanter の Web は `-BrowserRepl` 付き手順、CLR Star Bridge の HTTP は `Web/StartWithBrowser` で別途起動する。具体的な順序は各適用ガイドに従う。
アプリのガイドに従って手動起動済みの場合は、この Jack-in 手順を繰り返さず、次の手動接続を使う。

[共通スクリプト](../scripts/joyride/repository_repl.cljs) は最も近い `.git` を探し、その repository の設定から絶対 project root を解決して Calva の `jackIn` に渡す。
子の設定を VS Code が親 workspace 用として自動で読む仕組みではない。親 `C:\dev` の設定変更や、workspace の切替は不要。
REPL 出力ファイルからの起動、設定不足、別の Git ルートを起動先にする設定は拒否する。
設定ファイルは厳密な JSON のみ対応し、JSONC のコメント・末尾カンマは未対応。

### 手動起動と接続

WSLc 操作用 host は、lab ルートで次を実行する。Web 用はアプリの README を参照。

```powershell
cd C:\dev\wslc-clr-lab
.\scripts\start-nrepl.ps1
```

`.local/nrepl-app/` へビルドし、`127.0.0.1` の空きポートで起動する。
ポートは project root の `.nrepl-port` と起動メッセージに出る。Calva の
**Connect to a Running REPL Server in the Project** で先に表の project root を選び、次の **Project Type/Connect Sequence** で Generic を選択し、`127.0.0.1:ポート番号` を指定する。

ブラウザー用は同コマンドで先にブラウザー用の project root を選び、次に **shadow-cljs** を選ぶ。
ポートはそのフォルダーの `.local/shadow-cache/nrepl.port` にあり、単独用は `29001`、Pleasanter 用は `29002`、React 単独実験は `29003`、CLR Star Bridge browser は `29004`。
build `browser` を選び、対象ページの runtime へ接続する。ブラウザー用にも Generic を使う手順ではない。
JVM側に接続したところで止まる場合は **Calva: Select CLJS Build Connection** から `:browser` を選ぶ。runtime待ちの場合は対象Webページを開くか再読み込みする。

lab 単体を開く場合は、標準の **Calva: Start a Project REPL and Connect (aka Jack-In)** と専用設定も利用できる構成。
この標準メニューからの起動操作は未確認。横断 workspace では上記の Joyride 入口を使う。

## 終了と端末の片付け

Calva の接続解除だけでは host や shadow-cljs は終了しない。
次のフォームは **ClojureCLR の該当 session** で評価する。

| host | 終了フォーム |
| --- | --- |
| WSLc 操作用 | Linux 操作が返った後に `(WslcClrLab.Lab/Stop)` |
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

- WSLc 用 host：Joyride のメニューから起動・接続・評価・終了、CLR オブジェクトの保持、Linux 実行、例外後の評価継続を確認。
- Web 用 host：手動起動と Calva API 経由の接続、`clr` との併存、MCP 評価を確認。Joyride の選択画面からの一連の Jack-in 操作は未確認。詳細はアプリの README に記載。
- Pleasanter 用 host：手動起動、Calva API 経由の接続、`pleasanter` session の MCP 評価を確認。専用フォルダーへの出力ファイル配置も確認。Joyride の選択画面からの Jack-in は未確認。
- ブラウザー用：共用・Pleasanter・React 単独実験・CLR Star Bridge browser で手動起動と Calva API 経由の接続・評価を確認。アプリ用では ClojureCLR session との併存も確認。Joyride の選択画面からの Jack-in は未確認。検査内容は各適用ガイドに記載。
- ClojureCLR の補完・定義ジャンプ・デバッガ・interrupt・複数クライアント間の状態分離は未検証。JVM 用 cider-nrepl と同等の機能は前提にしない。例外メッセージは取得できたが、MCP の詳細 stacktrace は空だった。

ClojureCLR 側の `clojure.tools.nrepl` は 0.1.0-alpha2。この版の host 名解決を避け、[dev/nrepl.clj](../dev/nrepl.clj) で IPv4 loopback へ明示的に bind している。
listener 停止後もクライアントの future が残るため、専用 host 側でプロセス終了まで完結させる。
内部 API を使うアダプターなので、パッケージ更新時は再検証する。接続保持中の終了・再起動は [checks/nrepl-lifecycle.ps1](../checks/nrepl-lifecycle.ps1) で検査できる。

AI の REPL 評価は Calva Backseat Driver MCP、エディター操作は Joyride MCP を使う。両者は別サーバーで、手動の Calva 利用に MCP は不要。

## 参考

- [Calva の custom 接続・Jack-in](https://calva.io/connect-sequences/)
- [Calva + ClojureCLR starter](https://github.com/PEZ/clojure-clr-starter)
- [CLR nREPL](https://github.com/clojure/clr.tools.nrepl)
