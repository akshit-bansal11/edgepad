import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "从这里开始",
  "docs.troubleshooting.title": "故障排除",
  "docs.troubleshooting.lede":
    "手机会说明连接失败的原因。在下方查找对应提示；原因和解决办法就在同一行。",
  "docs.troubleshooting.colSays": "手机提示",
  "docs.troubleshooting.colFix": "含义与解决办法",
  "docs.troubleshooting.hungUpSays": "电脑在握手前挂断了连接。",
  "docs.troubleshooting.hungUpFix":
    "请查看电脑：如果它正在询问是否信任这部手机，请点击“信任”；如果电脑端 Edgepad 比手机端旧，请更新电脑端。如果刚才有另一部手机接管了电脑，请等待 30 秒后重试。",
  "docs.troubleshooting.refusedSays": "电脑未接受连接。",
  "docs.troubleshooting.refusedFix":
    "请确认电脑上的 Edgepad 正在运行，并且其蓝牙或“Wi-Fi 和 USB 连接”已开启。如果通过蓝牙连接的电脑仍然失败，请在手机和电脑两端同时删除配对记录，然后重新配对。",
  "docs.troubleshooting.noAnswerSays": "电脑接受了连接但未作回应。",
  "docs.troubleshooting.noAnswerFix": "请确认电脑上的 Edgepad 正在运行，然后重试。",
  "docs.troubleshooting.unrecognisedSays": "电脑未能识别这部手机。",
  "docs.troubleshooting.unrecognisedFix":
    "请在手机上选择“重新配对”，使用新的配对码重新配对。",
  "docs.troubleshooting.unprovenSays": "有一台设备冒充此电脑回应，但未能通过验证。",
  "docs.troubleshooting.unprovenFix": "请确认手机连接的是正确的网络。",
  "docs.troubleshooting.pairingFailedSays": "配对未完成。",
  "docs.troubleshooting.pairingFailedFix":
    "未能在规定时间内在电脑上输入配对码，或输入有误。请轻点电脑以使用新配对码重试。",
  "docs.troubleshooting.pairingPausedSays": "电脑正在配对另一部手机，或已暂停配对。",
  "docs.troubleshooting.pairingPausedFix":
    "输错配对码后会暂停一段时间。请几分钟后重试。",
  "docs.troubleshooting.tooManyPinsSays": "PIN 错误次数过多。",
  "docs.troubleshooting.tooManyPinsFix":
    "请等待显示的时间结束；锁定时间从 30 秒起逐步增加。忘记 PIN 只能在电脑上的“安全…”中重置。",
  "docs.troubleshooting.unpairedSays": "该电脑已不再与这部手机配对。",
  "docs.troubleshooting.unpairedFix": "请在手机的蓝牙设置中重新配对。",
  "docs.troubleshooting.noLaptopsSays": "未找到电脑。",
  "docs.troubleshooting.noLaptopsFix":
    "请在电脑上打开 Edgepad，确保处于同一 Wi-Fi，或通过 USB 连接并开启“USB 网络共享”。也可以开启蓝牙并进行配对。",
  "docs.troubleshooting.mismatchHeading": "两端必须来自同一版本",
  "docs.troubleshooting.mismatchP":
    "如果电脑端较旧，手机会提示“LAPTOP 上的 Edgepad 比此应用旧。请更新电脑上的 Edgepad。”如果手机端较旧，会提示“此应用比 LAPTOP 上的 Edgepad 旧。请在‘设置 > 关于和更新’中更新此应用。”电脑的菜单也会以同样方式指明较旧的一端。两端必须来自同一发布版本。",
  "docs.troubleshooting.gamepadHeading": "手柄提示处于键盘模式",
  "docs.troubleshooting.gamepadP":
    "电脑没有虚拟手柄，因此手柄会改为发送键盘按键。在 Windows 上请安装 ViGEmBus（见上文 Windows 部分）；手柄界面会说明具体是三种原因中的哪一种。Mac 和 Linux 应用没有虚拟手柄。",
  "docs.troubleshooting.macInputHeading": "Mac 上输入无效",
  "docs.troubleshooting.macInputP":
    "在菜单栏菜单中选择**允许 Edgepad 控制这台 Mac…**，然后在打开的面板中启用 Edgepad。每次更新后 macOS 都会把 Edgepad 当作新应用，因此请重新授权，然后退出并重新打开 Edgepad。",
  "docs.troubleshooting.removeHeading": "卸载 Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows：**关闭**开机时启动**，选择**退出 Edgepad**，然后删除 exe 文件。设置会保留在 `%LOCALAPPDATA%\\Edgepad` 中，直到你手动删除该文件夹。",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows（安装版）：** 在**设置 > 应用 > 安装的应用**中卸载 Edgepad。你的设置会保留。",
  "docs.troubleshooting.removeMac":
    "**Mac：**关闭**登录时启动**，从菜单栏退出 Edgepad，然后删除 `Edgepad.app`。",
  "docs.troubleshooting.removeLinux":
    "**Linux：**运行 `sudo ./install.sh --uninstall`。设置会保留在 `~/.config/edgepad` 中。",
  "docs.troubleshooting.removePhone": "**手机：**像普通应用一样卸载 Edgepad。",
  "docs.troubleshooting.forgetHeading": "忘记某台电脑或手机",
  "docs.troubleshooting.forgetP":
    "在手机上，对某台电脑点击**忘记**会将其从列表中移除并删除其配对码；Android 自带的蓝牙配对仍会保留，因此也请在蓝牙设置中将其移除。在电脑上，**安全…**会列出受信任的手机，每部旁都有**忘记**按钮，并提供**全部忘记…**。",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
