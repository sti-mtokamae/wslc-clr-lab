# CLR Star Bridge

.NET／ClojureCLR の REPL から表示と処理を組み替える、ローカルの Web 実験。
ソフトウェア探索の道具立てを使い、開発者と AI が既存ライブラリーの動作を確かめ、表示・通知処理をレシピで組合せる適用例。
ASP.NET Core・Razor・Datastar の既存機能を使い、C# は型・非同期処理・ライブラリー間の接続を補う。
このアプリは lab と同じ Git で管理する独立した `.csproj`。WSLc SDK は参照せず、Windows ホスト上で動く。

現在のlabでは、このアプリを主な探索対象とする。通知などの処理を調べる際にレシピ検索・観察の保存・比較・再開を実際に使い、その使い勝手から汎用の探索機能を改善する。通知前後の一巡が最初の適用で、共通機能の目的と現在地は[全体計画](../../docs/EXPLORATION_DATA_PLAN.md)に置く。

```text
ClojureCLR のレシピ
  → Razor の実行時コンパイル・HTML 生成
  → Datastar .NET SDK による SSE 配信
  → ブラウザーの通知領域を更新
```

## レシピを探して前回の調査から再開する

このアプリも同じGitのため、説明データはlabの固定目次[recipes/catalog.edn](../../recipes/catalog.edn)で管理する。アプリ用の別目次や専用の検索処理は持たない。

### Webで探す

