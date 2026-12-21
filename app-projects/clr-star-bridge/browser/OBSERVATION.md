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

`record-observation`は実際の本文を`:body`へ入れ、`:kind :observation`・`:evidence :observed`・出所・レシピキーを加える。後の記録の`:links :previous`へ前の観察IDを関連付ける。
`before.edn`と`after.edn`へ保存し、読み直して`compared`・`resumed`を確認する。
`:evidence`が`:observed`、`compared`の`:status`が`:changed`で、通知文の前後差分が返ることを確認する（同じ通知文を再送した場合は差分がない）。成功したら次の手順で保存したファイルだけから再開する。

新しく作る記録の`:recipe`はアプリ固有の`["wslc-clr-lab" :clr-star/notice-observation]`を使う。対象はページURLと`:target :key`の`:clr-star/notice`で区別する。
このキーはlabの固定目次に登録されているため、再開すると保存用ソースと、この文書の準備・取得・保存・再開の手順へ戻れる。共通の取得処理は従来どおり`browser-repl.observation`を使う。
以前に保存した`:browser/observation`を参照する記録は変更せず、その記録からは引き続き共通処理への参照が返る。

## 5. 保存したファイルから再開する

新しくcloneした環境では、過去の実観察EDNは含まれない。[観察記録の引継ぎ手順](../../../docs/OBSERVATION_RECORDS.md#clone後の開始と過去の記録の引継ぎ)で`before.edn`・`after.edn`を対象リポジトリ内へ復元し、その復元先を`data-directory`に指定する。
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

## 確認した結果と範囲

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
実データはGit対象外の`.local/observations/`へ置き、公開する架空の`observations/example.edn`とは分ける。

終了は[ブラウザーREADMEの所有範囲と終了](README.md#所有範囲と終了)に従い、このアプリとshadow-cljsだけを停止する。既存のlab共有REPLを停止する必要はない。
