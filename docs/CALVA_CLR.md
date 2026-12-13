# Calva + ClojureCLR の接続実験

2026-12-13、Windows の .NET host に組み込んだ ClojureCLR へ、Calva から nREPL 接続して確認した。
プロジェクト管理は引き続き `.csproj` + NuGet + MSBuild。JVM、Docker、deps.edn は追加していない。

## 確認できたこと

| 操作 | 実測結果 |
| --- | --- |
| Calva の Generic 接続 | localhost の CLR nREPL へ接続成功 |
| Calva / Backseat Driver から評価 | ClojureCLR `1.12.6`、`.NET 10.0.16`、同じ CLR プロセスを確認 |
| Var と CLR オブジェクトの保持 | `SessionSettings` オブジェクトと atom を別の評価でも参照・更新できた |
| WSLc SDK 呼出し | 前提条件の不足は 0 |
| レシピ読込みと Linux 実行 | `run-linux` で `/bin/uname -s` を実行。終了コード `0`、標準出力 `Linux\n`、標準エラー空 |
| 結果の保持 | `WslcClrLab.ProcessResult` として次の評価でも観察できた |
| 例外と復帰 | 意図した CLR 例外が Calva に表示され、その後も同じプロセスで評価できた |

コンテナと専用 SDK session は `run-linux` の finally で終了する。
このプロジェクトの作業ディレクトリ・Calva のプロジェクトルートは、どちらも `C:\dev\wslc-clr-lab` とする。
`C:\dev` は複数の独立した clone 先を横断するための workspace として扱い、この lab の都合で設定や開き方を変えない。
Generic の既定 session 名は `clj`、専用設定では `clr`。
これは Calva の表示上の名前で、どちらも実行エンジンは CLR。

## 再現手順：起動してから接続

通常の運用は、必要なときに REPL を起動し、使い終わったら終了する。
保持した値はその対話中に使い、次回は保存したレシピから再開する。
Calva 側から起動する設定は後述の Jack-in 手順、手動起動して接続する方法は以下。

