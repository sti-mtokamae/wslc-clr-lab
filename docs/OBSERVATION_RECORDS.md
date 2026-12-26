# 観察を保存・比較して再開する（A2）

[探索ツールの全体計画](EXPLORATION_DATA_PLAN.md)のうち、観察記録の保存・比較・再開の実装・使い方を説明する。

[レシピの目次](RECIPE_CATALOG.md)で見つけたレシピに、前回の観察記録を関連付ける共通部品を扱う。
主な探索対象の[CLR Star Bridgeの通知前後の実観察](../app-projects/clr-star-bridge/browser/OBSERVATION.md)で、実際の使い方を確かめる。CLRから通知を更新し、ブラウザーで取得した実DOMの値を、ここで説明する共通部品で保存・比較・再開する。

この文書内の最小実演は架空サンプルを使う。架空のブラウザー画面で、項目数が2件から3件に変わった前後の記録をEDNへ保存し、ファイルから読み戻して比較する。
この架空実演にはブラウザー接続・業務DB・XTDB・Linuxコンテナは不要で、実際の画面操作やDB更新が起きたことを示す例ではない。
CLR接続がなければ[ルートCLR hostの最小準備・起動・接続](CALVA_CLR.md#ルートclr-hostの最小準備起動接続)へ進む。保存済み観察の再開にもWSL/WSLcは不要。接続済みの`clr-star`も使えるため、再開のために両方のhostを起動しない。

## 正本と保存先

再利用・検索・再開に必要な観察事実・判断・根拠は、探索記録を所有するリポジトリのGit管理下に残す。記録の所有先には、調査対象の製品コードと同じリポジトリも、別のリポジトリも選べる。共通部品をlabから呼ぶ場合や記録を横断参照する場合も、正本の保存・引継ぎは記録の所有側が担当する。Privateの記録や認証情報を公開labへ持ち込まない。

- [observations/example.edn](../observations/example.edn)：公開可能な架空サンプル2件。`:evidence :synthetic`を明示する。
- [notebooks/observation_store.clj](../notebooks/observation_store.clj)：1記録の保存・再読込み・比較・レシピへの関連付け。
- [notebooks/observation_resume.clj](../notebooks/observation_resume.clj)：一巡の実演。ロードだけではファイルを保存しない。
- `.local/observations/`：CLR Star Bridgeの実観察を含む既存の実演・検証時の出力先。Git対象外。

訂正確認などで生成する一時的な検査結果・生ログ・中間ファイルから、残すべき結果を既存のMD・EDN・レシピ等へ取り出す。記録に合った既存形式を使い、共通形式への変換は任意とする。`.local/observations/`は実演時の配置で、恒久的な保存には上記のGit管理方針を適用する。ローカルに残る観察EDNの取得結果は、ビルドのように再生成できない。
現行APIが保存先に求めるのは絶対パス。指定先が記録を所有するリポジトリ内かどうかの自動検証や、保存先設定の自動発見はまだ行わない。

## clone後の開始と過去の記録の引継ぎ

新規cloneでは、コード・目次・検査用の架空サンプル・再作成手順と、Git管理された探索記録を引き継ぐ。初回準備で依存と生成物を再作成した後、過去の観察がなくても目次の閲覧や新しい観察を始められる。
`.local/observations/`などGit対象外に残るローカル記録も必要な場合だけ、次の退避・復元手順を使う。

1. **元のリポジトリで退避する**：引き継ぎたい実行の保存フォルダーから、完成した観察EDNをバックアップ先へコピーする。通知の例なら`before.edn`と`after.edn`を一組で保持する。バックアップも、どのリポジトリのどの実行か分かる単位で分ける。
2. **対象版の情報を保持する**：EDNのID・取得時刻・出所・対象版・関連IDを変更しない。取得時のcommitが参照できるようにし、未コミット変更の状態を別途保存していた場合は、そのソースや補足も一緒に引き継ぐ。
3. **clone先を準備する**：探索記録を所有するリポジトリをcloneし、READMEに従って必要な依存と実行環境を準備する。SDK・キャッシュ・ポートファイル等はbootstrapや起動処理で作り直す。
4. **記録を所有するリポジトリ内へ復元する**：引継ぎ先の新しい`.local/observations/<run>/`等へEDNをコピーする。既存の記録は上書きしない。labが別リポジトリの記録の恒久保管先になる構成にはしない。
5. **新しい絶対パスで読む**：保存済みファイルを`read-record`へ渡し、ID・取得時刻・値・関連IDを確認してから比較・再開する。CLR Star Bridgeでは[実観察ガイドの手順5](../app-projects/clr-star-bridge/browser/OBSERVATION.md#5-保存したファイルから再開する)で`data-directory`を復元先へ置き換える。再開のための`save!`再実行は不要。

通知の完成した記録2件を復元するPowerShellの例。`savedRun`は、手順1で別途保持したバックアップの場所へ置き換える。

```powershell
$repositoryRoot = 'C:/dev/wslc-clr-lab'
$savedRun = 'D:/observation-backups/wslc-clr-lab/<run>'
$restoredRun = Join-Path $repositoryRoot ('.local/observations/' + (Split-Path -Leaf $savedRun))
$recordNames = @('before.edn', 'after.edn')
if (Test-Path -LiteralPath $restoredRun) { throw '復元先は新規のフォルダーを指定してください。' }
foreach ($name in $recordNames) {
    if (-not (Test-Path -LiteralPath (Join-Path $savedRun $name) -PathType Leaf)) {
        throw "バックアップに記録がありません: $name"
    }
}
New-Item -ItemType Directory -Path $restoredRun -ErrorAction Stop | Out-Null
foreach ($name in $recordNames) {
    Copy-Item -LiteralPath (Join-Path $savedRun $name) -Destination (Join-Path $restoredRun $name) -ErrorAction Stop
}
$restoredRun
```

この例で復元するのは完成したEDN2件。ブラウザーからの受渡し用`browser-observations.edn`は完成後の再開には不要。取得時のソース等も退避している場合は、その資料を別途引き継ぐ。
現在の`:snapshot`は呼出し側が付ける識別ラベルで、ソース本体の自動保存ではない。取得時の未コミット変更を残していなければ、EDNの閲覧・比較はできても、その時点のプログラムの状態は復元できない。後から採取したソースを取得時のものとみなさない。
ローカルに残していた元のEDNもバックアップもなければ、その取得結果は復元できない。新たな取得は別のID・取得時刻を持つ新しい観察として扱う。退避した記録の保管先と共有範囲は、記録を所有する側で管理する。

## 架空サンプルで保存契約を確かめる

実際の探索を始める場合は上記のCLR Star Bridgeの手順へ進む。以下は、アプリやブラウザーを起動せず共通の保存契約を確認する最小実演。

CalvaのルートCLR session `clr`で、以下を1フォームずつ評価する。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/notebooks/observation_resume.clj")
(in-ns 'wslc-clr-lab.observation-resume)

(def demo-directory
  (System.IO.Path/Combine lab-root ".local" "observations"
    (str "a2-" (System.Guid/NewGuid))))
(save-demo! demo-directory)
(def resumed (resume-demo demo-directory))

(mapv :id (:records resumed))
(:comparison resumed)
(get-in resumed [:resume :recipe :references])
(get-in resumed [:resume :warnings])
```

`demo-directory`を控えておけば、次回はノートブックをロードし、`(resume-demo "控えた絶対パス")`だけで保存済みの記録を読み直せる。
保存関数の再実行は不要。すでにある観察ファイルは上書きせず、再保存の試行は失敗する。
再開のために共有REPLを停止する必要はない。別のCLRプロセスでも同じファイルを読み直せる。

## 記録の最小形式

観察は1ファイル1個のEDN map。共通の情報と種類固有の本文を分ける。

| 項目 | 意味 |
| --- | --- |
| `:kind`・`:format-version` | `:observation`・`1`。目次の形式とは別に扱う |
| `:id`・`:observed-at` | 観察IDとUTCの取得時刻。保存日時で代用しない |
| `:evidence` | 架空サンプルは`:synthetic`、取得した観察は`:observed`。仮説・推定は今回の観察値へ混ぜない |
| `:provenance` | 取得元リポジトリと対象版。呼出し側が明示する |
| `:recipe` | A1と同じ`[repository recipe-id]`。ソース・実行例へ辿るキー |
| `:links` | 前の観察ID等の関係。関連付けだけで因果関係は断定しない |
| `:body` | 既存ブラウザー観察のID・時刻・ページ・対象概要・状態・値等 |

既存の`browser-repl.observation/read-target`は変更しない。架空サンプルの本文はその結果を手掛かりにしたデータで、実観察では取得結果を本文へ入れる。生きたDOMや関数を含むhandleは保存しない。
IDと時刻は本文とも照合する。保存できる値はnil・真偽値・文字列・keyword・整数・有限のdoubleと、それらを含むmap／vector／setに限定する。ライブオブジェクト、関数、シンボル、レコード、シーケンス、ratio、decimal、非有限数等を暗黙に文字列化して保存しない。

版情報は、実際の対象には`:commit`と`:worktree`、架空サンプルには`:label`を使う。
未コミットの変更がある場合は`:worktree :modified`に加えて`:snapshot`で変更状態を識別する。
これらは呼出し側が指定する情報で、Gitの自動調査やソーススナップショットの採取は行わない。
同じラベルが付いていても、コードの同一性や再現性を自動検証したことにはならない。

## 比較と再開で区別すること

1. 完成EDNを `store/read-record` で読み、各記録の `:id`、`:observed-at`、`:body :target`、`:links :previous` を確認する。ブラウザー観察では `:body :page` の `:url` と `:page-id` を照合し、`:body :execution` に `:build` や `:runtime-id` があれば、それらも確認する。
2. 操作の前後関係と取得時刻を見て、記録が意図した順序に並んでいることを確かめる。Reactカウンターのように一続きの操作を追う場合は、後続の各記録が `:links :previous` で直前の記録の `:id` を参照していることを確認する。異なるページや実行環境を意図して対照する場合は、その違いを比較条件として明示する。
3. 系列と順序を確認してから `store/compare-records` の差分を読む。

現行の比較APIは、レシピ・架空／実観察の区分・出所と版・ページURL・対象キーが一致し、両方とも `:observed` で値を持つときに `:body :value` を比較する。条件に合わない組には `:not-comparable` と理由を返す。page-id・build・runtime IDの照合や、取得時刻の順序・前後リンクの確認は呼出し側が行う。
`:changed` は観察値に差があったことを示す。比較結果には前だけ・後だけ・共通のデータも含まれる。`:value nil`と`:value`未取得は区別する。
差分は`clojure.data/diff`の形式。vectorの差分にあるnilは、値が変化していない位置の埋め合わせにも使われるため、元の観察と併せて読む。
対象や版が異なる場合、`:stale`や`:error`の場合は値の差を成功結果として返さない。
時刻順の前後や`:previous`は比較を選ぶ手掛かりであり、変更原因の証明ではない。

再開時には保存済み観察と、A1の目次から引いたソース・実行例への参照を返す。
このlabの再開レシピも`read-lab-catalog`を使い、`recipes/catalog.edn`の統合目次から参照先を取得する。
CLR Star Bridgeの通知観察では `:clr-star/notice-observation` からアプリの取得・保存・再開の手順へ戻る。Reactカウンターの記録では `:browser/observation` から共通の観察処理へ、`:procedure` から個別のフォームと実行先へ辿る。
不明なレシピID、目次のID衝突、目次の部分的な読取り失敗を区別して読む。
参照先は現在のチェックアウトであり、観察時のソースへの自動checkoutはしない。対象版との一致は未確認であることを警告へ残す。

### Reactカウンターの保存値を読む

ClojureCLRで上から順に評価する。完成EDN4件のうち、基準と外枠更新後の2件を使う。前後の対象・ページ・runtimeと、後の記録が前のIDを参照していることを確認してから、値と差分を読む。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/notebooks/observation_resume.clj")
(in-ns 'wslc-clr-lab.observation-resume)

(def shell-records
  (mapv #(store/read-record
           (str lab-root "/app-projects/clr-star-bridge/browser/"
                "observations/react-counter-20261226/" % ".edn"))
        ["baseline" "patched"]))

(mapv (fn [{:keys [body] :as record}]
        [(select-keys record [:id :observed-at :links])
         (select-keys body [:stage :target :page :execution])])
      shell-records)
(mapv #(select-keys (get-in % [:body :value]) [:shell-text :counter-text])
      shell-records)
(store/compare-records (first shell-records) (second shell-records))
```

値を直接読むと、外枠は `"Server shell ready"` から `"from-clr-repl"` に変わり、カウンターの表示は両方とも `"9"`。比較結果は `:changed` で、`:before-only` と `:after-only` に外枠の文言が、`:common` に表示 `"9"` が返る。

観察の経緯・判断・確認範囲はMDに記録し、値と差分は完成EDNから読み戻せる。個別の操作と再観察フォームは[通知前後の実観察](../app-projects/clr-star-bridge/browser/OBSERVATION.md)と[Reactカウンターの実観察](../app-projects/clr-star-bridge/browser/REACT_COUNTER_OBSERVATION.md#再観察するフォーム)を参照する。

## 保存・読取りの範囲

保存先・読取り先は絶対パスで明示する。保存前に形式と値を検査し、既存ファイルがあれば失敗する。
EDN読取りでコードを評価せず、余分なトップレベル値や未対応の値を拒否する。
通常の書込み例外では、この呼出しが作成した不完全ファイルを回収する。書込み途中のプロセス強制終了・停電に対する原子性は保証せず、不完全なファイルは読取り失敗として扱う。
秘密情報の除去は呼出し側の責任とし、公開サンプルと実データを同じ保存場所に混ぜない。

WindowsのClojureCLRでの保存・再読込みに加え、通知の実観察1例をブラウザー→JVM→CLRで受け渡し、別CLRプロセスから復元する経路を確認した。EDNの対応値域すべてについて、各ランタイム間の往復を検査したわけではない。
履歴一覧の自動走査、関連観察IDの自動解決、静的解析記録、Gitの版照合、XTDBへの投入は後続の範囲とする。

## 検査

2026-12-19、共有Calvaの`clr` sessionで2件を`.local/observations/`へ保存し、読み戻した記録の比較が`:changed`、項目数が2→3となることを確認した。
再開結果から既存の観察レシピのソースと実行例へ辿れ、両ファイルの存在と`:source-version-unverified`警告を確認した。
別のCLRプロセスを作業フォルダー`C:\dev`から起動して同じ保存先を読み、ID・値・比較・ソース参照が復元できることもassertで照合した。共有REPLは停止していない。

検査入口は[checks/observation-store.clj](../checks/observation-store.clj)。ロードだけでは検査を実行しない。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/checks/observation-store.clj")
(wslc-clr-lab.observation-store-check/check!)
```

2026-12-19、共有CLRで6テスト・97項目が成功した。日本語・深い構造・nilの往復、表示省略設定から独立した保存、上書き拒否、不正記録によるファイル未作成、不正EDNとコード読取り構文の拒否、対象・版・状態の違いによる比較不能、不明・衝突・部分的な目次からの再開を検査した。
厳密なUTF8変換で書込み例外を発生させ、この呼出しが新規作成したファイルを回収し、既存ファイルを壊さないことも確認した。一時検査ファイルは回収済みで、共有REPLの評価エラーログは空だった。

2026-12-20、目次の統合に合わせて再検査し、共有CLRと別のCLRプロセスで7テスト・106項目が成功した。
実演の保存・再開を検査に追加し、前後の記録と差分、`recipes/catalog.edn`を出所とする参照先、その存在と版未照合の警告を確認した。
共有REPLで新しく保存した2件も、作業フォルダー`C:\dev`の別CLRプロセスで再開できた。一時ファイルは回収し、共有REPLは停止していない。

同日、CLR Star Bridgeの実通知前後を`:evidence :observed`で保存した。通知本文だけが差分、見出しが共通として返り、別CLRプロセスからID・値・前の観察ID・比較結果・現在のレシピ参照を復元できた。ブラウザーとJVMの受渡し用レシピも実行し、同じ出力先への再書込みが拒否されることを確認した。共通の保存・比較部品は変更せず、既存の7テスト・106項目も成功した。再現手順と制約は上記の実観察ガイドにまとめる。
