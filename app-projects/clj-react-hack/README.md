# React REPL 実験（clj-react-hack）

共用 [React オプション](../../browser-repl/extensions/react/README.md) の小さな適用例。
既存 Provider 内の Slot に、REPL から Helix／UIx のコンポーネントを表示する。
このフォルダーは lab と同じ Git で管理する。別に clone した `C:\dev\clj-react-hack` は参照例で、この実験から変更・起動しない。
.NET／WSLc は使わない。

## 起動と接続

初回は lab ルートで `.\browser-repl\extensions\react\bootstrap.ps1` を実行する。
その後、このフォルダーで watch を起動する。

```powershell
cd C:\dev\wslc-clr-lab\app-projects\clj-react-hack
.\start.ps1
```

コンパイル完了後、`http://127.0.0.1:29651/` を開く。
Calva の **Connect to a Running REPL Server in the Project** で shadow-cljs、
project root をこのフォルダー、接続先を `127.0.0.1:29003`、build を `browser` にする。
設定済み session は JVM `react-lab-clj`／ブラウザー `react-lab-cljs`。shadow HTTP は `29650`。

未起動なら、[Joyride ランチャー](../../docs/CALVA_CLR.md) でこの配下のソースから
**React option lab (Helix + UIx)** を選ぶ起動方法もある。手動起動と重ねない。

## レシピ

[notebooks/recipes.cljs](notebooks/recipes.cljs) を読み、ブラウザー側 session でフォームを一つずつ評価する。
`browser/status` の URL・page-id を確認してから操作する。

```clojure
(require '[browser-repl.core :as browser]
         '[browser-repl.react :as bridge]
         '[react-lab.core :as lab])
(browser/status)
(lab/mount!)
;; 次の評価で確認する。
@lab/observation
((:set-count @lab/observation) 7)
(lab/set-host-context! "updated-provider")
(bridge/mount! lab/ContextProbe "isolated")
(lab/unmount!)
(bridge/unmount! "isolated")
```

`host.mjs` がホストの Context／Provider と main Slot を配置する。
`src/react_lab/core.cljs` の Helix Counter は同じ Context を読み、内部に UIx Badge を配置する。
一方、独立 root の `isolated` Slot は Provider の外なので、Context の既定値を読む。
依存は Helix 0.2.0／UIx 1.4.5。CLJS の `react` import はホストの React へ解決する。

## 終了・確認範囲

別の PowerShell から、このフォルダーで `.\start.ps1 stop` を実行する。
生成 JS・shadow cache は `.local/` に置く。再作成は上の準備と起動で行う。

2026-12-15、実ブラウザーと Calva 経由の評価で、React インスタンスの一致、Helix／UIx の描画、
クリックと REPL からの state 更新、Provider の値の反映、独立 root の Context、解除後の effect cleanup を確認した。
[notebooks/react_lab/checks.cljs](notebooks/react_lab/checks.cljs) に確認フォームを残している。
既存の業務用 React アプリへの組込みは未実施。
