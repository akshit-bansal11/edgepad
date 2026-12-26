import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "ここから始める",
  "docs.install.title": "ダウンロードとインストール",
  "docs.install.lede":
    "2つのアプリはどちらも同じリリース、{version}から提供されます。下のリンクはそれぞれのファイルへ直接つながり、[すべてのダウンロード](allDownloads)はGitHubのリリースページにあります。いつも両方を同じリリースからインストールしてください。バージョンが異なると2つのアプリはハンドシェイクで互いを拒否し、それぞれどちらが古いかを伝えます。",
  "docs.install.testingNoteLabel": "テスト中",
  "docs.install.testingNoteP1":
    "**MacとLinuxはまだテスト中です。ご利用は自己責任でお願いします。**",
  "docs.install.testingNoteP2":
    "実際のノートPCで動かされているのはWindowsアプリだけです。Macアプリはコンパイルされ、CIでユニットテストされています。Linuxアプリは、LinuxのノートPCで動作しているところがまだ確認されていません。粗削りな部分があることを想定し、気づいた点を報告してください。",
  "docs.install.tabPhone": "スマホ",
  "docs.install.windowsVersionBadge": "Windows 10バージョン2004以降",
  "docs.install.windowsArchBadge": "64ビット",
  "docs.install.windowsStep1":
    "{file}をダウンロードしてください。自己完結した単一ファイルで、ほかにインストールするものはなく、ノートPCに.NETも必要ありません。",
  "docs.install.windowsStep1Setup":
    "{file} をダウンロードして実行すると、管理者権限も .NET も不要で、あなたのアカウントに Edgepad がインストールされます。インストールせずに使うには、代わりに {portable} をダウンロードしてください。同じアプリが1つのポータブルファイルになったものです。",
  "docs.install.windowsStep2":
    "実行してください。コード署名されていないため、SmartScreenが先に確認します。**詳細情報**を選び、次に**実行**を選んでください。",
  "docs.install.windowsStep3":
    "タスクトレイに常駐します。メニューは上から、スマホが接続されているか、あれば**アップデートあり**、注意が必要なものの行（**Windowsファイアウォールの通過を許可…**など）、続いて**Wi-FiおよびUSB接続**、**クリップボードを共有**、**Windowsの起動時に開始**、**マクロ…**、**セキュリティ…**、**ドキュメント**、**ログを開く**、**Edgepadを終了**です。また、**ファイルを送信**、**クリップボードの履歴**、**連携…**、**管理者として再起動**もあり、これにより入力が管理者権限のウィンドウにも届きます。",
  "docs.install.windowsUpdateP":
    "アプリはその場で自身をアップデートします。リリースの署名済みファイルハッシュ一覧を確認してから、自身を置き換えます。新しい{file}を手動で実行すると、実行中のコピーに終了を求めてその座を引き継ぎます。同じバージョンを2回起動すると、「Edgepad はすでに起動しています」と表示され、2つ目のコピーは終了します。",
  "docs.install.vigemNoteLabel": "任意：ゲームパッド用のViGEmBus",
  "docs.install.vigemNoteP1":
    "ゲームパッドはこれがなくても動作します。すべてのコントロールはキーボードのキーに割り当てられ、ノートPCにコントローラードライバーがないときは、パッドはそれを送ります。ほとんどのノートPCがその状態です。",
  "docs.install.vigemNoteP2":
    "{vigemBus}をインストールすると、代わりにEdgepadが本物の仮想XboxコントローラーをWindowsに接続します。コントローラーしか受け付けなかったゲームもスマホから遊べるようになり、スティックは4つのキーではなくスティックそのものになります。スティックとトリガーはアナログの全範囲を扱えます。これはサードパーティ製の署名済みカーネルドライバーで、Edgepadではなくあなたがインストールします。",
  "docs.install.vigemNoteP3":
    "2つのどちらにいるかを推測する必要はありません。ノートPCはコントローラーの要求すべてに`PAD_STATUS`トークンで応答し、ゲームパッド画面には*キーボードモード*と、3つの理由のどれなのかが表示され、黙って動かないままにはなりません。Edgepadの実行中にViGEmBusをインストールした場合は、次回の再接続時に認識されます。",
  "docs.install.macVersionBadge": "macOS 13以降",
  "docs.install.macArchBadge": "Apple SiliconとIntel",
  "docs.install.macStep1":
    "{file}をダウンロードしてください。この中に`Edgepad.app`が入っています。アプリケーションに移動して開いてください。",
  "docs.install.macStep2":
    "公証されていないため、macOSは最初これを拒否します。システム設定 > プライバシーとセキュリティで**このまま開く**を選んでください。",
  "docs.install.macStep3":
    "メニューバーに常駐します。求められたらBluetoothを許可し、メニューの**Edgepad にこの Mac の操作を許可…**を選んで、入力制御のペインを開いてください（アクセシビリティで、macOS 27からはデバイス制御とデータアクセスという名前になります）。これがないと、macOSはアプリが送るポインターの移動とキー入力のすべてを黙って捨ててしまいます。",
  "docs.install.macStep4":
    "同じメニューの**ログイン時に起動**をオンにすると、実行したままになります。許可した後も入力が何もしない場合は、メニューバーからEdgepadを終了して、もう一度開いてください。",
  "docs.install.macAfterUpdateLabel": "アップデート後",
  "docs.install.macAfterUpdateNote":
    "署名はアドホックなため、macOSは新しいバージョンをそれぞれ別のアプリとして扱い、アップデート後に入力の許可をやり直す必要があります。",
  "docs.install.macTestingNote":
    "Macアプリはコンパイルされ、CIでユニットテストされていますが、実際のMacではまだ実行されていません。また、仮想コントローラーを持ちません。MusicとSpotifyの再生中と再生位置を表示します。Wi-Fi接続を提供しますが、USBはサポートしていません。違いはREADMEに一覧されています。",
  "docs.install.linuxBadge": "BlueZ付き64ビットLinux",
  "docs.install.linuxStep1": "{file}をダウンロードし、{sums}と照合してください。",
  "docs.install.linuxStep1WithArm":
    "{file}（ARMマシンでは{armFile}）をダウンロードし、{sums}と照合してください。",
  "docs.install.linuxStep2":
    "展開し、rootとしてインストーラーを実行してください（コマンドは下記）。",
  "docs.install.linuxStep3":
    "一度ログアウトしてからログインし直し、セッションに`/dev/uinput`へのアクセスが与えられるようにしてから、ランチャーからEdgepadを起動するか、`edgepad`を実行してください。",
  "docs.install.linuxCodeTitle": "Linuxへのインストール",
  "docs.install.linuxCodeCaption":
    "その後、一度ログアウトしてからログインし直してください。sudo ./install.sh /opt/edgepadは別のプレフィックスにインストールし、sudo ./install.sh --uninstallは削除します。",
  "docs.install.linuxInstallerLabel": "インストーラーが行うこと",
  "docs.install.linuxInstallerP1":
    "`install.sh`はファイルをコピーしてモジュールを読み込むだけで、何もダウンロードしません。`edgepad`を`/usr/local/bin`に、ランチャーの登録項目とアイコンを`/usr/local/share`に、udevルールを`/etc/udev/rules.d`に、`uinput`を`/etc/modules-load.d`に置き、その後`modprobe uinput`を実行します。`--uninstall`はこれらをすべて削除し、設定は`~/.config/edgepad`に残します。",
  "docs.install.linuxInstallerP2":
    "アプリは自己完結した単一ファイルなので、.NETをインストールする必要はありません。BluetoothにはBlueZ、音量ダイヤルには`wpctl`（PipeWire）か`pactl`、ロックと明るさにはsystemd-logind、ファイル、フォルダ、ウェブアドレスを開くマクロと「ログを開く」と「ドキュメント」には`xdg-open`が必要です。Wayland上の`wl-copy`またはX11上の`xclip`は任意で、ASCII以外のテキストを入力するためのものです。GNOMEは、タスクトレイのアイコンを表示するためにAppIndicator拡張が必要です。",
  "docs.install.linuxTestingNote":
    "Waylandでは、書き込みはXWayland上で動作し、コンポジターが常に手前に表示する要求を無視することがあるため、できる範囲での動作になります。スマホに書き込みタイルが表示されるのは、動作できるときだけです。タスクビュー、デスクトップを表示、検索、通知、デスクトップの切り替えのショートカットは、デスクトップごとに異なります。GNOMEとKDEの表は記憶から書いたもので未確認で、ほかのデスクトップではこれらの動作は何もしません。リポジトリ内の`docs/LINUX.md`に、動作が確認できていないすべてが一覧されています。",
  "docs.install.phoneVersionBadge": "Android 10以降",
  "docs.install.phoneStep1":
    "スマホで{file}をダウンロードして開いてください。ブラウザがこの種類のファイルはデバイスに害を及ぼす可能性があると警告した場合は、**このままダウンロード**をタップしてください。",
  "docs.install.phoneStep2":
    "Androidが、ブラウザ（またはFiles）はアプリをインストールできない可能性があると表示した場合は、**設定**をタップして不明なアプリのインストールを許可し、元に戻ってください。Play Protectが尋ねてきた場合は、**このままインストール**を選んでください。正確な表示はAndroidのバージョンとメーカーによって異なります。",
  "docs.install.phoneStep3":
    "初回起動時に、**付近のデバイス**の許可を与えてください。Edgepadはこれを使って、Bluetoothですでにペアリング済みのノートPCを認識し、Wi-FiおよびUSB接続をオンにした場合はネットワーク経由でノートPCを見つけます。",
  "docs.install.phoneStep4":
    "以降のリリースはこのバージョンの上にインストールされ、設定は引き継がれます。スマホは通知を出して**後で**と**このバージョンをスキップ**を提示します。**設定 > アプリ情報とアップデート**と、ノートPCの**アップデートあり**の行でも確認できます。2つのアプリは必ず一緒にアップデートしてください。",
  "docs.install.pairingHeading": "ペアリングと初回接続",
  "docs.install.pairingStep1":
    "Bluetoothの場合は、ノートPC側の設定で一度、スマホとノートPCをペアリングします。Windowsは**設定 > Bluetoothとデバイス**、macOSは**システム設定 > Bluetooth**、またはLinuxデスクトップのBluetooth設定です。OSがコードを表示したら、両側で確認してください。この手順にEdgepadは何も加えません。Wi-FiとUSBは代わりに独自の1回限りのペアリングコードを使います（下記参照）。",
  "docs.install.pairingStep2":
    "Edgepadは、ノートPCではタスクトレイで、Macではメニューバーで実行したままにしてください。スマホが接続を試みる前に、すでに実行されている必要があります。ノートPC側には検出も再試行もありません。",
  "docs.install.pairingStep3":
    "スマホでEdgepadを開き、ノートPCをタップします。初回は、ノートPCが**NAMEを信頼しますか？**と尋ねます（NAMEはスマホです）。そこで**信頼する**を選んでください。ペアリングしたスマホには一度ずつ確認があり、信頼したスマホはそれぞれ登録されます。スマホの登録を解除するには、タスクトレイまたはメニューバーのメニューで**セキュリティ…**を開きます。信頼済みのスマホが一覧され、それぞれに**登録解除**があり、**すべて登録解除…**も用意されています。ノートPCを操作できるスマホは一度に1台です。接続した信頼済みのスマホが、接続中のスマホに取って代わり、置き換えられたスマホは30秒間拒否され、その後で再試行により再接続できます。",
  "docs.install.pairingStep4":
    "スマホはノートPCを記憶し、アプリを開くと再接続します。ハンドシェイクが完了した後にリンクが切れると、スマホは2秒間隔で最大10回まで再試行し、その旨を表示します。**再試行をやめる**ボタンで早めに切り上げられます。意図的な切断では再試行しません。スマホは接続したすべてのノートPCと接続を保ち、どれを操作するかを選びます。「接続を維持」がオンの間は、通知がリンクを保ち、Edgepadが最小化されている間も「NAMEへ再接続中…」として再試行を続けます。「クリップボードを共有」はオフ、「接続を維持」はオンで始まり、どちらも初回起動時に表示されます。",
  "docs.install.wifiHeading": "Wi-FiおよびUSB接続",
  "docs.install.wifiIntro":
    "任意で、オンにするまでオフです。Wi-FiとUSBはAndroidスマホ1台とWindowsノートPC1台で試していますが、MacやLinuxのノートPCでは試していないため、そちらでは粗削りな部分があることを想定してください。",
  "docs.install.wifiStep1":
    "ノートPCで、タスクトレイのメニューの**Wi-FiおよびUSB接続**をオンにします（Macでは**Wi-Fi 接続**。USBはサポートされていません）。初回起動時に、ノートPCは**スマホがこのノートPCを見つけられるようにしますか？**と尋ねます。**許可**を選んでください。",
  "docs.install.wifiStep2":
    "Windowsでは、ファイアウォールのプロンプトを許可するか、メニューの**Windowsファイアウォールの通過を許可…**を一度選んでください。Edgepadはポート47321で待ち受けます。",
  "docs.install.wifiStep3":
    "Wi-Fiの場合は、両方を同じネットワークに接続します。USBの場合は、ケーブルをつなぎ、スマホで**USBテザリング**をオンにします。次にスマホでEdgepadを開き、デバイスの下でノートPCを選び、求められたら**付近のデバイス**を許可します。ノートPCが一覧になければ、**アドレスで追加**を使い、そのアドレス（`192.168.1.20`、47321以外ならポート付き）を入力してください。",
  "docs.install.wifiStep4":
    "スマホに6桁のペアリングコードが表示されます。期限が切れる前に、ノートPCのペアリングウィンドウ（「スマホに表示されているペアリングコードを入力してください：」）に入力してください。Windowsではウィンドウに1桁ごとの入力欄があり、貼り付けるとすべて埋まります。ノートPCがコードの一致を伝えたら、スマホで**はい、ペアリング済み**をタップしてください。これでノートPCが記憶されます。",
  "docs.install.wifiStep5":
    "またはコードを省けます。ノートPCで**スマホをペアリング**を選ぶと2分間QRコードが表示されるので、スマホの**デバイス › QRをスキャン**からスキャンしてください。QRコードは1つにつき1回だけペアリングできます。",
} satisfies Record<keyof typeof en, string>;

export default install;
