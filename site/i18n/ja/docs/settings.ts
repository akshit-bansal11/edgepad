import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "ここから始める",
  "docs.settings.title": "設定",
  "docs.settings.lede":
    "これらはすべて1つのSharedPreferencesファイルに入っています。ダイヤルの位置とジェスチャーの割り当てはenum名で保存されるため、アクションの番号を振り直しても、コーナーの割り当てが黙って変わることはありません。",
  "docs.settings.intro":
    "スマホの設定画面は検索付きの1つだけで、すべての設定がここにあります。トラックパッドとコントロールの歯車はこの画面を開き、ほかの画面の歯車は、その画面専用のページがあればそれを開きます。グループは接続、トラックパッドとダイヤル、画面とツール、見た目と操作感、ヘルプです。オーバーレイは専用の行があり、見た目と操作感の一番上にあります。",
  "docs.settings.cardSurfaceTitle": "トラックパッドとダイヤル",
  "docs.settings.cardSurfaceBody":
    "ジェスチャー（1本指を静止させた時の動作、3本指と4本指の割り当て、図形、ポインターとスクロールの速度、ナチュラルスクロール）、ダイヤル（コーナーと分割コーナー、ダイヤルの操作感、ダイヤルを隠す、フローティングダイヤル）、アプリプロファイル。",
  "docs.settings.cardControlsTitle": "画面とツール",
  "docs.settings.cardControlsBody":
    "コントロール（アイコンサイズ、ラベル、ページあたりの数）、キーボード、ゲームパッドの配置エディター、マクロ（1ページの数、アイコンとラベル、ノートPCのアプリから追加）、キャプチャと書き込み、プレゼン。",
  "docs.settings.cardSystemTitle": "接続、見た目と操作感、ヘルプ",
  "docs.settings.cardSystemBody":
    "接続にはノートPCと共有（クリップボード、通知、カメラ、ノートPCからの操作、フレームレート）があります。見た目と操作感にはオーバーレイ、外観（テーマ、向き、言語、背景）、アクセシビリティがあります。ヘルプにはガイド、開発者モード、Edgepadについて（更新を含む）があります。",
  "docs.settings.themeP":
    "Android 12以降では、テーマはシステムのアプリごとのナイトモードで `UiModeManager.setApplicationNightMode` により適用されます。Edgepadはシステム、ダーク、ライトのどれを選んだかも記憶します。メディア部品の位置は操作面の幅と高さに対する割合で保存されるため、縦向きで作った配置は横向きでも形を保ちます。",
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
