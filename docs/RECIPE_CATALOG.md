# レシピを探して使う（EDN目次）

[探索ツールの全体計画](EXPLORATION_DATA_PLAN.md)の「レシピの目次と検索」に対応する使い方と契約を説明する。
例えば「コンテナ一覧を読むコードはどこにあるか」を探し、該当するコードと実行例へ辿るための仕組み。

## 最初に開くレシピ

入口は [notebooks/recipe_catalog.clj](../notebooks/recipe_catalog.clj)。末尾の`comment`ブロックに、読込み・一覧・検索・参照先取得のフォームを置いている。
READMEの「登録済みのレシピを探して使う」から、このファイルを開く。[Calvaガイド](CALVA_CLR.md)に従ってルートのClojureCLR（session `clr`）へ接続し、フォームを一つずつ評価する。

このlabの目次ファイルは **[recipes/catalog.edn](../recipes/catalog.edn) に固定**する。ホスト側・ブラウザー側の登録をこの1ファイルへまとめている。
`read-lab-catalog`がこの場所を読むので、利用者が目次の場所を探したり、複数のファイルを組み立てたりする必要はない。

| 役割 | ファイル |
| --- | --- |
| 利用者が開き、REPLで評価する入口 | `notebooks/recipe_catalog.clj`の`comment`ブロック |
| レシピの説明・タグ・実行先・参照先を保存する目次 | `recipes/catalog.edn` |
| 目次から見つけて開く操作手順やコード | 各項目の`:source`・`:example`が指すファイル |

目次を読むREPLは`clr`で統一する。業務DB・XTDB・Linuxコンテナ・ブラウザーの起動は、目次の閲覧には不要。

## 1. 目次を読み、登録されたレシピを一覧にする

