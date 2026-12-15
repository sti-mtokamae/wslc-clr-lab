# 共用 browser REPL

shadow-cljs の標準的な browser build を使い、既存ページの DOM・JavaScript を ClojureScript と Calva から扱う。
アプリに依存しない接続基盤と薄い DOM ヘルパーをここに置く。適用先の名前・DOM・API は共用コードに持ち込まない。

```text
browser-repl/                         # 共用ツール・src/browser_repl/・単独確認ページ
  extensions/react/                   # 任意の React ブリッジと追加依存
app-projects/<app>/browser/            # アプリ固有の設定・組込み・ラッパー・レシピ
app-projects/clj-react-hack/           # ブラウザーだけの React 単独実験
```

アプリ側の `shadow-cljs.edn` が共用 `src/` を source-paths に加える。一方向のソース参照で、
共用側から適用先を import しない。Pleasanter の例は [専用ガイド](../app-projects/pleasanter-lab/browser/README.md)。
任意の [React オプション](extensions/react/README.md) は、描画先の Slot と root 管理を提供する。
製品の Context・store・API の接続処理は、それぞれのアプリ側に置く。基本の browser-repl に React 依存は追加しない。
React の適用例は [Helix／UIx の単独実験](../app-projects/clj-react-hack/README.md) と
[CLR Star Bridge のアイランド](../app-projects/clr-star-bridge/browser/README.md)。前者はブラウザーだけの実験なので、アプリの直下を browser build の project root とする。

評価は Calva → JVM 上の shadow-cljs（nREPL）→ 読込み先ページ（WebSocket）と流れる。
生成 JS の配信は単独確認用サーバーか適用先アプリが担当し、ブラウザー内でフォームを実行する。
以下の PowerShell コマンドは lab ルート `C:\dev\wslc-clr-lab` で実行する。

## 初回準備

Windows x64・PowerShell 7 を使う。bootstrap が lab 共用の Temurin JDK 25 LTS と Node.js を準備する。
shadow-cljs は Java 21 以上を必要とするが、PC に Java を別途インストールする必要はない。
ClojureScript のコンパイラーと nREPL は **JVM** 上で動く。ClojureCLR のサーバー REPL とは別プロセス・別 session。

```powershell
cd C:\dev\wslc-clr-lab
.\browser-repl\scripts\bootstrap.ps1
```

