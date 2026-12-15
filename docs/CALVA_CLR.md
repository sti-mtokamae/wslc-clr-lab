# Calva + ClojureCLR

`C:\dev` を横断 workspace として開いたまま、リポジトリ内の設定から専用 REPL を起動・接続するためのガイド。
SDK と依存の準備は [lab の README](../README.md#初回準備)、Web アプリ固有の操作は [CLR Star Bridge の README](../app-projects/clr-star-bridge/README.md) を参照。

## 接続先

| 用途 | Joyride で選ぶ設定 | session | project root |
| --- | --- | --- | --- |
| WSLc 操作 | ClojureCLR (.NET host, experimental) | `clr` | `C:\dev\wslc-clr-lab` |
| Web 実験 | CLR Star Bridge (Razor + Datastar) | `clr-star` | `C:\dev\wslc-clr-lab\app-projects\clr-star-bridge` |
| Pleasanter 観察・操作 | Pleasanter (ClojureCLR + Web) | `pleasanter` | `C:\dev\wslc-clr-lab\app-projects\pleasanter-lab` |

session 名は Calva 上の識別名で、すべて ClojureCLR。Generic 接続の既定名は `clj`。
Pleasanter の準備・レシピ・DB の扱いは [専用 README](../app-projects/pleasanter-lab/README.md#同一プロセスの-clojureclr-repl) を参照。
AI からの評価でも、project root・namespace・session key を確認して対象を明示する。

## 初回導入

ブラウザー側の ClojureScript 接続は [共用 browser-repl](../browser-repl/README.md) と
[Pleasanter の適用ガイド](../app-projects/pleasanter-lab/browser/README.md) を参照。
shadow-cljs の JVM session とブラウザー session は、上表の ClojureCLR session とは別。
同じ共通ランチャーから、リポジトリ内の browser 用接続設定を選べる。

VS Code に Calva が必要。共通ランチャーは Joyride のユーザースクリプトとして一度だけ配置する。
検証構成は Joyride 0.0.93 / Calva 2.0.614。VS Code CLI `code` が使える PowerShell で実行する。

```powershell
code --install-extension betterthantomorrow.joyride@0.0.93
cd C:\dev\wslc-clr-lab
.\scripts\install-joyride-launcher.ps1
```

配置先は `~/.config/joyride/scripts/repository_repl.cljs`。
起動コマンドやプロジェクトのパスは埋め込まず、対象 repository の [.vscode/settings.json](../.vscode/settings.json) から読む。
既存のユーザースクリプトと内容が異なる場合は上書きしない。更新内容を確認したうえで installer の `-Force` を使う。

## 普段の起動・接続

1. 初回準備と、使うプロジェクトの locked restore を済ませる。
2. 対象のソースファイルを開く。WSLc 操作用なら `notebooks/connection.clj`、Web 用なら `app-projects/clr-star-bridge/notebooks/recipes.clj`。
3. **Ctrl＋Shift＋P → Joyride: Run User Script → repository_repl.cljs** を実行する。
4. 上の表から用途に合う設定を選ぶ。起動済みの同じ host へ接続する場合は、下の手動接続を使い、二重起動しない。
5. 接続先の session を確認し、対象レシピのフォームを評価する。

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
**Connect to a Running REPL Server in the Project** から Generic を選び、表の project root と `127.0.0.1:ポート番号` を指定する。

lab 単体を開く場合は、標準の **Calva: Start a Project REPL and Connect (aka Jack-In)** と専用設定も利用できる構成。
この標準メニューからの起動操作は未確認。横断 workspace では上記の Joyride 入口を使う。

## 終了と端末の片付け

Calva の接続解除だけでは host は終了しない。用途に合う終了フォームを評価する。

| host | 終了フォーム |
| --- | --- |
| WSLc 操作用 | Linux 操作が返った後に `(WslcClrLab.Lab/Stop)` |
| Web 実験用 | `(ClrStarBridge.App/StopHost)` |
| Pleasanter 用 | `(PleasanterLab.App/Stop)` |

これらは専用 host の終了 API。待受・ポートファイル・host lock を片付け、接続中のクライアントも終了する。
終了フォームへの応答より先に Calva が切断を表示する場合がある。強制終了時はポートファイルが残り得るため、その存在だけで起動中とは判断しない。

| 表示・端末 | 扱い |
| --- | --- |
| Calva Output / Joyride Output | 表示用。閉じても REPL 本体は止まらず、次の出力で再表示される場合がある |
| Calva Jack-in / host 起動用 PowerShell | 動作中に閉じると host に影響する。終了フォームで停止してから閉じる |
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
- 補完・定義ジャンプ・デバッガ・interrupt・複数クライアント間の状態分離は未検証。JVM 用 cider-nrepl と同等の機能は前提にしない。例外メッセージは取得できたが、MCP の詳細 stacktrace は空だった。

使用する `clojure.tools.nrepl` は 0.1.0-alpha2。この版の host 名解決を避け、[dev/nrepl.clj](../dev/nrepl.clj) で IPv4 loopback へ明示的に bind している。
listener 停止後もクライアントの future が残るため、専用 host 側でプロセス終了まで完結させる。
内部 API を使うアダプターなので、パッケージ更新時は再検証する。接続保持中の終了・再起動は [checks/nrepl-lifecycle.ps1](../checks/nrepl-lifecycle.ps1) で検査できる。

AI の CLR 評価は Calva Backseat Driver MCP、エディター操作は Joyride MCP を使う。両者は別サーバーで、手動の Calva 利用に MCP は不要。

## 参考

- [Calva の custom 接続・Jack-in](https://calva.io/connect-sequences/)
- [Calva + ClojureCLR starter](https://github.com/PEZ/clojure-clr-starter)
- [CLR nREPL](https://github.com/clojure/clr.tools.nrepl)
