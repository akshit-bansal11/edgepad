import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "从这里开始",
  "docs.using.title": "使用指南",
  "docs.using.lede":
    "整个手机屏幕就是操控区。每次触控都按起始位置分类：落在边角区域内则全程归属对应标尺，落在媒体组件或顶部中央按钮上则为按钮点击，其余位置均为触控板。",
  "docs.using.surfaceHeading": "操控区",
  "docs.using.colWhere": "位置",
  "docs.using.colTouch": "触控",
  "docs.using.colLaptopDoes": "电脑操作",
  "docs.using.surfaceCornerWhere": "边角标尺",
  "docs.using.surfaceCornerSlideTouch": "滑动",
  "docs.using.surfaceCornerSlideLaptop": "旋转对应标尺。顺时针增大数值。",
  "docs.using.surfaceCornerTapTouch": "轻点",
  "docs.using.surfaceCornerTapLaptop":
    "标尺动作：静音、播放/暂停、任务视图、重置缩放。",
  "docs.using.surfaceOneFingerWhere": "其他任意位置，单指",
  "docs.using.surfaceOneFingerTouch": "移动 / 轻点 / 按住不动再移动",
  "docs.using.surfaceOneFingerLaptop": "移动指针 / 左键单击 / 拖动。",
  "docs.using.surfaceTwoWhere": "双指",
  "docs.using.surfaceTwoDragTouch": "拖动",
  "docs.using.surfaceTwoDragLaptop": "双向滚动。",
  "docs.using.surfaceTwoPinchTouch": "捏合",
  "docs.using.surfaceTwoPinchLaptop": "缩放（Ctrl+滚轮）。",
  "docs.using.surfaceTwoTapTouch": "轻点",
  "docs.using.surfaceTwoTapLaptop": "右键单击。",
  "docs.using.surfaceMultiWhere": "三指或四指",
  "docs.using.surfaceMultiTouch": "轻点、上滑、下滑、左滑、右滑",
  "docs.using.surfaceMultiLaptop": "由设置指定的操作。共十个槽位。",
  "docs.using.surfaceShapeWhere": "其他任意位置，双指",
  "docs.using.surfaceShapeTouch": "按住不动直到轻震，然后绘制",
  "docs.using.surfaceShapeLaptop": "与所绘图形绑定的操作或宏。未识别的笔画无操作。",
  "docs.using.surfaceTopWhere": "顶部中央",
  "docs.using.surfaceTopTouch": "轻点四个按钮之一",
  "docs.using.surfaceTopLaptop":
    "从左到右依次为：设置、输入文字、锁定、控制（键盘、手柄、宏、标注、截取）。锁定仅作用于手机。",
  "docs.using.surfaceBackWhere": "返回",
  "docs.using.surfaceBackLaptop": "离开操控区，连接保持不断开。",
  "docs.using.twoFingerNoteLabel": "单指和双指操作已固定",
  "docs.using.twoFingerNote":
    "单指：移动，轻点为单击，按住不动再移动为拖动。双指：拖动为滚动，捏合为缩放，轻点为右键单击。自 2.0.0 起，这些操作不再支持自定义分配：它们是手部对触控板已有的肌肉记忆，行为不同的手机会被认为出故障而非经过配置。三指和四指仍可自由分配。",
  "docs.using.gesturesHeading": "默认三指与四指手势",
  "docs.using.gesturesIntro":
    "这里有意与 Windows 默认手势互换。所有手势都可在**操控区设置 > 手势**中修改。",
  "docs.using.colFingers": "手指",
  "docs.using.colGesture": "手势",
  "docs.using.fingersThree": "三指",
  "docs.using.fingersFour": "四指",
  "docs.using.gestureLeftRight": "左滑 / 右滑",
  "docs.using.gestureUp": "上滑",
  "docs.using.gestureDown": "下滑",
  "docs.using.gestureTap": "轻点",
  "docs.using.gestureThreeLeftRight": "上一个 / 下一个虚拟桌面",
  "docs.using.gestureThreeUp": "任务视图",
  "docs.using.gestureThreeDown": "显示桌面",
  "docs.using.gestureThreeTap": "搜索",
  "docs.using.gestureFourLeftRight": "在应用切换器中移动。手指按下期间保持按住 Alt",
  "docs.using.gestureFourTap": "通知",
  "docs.using.dialsHeading": "边角标尺",
  "docs.using.dialsP1":
    "标尺位于屏幕边缘，沿着屏幕圆角自然弯曲。手指在固定指示线下方滑动标尺；所有标尺都是顺时针增大数值，就像旋动旋钮一样。滑动超过一小段距离即会激活，无需长按。激活期间刻度线会拉长，每经过一个刻度都会触发一次触感反馈。轻点但不滑动则会执行该标尺对应的动作。",
  "docs.using.dialsP2":
    "共有十一种功能争夺四个位置：音量、亮度、进度调节、缩放、应用切换、刷新率、垂直滚动、水平滚动、虚拟桌面、浏览器标签页和“设备”标尺。边角也可以留空。在**操控区设置 > 边角**中开启**拆分边角**后，每个边角相邻的两条边各可放置一个标尺，共八个位置。边角原本的标尺会保留在其侧边，任意位置都可以放置任意标尺；关闭后会恢复原有的四个单标尺。标尺通过 `STATE` 帧显示电脑的实际数值，拖动时会发送绝对值的 `SET` 帧。",
  "docs.using.focusHeading": "专注与锁定操控区",
  "docs.using.focusP1":
    "顶部四个按钮中的第三个是锁定按钮。轻点一次会隐藏标尺和媒体，只保留触控板。在双击时间窗口内再点一次则会改为锁定触控板并重新显示标尺和媒体，这样手机放在口袋里或手掌下时就只会响应边角标尺。之后任意轻点都会恢复整个操控区。锁定时锁定按钮会保持实色显示，因为一个默默吞掉所有触控的屏幕看起来会像崩溃而不是进入某种模式。",
  "docs.using.focusP2":
    "该模式只存在于当前视图中：既不会被保存，也不作为设置提供，因为手机如果重新打开时默默处于锁定状态会让人以为出了故障。",
  "docs.using.shapesHeading": "图形",
  "docs.using.shapesP1":
    "在触控板上按住两根手指不动直到线条变为实线（如果开启了触感反馈，还会感受到一次轻震），然后抬起一根手指并用另一根绘制。在“操控区设置 > 图形”中绘制图形并绑定操作。抬起手指时，笔画会与**操控区设置 > 图形**中保存的图形进行匹配，并执行匹配到的电脑操作、宏槽位，或操控区自身的隐藏标尺和媒体/锁定功能。未匹配到任何图形的笔画不会执行任何操作，这是正确的设计：否则随手乱划就会误触最接近的绑定。",
  "docs.using.shapesP2":
    "拖动期间不会激活图形模式，第二根手指一落下就会立即停止，因此滚动、捏合以及三指和四指滑动都不会受影响。未绘制任何图形的手机行为与此前完全一致。",
  "docs.using.shapesP3":
    "如果新绘制的图形与已有图形过于相似，或者太小无法区分，系统会拒绝保存：请画得更独特或更大一些。删除图形后，绘制该图形将不再触发原本绑定的操作。",
  "docs.using.macrosHeading": "宏按钮",
  "docs.using.macrosP1":
    "最多支持 1000 个宏，可在电脑的系统托盘或菜单栏菜单中命名（Linux 上通过文本文件）。5.5 或更高版本的手机会按页加载。较旧的手机只能获取前 15 个，因为这是单帧能够容纳的上限：15 个 16 字节的名称加上 14 个分隔符共占 254 字节，而 `TEXT` 帧最多携带 255 字节。在手机已连接期间，于 Windows 或 Mac 编辑器中保存的宏会立即显现。在电脑发送列表之前，界面会保持为空：请在电脑的系统托盘（Mac 上为菜单栏）中打开 Edgepad 的“宏…”菜单添加宏，列表发送后就会立即显示。",
  "docs.using.macrosP2":
    "屏幕一次显示 2 到 15 个宏，可在宏设置的**每屏显示的宏**中调整（默认为 10）。电脑上的其余宏（最多 1000 个）会顺延到后续页面，左右滑动即可切换；每页网格布局相同，下方圆点指示当前所在页码。搜索框可按名称查找宏。宏位于“控制”中。连接 5.5 之前的电脑时，手机显示前 15 个。",
  "docs.using.macrosP3":
    "长按一个按钮可将其提起，拖动到当前页内的新位置时其他按钮会自动让位；松开即落位。轻点依然会执行宏，没有单独的编辑模式，TalkBack 为每个按钮提供了“前移”和“后移”操作。排序保存在手机上，无论放在哪个位置，按钮执行的仍是同一个宏。按钮直接置于背景上并保留按压和聚焦反馈，如果最后一行按钮数量少于其他行，会自动居中显示。",
  "docs.using.macrosP4":
    "宏设置可以列出电脑（Windows、Linux 和 Mac）上已安装的应用，以便直接从手机添加宏。选择一个应用即可创建在电脑上打开它的宏。在 Windows 上，如果列表里没有某个应用，请先在电脑上将其添加到“开始”菜单，然后刷新列表。已经添加为宏的应用会显示为已添加；如果电脑上的宏数量已满，系统会提示先删除一个再添加。",
  "docs.using.clipboardHeading": "共享剪贴板",
  "docs.using.clipboardP1":
    "在电脑上复制的文字和图片会立即发送到手机。Android 仅允许 Edgepad 在前台显示时读取剪贴板，因此要从手机发送复制的内容，复制后请切回 Edgepad，此时内容才会发送；轻点 Edgepad 的通知也有同样效果。不返回 Edgepad 就直接从手机复制到电脑粘贴是无法工作的。",
  "docs.using.clipboardP2":
    "自 Android 10 起只有前台应用可以读取剪贴板，因此在其他应用中复制的内容会在你切回 Edgepad 时发送给电脑。系统分享面板中的**分享到 Edgepad**选项可直接将文字或图片发送到当前电脑。",
  "docs.using.clipboardP3":
    "大尺寸照片会缩小后发送，来自密码管理器的复制内容永远不会被发送。只有你当前正在控制的电脑会参与共享，且手机和电脑各自都有独立开关。",
  "docs.using.securityHeading": "安全级别与 PIN",
  "docs.using.securityP1":
    "在电脑的系统托盘或菜单栏菜单的**安全…**中设置，绝不能从手机设置。级别 1 为默认值，只询问“是否信任 NAME？”。级别 2 还会在每部手机首次连接时要求输入六位 PIN，级别 3 则每次连接都要求输入。",
  "docs.using.securityP2":
    "手机会使用自带的键盘询问 PIN，因此任何输入法应用都看不到数字。应用从不保存 PIN，且该界面禁止截屏。输错时会显示剩余尝试次数；连续输错五次后电脑会拒绝该手机 30 秒，之后每再错五次锁定时间翻倍，最长为一小时。计数保存在内存中，退出电脑端应用会重置计数，修改 PIN 或安全级别会让所有手机重新输入 PIN。",
  "docs.using.securityP3":
    "忘记 PIN 后只能在电脑上使用“重置 PIN 并忘记手机…”进行重置，这会移除 PIN、恢复为级别 1 并忘记所有受信任的手机，因此每部手机都需要重新回答“是否信任 NAME？”。六位 PIN 只有一百万种组合，真正阻止暴力猜测的是锁定机制。它无法防范能够复制电脑设置文件的人，电脑仅存储 PIN 的加盐哈希值。",
  "docs.using.controlsHeading": "控制、标注、签名与截取",
  "docs.using.controlsP1":
    "操控区上的**控制**按钮会打开标题为“控制”的弹出窗口，旁边带有编辑铅笔图标。顶栏依次为控制、输入、锁定和设置。弹窗内铺满磁贴：键盘、手柄、宏、标注、截取、剪贴板、演示、发送文件和状态，开启“开发者模式”并连接工具后还会显示“开发者”（AI 页面）。手机仅显示电脑支持的功能，因此当电脑不提供标注或截取时，对应磁贴不会显示。磁贴下方的一行标签包括“隐藏标尺”、“隐藏媒体”、“空闲时黑屏”、“空中鼠标”和“悬浮转盘”。“电源”磁贴包含锁定、睡眠、休眠、重启和关机。“编辑”标签会显示全部磁贴：轻点即可隐藏或显示，长按并拖动可调整顺序。从键盘、手柄和截取返回后会回到“控制”。",
  "docs.using.controlsP2":
    "“标注”将手机作为绝对坐标画笔在电脑的主显示器上绘制：轻触位置与电脑屏幕一一对应，且仅响应触控。提供画笔、荧光笔、直线、箭头、矩形和椭圆，支持八种预设颜色或自定义颜色，可调整粗细和不透明度，并带有撤销和清除。切换为“签名”开关会将同一画板转为签名板：电脑上不会显示任何内容，仅提供画笔，点击“保存签名”会将透明 PNG 复制到剪贴板并保存为“图片”中 `Edgepad` 文件夹内的 `signature-yyyyMMdd-HHmmss.png`，不会覆盖旧文件。“清除”会移除电脑屏幕上的所有笔画且无法撤销。切换至“签名”会丢弃当前绘图并在电脑上开始新页面；切回则会丢弃未保存的签名。“标注”支持 Windows、Mac 和 Linux；在 Linux 上仅尽力支持。",
  "docs.using.controlsP3":
    "“截取”会触发电脑自带的截图或录制快捷键。截取区域时，先将指针移至一个角，轻点“区域”，然后在按钮下方的触控板上拖动到对角即可，无需按住。在开始拖动之前，在 Windows 和 Mac 上轻点不会发送任何操作，Windows 上的“录制”也是同样启动。开启“保存到：手机”后，电脑会将刚截取的内容发送到手机（尚未在真实电脑上验证）。",
  "docs.using.colLaptop": "电脑",
  "docs.using.colRegion": "区域",
  "docs.using.colWholeScreen": "全屏",
  "docs.using.colRecording": "录制",
  "docs.using.captureWindowsRegion": "Win+Shift+S",
  "docs.using.captureWindowsScreen": "PrtScn",
  "docs.using.captureWindowsRecord": "Win+Shift+R（需要较新的截图工具；未验证）",
  "docs.using.captureMacRegion": "Cmd+Shift+4",
  "docs.using.captureMacScreen": "Cmd+Shift+3",
  "docs.using.captureMacRecord": "Cmd+Shift+5",
  "docs.using.captureLinuxRegion": "Print",
  "docs.using.captureLinuxScreen": "Print",
  "docs.using.captureLinuxRecord":
    "GNOME 上为 Ctrl+Shift+Alt+R，KDE 上为 Meta+Alt+R（未验证）",
  "docs.using.sendFileHeading": "发送文件",
  "docs.using.sendFileP1":
    "支持双向发送文件，通过 Wi-Fi 和 USB 传输不限大小，通过蓝牙传输上限为 2 GB。发送文件夹时会包含其子文件夹。在手机上选择**控制 > 发送文件**或使用 Android 的“分享”。在电脑上使用系统托盘或菜单栏的“发送文件”；Windows 还支持文件资源管理器的“发送到”，Mac 支持“打开方式”和拖放到图标上，Linux 支持 `edgepad --send` 以及“发送到手机”选项。多个文件会依次发送。手机会显示文件名、“2 / 5”、带百分比和速度的进度条及“取消”按钮，完成后显示“已发送 N 个文件”或列出失败的文件并提供“重试”。文件名会经过安全化处理，传输校验 SHA-256，中断后可断点续传，每个方向同时只传输一个文件。通过 Wi-Fi 或 USB 传输时，数据会使用第二条套接字，且该套接字只能附加到已经连接的手机。",
  "docs.using.presenterHeading": "演示与激光笔",
  "docs.using.presenterP1":
    "**控制 > 演示**包含下一张和“上一张幻灯片”按钮，打开该页面时音量键也可翻页。激光画板始终显示。激光笔会在电脑（Windows、Mac、Linux）屏幕上绘制带光晕的亮红点；不留任何痕迹，连接断开时电脑会自动清除红点。**设置 > 演示**包含“激光大小”（三档）和“显示拖尾”（持续 250 ms 的渐细拖尾）。",
  "docs.using.historyStatsHeading": "剪贴板历史与状态",
  "docs.using.historyStatsP1":
    "**控制 > 剪贴板**会列出电脑和手机最近的复制记录，每条都标明来源和复制时间。轻点即可重新发送；列表为空时显示“尚未复制任何内容”。在 Windows 上，按 **Win+Alt+V**（或在系统托盘选择“剪贴板历史”）会打开最近复制记录面板，最新的排在最前：单击或按 Enter 粘贴回之前的应用，按 Ctrl+Enter 发送到手机，按 Esc 关闭。仅在内存中保留文字记录，最多 25 条，且仅在“共享剪贴板”开启时记录。",
  "docs.using.historyStatsP2":
    "**控制 > 状态**是一个单一页面，带有用于切换电脑和这部手机的设备下拉菜单。它显示设备信息、处理器、显卡、内存、磁盘、电池以及下载和上传速度。速度旁的“测速”仅在你轻点时运行测速（下行上限 25 MB，上行上限 10 MB），并在下方显示结果。请在电脑的“集成”窗口中开启系统状态。电脑无法提供的读数会显示为短横线，任何页面都不会显示 Wi-Fi 名称。",
  "docs.using.overlaysHeading": "叠加层、空中鼠标与更多",
  "docs.using.overlaysP1":
    "**叠加层**（时钟、状态、网络、正在播放、媒体按钮，以及连接后的 AI 用量）位于触控板后方且不拦截触控：路径为“操控区设置 > 显示 > 叠加层”。在叠加层布局中，长按某个组件并松开即可调整其大小、样式（共 64 种）和显示内容。**空中鼠标**允许你在手指放在触控板上时以任意握姿倾斜手机来移动指针，手指抬起即停止。**悬浮转盘**会在其他应用上方绘制标尺，需要 Android 的“显示在其他应用上层”权限和“保持连接”。**应用配置**会随电脑前台应用切换标尺和手势；默认开启，支持 Windows、Mac 以及 X11 上的 Linux。**自动**配置会按前台应用类型（媒体、时间线或浏览器）切换，且自定义配置优先于自动配置。电脑只发送应用类型，从不发送窗口标题。“控制”本身也提供图标大小、标签和每页控制项数量的设置。手机端还提供**快捷设置磁贴**以及“保持连接”通知上的播放/暂停和音量按钮。**笔记本通知**在两端均开启前保持关闭，且仅支持 Linux。",
  "docs.using.aiHeading": "开发者：AI 界面",
  "docs.using.aiP1":
    "在电脑的**集成…**窗口（系统托盘，或 Mac 菜单栏）中连接 AI 工具前，该功能保持关闭；窗口内提供了 Claude Code、Codex、Gemini CLI 和 OpenCode 的分步说明。连接后，“控制”中会出现对应磁贴。AI 界面会显示用量上限（Claude Code 和 Codex）、今日、7 天和 30 天的消费金额，以及每个已打开的 Claude Code、Codex、Gemini CLI 或 OpenCode 会话的上下文占用情况。审批请求可在任意界面上方的弹窗中回应；如果 30 秒内未回应或发生任何失败，问题会保留在终端中。",
  "docs.using.dataHeading": "Edgepad 的用途",
  "docs.using.dataP1":
    "该页面列出应用请求的每项权限和每个网络目标，并说明各自用途。手机在首次打开时以及**设置 > 关于和更新**中提供入口；仓库的 `docs/DATA-AND-PERMISSIONS.md` 中包含相同内容。5.5.0 新增：仅当两端开关均开启时手机通知才会发送到电脑，仅实时显示且从不存储或记录日志，使用 Android 的“通知使用权”。电脑的硬件地址仅在通过 Wi-Fi 或 USB 连接且电脑开启唤醒选项时发送给手机，并在你“忘记”该电脑时删除。自动锁定只发送一个开/关值。语音输入使用手机自带的识别器，可能会将音频发送给其服务商；Edgepad 没有麦克风权限。蓝牙键盘模式会请求“附近的设备（可见）”权限，你输入的内容只会发送给已配对的设备。商店版本不包含更新器，也没有任何安装权限。 6.0.0 新增：在 Windows 电脑上显示手机屏幕的窗口中的点击和输入，只有在“从电脑控制”开启时才会发送到手机，并且从不记录。**从电脑控制**还需要开启 Android 的无障碍开关，在你开启之前一直关闭。仅当电脑显示手机屏幕时才会点按、滚动和输入。在 Android 10 至 12 上它可以读取窗口内容，但只读取你正在输入的文本框，且无法在密码框中输入；从 Android 13 起不读取窗口内容。",
} satisfies Record<keyof typeof en, string>;

export default using;
