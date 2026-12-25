import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "リファレンス",
  "docs.decisions.title": "設計上の判断",
  "docs.decisions.lede":
    "どれにも、実際に検討して退けた代案がありました。理由はルールと一緒に残しています。理由をそぎ落とされたルールは、次に読む人に蒸し返されるからです。",
  "docs.decisions.rejected": "不採用",
  "docs.decisions.transportQ": "なぜBluetooth ClassicのRFCOMMなのか？",
  "docs.decisions.transportA":
    "すでにペアリング済みの2台のデバイスの間で、両端に順序どおりで暗号化されたバイトストリームを提供し、サーバーも検出も要りません。Bluetooth自体が要件でもありました。Wi-FiおよびUSB接続は4.0.0からの任意の追加です。",
  "docs.decisions.transportR":
    "BLE GATT：WindowsをGATTサーバーにすると、アダプターによっては不安定です。またGATTはデータグラム型で、必要なのは順序のあるストリームです。Wi-FiまたはLAN：共有のネットワークと検出の手順が必要なため、既定ではなく任意の追加です。",
  "docs.decisions.csharpQ": "なぜノートPC側は.NETのC#なのか？",
  "docs.decisions.csharpA":
    "WindowsのBluetooth（WinRT）、SendInput、Core Audio、WMIの各APIは、どれも.NETから直接扱えます。自己完結した単一ファイルのexeなので、ノートPCに何もインストールする必要がありません。LinuxアプリもC#で、プロトコル、信頼、ディスパッチのコードをWindows版と共有しています。",
  "docs.decisions.csharpR": "Python。選択肢の1つとして残していました。",
  "docs.decisions.trayQ": "なぜWindowsのサービスではなくタスクトレイアプリなのか？",
  "docs.decisions.trayA":
    "サービスはセッション0で動くため、デスクトップに入力を注入することも、ユーザーのオーディオセッションに届くこともできません。Edgepadはユーザーごとのタスクトレイアプリで、HKCUのRunキーによってログイン時に起動します。",
  "docs.decisions.binaryQ": "なぜJSON行ではなくバイナリの固定長フレームなのか？",
  "docs.decisions.binaryA":
    "遅延を優先したため、各フレームは1バイトのタイプと、そのタイプで長さが決まるペイロードでできています。未知のタイプは接続を閉じます。",
  "docs.decisions.semanticQ":
    "なぜスマホはキー入力ではなく、セマンティックフレームを送るのか？",
  "docs.decisions.semanticA":
    "ジェスチャーを認識するのはスマホで、各アクションIDが何をするかの表を持つのはノートPCです。これにより、2つの半分をそれぞれ独立してバージョン管理でき、未知のIDは誤って実行するものではなく、破棄するものになります。",
  "docs.decisions.fixturesQ": "なぜプロトコルの表はプレーンテキストファイルなのか？",
  "docs.decisions.fixturesA":
    "両方のテストスイートは、実行時にprotocol/frames.txtとprotocol/actions.txtを読みます。そのため1つのファイルが2つのコードベースのアサーションを動かし、片側だけのコーデック変更はテストで失敗します。JSONではなくプレーンテキストなのは、org.jsonがJVMのユニットテストでは例外を投げるスタブだからです。",
  "docs.decisions.viewsQ":
    "なぜAndroidではComposeではなくプラットフォームのViewなのか？",
  "docs.decisions.viewsA":
    "AGP 9はKotlinを自前でコンパイルし、その移行ガイドには、その下で使うComposeコンパイラプラグインについて何も書かれていません。操作画面はどちらにしても、生のMotionEventとバッファリングのないディスパッチのために、独自のViewにする必要があります。結果として、アプリの依存関係はJUnitだけになりました。",
  "docs.decisions.trustQ": "なぜペアリングコードではなく、初回接続時の信頼なのか？",
  "docs.decisions.trustA":
    "Bluetoothのペアリングは、ノートPC自身のBluetoothの設定で済んでいます。接続のたびにコードを尋ね直すのは、OSがきちんと行った手順の、二番目でより弱い版になってしまいます。各スマホには一度だけ尋ね、所有者が「はい」と言えばアドレスで記憶します。「セキュリティ…」ウィンドウにはそれらが一覧され、それぞれに「登録解除」があり、「すべて登録解除…」も用意されています。4.0.0以降は、所有者がレベル2か3を選んで、その上に6桁のPINを加えられます。値は100万通りしかないため、推測を止めるのはロックアウトで、ペアリングが関門のままです。",
  "docs.decisions.dropQ": "なぜ未知のIDは拒否せずに破棄するのか？",
  "docs.decisions.dropA":
    "壊れたフレーム（タイプ、長さ、マジック、フラグの各バイトのいずれかが不正）は接続を閉じます。形式は正しいものの、こちら側が知らないものを指すフレームは破棄して数えます。これにより、新しいスマホが古いノートPCと話せます。新しいIDがプロトコルのバージョンアップを強いないのも、このためです。",
  "docs.decisions.brightnessQ": "なぜ明るさは専用のスレッドで動くのか？",
  "docs.decisions.brightnessA":
    "WMIの呼び出しは、フレームよりはるかに遅いからです。明るさの書き込みを順番待ちにすると、ダイヤルを長く動かすほど、指からの遅れが広がってしまいます。そのため、ワーカーは最新の値だけを保持します。",
  "docs.decisions.releaseQ":
    "なぜインジェクターはセッションが終わるとすべてを離すのか？",
  "docs.decisions.releaseA":
    "アプリ切り替えの間は、Altがフレームをまたいで実際に押されたままになります。そうしないと、ジェスチャーの途中でリンクが切れたときに、ノートPC上でAlt（またはマウスのボタン）が押されたまま残ってしまいます。",
  "docs.decisions.lockQ": "なぜロックはWin+Lを送らずにLockWorkStationを呼ぶのか？",
  "docs.decisions.lockA": "Windowsは、注入したWin+Lを無視します。",
  "docs.decisions.placementQ": "なぜダイヤルはコーナーに固定されているのか？",
  "docs.decisions.placementA":
    "ダイヤルはいくつかのリリースの間、端に沿って自由に置けました。4つのコーナーに戻ったのは、11種類が4つの名前付きの場所を争う形なら設定画面で提示できますが、端に沿った任意の位置は細かい調整の手間がかかるからです。コーナーの弧は、ディスプレイ自身の丸みに従います。",
  "docs.decisions.twofingerQ": "なぜ2本指のジェスチャーは割り当てできなくなったのか？",
  "docs.decisions.twofingerA":
    "ドラッグでスクロール、ピンチでズーム、タップで右クリックは、手がトラックパッドにすでに期待している動きです。これらに違う反応をするスマホは、設定されたものではなく壊れたものに見えます。3本指と4本指は割り当てできます。",
  "docs.decisions.vigemQ":
    "なぜゲームパッドには自分でインストールするドライバーが必要なのか？",
  "docs.decisions.vigemA":
    "Windowsには、ユーザーモードのプログラムがコントローラーとして見せる方法がありません。XInputを読むゲームはバス上のデバイスを読むため、デバイスを作るにはカーネルドライバーが必要で、すでに存在する署名済みのものがViGEmBusです。Edgepadはそのクライアントライブラリを参照し、ドライバーがあればそれと通信し、なければキーボードのキー送信に切り替えます。ほとんどのノートPCがその状態で、ノートPCはパッドを黙って失敗させるのではなく、どちらの状態かを表示します。",
  "docs.decisions.vigemR":
    "Edgepadからドライバーを同梱またはインストールすること：カーネルドライバーを黙ってインストールする自己完結したexeは、人のノートPCに対して行うことではありません。しかもそのexeはコード署名されていません。自前で書くこと：署名のないドライバーにはテスト署名モードが必要で、仮想のPrecision Touchpadを退けたのも同じ理由です。キーのままにすること：8方位に量子化されたスティックはアナログになれず、コントローラーしか読まないゲームには何も見えません。",
  "docs.decisions.unistrokeQ": "なぜ何にも一致しない図形は何もしないのか？",
  "docs.decisions.unistrokeA":
    "照合は、描いたすべての図形に対して線を採点し、発火するには十分な点数と、2番目に対する十分な差の両方が必要です。どちらかが足りなければ、何も実行しません。代案は、なぐり書きで最も近い割り当てが実行されることで、何もしないより悪い結果になります。間違ったマクロは、すでに何かを開いてしまっているからです。",
  "docs.decisions.unistrokeR":
    "常に最も近いものを実行すること。また、$1の軸ごとのボックスフィットは、縦長のIと丸いOを同じ塊にしてしまいます。$1の回転の正規化も同じで、回したCはCではないからです。",
  "docs.decisions.layoutnamesQ":
    "なぜゲームパッドのレイアウト名が重なると番号が付くのか？",
  "docs.decisions.layoutnamesA":
    "2つ目のレイアウトをElden Ringとして保存すると、Elden Ring 2になります。上書きすると、二度と取り戻せない配置を捨てることになります。拒否するにはエラーを出す場所が要りますが、全画面のキャンバスの上に出すポップアップには、それがありません。組み込みの名前で保存すると、同じ名前の行を増やすのではなく、そのレイアウトを覆い隠します。そのためEdgepad自身のXboxはいつでも取り戻せ、名前を変えて失うこともありません。",
  "docs.decisions.monogramQ":
    "なぜ再生中のアプリは、アイコンではなくモノグラムなのか？",
  "docs.decisions.monogramA":
    "ノートPCはアプリの名前をTEXT種別1として送り、スマホはその頭文字を輪の中に描きます。アイコンのビットマップを送ると、RFCOMMではフレームがずっと大きくなります。また、Win32アプリとパッケージアプリでは、アイコンの置き場所が違います。SVGで提供されたプレーヤーのロゴは、提供されたとおりに描きます。",
  "docs.decisions.themeQ": "なぜテーマはシステムのアプリ別ナイトモードを使うのか？",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightModeはシステムが覚えているため、Edgepadはテーマについて独自の設定を保存しません。操作画面は白地に黒か、黒地に白で、製品にアクセントカラーはありません。",
  "docs.decisions.singleinstanceQ":
    "なぜノートPC側の新しいコピーは、古いコピーに終了を求めるのか？",
  "docs.decisions.singleinstanceA":
    "名前付きミューテックスと終了イベントを使います。新しいコピーはイベントを立て、最大10秒ロックを待ち、得られなければ理由を表示します。ほかのプロセスを終了させるのは乱暴だとして退けました。残しておきたいコピーまで終了させてしまうからです。",
  "docs.decisions.versionednamesQ":
    "なぜリリースのファイル名にはバージョンを付けるのか？",
  "docs.decisions.versionednamesA":
    "1台のスマホやノートPCにある複数のダウンロードを見分けられるようにするためです。Edgepad-4.0.0.apkであり、4つ目のEdgepad (3).apkではありません。2026年9月までは名前が固定で、releases/latest/download/Edgepad.apkが常に最新のビルドを指していましたが、そのリンクは誰も使っていませんでした。CIの成果物は配布経路として退けました。期限が切れ、GitHubへのログインが必要だからです。",
} satisfies Record<keyof typeof en, string>;

export default decisions;
