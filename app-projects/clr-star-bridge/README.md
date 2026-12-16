# CLR Star Bridge

.NET／ClojureCLR の REPL から表示と処理を組み替える、ローカルの Web 実験。
ソフトウェア探索の道具立てを使い、開発者と AI が既存ライブラリーの動作を確かめ、表示・通知処理をレシピで組合せる適用例。
ASP.NET Core・Razor・Datastar の既存機能を使い、C# は型・非同期処理・ライブラリー間の接続を補う。
このアプリは lab と同じ Git で管理する独立した `.csproj`。WSLc SDK は参照せず、Windows ホスト上で動く。

```text
ClojureCLR のレシピ
  → Razor の実行時コンパイル・HTML 生成
  → Datastar .NET SDK による SSE 配信
  → ブラウザーの通知領域を更新
```

## 構成

| 対象 | 役割 |
| --- | --- |
| [ClrStarBridge.csproj](ClrStarBridge.csproj)・[packages.lock.json](packages.lock.json) | アプリの依存と解決結果の固定 |
| [Program.cs](Program.cs)・[start.ps1](start.ps1) | 専用 CLR REPL の起動・終了 |
| [Views.cs](Views.cs) | RazorLight によるテンプレート登録・コンパイル・描画 |
| [Web.cs](Web.cs) | Kestrel の起動、Clojure の処理 Var 呼出し、通知チャネルと SDK の接続 |
| [views/](views/) | .NET のエディターでも編集できる Razor テンプレート |
| [notebooks/recipes.clj](notebooks/recipes.clj) | HTTP 処理、表示・通知の組み立て、対話用フォーム |
| [checks/smoke.clj](checks/smoke.clj) | HTTP／SSE と動的な再定義の検査 |
| [browser/](browser/README.md) | 任意の ClojureScript REPL と React アイランド。Datastar との所有範囲を検証 |

ClojureCLR 1.12.6、RazorLight 2.3.1、Datastar .NET SDK 1.4.0 を使用。
SSE の形式・ヘッダー・送信は SDK に任せる。Giraffe はこの最小実験には追加していない。

SDK と NuGet キャッシュは lab の `.dotnet/`・`.local/nuget/` を使う。
Kestrel は SDK 同梱の `.dotnet/shared/Microsoft.AspNetCore.App/10.0.16/` にあり、アプリのプロセス内へ読み込む。
ビルド出力、`.local/host/`、`.nrepl-port` はこのアプリ配下に置き、Git 対象外。
ルートの WSLc 操作用プロジェクトとは、依存・ビルド・起動プロセスを分けている。

## 初回準備と起動

