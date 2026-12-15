# React オプション

共用 browser-repl に React の描画先を追加する任意の拡張。
基本の DOM／JavaScript 操作や Pleasanter の利用には不要で、React 依存はこのフォルダーに分ける。
適用先は共用コードを参照し、共用側からアプリを参照しない。

```text
browser-repl/extensions/react/       React ブリッジ・追加依存・ビルド補助
app-projects/clj-react-hack/          Provider 共有・Helix／UIx の単独実験
app-projects/clr-star-bridge/browser/ Razor／Datastar の React アイランド
```

## 準備

lab ルートで実行する。共用 JDK／Node.js／shadow-cljs の準備も呼び出す。

```powershell
.\browser-repl\extensions\react\bootstrap.ps1
```

React／React DOM 19.3.1、scheduler 0.28.0、esbuild 0.28.2 を
`package.json` と `package-lock.json` で固定する。`node_modules/` と各適用先の `.local/` は Git 対象外。
clone 後は bootstrap と適用先の起動で再作成する。

使い方は [単独実験](../../../app-projects/clj-react-hack/README.md) と
[CLR Star Bridge の組込み](../../../app-projects/clr-star-bridge/browser/README.md) を参照。

## ホストとの境界

[bridge.mjs](bridge.mjs) の `createReactBridge` に、ホストで使う `React`、`jsxRuntime`、`scheduler`、必要なら `createRoot` を渡す。
生成した bridge を `window.__browserReplReact` に公開し、CLJS 側の `react` import もその同じインスタンスへ解決する。
設定例は単独実験の `shadow-cljs.edn`。React は 18 以上が必要で、今回検証したのは 19.3.1。

既存 React アプリでは、対象 Provider の子へ `bridge.Slot` を配置する。
その Slot に表示した CLJS コンポーネントは、ホストの Context を参照できる。
独立した root は別の React ツリーなので、隣接する Provider の Context は引き継がない。
製品の Provider・store・API の接続は適用先に置く。

[standalone.mjs](standalone.mjs) は、React を持たないページ用に React と renderer をまとめる入口。
既存 React アプリにはこの束を追加せず、上記の factory にホストのインスタンスを渡す。
同じインスタンスを使う理由は [React の説明](https://legacy.reactjs.org/warnings/invalid-hook-call-warning.html#duplicate-react) を参照。

## REPL の操作

適用先の source-paths に共用 `src/` と、この拡張の `src/` を加える。
CLJS の例:

```clojure
(require '[browser-repl.react :as bridge])
(bridge/status)
(bridge/mount! MyComponent)                 ; main Slot
(bridge/mount! MyComponent "side" {:n 1})   ; 名前付き Slot と props
(bridge/unmount!)
(bridge/unmount! "side")
```

`mount!` はコンポーネント関数を登録し、同じ Slot の再登録では state を初期化する。
`unmount!` はその表示を外して effect を解放する。React の反映は非同期なので、DOM・effect の確認は次の評価で行う。
`status` の `lastError` は描画エラー、`entries` は登録した Slot 名、`roots` は bridge が所有する独立 root の数。
アプリが所有する既存 root は数えない。

JavaScript 側の `watchRoots(selector, {slot})` は、指定要素への root 作成と、DOM から削除された root の解除を担当する。
戻り値の関数で監視を止められる。再挿入では新しい root となり state は初期化される。
手動の `attachRoot`／`detachRoot`、全解除の `dispose` も使える。
既存アプリが所有する root を、この bridge で重ねて作成しない。

`project.ps1` は適用先の `host.mjs` を束ね、共用 shadow-cljs を呼ぶ。
CLJS は watch／REPL で変更できる。`host.mjs` の変更は起動スクリプトを再実行して bundle を作り直し、ページを再読込みする。
この入口は開発用で、本番用の配信・認証・ビルド設定は扱わない。