Node.js 24.24.0 の公式 zip を SHA-256 検証して `browser-repl/.local/` へ展開し、
package-lock.json に対して `npm ci` する。shadow-cljs は 3.5.14、Calva 用 cider-nrepl は 0.58.0。
JDK は [java.json](../java.json) の版と SHA-256 で検証し、lab ルートの `.local/jdk/` に配置する。
システムへの Node.js インストールや PATH の恒久変更は行わない。
初回 watch 時には JVM 依存を取得する。Maven cache は標準のユーザープロファイル `.m2/` を使う。
watch・compile・stop は共用 JDK を選び、終了時に `JAVA_HOME`・`PATH` を復元する。
JDK が未配置なら `scripts/bootstrap-java.ps1` の実行を案内する。共用 JDK の更新方法は [ルート README](../README.md#共用-jdk) を参照。

## アプリなしで試す

初回準備後、PowerShell で watch を起動する。この shell は起動したまま使う。

```powershell
.\browser-repl\scripts\repl.ps1
```

1. `Build completed` を待ち、ブラウザーで `http://127.0.0.1:29631/` を開く。
2. VS Code で `browser-repl/notebooks/connection.cljs` を開く。
3. **Calva: Connect to a Running REPL Server in the Project** で **shadow-cljs** を選び、下表の project root と `127.0.0.1:29001` に接続する。
4. build `browser` を選ぶ。設定済みの **ClojureScript browser (standalone)** を使った接続では、ブラウザー側 session は `browser-cljs`。
5. `(browser-repl.core/status)` を評価し、URL が単独確認ページであることと page-id を確認する。

標準の shadow-cljs 接続で session 名が表と異なる場合は、Calva の接続一覧から実際のブラウザー側 session を確認する。

サーバー未起動なら、[共通 Joyride ランチャー](../docs/CALVA_CLR.md) から
**ClojureScript browser (standalone)** を選ぶ起動経路も設定している。その場合は上記の手動 watch 起動を重ねない。
本ガイドで動作確認したのは、手動起動と Calva API 経由の接続（確認範囲は末尾）。

| 対象 | 単独確認の設定 |
| --- | --- |
| project root | `C:\dev\wslc-clr-lab\browser-repl` |
| nREPL | `127.0.0.1:29001` |
| shadow HTTP／WebSocket | `127.0.0.1:29630` |
| 確認ページ | `http://127.0.0.1:29631/` |
| Calva session | JVM `browser-clj` / ブラウザー `browser-cljs` |

サーバーの待受は loopback に限定する。接続番号は `.local/shadow-cache/nrepl.port` にも出る。
単独確認用の生成物は次のとおり。すべて Git 対象外で、編集元のソースと設定から再作成する。

| 生成先（このフォルダー基準） | 作成元・操作 |
| --- | --- |
| `.local/public/index.html` | `index.html` を起動ツールがコピー |
| `.local/public/js/` | `shadow-cljs.edn` に従って ClojureScript をコンパイル |
| `.local/shadow-cache/` | コンパイル cache・接続ポートなどを shadow-cljs が生成 |
| `.local/node-v24.24.0-win-x64/`・`node_modules/` | 共用 bootstrap |

## 既存アプリに適用する

アプリ配下の `browser/shadow-cljs.edn` に、共用 source-paths・アプリ固有の entry namespace・
生成物の出力先・配信 URL・重複しないポートを指定する。
`-ProjectRoot` で選ぶ適用先の設定が使われ、共用側の `shadow-cljs.edn` は自動継承されない。
Calva 用の `cider/cider-nrepl` も適用先の設定に記載する。起動ツールは次のように共有できる。

```powershell
.\browser-repl\scripts\repl.ps1 -ProjectRoot '<アプリの browser フォルダーの絶対パス>'
```

パスは対象の実在するフォルダーへ置き換える。既定の build 名は `browser`、別の名前を使う場合は `-Build` で指定する。
適用先が生成 JS をページに読み込ませると、そのページが runtime として接続する。
既存ページへ classic script を追加する用途として `:target :browser` を使う。適用先の Web 起動は、shadow-cljs 起動とは別に行う。

JS の読込みやアプリ固有の CSP・配信方式への対応は適用側の責任。共用基盤は設定を変更しない。
アプリ別の起動では、CLI が「project に shadow-cljs が未インストール」と表示するが、
このランチャーは共用側に固定した npm パッケージを明示的に実行している。アプリ側への重複インストールは不要。

## runtime と終了

runtime は、ここでは評価を実行するブラウザーページ。同じ build を開いた複数タブは別 runtime。
**Calva: Select Shadow CLJS Runtime** と `(browser-repl.core/status)` の URL・page-id で対象を確認してから操作する。
page-id はホットリロードでは保持され、ページ再読込み・遷移で変わる。サーバー側 HTML の再生成で DOM 操作は失われ得る。
残したい処理は REPL 履歴ではなくアプリのレシピへ保存する。

停止は watch の shell で Ctrl+C。別の shell からは次でも停止できる。

```powershell
.\browser-repl\scripts\repl.ps1 -Action stop
# 適用先の停止（パスは起動時と同じものへ置き換える）
.\browser-repl\scripts\repl.ps1 -Action stop -ProjectRoot '<アプリの browser フォルダーの絶対パス>'
```

Calva の接続解除やブラウザータブを閉じるだけでは JVM は停止しない。
Web アプリと DB の停止方法は、それぞれのアプリのガイドに従う。

## 確認範囲

2026-12-15、単独ページの配信と Calva API 経由の接続・DOM 参照を確認した。
Pleasanter 用 browser session との併存も確認した。両方の build は警告なしでコンパイルできた。
同日、PC の Java に代わって lab 共用の Temurin 25.0.5.1+2 を使う構成へ変更し、
JVM Clojure から `java.home`・実行版・`JAVA_HOME` の一致と、両 build のコンパイルを確認した。
React オプションの描画・Provider 共有と、Datastar とのアイランド連携も確認した。内容と制約は各適用例のガイドを参照。
Joyride の選択画面からの一連の Jack-in 操作は未検証。Java 25 では Closure Compiler 由来の Unsafe 警告が出るが、コンパイルと評価は成功している。

標準機能の詳細は [shadow-cljs User's Guide](https://shadow-cljs.github.io/docs/UsersGuide.html)、
共通ランチャーは [Calva ガイド](../docs/CALVA_CLR.md) を参照。
