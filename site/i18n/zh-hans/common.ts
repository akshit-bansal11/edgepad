import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad：隔着房间，也能控制你的电脑",
  "meta.description":
    "Edgepad 通过蓝牙直连（也可按需选用 Wi-Fi 或 USB），把 Android 手机变成 Windows、Mac 或 Linux 电脑的触控板、媒体遥控器和控制面板，中间没有任何中转。无需账号、无需服务器、无遥测。采用 MIT 许可证。",
  "meta.ogDescription":
    "把手机当作 Windows、Mac 或 Linux 电脑的操控面板，默认通过蓝牙连接，也可按需选用 Wi-Fi 和 USB。无需账号、无需服务器。",
  "meta.imageAlt":
    "Edgepad：把手机变成 Windows、Mac 或 Linux 电脑的触控板、媒体遥控器和控制面板。无需账号、无需服务器、无需云端。",

  "header.skip": "跳至正文",
  "header.docsBadge": "文档",
  "header.sections": "章节",
  "header.features": "功能",
  "header.how": "工作原理",
  "header.get": "下载安装",
  "header.home": "首页",
  "header.docs": "文档",
  "header.download": "下载",
  "header.menu": "菜单",
  "header.contents": "目录",
  "header.thisPage": "本页",
  "header.elsewhere": "更多链接",
  "header.documentation": "文档",

  "theme.system": "跟随系统",
  "theme.light": "浅色",
  "theme.dark": "深色",
  "theme.title": "颜色主题：{current}",
  "theme.label": "颜色主题：{current}。切换为{next}。",

  "language.label": "语言",
  "link.newTab": "（在新标签页中打开）",

  "footer.tagline": "采用 MIT 许可证。本网站根据其所记录的代码仓库自动生成。",
  "footer.documentation": "文档",
  "footer.changelog": "更新日志",
  "footer.protocol": "协议",
  "footer.top": "返回顶部",
  "footer.featured": "收录于",
  "footer.signing": "代码签名政策",
} satisfies Record<keyof typeof en, string>;

export default common;