初回準備・locked restore は [README](../README.md#初回準備) のとおり。

```powershell
cd C:\dev\wslc-clr-lab
.\scripts\start-nrepl.ps1
```

スクリプトは `.local/nrepl-app/` にビルドして起動する。通常の console REPL の `bin/` とは別の出力先。
host は IPv4 `127.0.0.1` の空きポートを選び、`.nrepl-port` と起動メッセージへポート番号を出す。
同時起動は `.local/nrepl-host.lock` で防ぐ。起動中の nREPL host へ再ビルドは行わない。

以下は **lab 単体を開いた場合の専用設定による手順**。親フォルダーを開いたまま使う場合の制約は後述。

1. VS Code で lab 単体を開く。
2. **Ctrl＋Shift＋P** から **Calva: Connect to a Running REPL Server in the Project** を実行する。
3. プロジェクトルートを求められたら **`C:\dev\wslc-clr-lab`** を選ぶ。用意した専用設定では `projectRootPath` で指定する。
4. 専用の **ClojureCLR (.NET host, experimental)** を選ぶ。lab 単体の設定では自動選択される。`.nrepl-port` のポートへ接続する設定で、手動接続には **Generic** も使える。ポート入力を求められたら、起動メッセージのポート番号を使い `127.0.0.1:番号` を指定する。
5. `notebooks/connection.clj` の式を評価する。

```clojure
(in-ns 'user)
[(clojure-version)
 (System.Runtime.InteropServices.RuntimeInformation/FrameworkDescription)
 (WslcClrLab.Lab/Probe)]
```

接続解除だけでは外部起動した host は終了しない。実行中の Linux 操作が返った後、実験用 host を終了するには次を評価する。

```clojure
(in-ns 'user)
(WslcClrLab.Lab/Stop)
```

`Lab/Stop` は待受停止・`.nrepl-port` 削除・host lock 解放の後、この専用 CLR プロセスを終了する。
接続を保持するクライアントも切断されるため、終了フォームの応答前に Calva が切断を表示する場合がある。
公開版 alpha nREPL の listener 停止だけでは、クライアントの future によりプロセスが残ることがあったため、専用 host 側で終了を完結させる。
他のアプリへ組み込む場合の汎用的な終了 API としては扱わない。
プロセスを強制終了した場合はポートファイルが残り得るので、そこにある番号だけで起動中とは判断しない。

### 終了後の端末を片付ける

`Lab/Stop` で処理が終わった後、不要になった端末は VS Code の端末一覧から閉じられる。

| 端末 | 閉じた場合の影響 |
| --- | --- |
| Calva Output / Joyride Output | 表示用。CLR REPL 本体は止まらない。次の出力時に再表示されることがある |
| Calva Jack-in: ... | 起動した REPL と結び付いており、動作中に閉じると REPL も終了する。終了済みのものは閉じてよい |
| PowerShell から host を直接起動した端末 | 実行中に閉じると、その host も終了する |

同名の Jack-in 端末が複数ある場合は、終了したものから片付ける。使い続ける REPL の起動端末は残す。
REPL 画面のファイルを閉じる操作と、host の終了・起動端末の片付けは別の操作として扱う。

## Calva から起動する（Jack-in の確認手順）

[.vscode/settings.json](../.vscode/settings.json) は Calva 公式の custom Jack-in 設定を使う。
`autoSelectForJackIn`・`autoSelectForConnect` と `projectRootPath` で lab を選び、`selectedPortBehaviour: connect` でポートファイルから接続する構成。
`JACK_IN_NREPL_PORT_FILE` が渡された場合、host はそのファイルへポートを書く。

以下は lab 単体を開いた場合の確認手順で、横断 workspace での運用を置き換えるものではない。

1. 初回準備の restore を終え、VS Code で lab 単体を開く。
2. 同じ lab で外部起動した nREPL が動いている場合は、処理が返った後に `(WslcClrLab.Lab/Stop)` で終了する。再起動すると Var に保持した値は失われる。
3. **Ctrl＋Shift＋P** → **Calva: Start a Project REPL and Connect (aka Jack-In)** を実行する。
   種類の選択を求められたら **ClojureCLR (.NET host, experimental)** を選ぶ。
4. 起動後、`notebooks/connection.clj` の式を評価して CLR と WSLc の応答を確認する。
5. host の終了は上記の `Lab/Stop`。接続解除だけでプロセスが終了したと判断しない。

2026-12-13、別フォルダーで同じ起動スクリプトを実行し、Calva と同じ `JACK_IN_NREPL_PORT_FILE` の受渡しを検証した。
ビルド・動的ポート通知・nREPL 経由の CLR 評価・別評価での Var 保持・`Lab/Stop` による終了コード0・ポートファイル削除が成功した。
接続を保持した状態での host 終了と再起動は `checks/nrepl-lifecycle.ps1` で検査できる。専用の検査用 host を使い、Linux は起動しない。

標準 Jack-in を単体フォルダーの画面から選ぶ一連の手動操作は未確認。
横断 workspace で Joyride から同じ Calva コマンドへ設定を渡す経路は、下記のとおり実測済み。

## 横断 workspace から Joyride で起動する

各リポジトリの依存・起動方法・専用設定は、それぞれのリポジトリ内に閉じる。
横断 workspace に lab 固有の設定を追加したり、lab 用 workspace へ切り替えたりする方法は採用しない。

子リポジトリの `.vscode/settings.json` を、VS Code が親 workspace の設定として自動で読むわけではない。
共通の [Joyride スクリプト](../scripts/joyride/repository_repl.cljs) が対象リポジトリの設定を読み、Calva の `jackIn` コマンドに接続設定を引数で渡す。

### 初回導入

検証版は Joyride 0.0.93 / Calva 2.0.614。VS Code CLI `code` が使える PowerShell で実行する。

```powershell
code --install-extension betterthantomorrow.joyride@0.0.93
cd C:\dev\wslc-clr-lab
.\scripts\install-joyride-launcher.ps1
```

installer が作るのは **`~/.config/joyride/scripts/repository_repl.cljs` の汎用スクリプト1本**。
このコードに製品名・リポジトリの配置パス・起動設定は持たせず、実行時に対象リポジトリから読む。
既存スクリプトと内容が異なる場合は上書きしない。更新時は内容を確認して installer の `-Force` を使う。

### 普段の操作

1. `C:\dev` を開いたまま、対象リポジトリ内のソースや設定ファイルを開く。lab なら `notebooks/connection.clj`。
2. **Ctrl＋Shift＋P → Joyride: Run User Script** → **repository_repl.cljs** を選ぶ。
3. 共通スクリプトが最も近い `.git` を持つリポジトリを特定し、その `.vscode/settings.json` の `calva.replConnectSequences` を読む。
4. 設定が複数ある場合は選ぶ。`projectRootPath` はそのリポジトリを基準に解決し、絶対パスへ変換した設定を Calva に渡す。
5. 接続後は lab のフォームを評価する。終了は、Linux 操作が返った後に `(WslcClrLab.Lab/Stop)`。

Calva の REPL 出力ファイルを選択中の場合は起動せず、対象リポジトリのファイルを開くよう案内する。
設定がない場合も親の設定へフォールバックしない。別リポジトリや入れ子の別 Git ルートを起動先とする設定は拒否する。

### REPL 画面のファイルを確認する

接続先の project root と、Calva の REPL 画面用ファイルの場所は別に確認する。
Calva の REPL 画面はウィンドウ内で共有され、一度決まったファイルのパスは REPL 本体を停止しても保持される。
以前のプロジェクトのファイルが使われていた場合、単に lab へ接続し直すだけで保存先が切り替わるとは扱わない。

接続を終了した状態で **Developer: Reload Window** を行い、その後 lab のファイルから Joyride の共通スクリプトを最初に実行する。
この手順を利用者が実行し、**`wslc-clr-lab\.calva\repl.calva-repl`** が REPL 画面になることを確認した。

**Calva: Show/Open REPL Window** は REPL 画面を表示するコマンド。パス確認の機能ではない。
実パスは開かれたタブのパンくずや、タブのコンテキストメニューからパスをコピーして確認する。
生成された `.calva/repl.calva-repl` は Git 対象外。残したい試行は `notebooks/` などの通常のソースへ保存する。

この確認は、初期化後に lab のファイルが選ばれることの確認であり、複数リポジトリの REPL 画面・履歴が自動で分離されることの確認ではない。

### 検証範囲と制限

共通処理の設定読取り、独立したリポジトリの識別、最も近い Git ルートの選択、設定不足・別リポジトリを起動先とする設定の拒否を確認した。
Joyride から接続設定を直接 Calva へ渡す経路では、workspace が `C:\dev` のまま、project root が lab・session 名が `clr` となることと、CLR/.NET/WSLc SDK の評価成功を確認した。
さらに Run User Script と同じコマンド入口からの再起動・接続・評価・`Lab/Stop` による終了を確認した。検証後の CLR REPL は停止した。
ホストの起動メッセージを Calva が検出する `nREPL server started on port ... on host 127.0.0.1` に揃えた。
親 workspace の設定ファイルは変更されていないことを比較確認している。

試作の設定ファイル読取りは **厳密な JSON のみ**。VS Code で使えるコメントや末尾カンマを含む JSONC は未対応。
利用者のメニュー操作でも起動成功を確認した。複数の実プロジェクトの同時接続と、REPL 画面・履歴の分離は追加の確認項目。
Joyride のエディター操作用 MCP と、CLR の評価に使う Calva Backseat Driver MCP は別サーバー。通常の手動利用に MCP の設定は不要。

## パッケージの制約と起動アダプター

使用パッケージは NuGet `clojure.tools.nrepl` **0.1.0-alpha2**。実験段階として扱う。
この版の `start-server!` は数値の host も `Dns.GetHostEntry` で引き直し、先頭アドレスを選ぶ。
この PC では `127.0.0.1` 指定でもネットワークインターフェースの IPv6 アドレスになり、IPv4 localhost から接続できなかった。
該当 host は停止し、[dev/nrepl.clj](../dev/nrepl.clj) で `IPAddress.Loopback` に明示的に bind するアダプターへ変更した。
変更後の実際の TCP 待受が `127.0.0.1` であることと Calva 接続成功を確認した。ライブラリ本体のソースは変更していない。
内部の server/listen と middleware を使うため、パッケージ更新時には再検証が必要。

例外のメッセージは表示できたが、Backseat Driver が返す詳細 stacktrace は空だった。
補完・定義ジャンプ・デバッガ・interrupt・複数クライアント間の状態分離は未検証。JVM 用 cider-nrepl の全機能が使えるとは扱わない。

## 参考

- [Calva の custom 接続・Jack-in](https://calva.io/connect-sequences/)
- [Calva + ClojureCLR の既存 starter](https://github.com/PEZ/clojure-clr-starter)
- [CLR nREPL のソース](https://github.com/clojure/clr.tools.nrepl)
- [NuGet clojure.tools.nrepl 0.1.0-alpha2](https://www.nuget.org/packages/clojure.tools.nrepl/0.1.0-alpha2)
