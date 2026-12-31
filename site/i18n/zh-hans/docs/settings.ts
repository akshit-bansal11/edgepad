import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "从这里开始",
  "docs.settings.title": "设置",
  "docs.settings.lede":
    "所有设置都保存在一个 SharedPreferences 文件中。标尺位置和手势映射按枚举名称存储，因此调整操作编号绝不会静默改变边角映射。",
  "docs.settings.intro":
    "手机只有一个带搜索的设置界面，包含全部设置。触控板和控制面板上的齿轮打开它；其他界面上的齿轮打开该界面自己的页面（如果有）。分组为连接、触控板和标尺、屏幕和工具、外观和手感、帮助。叠加层有单独一行，位于外观和手感的第一项。",
  "docs.settings.cardSurfaceTitle": "触控板和标尺",
  "docs.settings.cardSurfaceBody":
    "手势（单指按住不动的作用、三指和四指映射、图形、指针和滚动速度、自然滚动）、标尺（角落和分角、标尺手感、隐藏标尺、悬浮标尺）和应用配置文件。",
  "docs.settings.cardControlsTitle": "屏幕和工具",
  "docs.settings.cardControlsBody":
    "控制（图标大小、标签、每页数量）、键盘、手柄布局编辑器、宏（每页数量、图标和标签、从电脑应用添加）、截取和标注、演示器。",
  "docs.settings.cardSystemTitle": "连接、外观和手感、帮助",
  "docs.settings.cardSystemBody":
    "连接包含你的电脑和共享（剪贴板、通知、摄像头、从电脑控制、帧率）。外观和手感包含叠加层、外观（主题、方向、语言、背景）和无障碍。帮助包含指南、开发者模式以及含更新的关于 Edgepad。",
  "docs.settings.themeP":
    "在 Android 12 及以上版本，主题通过系统的单应用夜间模式应用，由 `UiModeManager.setApplicationNightMode` 设置；Edgepad 还会记住你选的是系统、深色还是浅色。媒体部件的位置按界面宽高的比例保存，竖屏做的布局在横屏下保持形状。",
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