以下は入口の`comment`ブロックと同じ操作。パスはlabの配置先に合わせる。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/notebooks/recipe_catalog.clj")
(in-ns 'wslc-clr-lab.recipe-catalog)

(def recipe-index (read-lab-catalog))
(select-keys recipe-index [:ok? :errors])
;; => {:ok? true :errors []}

(mapv #(select-keys % [:id :description :runtime]) (:recipes recipe-index))
```

最後のフォームで、次の5件のID・説明・実行先が返る。

| ID | 内容 | レシピを実行する環境 |
| --- | --- | --- |
| `:host/prerequisites` | Windowsホストの前提確認 | ClojureCLR |
| `:host/container-list` | WSLcコンテナ一覧を読む | ClojureCLR |
| `:browser/dom-read` | ページのURL・タイトル・DOMを読む | ブラウザーのClojureScript |
| `:browser/observation` | 観察対象を捕捉し、有効性を確かめて読む | ブラウザーのClojureScript |
| `:catalog/browse` | この目次からレシピと参照先を探す | ClojureCLR |

`recipe-index`はEDNを読み込んだ時点の値。目次を編集した後は`(def recipe-index (read-lab-catalog))`を再評価して更新する。
目次を扱うこの入口自身も、通常のレシピとして登録している。最初の入口はREADMEから直接辿り、以後は一覧にも表示される。

## 2. やりたいことから探し、コードと使い方を開く

「コンテナ一覧を読みたい」という場合は、説明に「一覧」が含まれる項目を探す。

```clojure
(in-ns 'wslc-clr-lab.recipe-catalog)
(search recipe-index {:description "一覧"})
;; => :host/container-list の1件

(references recipe-index ["wslc-clr-lab" :host/container-list])
```

参照先には、次の情報が入る。

- `:source`：`notebooks/wslc_cli.clj`の`read-containers!`関数
- `:example`：`docs/WSLC_HOST_SUPPORT.md`の「Calvaで試す」
- `:absolute-path`：エディターで開くための絶対パス
- `:exists?`：参照するファイルが現在あるか

返ったファイルを開き、`:locator`の関数名や見出しを手掛かりに使い方を確認する。
`search`は全指定条件のANDで絞る。`:tags`は全タグ一致、`:description`・`:target`は大文字小文字を区別しない部分一致、`:runtime`はkeywordの一致。空の条件は全件、該当なしは空vector。
先に読込みの`:ok?`・`:errors`を確認し、読めなかった目次がある状態を「該当なし」と混同しない。

## 3. 見つけたレシピを、その実行先で使う

コンテナ一覧のレシピは`:runtime :clojure-clr`なので、そのまま`clr`で実行する。例えば次のフォームで、名前と状態を読める。

```clojure
(in-ns 'user)
(load-file "C:/dev/wslc-clr-lab/notebooks/wslc_cli.clj")
(def containers-result (wslc-clr-lab.wslc-cli/read-containers!))
(select-keys containers-result [:ok? :exit-code :timed-out? :parse-error])
(mapv #(select-keys % ["Names" "State"]) (:data containers-result))
```

この操作には呼出しユーザーが使える`wslc.exe`が必要。目次を探す操作と、見つけたレシピを実行する操作は別々のフォームになっている。

ブラウザー操作は、目次の`:runtime :clojurescript`を確認してから[共用browser-replの手順](../browser-repl/README.md)へ進み、対象ページへ接続したブラウザー側のREPLで実行する。
目次の置き場を実行先ごとに分ける必要はない。`recipes/catalog.edn`に両方を登録し、各項目の`:runtime`と`:requires`で実行先と前提を確認する。

`:effect`やタグは説明情報であり、レシピやcallbackの副作用・権限を保証するものではない。ブラウザー観察の実行例は検査用DOMを作成する。

## 目次の管理と、複数リポジトリからの読込み

このlabへの追加・修正は`recipes/catalog.edn`で行う。ブラウザー側の2件もここへ移し、`browser-repl/recipes/`に別の目次は持たない。
全レシピの自動収集や、登録情報からの自動実行は今回の範囲に含めない。

複数リポジトリで使うための低水準APIとして`read-catalogs`も残している。
呼出し側が`:repository`（リポジトリ識別文字列）、`:root`（絶対ルート）、`:catalog`（ルートからの相対パス）を明示した置場だけを読む。
他のリポジトリが別の配置を採用している場合も指定できる。これは、このlabの通常の入口`read-lab-catalog`とは別の、複数置場を組み合わせるためのAPI。
親workspace設定や自動走査には依存しない。複数置場の読込みは検査用の一時ファイルでも確かめる。

## データと結果の契約

目次は1ファイル1個のEDN map。`:kind :recipe-catalog`、`:format-version 1`、`:recipes` vectorを持つ。
各項目は`:id` keyword、`:description`・`:target`文字列、`:tags` keyword set、`:runtime` keyword、`:requires`文字列vector、`:effect` keyword、`:source`・`:example`を持つ。
参照先は`:path`と、人が辿るための`:locator`文字列。パスはリポジトリルートからの相対パスで、目次ファイルの配置フォルダーからは解決しない。

読込み結果は`:ok?`・`:errors`・`:recipes`。各項目に`:key [repository id]`と`:origin`（リポジトリ識別子・絶対ルート・目次の絶対パス）を付ける。
同じリポジトリとIDが複数回現れたら、内容が同じでも`:id-collision`として全候補を除外し、出所を返す。別のリポジトリ識別子で同じIDがあっても混同しない。
読取り失敗は`:errors`に残し、他の読めた置場を保持する。部分結果を完全な検索結果として扱わない。

空ファイル・不正EDN・複数のトップレベル値・未対応の形式版・項目不備・独自タグ・`#=`は失敗になる。
`clojure.edn/read`で読み、目次からコードを評価しない。絶対参照パス・`..`を含むパスは拒否する。
ファイルサイズの制限やシンボリックリンクの隔離は行わない。

`references`は不明IDと衝突を区別し、見つかった項目では参照ファイルごとに`:exists?`を返す。
locatorの正しさや対象版との一致は自動検証しない。[観察記録の保存・再開](OBSERVATION_RECORDS.md)では対象版を呼出し側が記録し、保存済み観察からこの目次へ関連付ける。Gitの自動照合と、JVM／ブラウザーでの目次読取りは今回の範囲に含めない。

## 検査と見直しの記録

```powershell
.\dotnet.ps1 run --no-build -- --eval '(load-file "checks/recipe-catalog.clj")'
```

2026-12-19の初回検査は既存4件・2か所で3テスト・47項目が成功した。
2026-12-20、利用者の操作順を見直し、labの目次を1ファイルへ統合した。入口のレシピ自身を追加して5件とし、`read-lab-catalog`・一覧・検索・参照先取得をREADMEと同じ順に揃えた。
見直し後は共有CLRと別のCLRプロセスで4テスト・58項目が成功した。5件の検索・参照、入口自身の検索、作業フォルダーから独立した通常の入口、複数置場・別リポジトリ・部分失敗・ID衝突・不正EDNを検査した。
