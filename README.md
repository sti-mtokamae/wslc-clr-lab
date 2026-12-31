# WSLc / .NET / ClojureCLR / ClojureScript lab

人とAIが共有REPLでソフトウェアを操作・観察し、確認した手順（レシピ）と記録を残して、前回の続きから調査を再開するための実験の場。
サーバー内の値・ソース・ブラウザーの表示を照合し、ほかのアプリにも使える探索の道具を育てる。

現在は **CLR Star Bridge** を主な題材に、レシピを探し、観察結果を保存・比較し、記録から調査を再開できる。実機で確認した範囲は[到達点と残る確認](#到達点と残る確認)、開発の現在地と次の作業は[全体計画](docs/EXPLORATION_DATA_PLAN.md)を参照。

## まず一巡する

アプリやREPLを起動せずに、[保存済みのReactカウンター観察](app-projects/clr-star-bridge/browser/observations/react-counter-resume-20261229.md)を見返せます。完成EDN、次に参照するフォームとその実行先を確認できます。

今回はCLR Star Bridgeの通知画面を使って、表示を変え、結果を観察し、記録から調査を再開する流れを試します。

1. **画面を開く**。アプリとブラウザーを準備します。[準備・接続](app-projects/clr-star-bridge/browser/OBSERVATION.md#1-アプリとブラウザーを準備する)
2. **通知を変える**。変更前と変更後の表示を読み取ります。[操作・観察](app-projects/clr-star-bridge/browser/OBSERVATION.md#2-通知前後のdomを取得する)
3. **変化を残す**。観察した結果を保存し、前後を比較します。[結果の受渡し](app-projects/clr-star-bridge/browser/OBSERVATION.md#3-jvm経由で本文をファイルへ渡す) → [保存・比較](app-projects/clr-star-bridge/browser/OBSERVATION.md#4-clrで記録として保存比較する)
4. **記録を読み返す**。アプリを起動せず、結果と使った手順を確認します。[再開](app-projects/clr-star-bridge/browser/OBSERVATION.md#5-保存したファイルから再開する)

詳しい手順と実施結果は[通知観察の記録](app-projects/clr-star-bridge/browser/OBSERVATION.md)、終了方法は[停止](app-projects/clr-star-bridge/browser/README.md#所有範囲と終了)にあります。

## 目的から選ぶ

### 探す・記録から再開する

| やりたいこと | 入口 | 補足 |
| --- | --- | --- |
| レシピをWebで探す | [HTTP起動から `/recipes` の表示まで](app-projects/clr-star-bridge/README.md#初回準備と起動) → [検索・詳細の使い方](docs/RECIPE_CATALOG.md#webから一覧検索詳細を見る) | HTTP起動後の閲覧にREPL接続は不要 |
| レシピをREPLで探す | [目次のロード・一覧・検索・参照先取得](docs/RECIPE_CATALOG.md#最初に開くレシピ) | 見つけたレシピの実行先と前提条件も確認する |
| 保存済みの観察から再開する | [CLR Star Bridgeの再開入口](app-projects/clr-star-bridge/README.md#replで探す保存済み観察から再開する)／[記録の引継ぎ](docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ) | 別環境へ移す場合は引継ぎ手順へ進む |
| 人とAIを共有REPLへ接続する | [Calvaの導入・接続・終了](docs/CALVA_CLR.md)／[AIのMCP接続](docs/CALVA_CLR.md#aiからmcpで共有replへ接続する) | |
| cloneと対象を明示して稼働先を照合する | [対象一覧・3状態判定・共有入口への受渡し](docs/REPL_TARGET_CONTRACT.md)／[Joyrideの明示接続](docs/CALVA_CLR.md#接続先を明示して呼び出す) | 起動・停止は所有側の手順。接続引数取得と実際の接続・評価は別段階 |

### 対象を調べる・動かす

| やりたいこと | 入口 | 補足 |
| --- | --- | --- |
| 既存.NETアプリの定義・DB・画面を照合する | [Pleasanter lab](app-projects/pleasanter-lab/README.md) → [調査結果と再確認レシピ](app-projects/pleasanter-lab/INVESTIGATION.md)／[ブラウザー接続](app-projects/pleasanter-lab/browser/README.md) | Pleasanterへの適用例 |
| Razor／Datastarの表示・通知を組み替える | [CLR Star Bridge](app-projects/clr-star-bridge/README.md#レシピで試す) | |
| ReactをREPLで操作する | [共用Reactオプション](browser-repl/extensions/react/README.md) → [単独実験](app-projects/clj-react-hack/README.md)／[Reactアイランド](app-projects/clr-star-bridge/browser/README.md#2つの-repl-で試す) | Datastarとの組合せはReactアイランドへ進む |
| WSLc公式SDKでLinuxを操作する | [ルートSDK hostの準備・実行・検査](docs/WSLC_HOST_SUPPORT.md#ルートsdk-hostの準備実行検査) | 既存CLIのsessionとは別に扱う |

### ほかの対象へ広げる・開発を進める

| やりたいこと | 入口 | 補足 |
| --- | --- | --- |
| 別のアプリへ観察・保存を適用する | [共用ブラウザーREPL](browser-repl/README.md)／[観察記録の契約](docs/OBSERVATION_RECORDS.md)／[複数リポジトリの目次管理](docs/RECIPE_CATALOG.md#目次の管理と複数リポジトリからの読込み) | |
| 別の開発環境からWindows／WSLc支援を使う | [共通部品と利用側の責務・PowerShell／REPL入口](docs/WSLC_HOST_SUPPORT.md) | |
| 開発の現在地・依存関係・次の作業を確認する | [探索ツールの全体計画](docs/EXPLORATION_DATA_PLAN.md)／[ブラウザー固有の残件](browser-repl/README.md#次の実験) | ブラウザー固有の残件は個別の改善計画（全体計画の下位計画）で扱う |

### 到達点と残る確認

- **ファイルだけで探す・再開する**：目次検索と保存済み観察の読み返しに、対象アプリの起動やXTDBは必須ではない。まず記録から根拠と次の操作を確かめる。
- **フロントの接続と対象照合**。CLR Star Bridgeでは対象一覧から新規接続し、対象ページを照合して通知欄を1件読み取った。別リポジトリでは既存手順での起動から新規接続、ログイン画面のruntime照合まで確認した。フロント経由のログイン、DB接続、ログイン後の画面読み取りは未実施。 [Joyrideの確認範囲](docs/EXPLORATION_DATA_PLAN.md#joyrideの確認範囲)
- **別リポジトリのバックエンドと通常構成でのDB接続**。新PCで停止状態から `env` を明示して起動し、JoyrideでCalvaに新規接続して同じ接続を再利用した。共有REPLから通常構成の接続先DBを照合し、読取り専用で `SELECT 1` の結果を確認した。稼働中の `fake` からの切り替えと業務データの参照は未確認。DataSourceの切り替え、DB接続、対象JVMの停止は所有側の手順に従う。 [新PCでの確認結果](docs/EXPLORATION_DATA_PLAN.md#新pcでの共有replと通常構成でのdb接続の確認)
- **次は調査での再利用を確かめる**：新しい問いで目次・記録・既存接続を使い、探し直し・再説明・承認・待ち時間を記録する。今回の経路でのフロント既存接続の再利用やXTDBの運用判断など未検証の範囲は、必要な環境と機会が揃ったときに確認する。 [次の観察](docs/EXPLORATION_DATA_PLAN.md#次に行う観察と追加の残件)

## 構成と共通の準備

### 構成

| 場所 | 役割 |
| --- | --- |
| [ルートのhost](WslcClrLab.csproj)・[notebooks/](notebooks/) | Windowsの.NET／ClojureCLR hostと、目次・保存再開・WSLc操作のレシピ |
| [recipes/catalog.edn](recipes/catalog.edn)・[docs/](docs/) | labの固定目次と、使い方・契約・計画・検証履歴 |
| [browser-repl/](browser-repl/README.md) | ClojureScript／shadow-cljsの共用基盤。既存ページのDOM・JavaScriptを操作する |
| [app-projects/clr-star-bridge/](app-projects/clr-star-bridge/README.md) | 主な探索対象。独立した.NETアプリ |
| [app-projects/pleasanter-lab/](app-projects/pleasanter-lab/README.md) | 既存アプリへの適用例。公式ソースは別cloneとして取得する |
| [app-projects/clj-react-hack/](app-projects/clj-react-hack/README.md) | Reactの独立した検証例 |

.NET側はClojureCLR、ブラウザー側はClojureScriptを使い、別プロセス・別REPLで操作する。共通機能はlab、対象固有の設定・レシピは各適用先に置く。親workspaceの共通設定には依存させない。

### 共通の準備

Windows x64・PowerShell 7でリポジトリを取得する。既存cloneでは再取得は不要。

```powershell
git clone https://github.com/sti-mtokamae/wslc-clr-lab.git C:\dev\wslc-clr-lab
cd C:\dev\wslc-clr-lab
```

使う機能に必要なものだけ準備します。

| 使うもの | 必要な準備 |
| --- | --- |
| .NET／ClojureCLR | labルートで `.\scripts\bootstrap.ps1`。ローカルSDKを配置した後、対象ガイドのlocked restore・起動へ進む |
| ブラウザーREPL | [browser-replの初回準備](browser-repl/README.md#初回準備)。共用JDK・Node.jsを配置する。ブラウザー側だけなら.NET SDKは不要 |
| React／CLR Star Bridgeの通知観察用browser build | [Reactオプションの準備](browser-repl/extensions/react/README.md#準備)。共用ツールと追加依存を準備する。通知観察でReact自体の操作は不要 |
| 共有REPLへの接続 | [Calva／Joyrideの初回導入](docs/CALVA_CLR.md#初回導入)。AIも同ガイドのMCP接続へ進む |
| WSL／WSLc | ルートhostからのLinux操作、WSLc支援の実機操作、PleasanterのDBを使う場合のみ。各ガイドに従って事前導入する |

SDK・依存の初回取得にはネットワークが必要。ローカルSDKの版は[global.json](global.json)、取得先・SHA-512は[bootstrap.ps1](scripts/bootstrap.ps1)で固定する。[dotnet.ps1](dotnet.ps1)はこのSDKとlab内のNuGetキャッシュを使い、システムのPATHは変更しない。JDKの版・更新・検査は[共用JDKの管理](browser-repl/README.md#共用-jdkの管理)へ。

### clone後の再作成と観察EDNの復元

cloneではGit管理された定義・コード・文書・探索記録を引き継ぐ。SDK・依存・ビルド出力・ポートファイルなどはbootstrapと各対象の起動手順で再作成する。詳細は[ルートhostの再作成表](docs/WSLC_HOST_SUPPORT.md#sdk-hostの再作成とローカルデータ)、[browser-replの生成物](browser-repl/README.md)、各アプリのREADMEを参照。

再利用・検索・再開に必要な事実・判断・根拠は、探索記録を所有するリポジトリのGitに残す。初めてなら履歴が空のまま開始できる。既存の実演出力など、Git対象外のローカル記録も必要な場合だけ[観察記録の退避・復元手順](docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)を使う。

## ライセンス・参考

このlabのコードと文書は [MIT License](LICENSE)。依存パッケージやimageはそれぞれのライセンスに従う。

- [WSLc公式API概要](https://learn.microsoft.com/en-us/windows/wsl/wsl-container/)
- [WSLc公式APIサンプル](https://github.com/microsoft/WSL/tree/master/doc/samples)
- [ClojureCLRを.NETへ組み込む](https://github.com/clojure/clojure-clr/wiki/Using-ClojureCLR-in-a-C%23-project)
