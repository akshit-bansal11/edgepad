import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "从这里开始",
  "docs.install.title": "下载与安装",
  "docs.install.lede":
    "两端都来自同一版本 {version}。下方链接直达各文件；[所有下载](allDownloads)位于 GitHub 发布页面。请始终从同一版本安装两端：当版本不一致时，两端会在握手阶段拒绝彼此，并分别提示哪一端版本较旧。",
  "docs.install.testingNoteLabel": "测试中",
  "docs.install.testingNoteP1": "**Mac 和 Linux 版本仍在测试中，使用风险请自行承担。**",
  "docs.install.testingNoteP2":
    "只有 Windows 应用在真实电脑上实际运行过。Mac 应用已在 CI 中编译并通过单元测试，Linux 应用尚未在 Linux 电脑上验证运行。可能会遇到不完善之处，欢迎反馈你发现的问题。",
  "docs.install.tabPhone": "手机",
  "docs.install.windowsVersionBadge": "Windows 10 版本 2004 或更高版本",
  "docs.install.windowsArchBadge": "64 位",
  "docs.install.windowsStep1":
    "下载 {file}。它是独立的单文件程序，无需安装其他组件，电脑也无需安装 .NET。",
  "docs.install.windowsStep1Setup":
    "下载 {file} 并运行：它会为你的账户安装 Edgepad，无需管理员权限，也无需 .NET。如果不想安装，请改为下载 {portable}：同一个应用的单文件便携版。",
  "docs.install.windowsStep2":
    "运行该文件。由于未进行代码签名，SmartScreen 会先弹出提示：选择**更多信息**，然后选择**仍要运行**。",
  "docs.install.windowsStep3":
    "应用运行在系统托盘中。菜单从上到下依次为：手机连接状态、有更新时显示的**有可用更新**、需要你处理的提示项（例如**允许通过 Windows 防火墙…**），接着是**Wi-Fi 和 USB 连接**、**共享剪贴板**、**开机时启动**、**宏…**、**安全…**、**文档**、**打开日志**和**退出 Edgepad**。菜单还包含**发送文件**、**剪贴板历史**、**集成…**以及**以管理员身份重新启动**（用于让输入能够作用于提权窗口）。",
  "docs.install.windowsUpdateP":
    "应用支持原地更新：它会先校验发布版本的签名文件哈希列表，然后替换自身。手动运行更新版本的 {file} 会通知正在运行的副本退出并接管。重复启动同一版本会提示“Edgepad 已在运行”，随后第二个副本会自动退出。",
  "docs.install.vigemNoteLabel": "可选：用于手柄的 ViGEmBus",
  "docs.install.vigemNoteP1":
    "没有它手柄也能使用。每个控件都可以绑定到键盘按键，当电脑没有手柄驱动程序时（大多数电脑默认如此），手柄就会发送按键。",
  "docs.install.vigemNoteP2":
    "安装 {vigemBus} 后，Edgepad 会改为在 Windows 中接入一个真正的虚拟 Xbox 手柄。原本只支持手柄的游戏就可以用手机玩，摇杆也不再是四个方向键：摇杆和扳机都会保留完整的模拟行程。这是来自第三方的已签名内核驱动程序，需要由你自行安装，Edgepad 不会代为安装。",
  "docs.install.vigemNoteP3":
    "你无需猜测自己处于哪种模式。电脑会用 `PAD_STATUS` 标记回复每次手柄请求，手柄界面会明确提示处于*键盘模式*以及三种可能原因中的哪一种，而不是悄无声息地失效。如果在 Edgepad 运行期间安装了 ViGEmBus，下次重新连接时即会自动检测到。",
  "docs.install.macVersionBadge": "macOS 13 或更高版本",
  "docs.install.macArchBadge": "Apple Silicon 与 Intel",
  "docs.install.macStep1":
    "下载包含 `Edgepad.app` 的 {file}，将其移至“应用程序”并打开。",
  "docs.install.macStep2":
    "由于未经过公证，macOS 首次会阻止打开：请在“系统设置 > 隐私与安全性”中选择**仍要打开**。",
  "docs.install.macStep3":
    "应用运行在菜单栏中。弹出提示时允许蓝牙访问，然后在菜单中选择**允许 Edgepad 控制这台 Mac…**以打开输入控制面板（“辅助功能”，从 macOS 27 起命名为 Device Control and Data Access）。未授权时，macOS 会静默丢弃应用发送的所有指针移动和按键输入。",
  "docs.install.macStep4":
    "同一菜单中的**登录时启动**可保持其持续运行。如果授权后输入仍然无效，请从菜单栏退出 Edgepad 并重新打开。",
  "docs.install.macAfterUpdateLabel": "更新后",
  "docs.install.macAfterUpdateNote":
    "由于采用临时签名，macOS 会将每个新版本视为不同的应用，因此每次更新后都需要重新授予输入控制权限。",
  "docs.install.macTestingNote":
    "Mac 应用已在 CI 中完成编译和单元测试，但尚未在真实 Mac 上运行过，且没有虚拟手柄。它支持显示“音乐”和 Spotify 的正在播放信息和进度。它提供“Wi-Fi 连接”；Mac 上不支持 USB。README 中列出了具体差异。",
  "docs.install.linuxBadge": "带 BlueZ 的 64 位 Linux",
  "docs.install.linuxStep1": "下载 {file} 并对照 {sums} 校验。",
  "docs.install.linuxStep1WithArm":
    "下载 {file}（在 ARM 机器上则下载 {armFile}）并对照 {sums} 校验。",
  "docs.install.linuxStep2": "解压并以 root 身份运行安装脚本（见下方命令）。",
  "docs.install.linuxStep3":
    "注销并重新登录一次，让会话获得 `/dev/uinput` 的访问权限，然后从启动器启动 Edgepad 或运行 `edgepad`。",
  "docs.install.linuxCodeTitle": "在 Linux 上安装",
  "docs.install.linuxCodeCaption":
    "然后注销并重新登录一次。sudo ./install.sh /opt/edgepad 可安装到其他前缀路径，sudo ./install.sh --uninstall 可将其卸载。",
  "docs.install.linuxInstallerLabel": "安装脚本的操作内容",
  "docs.install.linuxInstallerP1":
    "`install.sh` 只复制文件并加载内核模块，不下载任何内容。它会将 `edgepad` 放入 `/usr/local/bin`，将启动器项和图标放入 `/usr/local/share`，将 udev 规则写入 `/etc/udev/rules.d`，将 `uinput` 写入 `/etc/modules-load.d`，然后执行 `modprobe uinput`。`--uninstall` 会移除上述所有内容，并保留 `~/.config/edgepad` 中的设置。",
  "docs.install.linuxInstallerP2":
    "该应用是独立的单文件程序，无需安装 .NET。它需要 BlueZ 提供蓝牙支持、PipeWire 的 `wpctl` 或 `pactl` 用于音量标尺、systemd-logind 用于锁定和亮度调节，以及 `xdg-open` 用于打开文件/文件夹/网址的宏、“打开日志”和“文档”。Wayland 下的 `wl-copy` 或 X11 下的 `xclip` 为可选组件，用于输入非纯 ASCII 文字。GNOME 需要安装 AppIndicator 扩展才能显示系统托盘图标。",
  "docs.install.linuxTestingNote":
    "在 Wayland 下，标注功能通过 XWayland 运行，合成器可能会忽略其置顶请求，因此仅尽力支持：手机仅在可用时才会显示“标注”磁贴。任务视图、显示桌面、搜索、通知和切换虚拟桌面的快捷键因桌面环境而异；GNOME 和 KDE 的映射表凭记忆编写且未经验证，其他桌面环境下这些操作无效。仓库中的 `docs/LINUX.md` 列出了所有尚未验证的功能。",
  "docs.install.phoneVersionBadge": "Android 10 或更高版本",
  "docs.install.phoneStep1":
    "在手机上下载 {file} 并打开。如果浏览器警告此类文件可能损害设备，请轻点**仍然下载**。",
  "docs.install.phoneStep2":
    "如果 Android 提示浏览器（或“文件”）无法安装应用，请轻点**设置**并允许安装未知应用，然后返回。如果 Play Protect 弹出提示，请选择**仍然安装**。具体提示可能因 Android 版本和厂商而异。",
  "docs.install.phoneStep3":
    "首次运行时，请允许**附近的设备**权限。Edgepad 使用它来查看已通过蓝牙配对的电脑，以及在开启“Wi-Fi 和 USB 连接”时在你的网络上发现电脑。",
  "docs.install.phoneStep4":
    "后续版本可直接覆盖安装并保留你的设置。手机会弹出通知并提供**稍后**和**跳过此版本**；**设置 > 关于和更新**以及电脑端的**有可用更新**选项也会提示你。请同时更新两端。",
  "docs.install.pairingHeading": "配对与首次连接",
  "docs.install.pairingStep1":
    "使用蓝牙时，先在电脑自带的设置中将手机与电脑配对一次：Windows 为**设置 > 蓝牙和其他设备**，macOS 为**系统设置 > 蓝牙**，Linux 为桌面环境的蓝牙设置。系统显示配对码时在两端确认。Edgepad 不会在该步骤上增加任何操作。Wi-Fi 和 USB 则使用各自的一次性配对码（见下文）。",
  "docs.install.pairingStep2":
    "让 Edgepad 保持在电脑的系统托盘中运行（Mac 上为菜单栏）。在手机尝试连接之前，电脑端必须已经在运行：电脑端没有发现或重试机制。",
  "docs.install.pairingStep3":
    "在手机上打开 Edgepad 并轻点电脑。首次连接时，电脑会询问**是否信任 NAME？**（NAME 为手机名称）；在电脑上选择**信任**。每部已配对的手机只会询问一次，选择信任后会被记住。如需忘记手机，请打开系统托盘或菜单栏菜单中的**安全…**：这里列出了受信任的手机，每部旁都有**忘记**按钮，并提供**全部忘记…**。同一时间只允许一部手机控制电脑：另一部受信任的手机连接时会接管控制权，被替换的手机在 30 秒内无法通过“重试”重新连接。",
  "docs.install.pairingStep4":
    "手机会记住电脑，并在打开应用时自动重新连接。如果握手完成后连接断开，手机会每隔两秒重试一次，最多十次，并显示提示；点击**停止重试**可提前终止。主动断开连接不会重试。手机会与连接过的每台电脑保持连接，由你选择要控制的那台；开启“保持连接”时，通知会维持连接，并在 Edgepad 最小化时提示“正在重新连接到 NAME…”并继续重试。“共享剪贴板”默认关闭，“保持连接”默认开启；首次运行时都会显示这两项。",
  "docs.install.wifiHeading": "Wi-Fi 和 USB 连接",
  "docs.install.wifiIntro":
    "可选功能，开启前保持关闭。Wi-Fi 和 USB 功能已用一部 Android 手机和一台 Windows 电脑测试过，尚未在 Mac 或 Linux 电脑上测试，那里可能会有不完善之处。",
  "docs.install.wifiStep1":
    "在电脑的系统托盘菜单中开启**Wi-Fi 和 USB 连接**（Mac 上为**Wi-Fi 连接**；Mac 不支持 USB）。首次运行时，电脑会询问**允许手机找到这台电脑？**：选择**允许**。",
  "docs.install.wifiStep2":
    "在 Windows 上，请在防火墙弹窗中点击允许，或在菜单中选择一次**允许通过 Windows 防火墙…**。Edgepad 监听端口 47321。",
  "docs.install.wifiStep3":
    "使用 Wi-Fi 时，请将手机和电脑连接到同一网络。使用 USB 时，请连接数据线并在手机上开启**USB 网络共享**。然后在手机上打开 Edgepad，在“设备”中选择该电脑，如系统询问请允许**附近的设备**权限。如果列表中未出现电脑，请使用**按地址添加**并输入其 IP 地址（例如 `192.168.1.20`，若不是端口 47321 则附上端口号）。",
  "docs.install.wifiStep4":
    "手机会显示一个六位配对码。请在过期前将其输入电脑的配对窗口（“请输入手机上显示的配对码：”）。在 Windows 上，该窗口每位数字对应一个输入框，粘贴会自动填入全部数字。如果电脑提示配对码匹配，请在手机上轻点**是，已配对**。之后电脑即会被记住。",
  "docs.install.wifiStep5":
    "也可以跳过输入配对码：在电脑上选择**配对手机**，这会显示一个有效期为两分钟的二维码，然后用手机的**设备 › 扫描二维码**扫描即可。每个二维码只能配对一次。",
} satisfies Record<keyof typeof en, string>;

export default install;