[初回準備からHTTP・Web目次の起動まで](#初回準備と起動)を順に行い、トップページの「レシピの目次を開く」、または`http://127.0.0.1:5091/recipes`へ進む。別のHTTPポートを選んだ場合は、そのポートの`/recipes`を開く。
通常の`Web/Start`で利用でき、目次を見るためにブラウザー用REPLやReactを起動する必要はない。

説明の部分一致・タグ・実行環境を組み合わせて絞り込み、一覧からレシピを選ぶ。詳細には実行環境・前提条件・操作の範囲・ソースと実行手順の場所を表示する。VS CodeのURI handlerが登録されていれば「VS Codeで開く」から対象ファイルを開ける。絶対パスを表示して参照することもできる。
検索ごとに`read-lab-catalog`で同じEDNを読み、既存の`search`・`references`を使う。検索URLは再読込みやブックマークに使える。HTTPが起動した後の閲覧・検索に、REPLの接続・フォーム評価は不要。
取得したレシピは、詳細に書かれたsessionと手順に従って実行する。

### REPLで探す・保存済み観察から再開する

入口は[notebooks/observations.clj](notebooks/observations.clj)。labの共有CLR（`clr`）またはアプリの`clr-star`でロードし、冒頭の検索フォームから始める。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/app-projects/clr-star-bridge/notebooks/observations.clj")
(in-ns 'clr-star-bridge.observations)
(def recipe-index (catalog/read-lab-catalog))
(select-keys recipe-index [:ok? :errors])
(catalog/search recipe-index {:tags #{:clr-star}})
(catalog/references recipe-index ["wslc-clr-lab" :clr-star/notice-observation])
```

通知更新、観察・保存・比較・再開の一巡、ブラウザー取得、JVM受渡しの4件が見つかる。返った`:runtime`・`:requires`を確認し、`:source`・`:example`のファイルと`:locator`から手順を辿る。
通知更新は`clr-star`で実行し、観察から保存までは[通知前後の実観察](browser/OBSERVATION.md)にある複数REPLを順に使う。業務DBやWSLcは使わない。

前回保存した`after.edn`の絶対パスがあれば、同じCLRで次を評価する。目次検索・保存済み記録の再開にはアプリのHTTPやブラウザーは不要。
clone先ではGit管理された探索記録から続きを調べられる。このアプリの既存の実演・検証出力はGit対象外の`.local/observations/`にある。そのローカルEDNも必要な場合だけ、[記録の引継ぎ手順](../../docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)に従って復元する。

```clojure
(in-ns 'clr-star-bridge.observations)
(def previous-observation (store/read-record "<前回の保存先の絶対パス>/after.edn"))
(def previous-investigation (store/resume (catalog/read-lab-catalog) previous-observation))
(:body (:observation previous-investigation))
(get-in previous-investigation [:recipe :references])
(:warnings previous-investigation)
```

保存した値と、このアプリの取得・保存・比較手順への参照が返る。操作は自動再実行しない。参照先は現在のチェックアウトなので、保存した対象版との未照合を示す警告も読む。
以前の共通レシピキーで保存した記録は共通処理への参照が返り、新しくアプリ用キーで保存した記録はこのアプリの手順へ戻る。保存済みファイルの自動探索・過去のソース版への復元は行わない。

## 構成

| 対象 | 役割 |
| --- | --- |
| [ClrStarBridge.csproj](ClrStarBridge.csproj)・[packages.lock.json](packages.lock.json) | アプリの依存と解決結果の固定 |
| [Program.cs](Program.cs)・[start.ps1](start.ps1) | 専用 CLR REPL の起動・終了 |
| [Views.cs](Views.cs) | RazorLight によるテンプレート登録・コンパイル・描画 |
| [Web.cs](Web.cs) | Kestrel の起動、Clojure の処理 Var 呼出し、通知チャネルと SDK の接続 |
| [views/](views/) | .NET のエディターでも編集できる Razor テンプレート |
| [notebooks/recipes.clj](notebooks/recipes.clj) | HTTP 処理、表示・通知の組み立て、対話用フォーム |
| [notebooks/catalog.clj](notebooks/catalog.clj)・[views/catalog-page.cshtml](views/catalog-page.cshtml) | 共通目次のWeb用アダプターと一覧・検索・詳細。目次や検索ロジックは複製しない |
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
[`scripts/bootstrap.ps1`](../../scripts/bootstrap.ps1) を実行する。共通環境は [lab の README](../../README.md#共通の準備) を参照。
このアプリの実行に WSL/WSLc は不要。NuGet とブラウザー用 Datastar の CDN 読込みにはネットワーク接続が必要。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\clr-star-bridge
..\..\dotnet.ps1 restore ClrStarBridge.csproj --locked-mode
.\start.ps1
```

`start.ps1` は `.local/host/` へビルドし、IPv4 localhost の空きポートで nREPL を起動する。
ポートはこのアプリの `.nrepl-port` と起動メッセージへ出力する。
**この時点では HTTP は未起動**。接続後にレシピから起動する。
hostはアプリの作業ディレクトリにある`notebooks/recipes.clj`を`load-file`で読み込む。関連レシピの相対位置を解決するため、上記のとおりアプリのディレクトリから起動する。

### HTTPを起動してWeb目次を開く

続けて[Calvaの接続手順](#calva)で、このアプリの`clr-star`へ接続する。手動起動済みならGeneric接続を使う。namespaceと実行先を確認し、次を1フォームずつ評価する。

```clojure
(in-ns 'clr-star-bridge.recipes)
(def url (Web/Start 5091))
url
```

返ったURLをブラウザーで開き、トップページの「レシピの目次を開く」を選ぶ。標準では`http://127.0.0.1:5091/recipes`。一覧11件と検索フォームが表示されれば起動を確認できる。別ポートなら返ったURLの`/recipes`へ進む。
Web目次の閲覧にはshadow-cljs・ブラウザーREPL・Reactは不要。以後は[検索・詳細の使い方](#webで探す)、通知も試す場合は[レシピで試す](#レシピで試す)へ進む。
終了は同じnamespaceで`(Web/Stop)`（HTTPのみ）または`(App/StopHost)`（HTTPとnREPL）。詳しくは[停止](#停止)を参照。

## Calva

共通の Joyride ランチャーが未導入なら、[Calva ガイドの初回導入](../../docs/CALVA_CLR.md#初回導入) を行う。
host が未起動の場合は次の手順で起動・接続する。前項の `start.ps1` を実行済みなら、Joyride の **Connect to running CLR Star Bridge backend** を選ぶか、下の Generic 接続へ進む。接続専用項目が停止した場合は、表示された理由と[初回準備と起動](#初回準備と起動)の待受を確認する。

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
前項でHTTPを起動済みなら`Web/Start`を再評価せず、ブラウザーでトップページを開くところから続ける。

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
起動時のClojureソースは`load-file`で読み、ソースの場所を表す`*file*`を保持する。Web目次のアダプターはその場所からlabの共通目次部品を読み込む。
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

この検査は専用プロセスで実行する。Web目次の検索・詳細・エラー応答と、既存の通知・SSEを確認する。最後に[checks/catalog.clj](checks/catalog.clj)の検査を呼び、共通検索との一致、表示内容のエスケープ、リクエストごとの目次再読込みも確かめる。`catalog.clj`をロードしただけでは検査は実行しない。

2026-12-20、Web目次を追加。別出力先へのビルドは警告・エラー0、専用プロセスでHTTP／SSEの27項目とWeb目次の4テスト・24項目が成功した。実ブラウザーのレンダリングで通常幅・狭い幅の一覧と詳細を確認した。共有REPLと既存HTTPは停止せず、検査用HTTPは終了時に回収した。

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

2026-12-20、Web目次を確認:

- 新しいプロセスでのビルド・起動と、既存のHTTP／SSE smokeが成功。
- 同じsmokeに、一覧11件、説明・タグ・実行環境のAND検索、詳細と検索リンクの保持、入力のHTMLエスケープを追加。不明な条件は400、不明なIDは404、目次読込み失敗は503、検索0件は200として確認。
- 実ブラウザーで検索フォーム・詳細・再読込みによる条件保持を確認。幅1180px／390pxで横方向のはみ出しがないことと、狭い画面で詳細が先に表示されることを確認。
- VS Codeへの参照URIと絶対パスの表示を確認。URI handler経由でエディターを開く操作は未確認。
- 共通目次の既存テストは5件・78アサーションが成功。

外部の業務 API、認証、複数サーバーへの配信は未接続。
通知はメモリー内で、再送・永続化・低速クライアント向けの制御は未実装。
Razor の再定義は新しいキャッシュキーでコンパイルするため、長い編集作業では host を起動し直して再開する。
テンプレートは開発者が編集するコードとして扱う。
