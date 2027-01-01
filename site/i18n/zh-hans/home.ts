import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "隔着房间，也能控制你的电脑。",
  "hero.download": "下载",

  "demo.title": "三分钟看懂",
  "demo.captions": "英文（与画面中的字幕一致）",
  "demo.fallback": "下载演示视频",
  "demo.chaptersNav": "演示章节",
  "demo.chapters": "章节",
  "demo.download": "下载演示视频（MP4，13 MB）",
  "demo.chapter.what": "这是什么",
  "demo.chapter.surface": "操控区",
  "demo.chapter.type": "输入与游玩",
  "demo.chapter.present": "演示与截取",
  "demo.chapter.move": "传送内容",
  "demo.chapter.developers": "开发者",
  "demo.chapter.small": "细节功能",
  "demo.chapter.straight": "坦诚说明",
  "demo.chapter.get": "下载安装",

  "setup.title": "这就是开发 Edgepad 的书桌。",
  "setup.lede":
    "手机立在键盘上方的卡槽里，音量、正在播放的曲目、电脑负载、网速和 AI 用量上限都显示在同一块屏幕上。",
  "setup.deskAlt":
    "深色桌面，摆放着显示器、电脑、键盘和鼠标。一部运行 Edgepad 的手机立在键盘上方的卡槽中。",
  "setup.phoneAlt":
    "手机特写，显示 Edgepad 的边角标尺、时钟、用量圆环、网速、CPU 和内存圆环以及媒体按钮。",
  "setup.screenAlt":
    "同一个 Edgepad 界面的截图：边角有音量 35、缩放、应用和标签标尺，中间正在播放歌曲。",

  "features.title": "四角是旋钮，顶部是按钮，其余都是触控板。",
  "features.lede":
    "从某个角开始滑动，直到抬起手指前都在转那个旋钮。点按顶部按钮或媒体控件即可按下。触摸其他任何位置就能移动指针。",
  "features.more": "更多功能",
  "feature.dials.title": "边角标尺",
  "feature.dials.body":
    "在任意边角沿标尺滑动，即可调节音量、亮度、缩放等。顺时针为增大。",
  "feature.trackpad.title": "触控板",
  "feature.trackpad.body":
    "边角之间的区域都用来移动指针。单指单击，双指滚动和右键单击，三指和四指执行你指定的动作。",
  "feature.media.title": "媒体",
  "feature.media.body":
    "查看正在播放的内容和来源应用。上一首、播放/暂停和下一首放在你顺手的位置。打开多个播放器时，滑动卡片即可切换。",
  "feature.keyboard.title": "键盘",
  "feature.keyboard.body": "完整的屏幕键盘。修饰键支持长按或轻点。会以横屏打开。",
  "feature.files.title": "发送文件",
  "feature.files.body":
    "双向传输文件或文件夹，Wi-Fi 和 USB 不限大小，蓝牙最大 2 GB：从控制 › 发送、分享菜单，或电脑的托盘和“发送到”。多个文件依次传输，中断后可续传。",
  "feature.presenter.title": "演示器与激光笔",
  "feature.presenter.body":
    "用手机控制上一页和下一页翻页，音量键同样支持。激光面板会在电脑屏幕上投射红点，不会留下任何痕迹。",
  "feature.stats.title": "统计",
  "feature.stats.body":
    "“控制 › 统计”显示电脑或本机的处理器、内存、磁盘、电池和网速，还可以自己发起测速。在电脑上的“集成 › 统计…”中开启“在手机上显示系统统计”。",
  "feature.history.title": "剪贴板历史记录",
  "feature.history.body":
    "列出电脑和手机最近复制的内容，点按即可再次发送。在 Windows 上也可按 Win+Alt+V 打开剪贴板面板。",
  "feature.overlays.title": "叠加层",
  "feature.overlays.body":
    "时钟、统计、网络和正在播放位于触控板后面，绝不拦截触摸，每种都有 10 种以上样式。设置 › 外观和手感 › 叠加层。",
  "feature.profiles.title": "应用配置",
  "feature.profiles.body":
    "标尺和手势随电脑前台应用切换。自动配置文件默认开启。支持 Windows、Mac 和 X11 下的 Linux。",
  "feature.airMouse.title": "空中鼠标",
  "feature.airMouse.body": "手指放在触控板上时，倾斜手机即可移动指针；手指抬起即停止。",
  "feature.floating.title": "悬浮转盘",
  "feature.floating.body":
    "让标尺始终显示在手机其他应用上方。需要 Android 的“显示在其他应用上层”权限并开启“保持连接”。",
  "feature.power.title": "电源",
  "feature.power.body":
    "在“控制”弹窗中锁定、睡眠、休眠、重新启动或关机。重新启动和关机有 60 秒等待期，期间可在手机或电脑上取消。每台电脑只显示它支持的操作。",
  "feature.tile.title": "快捷设置磁贴",
  "feature.tile.body":
    "在 Android 快捷设置中提供磁贴，并在“保持连接”通知中提供播放/暂停和音量按钮。",
  "feature.update.title": "就地更新",
  "feature.update.body":
    "手机端提供“稍后”和“跳过此版本”选项。Windows、Mac 和 Linux 端在替换自身前会先校验已签名的文件哈希列表。",
  "feature.notifications.title": "笔记本通知",
  "feature.notifications.body":
    "在手机上显示 Windows 或 Linux 电脑的通知，在电脑上显示手机的通知。两项在开启前均为关闭。",
  "feature.ai.title": "开发者：开发者界面",
  "feature.ai.body":
    "可选项，在电脑的“集成”窗口中连接后才会开启。可在手机上查看 Claude Code、Codex、Gemini CLI 和 OpenCode 会话的用量上限与花费，并直接审批请求。",
  "feature.uses.title": "Edgepad 的用途",
  "feature.uses.body":
    "在一个页面中列出应用请求的所有权限、所有网络目标地址及其各自用途。路径：设置 › 关于与更新。",
  "feature.gamepad.title": "手柄",
  "feature.gamepad.body":
    "隔着房间也能玩游戏。在 Windows 上安装 ViGEmBus 后可模拟真正的 Xbox 手柄；未安装时改发键盘按键，并在界面中明确提示。",
  "feature.bindings.title": "你的手柄，你来绑定",
  "feature.bindings.body":
    "每个控件的位置、大小、标签和绑定都可自由调整。布局按游戏分别保存。",
  "feature.shapes.title": "图形",
  "feature.shapes.body":
    "按住后画出图形，即可执行操作或宏。未匹配到任何图形的笔画不会触发操作。",
  "feature.macros.title": "宏",
  "feature.macros.body":
    "通过按钮打开应用、文档、文件夹或网址，按下快捷键、输入文本或运行命令。可将宏归入文件夹，或把文件夹设为场景，轻点一下同时打开其中的所有应用。宏在电脑上配置，手机端只负责触发。",
  "feature.annotate.title": "标注与签名",
  "feature.annotate.body":
    "把手机当作画笔在电脑屏幕上绘图、擦除，或用带渐隐效果的激光笔在屏幕画面上指示；也可签名并保存为透明背景的 PNG。",
  "feature.capture.title": "截取",
  "feature.capture.body":
    "使用电脑自身的快捷键截图或开始录制，并直接在手机上框选区域。",
  "feature.clipboard.title": "共享剪贴板",
  "feature.clipboard.body":
    "一端复制，另一端粘贴，支持文字和图片。默认关闭，需在首次运行时开启。",
  "feature.laptops.title": "多台电脑",
  "feature.laptops.body":
    "可同时与多台电脑保持连接，并用“切换电脑”标尺在它们之间切换。",
  "feature.connected.title": "保持连接",
  "feature.connected.body":
    "Edgepad 最小化时通过常驻通知保持连接。默认开启，可在“设置”中关闭。",
  "feature.security.title": "安全级别与 PIN",
  "feature.security.body":
    "可设置仅需信任手机一次，或同时要求输入 PIN：每部手机输入一次，或每次连接都输入。",
  "feature.live.title": "实时状态",
  "feature.live.body": "标尺会显示电脑真实的音量、静音和亮度，并实时同步电脑上的更改。",

  "how.title": "手机和电脑直接通信。无需账号，没有服务器。",
  "how.lede":
    "其他遥控应用要么只能发送媒体键，要么仅为调音量就要求账号和服务器。Edgepad 首先是遥控器。查看屏幕和摄像头是附加功能，只在您自己的两台设备之间运行。",
  "how.pair.title": "像蓝牙耳机一样，配对一次即可",
  "how.pair.body":
    "在电脑自带的蓝牙设置中配对手机，并在两端确认配对码。无需任何账号。Wi-Fi 和 USB 为可选项，默认关闭，在电脑端菜单中开启后使用一次性配对码连接。电脑首次会询问“信任 NAME 吗？”；之后随时可以在“安全…”中忘记这部手机。",
  "how.send.title": "手机发送触摸，电脑执行动作",
  "how.send.body":
    "手机把触摸转换成移动、点击或滚动等简短消息。每条消息具体做什么由电脑端决定，因此手机只能请求执行操作，无法自行编造操作。已配对的手机相当于受信任的输入设备，请只信任你自己的手机。",
  "how.report.title": "电脑回报状态",
  "how.report.body":
    "音量、亮度和正在播放的内容会回传给手机，让标尺始终与电脑保持同步。协议细节见文档。",
  "how.protocol": "逐字节详解通信协议",

  "beam.phone": "手机",
  "beam.phoneDetail": "识别触摸",
  "beam.link": "连接",
  "beam.linkDetail": "蓝牙，或在开启后使用 Wi-Fi 与 USB",
  "beam.laptop": "电脑",
  "beam.laptopDetail": "执行操作",
  "beam.caption": "触摸操作发往电脑，音量、静音、亮度和正在播放的内容传回手机。",

  "figure.volume": "音量",
  "figure.brightness": "亮度",
  "figure.scrub": "进度",
  "figure.zoom": "缩放",
  "figure.trackpad": "触控板",

  "limits.title": "它做不到的事。",
  "limits.lede":
    "蓝牙有自身的限制。这是中间没有服务器的代价。不会因为不方便就隐瞒任何事。",
  "limits.link":
    "默认连接是蓝牙，因此两台设备都需要蓝牙。它到不了另一个房间，也连不到互联网。Wi-Fi 和 USB 是可选的，仅用一部 Android 手机和一台 Windows 电脑测试过，未用 Mac 或 Linux 电脑测试。",
  "limits.testing":
    "Mac 和 Linux 版仍在测试中，请自行承担使用风险。Android 和 Windows 应用已在真实设备上使用。Mac 和 Linux 应用主要靠 CI 自动化测试检查。Linux arm64 版本从未在设备上运行过。",
  "limits.release":
    "手机和电脑应用请安装同一个发布版本。6.x 应用使用协议 7，会拒绝旧版应用，并提示应更新哪一端。",
  "limits.system":
    "部分功能取决于系统。手机只能显示 Windows 和 Linux 电脑的通知。Android 9 上手机无法把声音发送到电脑。应用配置支持 Windows、Mac 和 X11 下的 Linux。Win+Alt+V 剪贴板面板仅限 Windows。在 Windows 10 上，Zoom、Teams 和浏览器能看到网络摄像头，但 Windows 相机应用看不到。",
  "limits.requirements":
    "电脑需要 Windows 10 版本 2004 或更高（64 位）、macOS 13 或更高，或带 BlueZ 的 64 位 Linux。手机需要 Android 9 或更高。",
  "limits.unsigned":
    "Edgepad.exe 未进行代码签名，因此首次运行时 SmartScreen 会弹出警告。",
  "limits.gamepad":
    "游戏手柄要充当真正的控制器，需要您自行安装第三方已签名驱动 ViGEmBus。作者已于 2023 年 11 月将其归档，不再更新，但签名仍有效，可以正常工作。没有它时，手柄发送键盘按键，电脑会告诉手机当前是哪一种。",
  "limits.elevated":
    "任务管理器等以管理员身份运行的程序会忽略手机操作，除非 Edgepad 也以管理员身份运行。手机永远无法操作锁屏界面、UAC 提示和 Ctrl+Alt+Del。",
  "limits.all": "查看所有已知限制",

  "proof.title": "每天使用的用户怎么说",
  "proof.video": "YouTube 视频",
  "proof.videoLanguage": "葡萄牙语",
  "proof.numbers": "实测数据",
  "proof.response": "往返响应时间（中位数和范围）",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "蓝牙",
  "review.source": "来源",

  "get.title": "获取 Edgepad {version}：电脑一个应用，手机一个应用。",
  "get.lede":
    "请始终从同一个发布版本安装两端。如果版本不一致，Edgepad 会告诉您应更新哪一个。",
  "get.laptop": "电脑",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1": "下载应用。单个独立 64 位可执行文件，电脑无需安装 .NET。",
  "get.laptopStep2":
    "运行应用。SmartScreen 首次会提示：先点“更多信息”，再点“仍要运行”。",
  "get.laptopStep3":
    "程序会常驻在系统托盘中。如需使用 Wi-Fi 和 USB 连接，可在托盘菜单中开启：具体步骤见安装指南。",
  "get.laptopStep4":
    "可选：如果你希望手柄模拟真正的游戏控制器，请安装 ViGEmBus；其余所有功能无需它即可使用。",
  "get.phone": "手机",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "下载并打开安装包。如果浏览器或 Android 发出警告，请允许操作：点“仍要下载”，再进入“设置”允许安装；如果 Play Protect 询问，点“仍要安装”。",
  "get.phoneStep2":
    "首次运行时请允许“附近的设备”权限。应用会显示已通过蓝牙配对的电脑；如果你开启了 Wi-Fi 和 USB，也会自动发现同一网络中的电脑。",
  "get.phoneStep3": "打开应用，点按电脑，操控区就会出现。",
  "get.testingTitle": "Mac 和 Linux 版本仍在测试中，请自行评估风险后使用。",
  "get.testingBody":
    "目前只有 Windows 应用在真实电脑上实际运行过；Mac 应用在 CI 中完成了编译和单元测试，Linux 应用尚未在真实 Linux 电脑上验证过运行效果。可能会遇到一些不完善的地方，欢迎反馈你发现的问题。在 Mac 上，电脑端文件为 {mac}；macOS 首次会拦截运行，请在“系统设置 > 隐私与安全性”中选择“仍要打开”。在 Linux 上为 {linux}{arm}，使用 sudo ./install.sh 安装。",
  "get.testingArm": "（ARM 电脑请使用 {file}）",
  "get.testingSteps": "Mac 和 Linux 安装步骤",
  "get.windows": "下载 Windows 版",
  "get.android": "下载 Android 版",
  "get.all": "所有下载",
  "get.guide": "完整安装指南",
  "get.free":
    "免费且采用 MIT 许可证。无需注册账号、无需连接服务器，也不会回传任何数据：手机端和电脑端源码均在代码仓库中，正式版本由 GitHub Actions 从仓库直接构建。",
  "hero.sub":
    "Edgepad 把 Android 手机变成 Windows、Mac 或 Linux 笔记本电脑的触控板、媒体遥控器和控制面板。",
  "hero.demo": "观看演示",
  "stage.hint": "试一试：在手机上拖动。",
  "how.facts":
    "两者只需配对一次，之后通过直接连接通信。Wi-Fi 和 USB 是可选的，只有屏幕和摄像头功能需要；无需账号、没有服务器、不做遥测，采用 MIT 许可证。",
  "review.rating": "{rating} 分（满分 5 分）",
  "feature.screen.title": "在手机上看电脑屏幕",
  "feature.webcam.title": "手机当摄像头",
  "feature.webcam.body":
    "通过 Wi-Fi 或 USB，支持 Windows 10 和 11：在 Zoom、Meet、Teams 或 OBS 中选择 Edgepad Camera。Windows 相机应用仅在 Windows 11 上显示它。",
  "feature.laptopCamera.title": "在手机上看电脑摄像头",
  "feature.laptopCamera.body":
    "通过 Wi-Fi 或 USB 查看 Windows 电脑的摄像头。在电脑上允许之前保持关闭。",
  "proof.conditions":
    "测试环境为 Android 13 和 Windows 11。其他设备和网络会得出其他数值。",
  "proof.reconnect": "点按后重新连接",
  "proof.wifi5": "5 GHz Wi-Fi",
  "proof.wifi24": "2.4 GHz 下约 11 ms（{range}）",
  "proof.screenValue":
    "设为 60 时每秒 60 帧（58–60）；在 120 Hz 手机上设为 120 时约 100 帧（94–107）",
  "proof.webcamValue": "每秒约 30 帧，2 秒内出画面",
  "proof.files": "通过 5 GHz Wi-Fi 传文件",
  "proof.filesValue": "传到手机 14–17 MB/s，传到电脑 15–16 MB/s",
  "proof.reconnectValue":
    "USB 和 2.4 GHz Wi-Fi 低于 0.5 秒，Bluetooth 约 0.5 秒（0.31–0.56）",
  "proof.phoneApp": "手机应用",
  "proof.phoneAppValue": "约 0.22 秒打开，连接时占用 51–65 MB 内存",
  "demo.earlier": "视频展示的是较早版本的 Edgepad。",
  "feature.screens.title": "屏幕，双向查看",
  "feature.screens.body":
    "在手机上查看并触控电脑屏幕（Windows、Mac 或 X11 下的 Linux），或把手机屏幕显示到 Windows 电脑上，通过 Wi-Fi 或 USB。锁屏的电脑绝不会显示。Android 每次都会询问，从电脑端控制默认关闭，需要您开启。",
  "feature.remote.title": "通知里的迷你遥控器",
  "feature.remote.body":
    "在通知中点按“遥控器”，即可在任何应用上方使用媒体、音量和触控板。",
  "feature.autoKeyboard.title": "自动弹出的键盘",
  "feature.autoKeyboard.body": "用触控板点击电脑上的文本框，键盘就会弹出。",
  "feature.keyboardPad.title": "键盘和触控板同屏",
  "feature.keyboardPad.body": "触控板放在按键旁边，竖持平板时则在按键下方。",
  "feature.dialStyles.title": "标尺布局",
  "feature.dialStyles.body": "边角、竖向、横向或全部 8 个。",
  "intro.skip": "跳过片头",
  "header.try": "试用",
  "badge.free": "免费开源",
  "badge.account": "无需账户",
  "badge.server": "无需服务器",
  "try.title": "直接在这里试用",
  "try.lede":
    "手机和它所控制的笔记本电脑的可操作模型。不会改动你真实电脑上的任何东西。",
  "try.phone": "手机",
  "try.laptop": "笔记本电脑",
  "try.hint":
    "沿屏幕角拖动即可转动旋钮，点按执行其功能，长按可更换。单指在触控板上移动指针。",
  "try.ask": "点按以使用触控板",
  "try.reset": "重置",
  "try.apps": "应用",
  "try.tabs": "标签页",
  "try.controls": "控制",
  "try.type": "输入文字",
  "try.settings": "设置",
  "try.lock": "锁定",
  "try.back": "返回",
  "try.presenter": "演示器",
  "try.clipboard": "剪贴板",
  "try.send": "发送",
  "try.annotate": "批注",
  "try.prevSlide": "上一张幻灯片",
  "try.nextSlide": "下一张幻灯片",
  "try.laser": "在此拖动以指示",
  "try.sleep": "睡眠",
  "try.restart": "重启",
  "try.shutdown": "关机",
  "try.cancel": "取消",
  "try.wake": "唤醒",
  "try.restarting": "{seconds} 秒后重启",
  "try.shuttingDown": "{seconds} 秒后关机",
  "try.received": "已将 {name} 发送到笔记本电脑",
  "try.pasted": "已在笔记本电脑上粘贴",
  "try.clear": "清除",
  "try.draw": "在笔记本电脑屏幕上绘画",
  "try.play": "播放或暂停",
  "try.previous": "上一首",
  "try.next": "下一首",
  "try.hideDials": "隐藏旋钮",
  "try.hideMedia": "隐藏媒体卡片",
  "try.clock": "时钟",
  "try.locked": "已锁定",
  "try.asleep": "睡眠中",
  "try.muted": "已静音",
  "try.space": "空格",
  "try.delete": "删除",
  "filter.label": "筛选功能",
  "filter.core": "常用",
  "filter.control": "控制",
  "filter.screens": "屏幕",
  "filter.sharing": "共享",
  "filter.all": "全部",
} satisfies Record<keyof typeof en, string>;

export default home;
