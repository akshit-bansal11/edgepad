import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "ここから始める",
  "docs.settings.title": "設定",
  "docs.settings.lede":
    "これらはすべて1つのSharedPreferencesファイルに入っています。ダイヤルの位置とジェスチャーの割り当てはenum名で保存されるため、アクションの番号を振り直しても、コーナーの割り当てが黙って変わることはありません。",
  "docs.settings.intro":
    "各画面の設定は、それぞれの歯車の後ろにあり、機能の設定はそこにしかありません。4.0.0以降、以前の1つの設定画面はそのように分かれています。スマホの「設定」画面は次の順にセクションが並びます：操作画面、キーボード、ゲームパッド、マクロ、プレゼンター、キャプチャと書き込み、クリップボードとファイル、開発者、デバイスと接続、アプリの外観、言語、ヘルプ、アプリ情報とアップデート。ペンの色、太さ、不透明度もキャプチャと書き込みにあります。",
  "docs.settings.cardSurfaceTitle": "操作画面の設定",
  "docs.settings.cardSurfaceBody":
    "操作画面の歯車から開きます。トラックパッド（ポインターとスクロールの速度、ナチュラルスクロール、3本指と4本指の割り当て、既定ではオフの画面のヒント）、図形（1つ描いて割り当て、削除する）、指1本の長押し、ダイヤル（コーナーとコーナーを分割、アプリ別プロファイル、ダイヤルの操作感（スライドの感度を全種類で共有するかダイヤルの種類ごとに設定するか、ダイヤルの長さと高さ、触覚の刻み、きりのよい値へのスナップ、ライブプレビュー付き）、ダイヤルを隠す、フローティングダイヤル）、表示（オーバーレイと、背景：操作部の色、操作画面の後ろに置く色、グラデーション、画像と、その上に重ねるグリッド、ドット、チェッカー）です。",
  "docs.settings.cardControlsTitle": "キーボード、ゲームパッド、マクロ",
  "docs.settings.cardControlsBody":
    "どれも独自の歯車アイコンを持ち、そのコントロールについての設定はすべてそこにあります。キーボードの文字サイズ、ゲームパッドのキャンバスとレイアウトのライブラリ、1ページに表示するマクロの数、マクロボタンをアイコンだけにするかアイコンとラベルにするか、ノートPCのアプリからマクロを追加するかどうかです。",
  "docs.settings.cardSystemTitle": "システム設定",
  "docs.settings.cardSystemBody":
    "「デバイス」画面の歯車か、操作画面の設定の最終行から開きます。どこでも共通の項目だけがあり、ノートPC、テーマ、縦向き / 横向き、接続を維持、言語（Android 13以降で15言語）、ガイド、アップデートです。ガイドは初回起動時と、ここから開けます。",
  "docs.settings.themeP":
    "テーマは、システム自身のアプリ別ナイトモードを`UiModeManager.setApplicationNightMode`で設定するもので、Edgepadはテーマについて独自の設定を保存しません。メディアのパーツの位置は、操作画面の幅と高さに対する割合で保存されるため、縦向きで作ったレイアウトは横向きでも形を保ちます。",
  "docs.settings.orientationP":
    "画面の向きは縦向きか横向きの切り替えで、自由回転はできません。4.0.0以降は、キーボード、ゲームパッド、ゲームパッドのエディターを除くすべての画面に適用されます。この3つは設定に関係なく横向きです。3.0.0からそれまでは、操作画面と、その代わりに立つ2つのキャンバス（メディアレイアウトのエディターと図形のキャンバス）にだけ適用され、ほかの画面はスマホの向きに従っていました。",
  "docs.settings.devicesHeading": "デバイスと接続",
  "docs.settings.devicesP1":
    "登録済みのノートPCは、Edgepadを開くと接続します。切断すると、もう一度ノートPCをタップするまでその状態が続きます。登録済みのノートPCがない場合は、ノートPCをタップして接続してください。複数のノートPCに同時に接続できます。操作中とは、コントロールが操作しているノートPCのことです。切り替えるには**操作先にする**をタップします。コントロールを開くには、先にノートPCへ接続してください。",
  "docs.settings.devicesP2":
    "**自動で再接続**は、Edgepadを開いたときに登録済みのノートPCへ接続し、接続が切れたときにもう一度試します。**バックグラウンドでも接続を維持**は、Edgepadを最小化している間もノートPCとの接続を保ち、切断用の通知を出します。アプリを離れてもノートPCの接続は保たれ、切断するときはその通知から行います。既定ではオンです。オフにすると、アプリを離れてまもなく切断され、ファイルの転送が失敗することがあります。",
  "docs.settings.devicesP3":
    "ノートPCが応答しなくなると、スマホには届かないと表示され、すべてのコントロールが一時停止し、押した内容は順番待ちにもなりません。何回目の再試行かを表示します。再試行をやめたら、ノートPCがスリープしておらずEdgepadが実行中かどうかを確認するか、「デバイス」を開いてください。",
  "docs.settings.devicesP4":
    "スマホにWi-FiまたはUSBのペアリングコードが表示されたら、そのノートPCのEdgepadに入力してください。ノートPCにはウィンドウが開きますが、開かない場合はノートPCでEdgepadのメニューを開いてください。ノートPCにコードが違うと表示された場合は、**一致しない**をタップしてください。ほかのデバイスが代わりに応答している可能性があります。",
  "docs.settings.devicesP5":
    "設定からスマホのアプリをアップデートすると、アップデートをダウンロードしてEdgepadを再起動するため、ノートPCとの接続は切れます。Androidが確認を求めることがあります。メジャーリリースの場合は、ノートPCのEdgepadも同じリリースにアップデートしてください。Androidがアップデートをブロックする場合は、Androidの設定でEdgepadにアップデートのインストールを許可してから、もう一度試してください。",
  "docs.settings.filesHeading": "ノートPCが保存する場所",
  "docs.settings.filesTitle": "ノートPCのファイル",
  "docs.settings.filesCaption":
    "ログはタスクトレイのメニューのログを開くからも開けます。",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   信頼済みのスマホのBluetoothアドレスが1行に1つ
%LOCALAPPDATA%\\Edgepad\\edgepad.log         接続、拒否、落ちたフレーム、
                                           Windowsが拒否した入力バッチ
~/Library/Application Support/Edgepad/trusted-phone.txt   同じ内容（Macの場合）
~/Library/Logs/Edgepad/edgepad.log                        ログ（Macの場合）
~/.config/edgepad/trusted-phone.txt                       同じ内容（Linuxの場合）
~/.local/share/Edgepad/edgepad.log                        ログ（Linuxの場合）`,
} satisfies Record<keyof typeof en, string>;

export default settings;
