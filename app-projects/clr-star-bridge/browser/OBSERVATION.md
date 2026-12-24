# 通知前後を実際に観察し、保存・比較して再開する（A2）

CLR REPLから通知を更新し、ブラウザーに表示された通知文を前後で取得する。その取得結果を共通の[A2保存・比較部品](../../../docs/OBSERVATION_RECORDS.md)へ渡し、後からファイルだけで読み直す。
業務DB・WSLc・XTDBは使わない。Reactのcounterを操作する必要もない。

レシピを探す入口は[親READMEの検索・再開](../README.md#レシピを探して前回の調査から再開する)。labの固定目次を`:tags #{:clr-star}`で検索すると、通知更新・この観察手順・ブラウザー取得・JVM受渡しの4件へ辿れる。

## 使う場所

| Calva session | 操作 | ファイル |
| --- | --- | --- |
| `clr-star`（ClojureCLR） | HTTPを起動し、通知を送る | [recipes.clj](../notebooks/recipes.clj) |
| `clr-star-browser-cljs`（ブラウザー） | 実DOMの通知を取得する | [observation_record.cljs](notebooks/clr_star_browser/observation_record.cljs) |
| `clr-star-browser-clj`（JVM） | 取得済みの本文をローカルEDNへ受け渡す | [export_observations.clj](notebooks/clr_star_browser/export_observations.clj) |
| `clr-star`（アプリのClojureCLR） | 記録形式へ包み、保存・比較・再開する | [observations.clj](../notebooks/observations.clj) |

最後の操作はlab共有REPL `clr`でも実行できる。以下では準備したアプリの`clr-star`を使うため、別のCLR hostを起動する必要はない。各ファイルをロードしてから、`comment`内のフォームを1つずつ評価する。ロードだけでは観察や保存を実行しない。

## 1. アプリとブラウザーを準備する

[ブラウザーREADMEの準備・起動](README.md#準備起動)に従い、アプリのCLR host、shadow-cljs、ブラウザーREPL付きHTTPを起動し、Calvaへ接続する。手動起動とJoyrideの起動は重ねない。

### ブラウザーの状態確認

アプリ・shadow-cljs・HTTP・Calvaの準備が済んでいれば、ここから続ける。
`http://127.0.0.1:5091/`を開き、ブラウザーsession `clr-star-browser-cljs`で次を1フォームずつ評価する。React実験のnamespaceやaliasを事前に評価する必要はない。

```clojure
(in-ns 'cljs.user)
(require '[browser-repl.core :as browser])
(browser/status)
```

返ったURLが対象ページで、page-idがあることを確かめてから次へ進む。

新しく起動したアプリの通知欄は、見出し「通知待ち」、本文「REPL またはボタンから通知してください。」になる。既に利用中なら、その時点の表示を変更前として使ってよい。
複数のタブがある場合は対象を選ぶ。ブラウザーのruntime IDは再接続で変わり得る。

## 2. 通知前後のDOMを取得する

ブラウザー側で次を評価する。

```clojure
(in-ns 'cljs.user)
(require '[clr-star-browser.observation-record :as notice-record] :reload)
(in-ns 'clr-star-browser.observation-record)
(def notice-target-before (capture-notice))
(def notice-before (read-notice notice-target-before))
notice-before
```

`:status :observed`と`:value`内の見出し・本文を確認する。次にアプリの`clr-star`へ切り替える。

```clojure
(in-ns 'clr-star-bridge.recipes)
(notify! "A2実観察: REPLから更新した通知です")
```

画面への反映を確認してから、ブラウザー側の`observation_record.cljs`の後半を評価する。古い対象が`:current`なら再利用し、それ以外なら取り直して`notice-after`を取得する。
通知の更新後もDOMのrootが維持される場合があるため、更新しただけで`:stale`になるとは限らない。

`notice-target-before`等のhandleはDOMや関数を含むためブラウザー内に置く。保存するのは`read-notice`が返すデータだけで、ID・取得時刻・値を書き換えない。

## 3. JVM経由で本文をファイルへ渡す

PowerShellで実行ごとに新しい保存先を作り、その絶対パスを控える。
このアプリはlabと同じGitリポジトリのため、以下は対象リポジトリ内の保存先になる。別リポジトリのアプリで使う場合は、そのリポジトリ内に保存する。

```powershell
$runDirectory = Join-Path C:/dev/wslc-clr-lab/.local/observations ([guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $runDirectory
$runDirectory
```

Calvaの接続一覧で、上で観察したタブの現在のruntime IDを確認する。AI経由なら`clojure_list_sessions`の`:browser` buildにあるruntime情報を使う。
JVM session `clr-star-browser-clj`で次を評価する。

```clojure
(in-ns 'user)
(require '[clr-star-browser.export-observations :as exporter] :reload)
```

`export_observations.clj`の`comment`内の`export!`を、現在のruntime IDと`<保存先>/browser-observations.edn`の絶対パスに置き換えて評価する。
これはshadow-cljsの接続済みブラウザーから`notice-before`・`notice-after`をEDN文字列として受け取り、新規ファイルへ書く。表示用の省略設定には依存せず、既存ファイルは上書きしない。保存先の親フォルダーは先に作る。
このファイルは本文2件の受渡し用で、まだA2の完成した記録ではない。
返った`:path`が指定した新規ファイルで、`:ids`に観察2件のIDがあれば受渡し完了。次は同じ保存先をCLRで読む。

## 4. CLRで記録として保存・比較する

アプリの`clr-star`で次を評価し、[observations.clj](../notebooks/observations.clj)の`comment`内にある`data-directory`以降を1フォームずつ評価する。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/app-projects/clr-star-bridge/notebooks/observations.clj")
(in-ns 'clr-star-bridge.observations)
```

`data-directory`は上の保存先へ、`source-version`のcommitとsnapshotは観察に使ったソースの情報へ置き換える。
commitは`git rev-parse HEAD`で確認し、変更がある場合は`:worktree :modified`と、その変更状態を区別する`:snapshot`を指定する。ソースの採取・版照合を自動実行する機能ではない。
変更のないcheckoutを使った場合は、ノートブックの既定の`:modified`・snapshotの仮値を残さず、`:revision {:commit "<取得時のcommit>" :worktree :clean}`に置き換える。別worktreeでhostを起動した場合は、そのworktreeとブラウザー側のソースの版をそれぞれ確認する。

`record-observation`は実際の本文を`:body`へ入れ、`:kind :observation`・`:evidence :observed`・出所・レシピキーを加える。後の記録の`:links :previous`へ前の観察IDを関連付ける。
`before.edn`と`after.edn`へ保存し、読み直して`compared`・`resumed`を確認する。
`:evidence`が`:observed`、`compared`の`:status`が`:changed`で、通知文の前後差分が返ることを確認する（同じ通知文を再送した場合は差分がない）。成功したら次の手順で保存したファイルだけから再開する。

新しく作る記録の`:recipe`はアプリ固有の`["wslc-clr-lab" :clr-star/notice-observation]`を使う。対象はページURLと`:target :key`の`:clr-star/notice`で区別する。
このキーはlabの固定目次に登録されているため、再開すると保存用ソースと、この文書の準備・取得・保存・再開の手順へ戻れる。共通の取得処理は従来どおり`browser-repl.observation`を使う。
以前に保存した`:browser/observation`を参照する記録は変更せず、その記録からは引き続き共通処理への参照が返る。

## 5. 保存したファイルから再開する

Git管理された探索記録はcloneで引き継ぐ。この実演のGit対象外の`before.edn`・`after.edn`も必要な場合は、[観察記録の引継ぎ手順](../../../docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)で復元し、復元先を`data-directory`に指定する。
ブラウザーやshadow-cljsを起動し直す必要はない。接続中の`clr-star`または`clr`で次を評価する。CLR接続がなければ[ルートCLR hostの最小手順](../../../docs/CALVA_CLR.md#ルートclr-hostの最小準備起動接続)で準備・起動・接続し、HTTPは起動しない。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/app-projects/clr-star-bridge/notebooks/observations.clj")
(in-ns 'clr-star-bridge.observations)
(def data-directory "<控えた絶対パス>")
(def restored
  (mapv store/read-record
    [(str data-directory "/before.edn") (str data-directory "/after.edn")]))
(store/compare-records (first restored) (second restored))
(store/resume (catalog/read-lab-catalog) (second restored))
```

新しいCLRプロセスでも同じ手順で読み直せる。アプリのHTTPを起動するフォームは含まない。`:source-version-unverified`は、現在の参照先と観察時のソースの一致を自動確認していないことを示す。

### 新しいCLRプロセスでファイルだけを読む

取得時のREPL変数を使っていないことを確かめる場合は、別のPowerShellで、ルートhostを**今回専用の出力先へ新しくビルド**する。`clr-star`だけでここまで進んだ場合も、既存の`.local/nrepl-app/`やビルド済みDLLには依存しない。
Windows x64・PowerShell 7を使う。SDKが未配置ならbootstrapで配置する。SDK・NuGet依存の初回取得にはネットワークが必要だが、WSL/WSLcの導入・probe・Linux起動は不要。

```powershell
cd C:\dev\wslc-clr-lab
.\scripts\bootstrap.ps1
$resumeRoot = Join-Path (Get-Location).Path ('.local/resume-' + [guid]::NewGuid().ToString('N'))
$resumeObj = (Join-Path $resumeRoot 'obj') + '/'
$resumeOut = Join-Path $resumeRoot 'app'
$resumeProperties = @(
    "-p:MSBuildProjectExtensionsPath=$resumeObj"
    "-p:IntermediateOutputPath=$resumeObj"
)
.\dotnet.ps1 restore WslcClrLab.csproj --locked-mode @resumeProperties
if ($LASTEXITCODE -ne 0) { throw '再開用CLRのrestoreに失敗しました。' }
.\dotnet.ps1 build WslcClrLab.csproj --no-restore --output $resumeOut @resumeProperties
if ($LASTEXITCODE -ne 0) { throw '再開用CLRのbuildに失敗しました。' }
.\dotnet.ps1 (Join-Path $resumeOut 'WslcClrLab.dll')
```

restore用の生成物とコンパイル中間物は`$resumeObj`、実行用DLLと依存物は`$resumeOut`に作る。既存hostが使う`.local/nrepl-app/`やアプリの`.local/host/`へは出力しない。SDK・NuGetキャッシュはlabの共通環境を使う。
SDKの版表示、restore・buildの正常終了、最後に`user=>`が出ることを確認する。これはnREPLを起動しないコンソールCLRで、Calvaへの追加接続も不要。
このコンソールで[手順5の読戻しフォーム](#5-保存したファイルから再開する)を1つずつ評価し、`data-directory`だけを保存先へ置き換える。ブラウザー・JVMへの評価、本文の再取得、`save!`の再実行は不要。
返った`:observation`の値・ID・取得時刻・出所と、比較結果・レシピの`:references`・`:warnings`を読む。終了はこのコンソール内で`(System.Environment/Exit 0)`。`$resumeRoot`は再作成できるビルド生成物で、残しておく観察EDNとは別に扱う。

## 確認した結果と範囲

### 2026-12-21：READMEからの一巡

開始時はcommit `fd9689ff0e87a4bd1841117021f1d6a92d2e896f`で未コミット変更なし。README→このガイド→ブラウザー／アプリの準備手順→レシピの順に進み、次を確認した。

| 段階 | 結果と読み替え |
| --- | --- |
| 準備・接続 | 配置済みSDK・NuGet・JDK・Node.jsを再利用。既存5091の通常HTTPを止められないため、同じcommitの専用worktreeでlocked restore・`start.ps1 -Port 55746`を実行し、Calvaの専用sessionへ接続。HTTPは5092、browser publicは元のcheckoutの絶対パスを指定した |
| ブラウザーの識別 | Calvaの`:browser` buildからruntimeを選び、`browser/status`で専用URL・page-id・`:ready-state "complete"`を確認した |
| 取得・通知・再取得 | 初期通知を`:observed`で取得。専用CLRから通知し、`browser/text`で実DOMへの反映を確認してから後の本文を取得した。見出しは共通で、通知文だけが変わった |
| 受渡し・保存・比較 | JVMの`export!`で新規フォルダーへ受け渡し、CLRで完成した2件を保存した。取得ID・時刻・本文を変えず、出所・取得時のcommit・`:worktree :clean`を保持した。比較は`:changed`、再開の参照先2件は存在し、警告は`[:source-version-unverified]`だった |
| 新プロセスで再開 | 当時すでにあったルートhost DLLを使い、新しいCLRの`--eval`とコンソールの両方で確認。完成済みEDN・現在の目次／ソースだけを読み、値・ID・時刻・出所・差分・参照先・警告を復元した。この再開確認ではブラウザー／JVM／HTTPへ評価せず、再取得・再保存も行っていない。前後でEDNのSHA-256は不変だった |
| 終了 | 今回起動した専用CLRとshadow-cljsを終了。専用HTTP・nREPLの終了とポートファイルの削除を確認した。SDK／キャッシュ共有用junctionを外して専用worktreeを回収し、実観察EDNは元のリポジトリ内に残した。既存5091のPID・通知文・HTTP 200と、共有`clr`接続を保持した |

文書だけでは選びにくかったのは、既存の通常HTTPを止めずに観察する際のhost分離、生成済みpublicの絶対パス、ポートファイルが残る一方でJVMが終了している場合の確認、cleanな対象版の指定、新CLRプロセスでの開始方法。worktreeの作成とSDK・NuGetキャッシュの共有は、この検証で追加した準備であり、最初から手順に書かれていたものとして扱わない。担当するブラウザーREADMEと、このガイドを補足した。当初のコンソール手順は既存DLLがある環境でのみ再実行したため、DLL未生成からの準備までは確認できていなかった。

当初再利用を予定したshadow JVMは途中で終了し、古いPID・ポートファイルだけが残った。終了原因は未特定。空きポートを確認してから文書の起動スクリプトで新しく起動し、以後は今回所有するプロセスとして終了した。コンパイルは119ファイル・警告0。locked restore／buildは成功したが、NuGetの脆弱性情報取得は通信エラー（NU1900）で確認できなかった。

Calva接続への影響は、保存したMCP応答と作業記録から次の範囲で確認した（時刻はJST）。接続一覧から外れた事実と、JVMが終了した事実は分けて扱う。

| 時点 | 確認した事実 |
| --- | --- |
| 開始時 | `clr`に加え、既存の`clr-star-browser-clj`／`clr-star-browser-cljs`（client 3）が一覧にあった。JVMへの評価でPID 6212が返った |
| 16:26 | 専用hostへの接続はclient 4として成功。その直後の一覧は`clr`と`clr-star-walkthrough`だけで、既存のブラウザー側2接続は外れていた。この前後関係だけから、接続操作がJVM終了を引き起こしたとは判断できない |
| 16:43 | PID 6212が存在せず、29004へ接続できないことを確認。元の設定・session名によるCalva再接続を試みたが、応答は`connected false`で、この試行では復元できなかった |
| 16:46 | 新しいshadow JVMを起動後、再接続はclient 9として成功。両session名が一覧に戻り、JVMのPID 31188、ブラウザーの`:browser` build・runtime 3への評価も確認した。同名の接続を新JVM上に作れたのであって、元のclient 3やJVMの保持値を復元したものではない |
| 16:56・終了時 | 今回起動した専用CLR・新shadow JVMの終了後、一覧に残ったのは共有`clr`だけ。元のブラウザー側2接続が作業終了時にも維持されたとは言えず、開始時の接続・JVM状態へは戻せていない |

既存HTTP 5091と共有`clr`の維持は個別に確認できた範囲であり、すべての接続・利用者の状態が維持されたという意味には広げない。元のJVMの終了原因と、Calvaの一覧から外れた事象との因果関係は不明のままとする。

再開手順の補足修正後、新規の`.local/resume-<GUID>/`にrestore生成物・中間物・実行DLLを分離し、文書のlocked restore・build・コンソール起動を実行した。新CLR（PID 27192）のアセンブリー実体がその専用出力先にあること、保存済みEDNの比較が`:changed`、参照先2件が存在し、警告が`[:source-version-unverified]`であることを確認し、`System.Environment/Exit`で終了コード0となった。既存共有hostのDLL2件と観察EDN2件は前後のSHA-256が不変だった。配置済みSDK・依存キャッシュを利用し、NU1900の通信警告は出たがrestore・build自体は成功した。
この補足確認では共有REPL・アプリ・shadow-cljs・Calvaへ操作・再接続を行っていない。ブラウザーREADMEからの新しいリンクは、状態確認節の`cljs.user`→`require`→`browser/status`の順序と、準備へ戻るリンクがないことを静的に照合した範囲に留める。

ブラウザー操作ツールが失敗したため、タブを開く操作にはVS Codeの`env.openExternal`を追加使用し、通知の反映はブラウザーREPLから実DOMで確認した。スクリーンショットによる目視確認と検証タブすべての閉鎖確認はできていない。新規PC・空のキャッシュ・未導入環境、対応値域全体の往復も今回の確認範囲には含めない。WSLc・業務DB・XTDBは使用していない。

### 2026-12-21：接続保持の再試行

前回の接続脱落が再現するか、接続前後のMCP一覧・JVM PID・保持値・ブラウザーのpage-idを記録して再試行した。開始時にあったCalva接続は共有`clr`（client 1）のみで、shadow-cljsは停止していた。このためshadow-cljsを今回起動し、先にCalvaへ接続してから専用CLRを追加した。既存5091のアプリは操作対象にせず、専用worktreeのCLR（PID 9440）とHTTP 5093を使った。

| 確認する区切り | 結果 |
| --- | --- |
| shadow側の接続後に専用CLRを追加 | 共有`clr`のclient 1とJVM側のclient 10が維持され、JVM PID 6168と確認用namespaceに保持した文字列も変わらなかった。専用CLRはclient 11として追加された |
| ブラウザー側も接続済みの状態で追加接続を試す | 共有`clr`、shadowのJVM／ブラウザー、専用CLRの4つのsessionが揃った後、同じ専用CLRへ別session名でclient 12を追加した。既存4つのclient ID、JVMのPID・保持値、runtime 3のpage-idは不変だった |
| 通知・保存・再開を一巡 | 専用タブの実DOMで通知前後を取得し、JVM経由で新規EDNへ渡してCLRで保存した。比較は`:changed`で通知文だけが変化。ID・取得時刻・本文を保持し、未コミットの文書変更を含む取得時の状態はcommitと`:worktree :modified`・snapshotラベルで記録した |
| 新しいCLRから再開 | 別CLR（PID 10768）で完成済みEDNだけを読み、同じ値・差分・参照先2件・`[:source-version-unverified]`を復元。ブラウザー／JVMへの評価、再取得・再保存は行わず、EDNのSHA-256も不変だった |
| 一巡後・専用CLRの終了後 | 意図的な終了操作の直前まで5つのsessionが同じclient IDで残り、JVMのPID・保持値・page-idも継続した。専用CLRを終了した後もshadow側の両sessionはclient 10のままで、JVMのPID・保持値も確認できた |
| 回収 | 今回起動したshadow-cljsを終了し、専用worktreeを回収。今回所有する待受が解放され、開始時の共有`clr`はclient 1のまま残った。既存5091は同じPID 29748・同じ通知文でHTTP 200だった |

この再試行では意図しない接続脱落・JVM終了は再現せず、通知の実観察から保存・別CLRでの再開まで完了した。shadow-cljsは開始時から稼働していた既存プロセスを再利用したのではなく、今回起動して基準接続を作ったもの。終了時のclient 10の消失は、その所有プロセスを明示的に終了した結果として区別する。長時間待機を挟む耐久試験は行っておらず、前回の終了原因を特定した結果ではない。

### 2026-12-20：通知の実観察

2026-12-20、実ブラウザーで取得した通知前後を保存し、共有CLRと別CLRプロセスから読み直した。

| 比較結果 | 値 |
| --- | --- |
| `:status` | `:changed` |
| `:before-only` | `{:message "REPL またはボタンから通知してください。"}` |
| `:after-only` | `{:message "A2実観察: REPLから更新した通知です"}` |
| `:common` | `{:title "通知待ち"}` |

観察ID・時刻はブラウザーの取得結果を保持し、前の観察ID・実観察の区分・値・比較・現在のレシピ参照を別プロセスでも照合した。受渡し用レシピをソースから再実行し、既存出力への上書き拒否も確認した。
共通の保存・比較処理は変更せず、既存のA2検査7テスト・106項目も成功した。

さらに、取得済みの本文・ID・取得元情報を保ち、アプリ用の`:clr-star/notice-observation`へ関連付けた記録を別フォルダーへ保存した。別CLRプロセスで比較結果と、このアプリのソース・実行手順への参照を確認した。この関連付けの検証でブラウザーから再取得したわけではなく、元の記録も書き換えていない。

これは通知1例の検証で、対応値域すべてのランタイム間往復を保証するものではない。操作と取得の順序は手動で管理し、差分だけから一般的な因果関係は推定しない。受渡しと出所の指定にも手順が残っており、自動化は今後の改善対象。
この実演・検証の出力はGit対象外の`.local/observations/`に置いた。公開する架空の`observations/example.edn`は別に管理している。再利用・検索・再開に必要な事実・判断・根拠は、[観察記録の保存方針](../../../docs/OBSERVATION_RECORDS.md#正本と保存先)に沿って、記録を所有するリポジトリのMD・EDN・レシピ等に残す。

終了は[ブラウザーREADMEの所有範囲と終了](README.md#所有範囲と終了)に従い、このアプリとshadow-cljsだけを停止する。既存のlab共有REPLを停止する必要はない。
