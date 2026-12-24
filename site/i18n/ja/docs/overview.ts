import type en from "../../en/docs/overview";

/** The "What Edgepad is" section on /docs. */
const overview = {
  "docs.overview.eyebrow": "はじめに",
  "docs.overview.title": "Edgepadとは",
  "docs.overview.lede":
    "Edgepadは、Androidスマホを、Windows、Mac、LinuxのノートPC用のトラックパッド、メディアリモコン、コントロールパネルに変えます。接続はBluetoothの直接リンクで、間に何も挟みません。Wi-FiおよびUSB接続は任意です。",
  "docs.overview.p1":
    "ノートPCが手元ではなく部屋の反対側にあるときのためのものです。テレビにつないである、座っていない机にドッキングしてある、マウスのドングルが届かない場所に置いてある、そんなときに。",
  "docs.overview.p2":
    "代わりになるのは、メディアキーを送るだけのリモートアプリか、画面全体をストリーミングし、音量を変えるのにアカウントとネットワークの往復を必要とするリモートデスクトップアプリです。Edgepadはどちらでもありません。スマホとノートPCはヘッドセットのように一度ペアリングすれば、あとは直接やり取りします。アカウントは不要で、遅くなったり停止したりする中間サービスもありません。",
  "docs.overview.p3":
    "既定のリンクの代償は、Bluetooth自体のものです。両端にBluetoothが必要で、別の部屋やインターネットには届きません。Wi-FiおよびUSB接続は任意で、ノートPCのメニューでオンにするまでオフのままで、Androidスマホ1台とWindowsノートPC1台では試していますが、MacやLinuxのノートPCでは試していません。",
  "docs.overview.featuresHeading": "できること",
  "docs.overview.featureCornerRulersTitle": "コーナーの目盛り",
  "docs.overview.featureCornerRulersBody":
    "各コーナーには、曲がり角を包む目盛りとして描かれたダイヤルがあります。それに沿ってスライドし、時計回りで値を上げます。音量、明るさ、メディアシーク、ズーム、アプリ切り替え、リフレッシュレート、スクロール、デスクトップ、ブラウザのタブ、または「デバイス」のダイヤルから選べ、操作画面の設定では、各コーナーの役割、目盛りの長さ、高さを選べます。「コーナーを分割」にすると、各コーナーに2つ、合計8つのダイヤルになります。",
  "docs.overview.featureTrackpadTitle": "トラックパッド",
  "docs.overview.featureTrackpadBody":
    "コーナーの間の領域全体が、ノートPCのポインターを動かします。1本指は移動とクリック、2本指はスクロールとピンチ、3本指と4本指は割り当てた動作を行います。",
  "docs.overview.featureMediaTitle": "メディア",
  "docs.overview.featureMediaBody":
    "再生中の曲、それを再生しているアプリ、再生位置を表示し、前へ、再生 / 一時停止、次へを備えます。3つの部分は操作画面のどこへでもドラッグできます。ノートPCで複数のプレーヤーを開いているときは、カードを横にスワイプすると次のプレーヤーに切り替わり、カードの両側の矢印が、別のプレーヤーが待つ方向を示します。進行線上のドットをドラッグするとシークできます。",
  "docs.overview.featureKeyboardTitle": "キーボード",
  "docs.overview.featureKeyboardBody":
    "画面上のフルキーボードで、修飾キーは押したままでもタップでも使えます。横向きで開き、文字の大きさは設定で変更できます。",
  "docs.overview.featureGamepadTitle": "ゲームパッド",
  "docs.overview.featureGamepadBody":
    "ViGEmBusドライバーがインストールされているノートPCでは、アナログスティックとトリガーを備えた本物の仮想Xboxコントローラーになります。インストールされていない場合は、同じパッドがキー送信に切り替わります。すべてのコントロールは配置、割り当て、サイズ、ラベルを自由に決められ、レイアウトはゲームごとに1つずつ保存されます。",
  "docs.overview.featureShapesTitle": "図形",
  "docs.overview.featureShapesBody":
    "2本の指をトラックパッドに静止させ、線が実線になるまで待ってから、片方を離して残りの指で描きます。描いた線は設定で描いた図形と照合され、一致した図形がノートPCの操作、マクロ、またはパッド自体の「ダイヤルとメディアを隠す」か「ロック」を実行します。",
  "docs.overview.featureMacrosTitle": "マクロボタン",
  "docs.overview.featureMacrosBody":
    "ノートPCがタスクトレイまたはメニューバーのメニューに並べるマクロは最大1,000個です（Linuxではテキストファイル、5.5より前のスマホでは最初の15個を表示）。内容は、アプリ、ドキュメント、フォルダ、URLを開く、記録したショートカットを押す、テキストを入力する、コマンドを実行する、といったものです。スマホが送るのはスロット番号だけで、何を実行するかは送りません。最大12個のフォルダがスマホにチップとして表示され、フォルダはシーンにもできます。1回のタップでその中のすべてのアプリを開くか前面に出し、ほかのシーンのアプリを先に閉じることもできます。画面には一度に2～10個を表示し、残りはスライドして切り替えるページに並びます。ボタンを長押しすると、好きな順番にドラッグできます。スマホから追加するときは、ノートPCのアプリから選びます。",
  "docs.overview.featureControlsTitle": "コントロール",
  "docs.overview.featureControlsBody":
    "操作画面の1つのボタンで、タイルのポップアップが開きます。キーボード、ゲームパッド、マクロ、書き込み、キャプチャ、クリップボード、プレゼンター、ファイルを送信、統計に加え、開発者モードがオンでツールが接続されているときは開発者（AI）も並びます。最上段はコントロール、入力、ロック、設定です。ノートPCではできることだけが表示され、タイルの下の「編集」では、タイルを隠したり、表示したり、ドラッグしたりできます。",
  "docs.overview.featureClipboardTitle": "クリップボードを共有",
  "docs.overview.featureClipboardBody":
    "ノートPCでコピーしたテキストや画像は、すぐにスマホに届きます。AndroidではEdgepadが画面に表示されている間しかクリップボードを読めないため、スマホでコピーしたものを送るときは、コピー後にEdgepadへ戻ってください。",
  "docs.overview.featureMultiLaptopTitle": "複数のノートPC",
  "docs.overview.featureMultiLaptopBody":
    "スマホは接続したすべてのノートPCと接続を保ち、どれを操作するかは「設定」›「デバイスと接続」か「ノートPCの切り替え」のダイヤルで選びます。「接続を維持」は、Edgepadが最小化されている間、通知の中で接続を保ちます。",
  "docs.overview.featureAnnotateTitle": "書き込みと署名",
  "docs.overview.featureAnnotateBody":
    "「コントロール」>「書き込み」で、スマホがノートPCの画面用の絶対座標ペンになります。ペン、蛍光ペン、直線、矢印、四角形、楕円が8色で使え、「元に戻す」で取り消せる消しゴムと、ペンを離してから1秒で光る線が消えるレーザーペンもあります。キャンバスの下にはノートPC画面の静止画を表示できます。「署名」は同じパッドを署名として使うもので、透明なPNGで保存されます。",
  "docs.overview.featureCaptureTitle": "キャプチャ",
  "docs.overview.featureCaptureBody":
    "範囲、全画面、録画のボタンは、ノートPC自身のスクリーンショットのショートカットを押します。範囲の場合は、ポインターで一角を指し、「範囲」をタップしてから、ボタンの下のトラックパッドで反対の角までドラッグします。長押しは不要です。",
  "docs.overview.featureSecurityTitle": "セキュリティレベルとPIN",
  "docs.overview.featureSecurityBody":
    "レベル2では初回に、レベル3では接続のたびに、スマホ自身のキーパッドで6桁のPINを求めます。設定はノートPCで行い、5回間違えるとそのスマホは30秒間ロックされ、その後はより長くロックされます。",
  "docs.overview.featureLiveStateTitle": "ライブ状態",
  "docs.overview.featureLiveStateBody":
    "ダイヤルはノートPCの実際の音量、ミュート、明るさ、再生位置を表示し、ノートPC側での変更にも追従します。",
  "docs.overview.featureSendFilesTitle": "ファイルの送信",
  "docs.overview.featureSendFilesBody":
    "ファイルやフォルダをどちらの向きにも移動できます。Wi-FiおよびUSB経由ならサイズを問わず、Bluetooth経由なら最大2GBです。スマホからは「コントロール」>「ファイルを送信」、または「共有」から行います。ノートPCからは、タスクトレイまたはメニューバーにある「ファイルを送信」、Windowsでは「送る」、Macでは「このアプリケーションで開く」かアイコンへのドロップ、Linuxではedgepad --sendを使います。複数のファイルは進行状況カードとともに1つずつ送られ、失敗したものには「もう一度試す」が表示されます。SHA-256が照合され、中断した転送は再開します。",
  "docs.overview.featureUpdateTitle": "その場でアップデート",
  "docs.overview.featureUpdateBody":
    "Windows、Mac、Linuxでは、自身を置き換える前に署名されたファイルハッシュの一覧を確認します。スマホでは「後で」と「このバージョンをスキップ」を選べます。両方を同じリリースからインストールしてください。",
  "docs.overview.featurePresenterTitle": "プレゼンターとレーザーポインター",
  "docs.overview.featurePresenterBody":
    "「コントロール」>「プレゼンター」には次へと前のスライドがあり、開いている間は音量キーでもスライドを進められます。レーザーパッドはノートPCに赤い点を描き、何も残しません。「設定」>「プレゼンター」でレーザーのサイズと軌跡を表示を設定します。",
  "docs.overview.featureClipboardHistoryTitle": "クリップボードの履歴",
  "docs.overview.featureClipboardHistoryBody":
    "「コントロール」>「クリップボード」には、ノートPCとスマホからの最近のコピーが、どこから来たかとどれくらい前かにあわせて並びます。1つをタップすると、もう一度送信します。Windowsでは、Win+Alt+Vで最近のコピーのパネルが開き、クリックするかEnterで貼り付けられます。",
  "docs.overview.featureStatsTitle": "統計",
  "docs.overview.featureStatsBody":
    "「コントロール」>「統計」は、デバイスを選ぶドロップダウンがある1つのページです。プロセッサー、グラフィックス、メモリ、ディスク、バッテリー、ダウンロードとアップロードの速度を表示します。その横の「速度をテスト」は、タップしたときだけ速度テストを実行します。ノートPCの「連携」ウィンドウでシステム統計をオンにしてください。",
  "docs.overview.featureOverlaysTitle": "オーバーレイ",
  "docs.overview.featureOverlaysBody":
    "時計、統計、ネットワーク、再生中、メディアのボタン、AI の使用状況は、タッチを一切受け付けない背景としてトラックパッドの上に表示されます。それぞれに10以上のスタイル、サイズ、隠せる部分があります。「操作画面の設定」>「表示」>「オーバーレイ」でオンにできます。",
  "docs.overview.featureAppProfilesTitle": "アプリ別プロファイル",
  "docs.overview.featureAppProfilesBody":
    "ノートPCで前面にあるアプリに合わせて、ダイヤルとジェスチャーが切り替わります。既定ではオフです。対応するのはWindows、Mac、X11上のLinuxです。",
  "docs.overview.featureAirMouseTitle": "エアマウス",
  "docs.overview.featureAirMouseBody":
    "指をトラックパッドに置いたままスマホを傾けると、ポインターが動きます。指を離した瞬間に止まります。",
  "docs.overview.featureFloatingDialsTitle": "フローティングダイヤル",
  "docs.overview.featureFloatingDialsBody":
    "他のアプリの上にダイヤルを表示します。Androidの「他のアプリの上に重ねて表示」の許可と「接続を維持」を使います。",
  "docs.overview.featurePowerTitle": "電源",
  "docs.overview.featurePowerBody":
    "「コントロール」のポップアップから、ノートPCをロック、スリープ、休止状態、再起動、シャットダウンできます。再起動とシャットダウンは60秒待ち、スマホからもノートPCからもキャンセルできます。ノートPCごとに、できることだけが表示されます。",
  "docs.overview.featureQuickSettingsTitle": "クイック設定のタイル",
  "docs.overview.featureQuickSettingsBody":
    "Androidの「クイック設定」のタイルと、「接続を維持」の通知にある再生 / 一時停止と音量のボタンです。",
  "docs.overview.featureLaptopNotificationsTitle": "ノートPCの通知",
  "docs.overview.featureLaptopNotificationsBody":
    "ノートPCの通知をスマホに表示します。既定では両側ともオフで、Linuxのみ対応です。",
  "docs.overview.featureAiTitle": "開発者向け：AI画面",
  "docs.overview.featureAiBody":
    "任意の機能で、ノートPCの「連携」ウィンドウで接続するまでオフです。AI画面には、使用上限（Claude CodeとCodex）、支出、Claude Code、Codex、Gemini CLI、OpenCodeの開いているセッションが表示され、スマホから承認リクエストに答えられます。",
  "docs.overview.featureDataTitle": "Edgepadが使うもの",
  "docs.overview.featureDataBody":
    "アプリが求めるすべての許可と、すべてのネットワーク接続先を、それぞれの目的とともに一覧するページです。スマホでは「設定」>「アプリ情報とアップデート」から開けます。",
  "docs.overview.speedNoteLabel": "速度について",
  "docs.overview.speedNote":
    "遅延は正確さに次ぐ設計上の優先事項で、アプリには`PING`/`PONG`から作られた往復時間のライブ表示があり、実機で実際の数値を測れます。あるAndroidスマホとWindowsノートPCの組み合わせでは、往復でUSB経由が約8ms、Wi-Fi経由が15ms、Bluetooth経由が36msでした。",
} satisfies Record<keyof typeof en, string>;

export default overview;
