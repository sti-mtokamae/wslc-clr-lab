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
VS Code の workspace は `C:\dev` のままでもよい。workspace のルートと、この lab のプロジェクトルートは別に設定する。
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

1. VS Code で lab 単体を開くか、後述の親 workspace 用設定を追加して **`C:\dev` を開いたまま**使う。
2. **Ctrl＋Shift＋P** から **Calva: Connect to a Running REPL Server in the Project** を実行する。
3. プロジェクトルートを求められたら **`C:\dev\wslc-clr-lab`** を選ぶ。親 workspace の一覧に lab がない場合の選び方は後述。
4. 専用の **ClojureCLR (.NET host, experimental)** を選ぶ。lab 単体の設定では自動選択される。`.nrepl-port` のポートへ接続する設定で、手動接続には **Generic** も使える。ポート入力を求められたら、起動メッセージの `127.0.0.1:番号` を指定する。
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

## Calva から起動する（Jack-in の確認手順）

[.vscode/settings.json](../.vscode/settings.json) は Calva 公式の custom Jack-in 設定を使う。
`autoSelectForJackIn`・`autoSelectForConnect` と `projectRootPath` で lab を選び、`selectedPortBehaviour: connect` でポートファイルから接続する構成。
`JACK_IN_NREPL_PORT_FILE` が渡された場合、host はそのファイルへポートを書く。

1. 初回準備の restore を終え、VS Code で lab 単体を開くか、下記の親 workspace 用設定を追加する。
2. 同じ lab で外部起動した nREPL が動いている場合は、処理が返った後に `(WslcClrLab.Lab/Stop)` で終了する。再起動すると Var に保持した値は失われる。
3. **Ctrl＋Shift＋P** → **Calva: Start a Project REPL and Connect (aka Jack-In)** を実行する。
   親 workspace では **ClojureCLR (.NET host, experimental)** を選ぶ。
4. 起動後、`notebooks/connection.clj` の式を評価して CLR と WSLc の応答を確認する。
5. host の終了は上記の `Lab/Stop`。接続解除だけでプロセスが終了したと判断しない。

2026-12-13、別フォルダーで同じ起動スクリプトを実行し、Calva と同じ `JACK_IN_NREPL_PORT_FILE` の受渡しを検証した。
ビルド・動的ポート通知・nREPL 経由の CLR 評価・別評価での Var 保持・`Lab/Stop` による終了コード0・ポートファイル削除が成功した。
接続を保持した状態での host 終了と再起動は `checks/nrepl-lifecycle.ps1` で検査できる。専用の検査用 host を使い、Linux は起動しない。

**Calva UI から Jack-in を実行して自動接続する一連の操作は、まだ未検証。**
手動起動後の Generic 接続・Calva／Backseat Driver からの評価は実測済みで、上記のスクリプト単体の検証と区別する。

## 親 workspace（C:\dev）から使う

VS Code で `C:\dev` を開いている場合、子フォルダーの `.vscode/settings.json` は workspace 設定として読み込まれない。
`C:\dev\.vscode\settings.json` の既存 `calva.replConnectSequences` 配列に、次の要素を追加する。他の接続設定や項目は維持する。

```json
{
  "name": "ClojureCLR (.NET host, experimental)",
  "projectType": "custom",
  "projectRootPath": ["wslc-clr-lab"],
  "customJackInCommandLine": "pwsh -NoProfile -File scripts/start-nrepl.ps1",
  "nReplPortFile": [".nrepl-port"],
  "selectedPortBehaviour": "connect",
  "autoSelectForJackIn": false,
  "autoSelectForConnect": false,
  "cljsType": "none",
  "replSessionNames": { "primary": "clr" }
}
```

親 workspace では他のプロジェクトも扱うため、接続設定はメニューで選ぶ。
最初の Project Root 一覧に lab がない場合は workspace の `C:\dev` を選び、続く種類の一覧で上記の ClojureCLR 設定を選ぶ。
専用設定の `projectRootPath` が優先され、実際の起動先・作業ディレクトリ・ポートファイルの基準は **`C:\dev\wslc-clr-lab`** になる。
root が切り替わった旨の Calva 出力が出る場合がある。初期の選択画面と、実際に使うプロジェクトルートを区別する。
親 workspace 自体の設定は各利用者のローカル設定で、このリポジトリには含めない。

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
