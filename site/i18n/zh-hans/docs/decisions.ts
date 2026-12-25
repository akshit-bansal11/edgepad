import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "参考",
  "docs.decisions.title": "设计决策",
  "docs.decisions.lede":
    "以下每项决策都有过认真考虑并最终否决的替代方案。我们将原因与规则一并保留，因为剥离了理由的规则很容易被后来者反复推翻重议。",
  "docs.decisions.rejected": "已否决",
  "docs.decisions.transportQ": "为什么使用经典蓝牙 RFCOMM？",
  "docs.decisions.transportA":
    "它在两台已配对设备之间为两端提供有序、加密的字节流，无需服务器也无需发现过程。使用蓝牙本身也是最初的需求。Wi-Fi 和 USB 连接是从 4.0.0 起提供的可选扩展。",
  "docs.decisions.transportR":
    "BLE GATT：Windows 作为 GATT 服务器在不同适配器上表现不可靠，而且 GATT 是数据报形态，我们需要的是有序字节流。Wi-Fi 或局域网：需要共享网络并多一步发现流程，因此作为可选扩展而非默认方案。",
  "docs.decisions.csharpQ": "为什么电脑端选择 .NET 上的 C#？",
  "docs.decisions.csharpA":
    "Windows 的蓝牙（WinRT）、SendInput、Core Audio 和 WMI API 在 .NET 下都是一等公民，而且自包含单文件 exe 无需在电脑上安装任何依赖。Linux 应用也用 C# 编写，因此可以与 Windows 端共享协议、信任管理和事件分发代码。",
  "docs.decisions.csharpR": "Python，曾保留作为备选方案。",
  "docs.decisions.trayQ": "为什么做成托盘应用而不是 Windows 服务？",
  "docs.decisions.trayA":
    "服务运行在会话 0 中，既无法向桌面注入输入，也无法访问用户的音频会话。Edgepad 是每用户托盘应用，通过 HKCU Run 注册表项实现登录时启动。",
  "docs.decisions.binaryQ": "为什么使用固定长度的二进制帧而不是按行分隔的 JSON？",
  "docs.decisions.binaryA":
    "延迟成为首要考虑，因此每个帧由 1 字节类型加对应类型固定长度的载荷组成。遇到未知类型会直接关闭连接。",
  "docs.decisions.semanticQ": "为什么手机发送语义帧而不是按键？",
  "docs.decisions.semanticA":
    "手机负责识别手势；电脑负责维护每个操作 ID 对应动作的映射表。这样两端可以独立演化版本，未知 ID 也只需丢弃而不会误执行。",
  "docs.decisions.fixturesQ": "为什么协议表使用纯文本文件？",
  "docs.decisions.fixturesA":
    "两套测试都在运行时读取 protocol/frames.txt 和 protocol/actions.txt，因此同一份文件同时驱动两套代码库的断言，单侧修改编解码器就会导致测试失败。采用纯文本而不是 JSON，是因为 org.json 在 JVM 单元测试中只是一个会抛异常的存根。",
  "docs.decisions.viewsQ": "为什么 Android 端使用原生 View 而不是 Compose？",
  "docs.decisions.viewsA":
    "AGP 9 自行编译 Kotlin，其迁移指南未提及 Compose 编译器插件在其下的支持情况。而且无论如何，操控区都必须使用自定义 View 来获取原始 MotionEvents 并进行无缓冲分发。结果就是 JUnit 成了应用唯一的外部依赖。",
  "docs.decisions.trustQ": "为什么采用首次信任而不是配对码？",
  "docs.decisions.trustA":
    "蓝牙配对已经在电脑自带的蓝牙设置中完成了，每次连接再问一次配对码只是用更弱的方式重复操作系统已经妥善完成的一步。每部手机只需询问一次，用户同意后按地址记住；“安全…”窗口列出所有受信任的手机，每部旁都有“忘记”，并提供“全部忘记…”。自 4.0.0 起，用户还可以选择级别 2 或 3 来叠加六位 PIN。六位数字只有一百万种组合，真正阻止猜测的是锁定机制，配对本身依然是第一道门槛。",
  "docs.decisions.dropQ": "为什么丢弃未知 ID 而不是拒绝连接？",
  "docs.decisions.dropA":
    "格式错误的帧（类型、长度、魔数或标志字节无效）会关闭连接。而格式正确但包含当前端不认识的 ID 的帧会被丢弃并计数。这让新版手机可以与旧版电脑通信，也是新增 ID 无需提升协议版本的原因。",
  "docs.decisions.brightnessQ": "为什么亮度调节运行在独立线程上？",
  "docs.decisions.brightnessA":
    "WMI 调用比帧传输慢得多。如果将亮度写入请求排队，拖动标尺时延迟会越积越大，因此工作线程只保留最新值。",
  "docs.decisions.releaseQ": "为什么注入器在会话结束时释放所有按键？",
  "docs.decisions.releaseA":
    "切换应用期间 Alt 键确实会跨帧保持按下。如果手势中途断连，不释放的话 Alt 键（或鼠标按键）就会卡死在电脑上。",
  "docs.decisions.lockQ": "为什么“锁定”调用 LockWorkStation 而不是发送 Win+L？",
  "docs.decisions.lockA": "Windows 会忽略注入的 Win+L 组合键。",
  "docs.decisions.placementQ": "为什么标尺固定在边角？",
  "docs.decisions.placementA":
    "此前几个版本中标尺可以沿着边缘自由放置。现在放回四个边角，是因为让十一种功能去分配四个具名位置是设置界面易于呈现的选择，而在边缘上随意调整位置过于繁琐。边角弧线紧贴屏幕自身的圆角。",
  "docs.decisions.twofingerQ": "为什么双指手势不再支持自定义分配？",
  "docs.decisions.twofingerA":
    "拖动滚动、捏合缩放和轻点右键是手部对触控板已有的预期。表现不同的手机会被觉得坏掉了而不是配置过的。三指和四指仍可自由分配。",
  "docs.decisions.vigemQ": "为什么手柄需要你自行安装驱动程序？",
  "docs.decisions.vigemA":
    "Windows 没有提供让用户态程序模拟手柄的接口。读取 XInput 的游戏读取的是总线上的设备，因此生成手柄必须靠内核驱动，而 ViGEmBus 就是现成的已签名驱动。Edgepad 引用其客户端库，检测到驱动时与其通信，未检测到时（大多数电脑的默认状态）则退回到发送键盘按键，并明确告知当前处于哪种状态，而不是让手柄静默失效。",
  "docs.decisions.vigemR":
    "由 Edgepad 随包附带或安装该驱动：一个未进行代码签名的自包含 exe 悄悄往用户电脑上装内核驱动是不妥的。自行编写驱动：未签名驱动需要开启测试签名模式，这也是当初否决虚拟精确式触控板的原因。仅保留按键模式：被量化成八个方向的摇杆无法做到模拟输入，而只识别手柄的游戏完全接收不到输入。",
  "docs.decisions.unistrokeQ": "为什么未匹配到任何图形时什么也不做？",
  "docs.decisions.unistrokeA":
    "匹配器会给笔画相对每个已绘图形打分，并且必须同时满足足够高的分数以及相对第二名足够大的差距才会触发。任一条件不满足则什么也不执行。另一种做法是强行触发最接近的绑定，这比没有反应更糟：误触的宏可能已经打开某个程序了。",
  "docs.decisions.unistrokeR":
    "总是执行最接近的匹配。同时也否决了 $1 的按轴包围盒缩放（会让高瘦的 I 和圆的 O 变成同一种形状）以及 $1 的旋转归一化（因为转了个方向的 C 就不再是 C 了）。",
  "docs.decisions.layoutnamesQ": "为什么手柄布局重名会自动追加数字？",
  "docs.decisions.layoutnamesA":
    "再保存一份名为 Elden Ring 的布局会得到 Elden Ring 2。覆盖会丢掉无法恢复的布局，而拒绝保存则需要一个地方显示错误，全屏画布上的弹窗没有这样的空间。使用内置名称保存会覆盖显示该内置布局，而不是多出一行同名项，这样 Edgepad 自带的 Xbox 布局始终可以找回，也不会被改名丢弃。",
  "docs.decisions.monogramQ": "为什么正在播放的应用显示首字母标志而不是图标？",
  "docs.decisions.monogramA":
    "电脑将应用名称作为 TEXT 类型 1 发送，手机在圆环中绘制其首字母。发送图标位图会显著增大 RFCOMM 上的帧体积，而且 Win32 应用和打包应用的图标存放位置各不相同。作为 SVG 提供的播放器标志则按原样绘制。",
  "docs.decisions.themeQ": "为什么主题使用系统自带的应用级夜间模式？",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode 由系统记住，因此 Edgepad 不自行存储偏好。操控区是白底黑字或黑底白字；产品中没有强调色。",
  "docs.decisions.singleinstanceQ": "为什么电脑端新副本会请求旧副本退出？",
  "docs.decisions.singleinstanceA":
    "使用命名互斥量加退出事件：新副本触发该事件并最多等待十秒以获取锁，若未获取到则向用户说明。直接强杀旧进程过于粗暴，也可能误杀你原本想保留的副本，因此被否决。",
  "docs.decisions.versionednamesQ": "为什么发布文件要带上版本号？",
  "docs.decisions.versionednamesA":
    "为了区分同一部手机或电脑上的多个下载文件：显示为 Edgepad-4.0.0.apk，而不是第四个 Edgepad (3).apk。在 2026 年 9 月之前使用的是固定名称，以便 releases/latest/download/Edgepad.apk 总是指向最新版本，但并没有任何地方用到该链接。CI 构建产物则因为会过期且需要 GitHub 登录而被否决。",
} satisfies Record<keyof typeof en, string>;

export default decisions;
