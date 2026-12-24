import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "リファレンス",
  "docs.limits.title": "既知の制限",
  "docs.limits.lede":
    "作っていないもの、確認できていないもの、意図して選んだトレードオフをまとめています。都合が悪いから隠したものは、ここにはありません。",
  "docs.limits.kindNotBuilt": "未実装",
  "docs.limits.kindUnverified": "未確認",
  "docs.limits.kindAccepted": "許容",
  "docs.limits.rttTitle": "往復時間は1組のデバイスでしか測っていない",
  "docs.limits.rttBody":
    "2026年12月24日、アプリ自身の表示では、Android 13のスマホ1台とWindowsのノートPC1台の間で、USB経由が約7ms、Wi-Fi経由が11ms、Bluetooth経由が33msでした。これはメッセージの往復時間で、タッチしてからポインターが動くまでの時間ではなく、ほかのデバイスでは値が変わります。",
  "docs.limits.feelTitle": "操作感の定数は最初の推測にすぎない",
  "docs.limits.feelBody":
    "TrackpadRecognizerのポインターゲイン、dpあたりのスクロール単位、ズームと切り替えのステップ幅。Dialのdpあたりの基本単位、ステップあたりの単位、触覚の刻みの大きさ。ControlSurfaceの目盛りのサイズと当たり判定の深さ。PadAxisのスティックのデッドゾーンです。測定ではなく感覚で調整した値なので、感度の設定は好みに合わせて調整するものと考えてください。",
  "docs.limits.shapesTitle": "実際の線を図形のしきい値で採点したことはない",
  "docs.limits.shapesBody":
    "ShapesのMIN_SCOREとMIN_MARGINが、どれくらい近ければ十分か、発火する前に最良の一致が2番目にどれだけ勝っていなければならないかを決めます。どちらもこのページのほかの操作感の定数と同じく、測っていない推測値です。図形がすぐ発火しすぎる、またはなかなか発火しない場合は、調整する価値のある2つの数です。",
  "docs.limits.vigemArchivedTitle":
    "ViGEmBusはアーカイブされ、メンテナンスされていない",
  "docs.limits.vigemArchivedBody":
    "仮想コントローラーは、作者が2023年11月にアーカイブしたサードパーティ製の署名済みカーネルドライバーで、アップデートはありません。署名済みのままで、いまもインストールでき、動作します。Edgepad側ではそれを変えられません。Edgepadは同梱もインストールもしませんが、なくても動作し、ゲームパッド画面に2つのモードのどちらにいるかを表示します。ドライバーを受け付けなくなったWindowsのリリースが出れば、コントローラーもそれに連れて失われ、キーボードモードが残ります。",
  "docs.limits.vigemReconnectTitle":
    "セッション中にインストールしたViGEmBusは、再接続するまで気づかれない",
  "docs.limits.vigemReconnectBody":
    "ドライバーは接続ごとに一度だけ探し、その結果を保持します。ゲームパッド画面が開くたびにスマホはPAD_ATTACHを送るため、ドライバーがないのに再試行すると、押すたびに探査とログの1行が増えてしまうからです。代償は、自分で見ているインストールのあとに、再接続が1回必要になることだけです。",
  "docs.limits.layout2xTitle":
    "2.xで保存したゲームパッドのレイアウトは移行されず、拒否される",
  "docs.limits.layout2xBody":
    "2.xのレイアウトにはコントローラーの割り当てが入っていないため、移行するのは嘘をつくことになります。その場所には、いまは本物のコントローラーになった最初の組み込みレイアウトが入ります。ドラッグした位置は一度だけ失われます。古い単一レイアウトのキーはアップデート時に一度だけ読み込まれるため、すでに3.0の形式で保存されている配置は、そのキーと一緒に捨てられるのではなく、ライブラリの最初の項目になります。",
  "docs.limits.overlayTitle": "オーバーレイモードは未実装",
  "docs.limits.overlayBody":
    "画面に表示されているものの上にダイヤルだけを描き、フォアグラウンドサービスで動かし続けるモードは、計画中でまだ存在しません。オーバーレイモードでは、Android自身のジェスチャーから取り戻せるものは何もないため、コーナーのドラッグはアシスタントのジェスチャーや通知シェードに奪われることがあります。",
  "docs.limits.backlightTitle": "キーボードバックライトのダイヤルはない",
  "docs.limits.backlightBody":
    "要望はありました。WindowsにはノートPCのキーボードバックライト向けの汎用APIがなく、メーカー独自のドライバーとユーティリティを経由します。Windowsのダイナミック ライティングは対応するRGBデバイスだけを対象とし、あるノートPCのキーボードがそれに当たるかは確認していません。推測で作らず、未対応のままにしています。",
  "docs.limits.backGestureTitle": "端の一部はAndroidの戻るジェスチャーのものになる",
  "docs.limits.backGestureBody":
    "戻るジェスチャーの除外はすべてのダイヤルで要求していますが、Androidが認めるのは縦の端あたり最大200dpまでで、下端はまったく要求できません。レイアウトによっては、ジェスチャーナビゲーションの下で、目盛りの一部が戻るジェスチャーに負けます。没入モードで和らぐ可能性がありますが、未確認です。",
  "docs.limits.seekingTitle": "シークはプレーヤー次第",
  "docs.limits.seekingBody":
    "メディアの再生位置はWindowsのシステムメディアトランスポートコントロールから読み取り、シークにはTryChangePlaybackPositionAsyncを使いますが、プレーヤーが許さない場合、その要求は捨てられます。ブラウザはサイトによって異なります。",
  "docs.limits.backgroundTabTitle":
    "バックグラウンドのブラウザのタブはブラウザの名前のまま",
  "docs.limits.backgroundTabBody":
    "ウィンドウに名前を付けるのは前面のタブだけなので、バックグラウンドのタブで再生中のストリームはブラウザとして報告されます。パッケージアプリは代わりに自身のIDで照合されます。",
  "docs.limits.elevatedTitle": "SendInputは管理者権限のウィンドウに届かない",
  "docs.limits.elevatedBody":
    "管理者権限のウィンドウ、UACのプロンプト、セキュアデスクトップは、注入された入力を黙って拒否します。これはWindowsがそれらを守っているためです。拒否は数えられ、セッションごとに一度ログに記録されます。",
  "docs.limits.unsignedExeTitle": "Edgepad.exeはコード署名されていない",
  "docs.limits.unsignedExeBody":
    "SmartScreenはダウンロードのたびに警告を出します。利用者が少ないうちは許容範囲で、もし大量の流入があれば、いちばん大きな離脱点になります。",
  "docs.limits.macAdHocTitle": "Macアプリはアドホック署名で、公証されていない",
  "docs.limits.macAdHocBody":
    "このプロジェクトにはApple Developer IDがないため、macOSは初回起動時にアプリを拒否し、「このまま開く」を選ぶまで開きません。また、新しいバージョンをそれぞれ別のアプリとして扱うため、アップデートのたびに入力制御の許可をやり直す必要があります。zipはSHA256SUMS.txtと照合してください。",
  "docs.limits.macHardwareTitle": "Macアプリは実際のMacで動かしたことがない",
  "docs.limits.macHardwareBody":
    "コンパイルされ、CIでユニットテストされています。Bluetooth、入力の注入、オーディオ、ディスプレイに触れる部分は、実機で動かしたことがありません。また、再生中、レベルの表示、仮想コントローラーはまだありません。",
  "docs.limits.linuxHardwareTitle":
    "LinuxアプリはLinuxのノートPCで動くところが確認されていない",
  "docs.limits.linuxHardwareBody":
    "ビルドされ、CIでユニットテストされています。BlueZ、uinput、サウンドサーバー、タスクトレイ、書き込みのオーバーレイに触れる部分は、LinuxのノートPCで動作しているところがまだ確認されていません。タスクビュー、デスクトップを表示、検索、通知、デスクトップの切り替えのショートカットは、GNOMEとKDE向けにデスクトップごとに選んだもので、記憶から書いたものです。どちらでもないデスクトップでは、これらは何もしません。Waylandでは、コンポジターがオーバーレイの常に手前に表示する要求を無視することがあるため、書き込みはできる範囲での動作です。docs/LINUX.mdに、未確認の項目がすべて一覧されています。",
  "docs.limits.artifactSizesTitle": "配布ファイルのサイズ",
  "docs.limits.artifactSizesBody":
    "Edgepad.exeは、圧縮した単一ファイルで約58.5MBです。非圧縮のおよそ143MBから減りました。Edgepad.apkはR8をオフにした状態で約2.3MBで、ほとんどがKotlinの標準ライブラリです。不具合ではなく、今後の対応事項です。",
  "docs.limits.notGoalsTitle": "目標にしていないこと",
  "docs.limits.notGoalsBody":
    "アカウントなし、サーバーなし、テレメトリーなし、ウェブへのデプロイもなし。EdgepadはGitHub Releasesからネイティブアプリとして配布され、ホストするものは何もありません。既定のBluetoothリンクは別の部屋にもインターネットにも届かず、そうするつもりもありません。任意のWi-Fiリンクはローカルネットワーク内にとどまります。",
} satisfies Record<keyof typeof en, string>;

export default limits;
