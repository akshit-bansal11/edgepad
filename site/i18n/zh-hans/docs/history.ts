import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "参考",
  "docs.history.title": "版本历史",
  "docs.history.lede":
    "完整记录见 {changelog}，遵循 Keep a Changelog 格式。版本号遵循 Semantic Versioning。",
  "docs.history.noteLabel": "两端请安装同一版本",
  "docs.history.note":
    "当两端应用的协议版本不同时，它们会在握手阶段拒绝彼此并给出提示。1.0.0 至 2.3.0 都使用协议版本 3，因此任意两版本均可互通，只有匹配的版本对才支持较新的控制项。3.0.0 至 3.5.0 使用版本 4，4.0.0 至 4.2.1 使用版本 5，所有 5.x 版本都使用版本 6；不同协议版本之间会直接拒绝连接，这是新增帧类型的代价。",
} satisfies Record<keyof typeof en, string>;

export default history;
