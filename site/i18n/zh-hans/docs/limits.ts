import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "参考",
  "docs.limits.title": "已知限制",
  "docs.limits.lede":
    "这里列出了尚未实现的功能、未经验证的部分以及有意为之的取舍。没有任何内容会因为不好看而被隐藏。",
  "docs.limits.kindNotBuilt": "未实现",
  "docs.limits.kindUnverified": "未验证",
  "docs.limits.kindAccepted": "已接受",
  "docs.limits.rttTitle": "往返时延仅在一对设备上测量过",
  "docs.limits.rttBody":
    "2026 年 12 月 24 日，在一部 Android 13 手机和一台 Windows 电脑之间，应用自带读数显示：通过 USB 约 7 ms，通过 Wi-Fi 约 11 ms，通过蓝牙约 33 ms。这只是消息往返一次的时间，而非从触控到指针移动的总耗时，其他设备结果也会有所不同。",
  "docs.limits.feelTitle": "手感参数均为经验初值",
  "docs.limits.feelBody":
    "TrackpadRecognizer 中的指针增益、每 dp 滚动单位数、缩放与切换步长；Dial 中的每 dp 基础单位数、每步单位数和触感刻度大小；ControlSurface 中的标尺尺寸与点击深度；PadAxis 中的摇杆死区。这些数值都是凭手感调整而非测量所得，因此你可以按喜好自行调整灵敏度设置。",
  "docs.limits.shapesTitle": "尚未用真实笔画校准图形阈值",
  "docs.limits.shapesBody":
    "Shapes 中的 MIN_SCORE 和 MIN_MARGIN 决定了匹配到多接近才算够近，以及第一名必须领先第二名多少才会触发。和其他手感参数一样，这两个值都是未经实测的猜测；如果图形触发太容易或太难，就值得调整它们。",
  "docs.limits.vigemArchivedTitle": "ViGEmBus 已归档且停止维护",
  "docs.limits.vigemArchivedBody":
    "该虚拟手柄依赖的第三方已签名内核驱动已于 2023 年 11 月被作者归档，不再接收更新。它目前仍保持签名、可正常安装和运行，Edgepad 对此无能为力。Edgepad 既不附带也不安装它，没有它也能正常工作，并会在手柄界面说明当前处于两种模式中的哪一种。如果未来某个 Windows 版本不再接受该驱动，虚拟手柄将失效并仅保留键盘模式。",
  "docs.limits.vigemReconnectTitle": "会话中途安装的 ViGEmBus 需重新连接后才会被检测到",
  "docs.limits.vigemReconnectBody":
    "每次连接只会检测一次该驱动并缓存结果，因为每次打开手柄界面手机都会发送 PAD_ATTACH，若驱动不存在还反复重试，每次打开都会产生一次探测和一条日志。代价是安装驱动后需要重新连接一次。",
  "docs.limits.layout2xTitle": "2.x 保存的手柄布局会被拒绝而非迁移",
  "docs.limits.layout2xBody":
    "2.x 布局中没有可迁移的手柄绑定，强行迁移反而不真实；它会由首个内置布局（现为真实手柄布局）替代。此前拖动调整的位置会丢失一次。更新时仍会读取一次旧的单布局键，因此已经是 3.0 编码的布局会成为布局库中的第一项，而不会被丢弃。",
  "docs.limits.overlayTitle": "叠加模式尚未实现",
  "docs.limits.overlayBody":
    "计划中有一个仅在当前屏幕上方绘制标尺、并通过前台服务保活的模式，但目前尚未实现。在叠加模式下，无法从 Android 自带手势中抢回边缘控制权，因此边角拖动可能会被助手手势或通知栏下拉手势拦截。",
  "docs.limits.backlightTitle": "无键盘背光标尺",
  "docs.limits.backlightBody":
    "曾有用户提出该需求。但 Windows 没有统一的笔记本键盘背光 API：它通常走厂商自己的驱动和工具。Windows 动态光效仅覆盖合规的 RGB 设备，且尚未验证具体某款电脑的键盘是否属于此类。因此暂且搁置，而非凭空猜测。",
  "docs.limits.backGestureTitle": "Android 返回手势会抢占部分边缘区域",
  "docs.limits.backGestureBody":
    "我们为每个标尺都申请了返回手势排除区域，但 Android 每条垂直边缘最多只允许排除 200 dp，且底部边缘完全无法申请。在某些布局下，开启手势导航时部分标尺会被返回手势抢占。沉浸模式或许可以缓解，但尚未测试。",
  "docs.limits.seekingTitle": "进度跳转取决于播放器",
  "docs.limits.seekingBody":
    "媒体播放位置读取自 Windows 系统媒体传输控件，跳转使用 TryChangePlaybackPositionAsync；若播放器不允许跳转，请求会被忽略。浏览器中的表现因网站而异。",
  "docs.limits.backgroundTabTitle": "后台浏览器标签页只显示浏览器名称",
  "docs.limits.backgroundTabBody":
    "窗口标题只反映前台标签页，因此在后台标签页中播放的流媒体会被识别为浏览器。打包应用则会按其自身 ID 进行匹配。",
  "docs.limits.elevatedTitle": "SendInput 无法作用于提权窗口",
  "docs.limits.elevatedBody":
    "提权窗口、UAC 提示框和安全桌面会静默拒绝注入的输入。这是 Windows 的安全保护机制。拒绝次数会被计数并在每次会话中记录一次日志。",
  "docs.limits.unsignedExeTitle": "Edgepad.exe 未进行代码签名",
  "docs.limits.unsignedExeBody":
    "每次下载时 SmartScreen 都会发出警告。对于小众用户群尚可接受；如果以后流量扩大，这里会是最大的流失点。",
  "docs.limits.macAdHocTitle": "Mac 应用为临时签名且未公证",
  "docs.limits.macAdHocBody":
    "项目没有 Apple Developer ID，因此 macOS 会在首次启动时拒绝运行，直到你选择“仍要打开”；而且每次新版本都会被视为不同应用，导致每次更新后都要重新授予输入控制权限。请对照 SHA256SUMS.txt 校验压缩包。",
  "docs.limits.macHardwareTitle": "Mac 应用尚未在真实 Mac 上运行",
  "docs.limits.macHardwareBody":
    "它已在 CI 中完成编译和单元测试。所有涉及蓝牙、输入注入、音频或显示的部分都尚未在真实硬件上测试，且目前还没有正在播放信息、数值读数或虚拟手柄。",
  "docs.limits.linuxHardwareTitle": "Linux 应用尚未在 Linux 电脑上实测运行",
  "docs.limits.linuxHardwareBody":
    "它已在 CI 中完成构建和单元测试。但所有涉及 BlueZ、uinput、音频服务、系统托盘和标注叠加层的部分，都尚未在真实的 Linux 电脑上验证运行。任务视图、显示桌面、搜索、通知和切换桌面的快捷键是按 GNOME 和 KDE 凭记忆编写的，其他桌面环境会直接忽略它们；在 Wayland 上，由于合成器可能忽略叠加层的置顶请求，标注功能也仅尽力支持。docs/LINUX.md 列出了所有未验证项。",
  "docs.limits.artifactSizesTitle": "安装包体积",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe 压缩后的单文件体积约为 58.5 MB（未压缩约 143 MB）。关闭 R8 的 Edgepad.apk 约为 2.3 MB，主要是 Kotlin 标准库。这些属于后续优化项，而非缺陷。",
  "docs.limits.notGoalsTitle": "非目标范围",
  "docs.limits.notGoalsBody":
    "无账号、无服务器、无遥测，也无需 Web 部署：Edgepad 通过 GitHub Releases 发布原生应用，没有任何需要托管的服务。默认蓝牙连接无法跨房间或经互联网连接，这本就不是它的目标；可选的 Wi-Fi 连接也仅限于局域网内。",
} satisfies Record<keyof typeof en, string>;

export default limits;
