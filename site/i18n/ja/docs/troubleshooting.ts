import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "ここから始める",
  "docs.troubleshooting.title": "トラブルシューティング",
  "docs.troubleshooting.lede":
    "接続に失敗した理由はスマホが表示します。以下でそのメッセージを探してください。原因と対処は同じ行にあります。",
  "docs.troubleshooting.colSays": "スマホの表示",
  "docs.troubleshooting.colFix": "意味と対処",
  "docs.troubleshooting.hungUpSays": "ハンドシェイクの前にノートPCから切断されました。",
  "docs.troubleshooting.hungUpFix":
    "ノートPCを確認してください。このスマホについて尋ねられたら「信頼する」を選び、ノートPCのEdgepadがスマホのアプリより古ければアップデートしてください。ほかのスマホがちょうどノートPCを引き継いだ場合は、30秒後にもう一度試してください。",
  "docs.troubleshooting.refusedSays": "ノートPCが接続を受け取りませんでした。",
  "docs.troubleshooting.refusedFix":
    "ノートPCでEdgepadが実行中で、Bluetooth、またはWi-FiおよびUSB接続がオンになっているか確認してください。BluetoothのノートPCでまだ失敗する場合は、スマホとノートPCの両方でペアリングを削除してから、もう一度ペアリングしてください。",
  "docs.troubleshooting.noAnswerSays":
    "ノートPCは接続を受け取りましたが、応答がありませんでした。",
  "docs.troubleshooting.noAnswerFix":
    "ノートPCでEdgepadが実行中か確認してから、もう一度試してください。",
  "docs.troubleshooting.unrecognisedSays":
    "ノートPCがこのスマホを認識できませんでした。",
  "docs.troubleshooting.unrecognisedFix":
    "スマホで再ペアリングを選ぶと、新しいコードでペアリングできます。",
  "docs.troubleshooting.unprovenSays":
    "このノートPCとして応答したデバイスが、そうであることを証明できませんでした。",
  "docs.troubleshooting.unprovenFix":
    "スマホが正しいネットワークにつながっているか確認してください。",
  "docs.troubleshooting.pairingFailedSays": "ペアリングが完了しませんでした。",
  "docs.troubleshooting.pairingFailedFix":
    "コードがノートPCに間に合うように入力されなかったか、正しく入力されませんでした。ノートPCをタップすると、新しいコードでもう一度試します。",
  "docs.troubleshooting.pairingPausedSays":
    "ノートPCがほかのスマホとペアリング中か、ペアリングを一時停止しています。",
  "docs.troubleshooting.pairingPausedFix":
    "コードを間違えると一時停止します。数分後にもう一度試してください。",
  "docs.troubleshooting.tooManyPinsSays": "PINの間違いが多すぎます。",
  "docs.troubleshooting.tooManyPinsFix":
    "表示された時間だけ待ってください。ロックアウトは30秒から始まり、長くなっていきます。忘れたPINはノートPCのセキュリティ…でリセットします。",
  "docs.troubleshooting.unpairedSays":
    "そのノートPCは、このスマホとのペアリングが解除されています。",
  "docs.troubleshooting.unpairedFix":
    "スマホのBluetoothの設定でもう一度ペアリングしてください。",
  "docs.troubleshooting.noLaptopsSays": "ノートPCが見つかりません。",
  "docs.troubleshooting.noLaptopsFix":
    "ノートPCでEdgepadを開き、同じWi-Fiにつないでください。またはUSBで接続してUSBテザリングをオンにしてください。Bluetoothをオンにしてペアリングする方法もあります。",
  "docs.troubleshooting.mismatchHeading": "両方のアプリを同じリリースに",
  "docs.troubleshooting.mismatchP":
    "ノートPCが古い場合、スマホには「LAPTOPのEdgepadはこのアプリより古いです。ノートPCのEdgepadをアップデートしてください」と表示されます。スマホが古い場合は「このアプリはLAPTOPのEdgepadより古いです。設定 > アプリ情報とアップデートでこのアプリをアップデートしてください」と表示されます。ノートPCのメニューも、古いほうを同じように示します。両方のアプリは同じリリースのものである必要があります。",
  "docs.troubleshooting.gamepadHeading": "ゲームパッドがキーボードモードと表示する",
  "docs.troubleshooting.gamepadP":
    "ノートPCに仮想コントローラーがないため、パッドは代わりにキーボードのキーを送ります。WindowsではViGEmBusをインストールしてください（上のWindowsの項を参照）。ゲームパッド画面には、3つの理由のどれなのかが表示されます。MacとLinuxのアプリには仮想コントローラーがありません。",
  "docs.troubleshooting.macInputHeading": "Macで入力が効かない",
  "docs.troubleshooting.macInputP":
    "メニューバーのメニューで**Edgepad にこの Mac の操作を許可…**を選び、開いた画面でEdgepadを有効にしてください。macOSはアップデートのたびにEdgepadを新しいアプリとして扱うため、もう一度許可してから、Edgepadを終了して開き直してください。",
  "docs.troubleshooting.removeHeading": "Edgepadを削除する",
  "docs.troubleshooting.removeWindows":
    "**Windows：**「**Windowsの起動時に開始**」をオフにし、**Edgepadを終了**を選んでから、.exeを削除します。設定は、そのフォルダを削除するまで`%LOCALAPPDATA%\\Edgepad`に残ります。",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows（インストール版）:** **設定 > アプリ > インストールされているアプリ**で Edgepad をアンインストールします。設定は残ります。",
  "docs.troubleshooting.removeMac":
    "**Mac：**「**ログイン時に起動**」をオフにし、メニューバーからEdgepadを終了して、`Edgepad.app`を削除します。",
  "docs.troubleshooting.removeLinux":
    "**Linux：**`sudo ./install.sh --uninstall`です。設定は`~/.config/edgepad`に残ります。",
  "docs.troubleshooting.removePhone":
    "**スマホ：**ほかのアプリと同じようにEdgepadをアンインストールします。",
  "docs.troubleshooting.forgetHeading": "ノートPCを1台、またはスマホを登録解除する",
  "docs.troubleshooting.forgetP":
    "スマホで、ノートPCの**登録解除**をタップすると、そのノートPCは一覧から消え、ペアリングコードも削除されます。Android自身のBluetoothペアリングは残るため、Bluetoothの設定でも削除してください。ノートPCの**セキュリティ…**には信頼済みのスマホが一覧表示され、それぞれに**登録解除**があり、**すべて登録解除…**も用意されています。",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