Windows x64・PowerShell 7 と、lab のローカル SDK が必要。SDK が未導入なら、lab ルートで
[`scripts/bootstrap.ps1`](../../scripts/bootstrap.ps1) を実行する。共通環境は [lab の README](../../README.md#初回準備) を参照。
このアプリの実行に WSL/WSLc は不要。NuGet とブラウザー用 Datastar の CDN 読込みにはネットワーク接続が必要。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\clr-star-bridge
..\..\dotnet.ps1 restore ClrStarBridge.csproj --locked-mode
.\start.ps1
```

`start.ps1` は `.local/host/` へビルドし、IPv4 localhost の空きポートで nREPL を起動する。
ポートはこのアプリの `.nrepl-port` と起動メッセージへ出力する。
**この時点では HTTP は未起動**。接続後にレシピから起動する。

## Calva

共通の Joyride ランチャーが未導入なら、[Calva ガイドの初回導入](../../docs/CALVA_CLR.md#初回導入) を行う。
host が未起動の場合は次の手順で起動・接続する。前項の `start.ps1` を実行済みなら、下の Generic 接続へ進む。

1. `C:\dev` を開いたまま、このアプリの `notebooks/recipes.clj` を開く。
2. **Ctrl＋Shift＋P → Joyride: Run User Script → repository_repl.cljs** を実行する。
3. **CLR Star Bridge (Razor + Datastar)** を選ぶ。専用 session 名は **`clr-star`**。

接続設定は [lab 内の設定](../../.vscode/settings.json) にあり、親 `C:\dev` の設定変更は不要。
上の手動起動と Joyride の Jack-in は重ねない。手動で `start.ps1` を起動した場合は Calva の Generic 接続を使い、project root を
`C:\dev\wslc-clr-lab\app-projects\clr-star-bridge`、ポートをその配下の `.nrepl-port` に合わせる。
既存の WSLc 操作用 `clr` とは別プロセス。AI から評価する場合も project root・session を確認し、
namespace `clr-star-bridge.recipes` と session key を明示する。
REPL 出力ファイルの共有など、Calva 共通の制約は [Calva ガイド](../../docs/CALVA_CLR.md) を参照。

## レシピで試す

[notebooks/recipes.clj](notebooks/recipes.clj) の `comment` 内のフォームを一つずつ評価する。

```clojure
(in-ns 'clr-star-bridge.recipes)
(def url (Web/Start 5091))
url
```

ブラウザーで `http://127.0.0.1:5091/` を開くと通知用の SSE 接続を開始する。

```clojure
Web/Connections
(notify! "REPL からの通知")

(define-view! :notice
  "<section id=\"notice\"><strong>@Model.Message</strong></section>")
(notify! "再定義した表示で通知")
```

通常の `.cshtml` を編集する場合は、次の評価で読込み・配信する。サーバーや接続の再起動は不要。

```clojure
(load-views!)
(notify! "ファイルの定義へ戻しました")
```

レシピの map は、キーの名前を使って .NET の `ExpandoObject` へ渡す。
テンプレートはその場でコンパイルし、同じ内容は再利用する。コンパイルに失敗した定義へは切り替えない。
Razor 内のリテラル `@` は `@@` と書く（Datastar の `@get`・`@post`、CDN URL など）。
`Web` は現在の関数を固定せず Var を呼ぶため、`handle-request` の再定義も次のリクエストに反映する。
通知データはチャネル経由で接続ごとの処理へ渡し、切断や host 停止で待ち受けを解除する。

React アイランドも試す場合は、[browser ガイド](browser/README.md) に進む。
共用 React オプションを使い、CLR REPL の外枠更新とブラウザー REPL のコンポーネント操作を組み合わせる。
通常の `Web/Start` は React／browser-repl を読み込まない。

## 停止

```clojure
(Web/Stop)      ; HTTP だけを停止。REPL は続ける。
(App/StopHost)  ; このアプリの HTTP と nREPL を終了。
```

Calva の切断だけでは host は終了しない。終了後の Jack-in 端末は閉じてよい。
既存の WSLc 操作用 `clr` を、このアプリのために再起動する必要はない。

## 検査と確認範囲

専用のプロセス・空きポートで HTTP／SSE を検査する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\clr-star-bridge
..\..\dotnet.ps1 build ClrStarBridge.csproj --no-restore
..\..\dotnet.ps1 bin/Debug/net10.0/ClrStarBridge.dll --eval-file checks/smoke.clj
```

2026-12-14 に確認:

- locked restore、Web／WSLc 両プロジェクトのビルドが成功。
- 専用 REPL から HTTP を起動し、Edge で初期表示・ボタンと REPL からの通知を確認。
- ページ再読込みなしで Razor を再定義し、見出し・本文の表示変更を確認。
- Calva API 経由で `clr` と `clr-star` の併存、MCP からのフォーム評価を確認。
- smoke で2接続への配信、エスケープ、コンパイル再利用、失敗時の旧定義維持、HTTP 処理 Var の差し替え、接続保持中の停止と再起動を確認。
- Web host 終了後の専用ポートファイル削除と、既存 `clr` の接続維持を確認。

Joyride の設定選択画面から新しい host を Jack-in する一連の UI 操作は未確認。
同じ起動スクリプトの手動起動と、新しい project root を渡した Calva 接続は確認済み。

2026-12-15、実ブラウザーで React の mount、SSE による外枠更新時の state／DOM 維持、島の削除時の effect 解放、再挿入時の state 初期化を確認した。
操作と確認フォームは [browser ガイド](browser/README.md) に記載する。

外部の業務 API、認証、複数サーバーへの配信は未接続。
通知はメモリー内で、再送・永続化・低速クライアント向けの制御は未実装。
Razor の再定義は新しいキャッシュキーでコンパイルするため、長い編集作業では host を起動し直して再開する。
テンプレートは開発者が編集するコードとして扱う。
