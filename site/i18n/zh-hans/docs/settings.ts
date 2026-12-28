import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "从这里开始",
  "docs.settings.title": "设置",
  "docs.settings.lede":
    "所有设置都保存在一个 SharedPreferences 文件中。标尺位置和手势映射按枚举名称存储，因此调整操作编号绝不会静默改变边角映射。",
  "docs.settings.intro":
    "每个界面都有各自的齿轮图标，对应功能的设置仅位于该处。自 4.0.0 起，旧的单一设置中心已按此方式拆分。手机的“设置”界面依次分为以下部分：操控区、键盘、手柄、宏、演示、截取与标注、剪贴板与文件、开发者、设备与连接、应用外观、语言、帮助，以及关于和更新。“截取与标注”还包含画笔颜色、粗细和不透明度设置。",
  "docs.settings.cardSurfaceTitle": "操控区设置",
  "docs.settings.cardSurfaceBody":
    "从操控区的齿轮图标进入：触控板（指针与滚动速度、自然滚动、三指和四指映射以及默认关闭的屏幕提示）、图形（绘制、绑定、删除）、单指按住、标尺（边角与拆分边角、应用配置、标尺手感（滑动灵敏度、全局或按类型设置、标尺长度与高度、触感反馈、吸附到整数以及实时预览）、隐藏标尺和悬浮转盘）和显示（叠加层，以及背景：控件颜色、操控区后方的纯色/渐变/图片，以及上方的网格/圆点/棋盘格）。",
  "docs.settings.cardControlsTitle": "键盘、手柄与宏",
  "docs.settings.cardControlsBody":
    "每个界面都有自己的齿轮图标，并集中管理对应控制项的全部设置：键盘文字大小、手柄画布与布局库、每页显示的宏数量、宏按钮仅显示图标还是同时显示图标与标签，以及从电脑应用添加宏。",
  "docs.settings.cardSystemTitle": "系统设置",
  "docs.settings.cardSystemBody":
    "从“设备”界面的齿轮图标或操控区设置的最后一行进入，仅包含全局选项：电脑、主题、竖屏或横屏、保持连接、语言（Android 13 及更高版本支持 15 种语言）、指南和更新。指南会在首次运行时打开，也可以从这里重新打开。",
  "docs.settings.themeP":
    "主题使用系统自带的应用级夜间模式，通过 `UiModeManager.setApplicationNightMode` 设置，因此 Edgepad 不自行保存主题偏好。媒体组件位置按操控区宽高的比例存储，因此竖屏制作的布局在横屏中仍能保持比例。",
  "docs.settings.orientationP":
    "屏幕方向是一个开关（竖屏或横屏），并非自由旋转。自 4.0.0 起，它适用于除键盘、手柄和手柄编辑器外的所有界面（这三者无论该设置如何都保持横屏）。在 3.0.0 到 4.0.0 之间，它仅作用于操控区以及与之对应的两个画布（媒体布局编辑器和图形画布），其他界面都跟随手机方向。",
  "docs.settings.devicesHeading": "设备与连接",
  "docs.settings.devicesP1":
    "已记住的电脑会在 Edgepad 打开时自动连接。断开连接后将不再自动连接，直到你再次轻点该电脑；没有已记住的电脑时，轻点某台电脑即可连接。你可以同时连接多台电脑。“当前”电脑即为控制项所操控的电脑；轻点**设为当前**即可切换。请先连接到一台电脑再打开控制界面。",
  "docs.settings.devicesP2":
    "**自动重新连接**会在 Edgepad 打开时连接已记住的电脑，并在连接中断时尝试重连。**在后台保持连接**会在 Edgepad 最小化时保持电脑连接，并通过通知提供断开入口；离开应用时电脑保持连接，你可以从该通知断开连接。此项默认开启。关闭后，离开应用不久便会断开连接，文件传输也可能会失败。",
  "docs.settings.devicesP3":
    "当电脑停止响应时，手机会提示超出范围，所有控制都会暂停，按键操作不会排队。界面会显示当前重试次数。放弃重试后，请检查电脑是否处于唤醒状态且 Edgepad 正在运行，或前往“设备”查看。",
  "docs.settings.devicesP4":
    "手机上显示 Wi-Fi 或 USB 配对码时，请在对应电脑的 Edgepad 中输入；电脑上会自动打开一个窗口，若未打开请点开电脑上的 Edgepad 菜单。如果电脑提示配对码错误，请轻点**它们不匹配**：可能有其他设备正在冒充它响应。",
  "docs.settings.devicesP5":
    "从“设置”中更新手机应用会下载更新并重启 Edgepad，这会断开已连接的电脑；Android 可能会要求你确认。对于重大版本，请将电脑上的 Edgepad 也更新至同一版本。如果 Android 阻止更新，请在 Android 设置中允许 Edgepad 安装更新，然后重试。",
  "docs.settings.filesHeading": "电脑端文件位置",
  "docs.settings.filesTitle": "电脑端文件",
  "docs.settings.filesCaption": "日志也可在系统托盘菜单中的“打开日志”找到。",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   受信任的手机的蓝牙地址，每行一个
%LOCALAPPDATA%\\Edgepad\\edgepad.log         连接、拒绝、丢弃的帧，
                                           以及 Windows 拒绝的输入批次
~/Library/Application Support/Edgepad/trusted-phone.txt   同上（Mac）
~/Library/Logs/Edgepad/edgepad.log                        日志（Mac）
~/.config/edgepad/trusted-phone.txt                       同上（Linux）
~/.local/share/edgepad/edgepad.log                        日志（Linux）`,
} satisfies Record<keyof typeof en, string>;

export default settings;
