import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Edgepad 文档",
  "docs.shell.metaDescription":
    "Edgepad 用户指南：在 Windows、Mac 或 Linux 上安装、配对手机、使用操控区、设置、故障排除与已知限制。",
  "docs.shell.breadcrumb": "面包屑导航",
  "docs.shell.crumbHome": "首页",
  "docs.shell.crumbDocs": "文档",
  "docs.shell.eyebrow": "文档",
  "docs.shell.title": "Edgepad 的全部功能与用法。",
  "docs.shell.intro":
    "了解如何安装、配对、使用操控区及排查故障。如果你想查看通信协议、架构或质量门禁，请参阅[开发者文档](developers)。",
  "docs.shell.onThisPage": "本页内容",
  "docs.shell.groupStart": "从这里开始",
  "docs.shell.groupReference": "参考",
  "docs.shell.navOverview": "Edgepad 是什么",
  "docs.shell.navInstall": "下载与安装",
  "docs.shell.navUsing": "使用指南",
  "docs.shell.navSettings": "设置",
  "docs.shell.navTroubleshooting": "故障排除",
  "docs.shell.navDecisions": "设计决策",
  "docs.shell.navLimits": "已知限制",
  "docs.shell.navHistory": "版本历史",
  "docs.shell.navCredits": "许可与致谢",
  "docs.shell.note": "注意",
  "docs.shell.tableScroll": "表格，可横向滚动",
  "docs.shell.codeScroll": "{title}，可横向滚动",
  "docs.shell.copy": "复制{label}",
  "docs.shell.copied": "已复制",
  "docs.shell.copyFailed": "复制失败，请手动选中文本。",
  "docs.shell.search": "搜索",
  "docs.shell.searchTitle": "搜索文档",
  "docs.shell.searchPlaceholder": "蓝牙配对、手柄、质量门禁…",
  "docs.shell.searchIdle": "输入关键词搜索文档",
  "docs.shell.searchLoading": "加载中",
  "docs.shell.searchUnavailable": "搜索不可用",
  "docs.shell.searchNone": "未找到“{query}”的相关结果",
  "docs.shell.searchCount": "结果数：{count}",
  "docs.shell.searchClose": "关闭",
} satisfies Record<keyof typeof en, string>;

export default shell;
