import type en from "../../en/docs/overview";

/** The "What Edgepad is" section on /docs. */
const overview = {
  "docs.overview.eyebrow": "从这里开始",
  "docs.overview.title": "Edgepad 是什么",
  "docs.overview.lede":
    "Edgepad 通过直连蓝牙（无任何中间环节）将 Android 手机变成 Windows、Mac 或 Linux 电脑的触控板、媒体遥控器和控制面板。Wi-Fi 和 USB 连接为可选功能。",
  "docs.overview.p1":
    "它适合电脑不在手边而在房间另一头的时候：比如接在电视上、放在没坐人的书桌扩展坞上，或者放在鼠标接收器信号够不到的地方。",
  "docs.overview.p2":
    "常见替代方案要么是只能发媒体键的遥控应用，要么是串流整个屏幕、需要账号且调个音量都要绕一圈网络的远程桌面应用。Edgepad 两者都不是。手机和电脑像耳机一样配对一次，之后就直连通信：无需账号，也没有会变慢或宕机的中间服务。",
  "docs.overview.p3":
    "默认连接的代价来自蓝牙本身：两端都需要支持蓝牙，且无法跨房间远距离或经由互联网连接。Wi-Fi 和 USB 连接是可选的，在电脑菜单中开启前保持关闭，目前已用一部 Android 手机和一台 Windows 电脑测试过，尚未在 Mac 或 Linux 电脑上测试。",
  "docs.overview.featuresHeading": "功能一览",
  "docs.overview.featureCornerRulersTitle": "边角标尺",
  "docs.overview.featureCornerRulersBody":
    "每个边角都有一个沿着圆角弯曲的标尺。沿标尺滑动，顺时针增大数值。可设置为音量、亮度、进度调节、缩放、应用切换、刷新率、滚动、虚拟桌面、浏览器标签页或“设备”标尺；在操控区设置中可选择每个边角的功能以及标尺的长度和高度。开启“拆分边角”后，每个边角可放置两个标尺，共八个。",
  "docs.overview.featureTrackpadTitle": "触控板",
  "docs.overview.featureTrackpadBody":
    "边角之间的整个区域都用来移动电脑指针。单指移动和单击，双指滚动和捏合，三指和四指执行你分配的操作。",
  "docs.overview.featureMediaTitle": "媒体",
  "docs.overview.featureMediaBody":
    "显示当前曲目、播放应用和播放进度，以及上一曲、播放/暂停和下一曲按钮。可将这三个组件拖动到操控区的任意位置。当电脑上打开了多个播放器时，左右滑动卡片可切换播放器；两侧箭头提示还有其他播放器。拖动进度条上的圆点可跳转播放位置。",
  "docs.overview.featureKeyboardTitle": "键盘",
  "docs.overview.featureKeyboardBody":
    "完整的屏幕键盘，修饰键支持按住或轻点。打开时为横屏，文字大小可在设置中调整。",
  "docs.overview.featureGamepadTitle": "手柄",
  "docs.overview.featureGamepadBody":
    "在安装了 ViGEmBus 驱动程序的电脑上提供真正的虚拟 Xbox 手柄，带有模拟摇杆和扳机；未安装该驱动时，同一个手柄会退回到发送按键模式。每个控件都可自行调整位置、绑定、大小和标签，且每款游戏独立保存布局。",
  "docs.overview.featureShapesTitle": "图形",
  "docs.overview.featureShapesBody":
    "在触控板上按住两根手指不动直到线条变为实线，然后抬起一根手指并用另一根绘制。笔画会与“设置”中绘制的图形进行匹配，匹配成功后执行对应的电脑操作、宏，或者操控区自身的隐藏标尺和媒体或锁定功能。",
  "docs.overview.featureMacrosTitle": "宏按钮",
  "docs.overview.featureMacrosBody":
    "电脑可在系统托盘或菜单栏菜单中配置最多 1000 个宏（Linux 上使用文本文件；5.5 之前的手机显示前 15 个）：用于打开应用、文档、文件夹或网址，触发录制的快捷键，输入文字或运行命令。手机只发送槽位编号，从不发送要执行的内容。最多 12 个文件夹会在手机上显示为标签，文件夹也可以设为场景：轻点一次即可打开或置前该场景中的所有应用，并可先关闭其他场景的应用。屏幕一次显示 2 到 10 个宏，其余分布在可滑动切换的页面上。长按按钮可拖动排序，也可以从电脑的应用列表中添加。",
  "docs.overview.featureControlsTitle": "控制",
  "docs.overview.featureControlsBody":
    "操控区上的一个按钮会打开磁贴弹出窗口：键盘、手柄、宏、标注、截取、剪贴板、演示、发送文件和状态，开启“开发者模式”并连接工具后还会显示“开发者”（AI）。顶栏为控制、输入、锁定和设置。手机仅显示电脑支持的功能，磁贴下方的“编辑”可隐藏、显示和拖动它们。",
  "docs.overview.featureClipboardTitle": "共享剪贴板",
  "docs.overview.featureClipboardBody":
    "在电脑上复制的文字和图片会立即发送到手机。Android 仅允许 Edgepad 在前台显示时读取剪贴板，因此要从手机发送复制的内容，复制后请切回 Edgepad。",
  "docs.overview.featureMultiLaptopTitle": "多台电脑",
  "docs.overview.featureMultiLaptopBody":
    "手机会与你连接过的每台电脑保持连接，你可以在“设置 › 设备与连接”或“切换电脑”标尺中选择要控制的电脑。“保持连接”会在 Edgepad 最小化时通过通知维持连接。",
  "docs.overview.featureAnnotateTitle": "标注与签名",
  "docs.overview.featureAnnotateBody":
    "“控制 > 标注”将手机变成电脑屏幕的绝对坐标画笔：提供画笔、荧光笔、直线、箭头、矩形和椭圆（八种颜色可选），可撤销的橡皮擦，以及抬手一秒后发光线条淡出的激光笔。手机可以在画布下方显示电脑屏幕的静态画面。“签名”使用同一块画板作为签名板，并保存为透明 PNG。",
  "docs.overview.featureCaptureTitle": "截取",
  "docs.overview.featureCaptureBody":
    "区域、全屏和录制按钮会触发电脑自带的截图快捷键。截取区域时，先将指针移至一个角，轻点“区域”，然后在按钮下方的触控板上拖动到对角即可，无需按住。",
  "docs.overview.featureSecurityTitle": "安全级别与 PIN",
  "docs.overview.featureSecurityBody":
    "级别 2 会在每部手机首次连接时要求输入六位 PIN，级别 3 则每次连接都要求在手机自带的键盘上输入。PIN 在电脑上设置，连续输错五次会锁定该手机 30 秒，之后锁定时间继续增加。",
  "docs.overview.featureLiveStateTitle": "实时状态",
  "docs.overview.featureLiveStateBody":
    "标尺会显示电脑的实际音量、静音状态、亮度和播放进度，并同步反映电脑上的改动。",
  "docs.overview.featureSendFilesTitle": "发送文件",
  "docs.overview.featureSendFilesBody":
    "支持双向传输文件或文件夹，通过 Wi-Fi 和 USB 传输不限大小，通过蓝牙传输最大 2 GB。从手机发送：选择“控制 > 发送文件”或使用“分享”。从电脑发送：使用系统托盘或菜单栏的“发送文件”、Windows 上的“发送到”、Mac 上的“打开方式”或拖放到图标上，Linux 上使用 edgepad --send。多个文件会依次发送，显示进度卡片，失败的文件可点击“重试”。传输会校验 SHA-256，中断后可续传。",
  "docs.overview.featureUpdateTitle": "原地更新",
  "docs.overview.featureUpdateBody":
    "Windows、Mac 和 Linux 在替换自身前会校验经过签名的文件哈希列表。手机提供“稍后”和“跳过此版本”。两端请从同一版本安装。",
  "docs.overview.featurePresenterTitle": "演示与激光笔",
  "docs.overview.featurePresenterBody":
    "“控制 > 演示”提供下一张和“上一张幻灯片”按钮，打开时也可使用音量键翻页。激光画板会在电脑上绘制红点且不留痕迹。“设置 > 演示”可设置激光大小和“显示拖尾”。",
  "docs.overview.featureClipboardHistoryTitle": "剪贴板历史",
  "docs.overview.featureClipboardHistoryBody":
    "“控制 > 剪贴板”列出电脑和手机上最近的复制记录，每条都标明来源和复制时间。轻点即可重新发送。在 Windows 上，按 Win+Alt+V 可打开最近复制记录面板，单击或按 Enter 即可粘贴。",
  "docs.overview.featureStatsTitle": "状态",
  "docs.overview.featureStatsBody":
    "“控制 > 状态”是一个带设备下拉菜单的页面，显示处理器、显卡、内存、磁盘、电池以及下载和上传速度。旁边的“测速”仅在你轻点时运行。请在电脑的“集成”窗口中开启系统状态。",
  "docs.overview.featureOverlaysTitle": "叠加层",
  "docs.overview.featureOverlaysBody":
    "时钟、状态、网络、正在播放、媒体按钮和 AI 用量可作为背景叠加在触控板上，完全不拦截触控操作。每项都提供 10 种或更多样式，并可调整大小和隐藏部分内容。可在“操控区设置 > 显示 > 叠加层”中开启。",
  "docs.overview.featureAppProfilesTitle": "应用配置",
  "docs.overview.featureAppProfilesBody":
    "标尺和手势会随电脑上当前位于前台的应用自动切换。默认关闭。支持 Windows、Mac 以及 X11 上的 Linux。",
  "docs.overview.featureAirMouseTitle": "空中鼠标",
  "docs.overview.featureAirMouseBody":
    "手指放在触控板上时倾斜手机即可移动指针。手指抬起时立即停止。",
  "docs.overview.featureFloatingDialsTitle": "悬浮转盘",
  "docs.overview.featureFloatingDialsBody":
    "通过 Android 的“显示在其他应用上层”权限和“保持连接”，在其他应用上方显示标尺。",
  "docs.overview.featurePowerTitle": "电源",
  "docs.overview.featurePowerBody":
    "可在“控制”弹出窗口中锁定、睡眠、休眠、重启或关闭电脑。重启和关机会等待 60 秒，期间可在手机或电脑上取消。手机仅显示电脑支持的电源操作。",
  "docs.overview.featureQuickSettingsTitle": "快捷设置磁贴",
  "docs.overview.featureQuickSettingsBody":
    "在 Android 快捷设置中提供磁贴，并在“保持连接”通知中提供播放/暂停和音量按钮。",
  "docs.overview.featureLaptopNotificationsTitle": "笔记本通知",
  "docs.overview.featureLaptopNotificationsBody":
    "在手机上显示笔记本通知。两端默认均为关闭状态，且仅支持 Linux。",
  "docs.overview.featureAiTitle": "开发者：AI 界面",
  "docs.overview.featureAiBody":
    "可选功能，在电脑的“集成”窗口中连接前保持关闭。AI 界面显示用量上限（Claude Code 和 Codex）、消费金额，以及 Claude Code、Codex、Gemini CLI 和 OpenCode 的当前会话，并允许你在手机上回应审批请求。",
  "docs.overview.featureDataTitle": "Edgepad 的用途",
  "docs.overview.featureDataBody":
    "该页面列出应用请求的每项权限和每个网络目标，并说明各自用途。可在手机的“设置 > 关于和更新”中打开。",
  "docs.overview.speedNoteLabel": "关于速度",
  "docs.overview.speedNote":
    "延迟是仅次于正确性的设计优先级，应用内置基于 `PING`/`PONG` 的实时往返时延读数，便于在真实硬件上实测。在一部 Android 手机和一台 Windows 电脑上，实测往返时延约为：通过 USB 约 8 ms，通过 Wi-Fi 约 15 ms，通过蓝牙约 36 ms。",
} satisfies Record<keyof typeof en, string>;

export default overview;
