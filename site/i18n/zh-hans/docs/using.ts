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
    "从左到右：控制（键盘、游戏手柄、宏、标注、截取）、输入文本、设置和锁定。锁定只作用于手机。",
  "docs.using.surfaceBackWhere": "返回",
  "docs.using.surfaceBackLaptop": "离开操控区，连接保持不断开。",
  "docs.using.twoFingerNoteLabel": "单指和双指操作已固定",
  "docs.using.twoFingerNote":
    "单指：移动，轻点为单击，按住不动再移动为拖动。双指：拖动为滚动，捏合为缩放，轻点为右键单击。自 2.0.0 起，这些操作不再支持自定义分配：它们是手部对触控板已有的肌肉记忆，行为不同的手机会被认为出故障而非经过配置。三指和四指仍可自由分配。",
  "docs.using.gesturesHeading": "默认三指与四指手势",
  "docs.using.gesturesIntro":
    "有意与 Windows 默认值不同。全部可在**设置 > 手势**中修改。",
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
    "十一种标尺争夺四个位置：音量、亮度、媒体进度、缩放、应用切换、刷新率、滚动、水平滚动、虚拟桌面、浏览器标签页和设备标尺。角落也可以留空。在**设置 > 角落**中开启**分角**后，每个角在相接的两条边上各放一把标尺，共八个位置。原有标尺留在侧边，任何位置可放任何标尺，关闭后四把单标尺原样恢复。标尺依据 `STATE` 帧显示电脑的真实数值，拖动时发送绝对值 `SET` 帧。",
  "docs.using.focusHeading": "专注与锁定操控区",
  "docs.using.focusP1":
    "顶部四个按钮中的最后一个是锁定。点一下隐藏标尺和媒体，只留触控板。在双击时间内再点一下，则改为锁定触控板并恢复标尺和媒体，手机放在口袋或手掌下时只响应标尺。之后任意一次点击恢复整个界面。锁定时按钮以实色绘制，因为默默吞掉触摸的界面看起来像崩溃。",
  "docs.using.focusP2":
    "该模式只存在于当前视图中：既不会被保存，也不作为设置提供，因为手机如果重新打开时默默处于锁定状态会让人以为出了故障。",
  "docs.using.shapesHeading": "图形",
  "docs.using.shapesP1":
    "在触控板上按住两指不动直到线条变实（开启触感反馈时还会有一下震动），抬起一指，用另一指画。在**设置 > 图形**中画一个图形并指定要运行的内容。抬手后笔画与你画过的图形比较，匹配的那个运行：电脑操作、宏，或触控板的专注或锁定。什么都不匹配就什么也不做，这才正确：否则随手涂鸦会触发最接近的绑定。",
  "docs.using.shapesP2":
    "拖动期间不会激活图形模式，第二根手指一落下就会立即停止，因此滚动、捏合以及三指和四指滑动都不会受影响。未绘制任何图形的手机行为与此前完全一致。",
  "docs.using.shapesP3":
    "如果新绘制的图形与已有图形过于相似，或者太小无法区分，系统会拒绝保存：请画得更独特或更大一些。删除图形后，绘制该图形将不再触发原本绑定的操作。",
  "docs.using.macrosHeading": "宏按钮",
  "docs.using.macrosP1":
    "最多支持 1000 个宏，可在电脑的系统托盘或菜单栏菜单中命名（Linux 上通过文本文件）。5.5 或更高版本的手机会按页加载。较旧的手机只能获取前 15 个，因为这是单帧能够容纳的上限：15 个 16 字节的名称加上 14 个分隔符共占 254 字节，而 `TEXT` 帧最多携带 255 字节。在手机已连接期间，于 Windows 或 Mac 编辑器中保存的宏会立即显现。在电脑发送列表之前，界面会保持为空：请在电脑的系统托盘（Mac 上为菜单栏）中打开 Edgepad 的“宏…”菜单添加宏，列表发送后就会立即显示。",
  "docs.using.macrosP2":
    "一屏最多显示 15 个宏，由**设置 > 宏**中的**每屏显示的宏**设定（默认 15）。电脑的其余宏（最多 1000 个）在后续页面，左右滑动即可到达；每页网格相同，下方圆点表示当前页。搜索框可按名称查找。宏在控制中。连接低于 5.5 的电脑时，手机显示前 15 个。",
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
    "界面上的**控制**打开标题为“控制”的窗口，旁边是编辑铅笔。顶行是控制、输入、锁定和设置。磁贴填满窗口：键盘、游戏手柄、宏、标注、截取、剪贴板、演示器、发送、投屏、摄像头、用作显示器和统计，以及开启开发者模式并连接工具后的开发者。电脑只显示它能做的功能：不支持标注就没有标注磁贴，不能截取就没有截取磁贴。磁贴下方一排芯片：隐藏标尺、隐藏媒体、空闲时黑屏、空中鼠标和悬浮标尺。电源磁贴包含锁定、睡眠、休眠、重启和关机。编辑芯片显示所有磁贴；点按可隐藏或显示，长按拖动可移动。从键盘、手柄和截取返回会回到控制。",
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
  "docs.using.screensP1":
    "**投屏**在手机上显示电脑屏幕。**摄像头**显示 Windows 电脑的摄像头，可拍照和录制；照片和录像（无声音）保存在手机的 Pictures/Edgepad 和 Movies/Edgepad。**用作显示器**通过 Wi-Fi 或 USB 把手机变成 Windows 电脑的第二块屏幕。“扩展”和“仅手机”仅限 Windows，并且需要 Edgepad 的显示驱动，目前并非每台电脑都有：它未经签名，因此任何发行版都不包含它。“复制”无需驱动即可使用。",
  "docs.using.screensP2":
    "在 Windows 电脑上，托盘菜单中的 **Show phone screen** 和 **Show phone camera** 会在窗口中打开手机。手机屏幕上方的工具栏有返回、主屏幕、最近任务、通知、手机音量和亮度、截图、全屏，以及在手机提供声音时的扬声器按钮；摄像头则有拍照、录制和全屏。从返回到亮度需要在手机上开启**从电脑控制**，亮度还需要 Android 的“修改系统设置”权限，手机会通过通知请求。F11 进入或退出全屏，全屏时鼠标移到顶部边缘工具栏会重新出现。未开启从电脑控制时，Escape 也会退出全屏；开启后 Escape 是手机上的返回。截图和照片保存在电脑的 Pictures\\Edgepad，录像（无声音）保存在 Videos\\Edgepad。",

  "docs.using.sendFileHeading": "发送文件",
  "docs.using.sendFileP1":
    "文件可双向传输，Wi-Fi 和 USB 不限大小，蓝牙最大 2 GB。文件夹连同子文件夹一起传。手机上选择**控制 > 发送**或使用 Android 分享。电脑上使用托盘或菜单栏菜单中的**发送**；Windows 还有资源管理器的“发送到”，Mac 有“打开方式”和拖到图标上，Linux 有 `edgepad --send` 和“发送到手机”项。多个文件依次传输。卡片显示文件名、进度和速度，之后显示结果，失败的可“重试”。文件名会做安全处理，校验 SHA-256，中断后续传，每个方向一次传一个文件。经 Wi-Fi 或 USB 时，数据走第二个套接字，它只能接到已连接的手机。",
  "docs.using.presenterHeading": "演示与激光笔",
  "docs.using.presenterP1":
    "**控制 > 演示器**有下一张和上一张幻灯片，屏幕打开时音量键也能翻页。激光板始终显示。激光笔在电脑上（Windows、Mac、Linux）画出带光晕的鲜红圆点；不留任何痕迹，连接断开时电脑会清除圆点。**设置 > 演示器**中有激光大小（五档）和“显示轨迹”，即 250 毫秒内逐渐变细的尾迹。",
  "docs.using.historyStatsHeading": "剪贴板历史与状态",
  "docs.using.historyStatsP1":
    "**控制 > 剪贴板**会列出电脑和手机最近的复制记录，每条都标明来源和复制时间。轻点即可重新发送；列表为空时显示“尚未复制任何内容”。在 Windows 上，按 **Win+Alt+V**（或在系统托盘选择“剪贴板历史”）会打开最近复制记录面板，最新的排在最前：单击或按 Enter 粘贴回之前的应用，按 Ctrl+Enter 发送到手机，按 Esc 关闭。仅在内存中保留文字记录，最多 25 条，且仅在“共享剪贴板”开启时记录。",
  "docs.using.historyStatsP2":
    "**控制 > 状态**是一个单一页面，带有用于切换电脑和这部手机的设备下拉菜单。它显示设备信息、处理器、显卡、内存、磁盘、电池以及下载和上传速度。速度旁的“测速”仅在你轻点时运行测速（下行上限 25 MB，上行上限 10 MB），并在下方显示结果。请在电脑的“集成”窗口中开启系统状态。电脑无法提供的读数会显示为短横线，任何页面都不会显示 Wi-Fi 名称。",
  "docs.using.overlaysHeading": "叠加层、空中鼠标与更多",
  "docs.using.overlaysP1":
    "**叠加层**（时钟、统计、网络、正在播放、媒体按钮，以及连接后的 AI 用量）位于触控板后面，绝不拦截触摸：**设置 > 外观和手感 > 叠加层**。在叠加层布局中双击某一项，可设置尺寸、样式（共 64 种）和显示部分。**空中鼠标**在手指停在触控板上时随手机倾斜移动指针，任何握法都可以，抬指即停。**悬浮标尺**把标尺画在其他应用之上，需要 Android 的悬浮窗权限和“保持连接”。**应用配置文件**随电脑前台应用切换标尺和手势；自动配置文件默认开启，支持 Windows、Mac 和 X11 下的 Linux。**自动**配置文件按应用类型（媒体、时间线或浏览器）切换，你自己的配置文件优先。电脑只发送类型，从不发送窗口标题。控制有自己的图标大小、标签和每页数量设置。**快捷设置磁贴**以及连接通知中的播放/暂停和音量按钮在手机上。**电脑通知**在两端都开启前保持关闭，来自 Windows 和 Linux 电脑。",
  "docs.using.aiHeading": "面向开发者：开发者界面",
  "docs.using.aiP1":
    "在开启开发者模式并在电脑的 Edgepad 中连接 AI 工具之前它是关闭的；那里有 Claude Code、Codex、Gemini CLI 和 OpenCode 的编号步骤。之后控制中出现开发者磁贴。界面列出使用限额（Claude Code 和 Codex）、今天、7 天和 30 天的花费，以及每个打开会话的上下文用量。审批请求可在任意界面上弹出的面板中回答；30 秒内无回应或发生任何故障时，问题仍留在终端。",
  "docs.using.dataHeading": "Edgepad 的用途",
  "docs.using.dataP1":
    "该页面列出应用请求的每项权限和每个网络目标，并说明各自用途。手机在首次打开时以及**设置 > 关于和更新**中提供入口；仓库的 `docs/DATA-AND-PERMISSIONS.md` 中包含相同内容。5.5.0 新增：仅当两端开关均开启时手机通知才会发送到电脑，仅实时显示且从不存储或记录日志，使用 Android 的“通知使用权”。电脑的硬件地址仅在通过 Wi-Fi 或 USB 连接且电脑开启唤醒选项时发送给手机，并在你“忘记”该电脑时删除。自动锁定只发送一个开/关值。语音输入使用手机自带的识别器，可能会将音频发送给其服务商；Edgepad 没有麦克风权限。蓝牙键盘模式会请求“附近的设备（可见）”权限，你输入的内容只会发送给已配对的设备。商店版本不包含更新器，也没有任何安装权限。 6.0.0 新增：在 Windows 电脑上显示手机屏幕的窗口中的点击和输入，只有在“从电脑控制”开启时才会发送到手机，并且从不记录。**从电脑控制**还需要开启 Android 的无障碍开关，在你开启之前一直关闭。仅当电脑显示手机屏幕时才会点按、滚动和输入。在 Android 10 至 12 上它可以读取窗口内容，但只读取你正在输入的文本框，且无法在密码框中输入；从 Android 13 起不读取窗口内容。",
} satisfies Record<keyof typeof en, string>;

export default using;
