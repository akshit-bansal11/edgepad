import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "参考",
  "docs.history.title": "版本历史",
  "docs.history.lede":
    "完整记录见 {changelog}，遵循 Keep a Changelog 格式。版本号遵循 Semantic Versioning。",
  "docs.history.noteLabel": "两端请安装同一版本",
  "docs.history.note":
    "协议版本不同时，两端应用会在握手时互相拒绝并说明原因。1.0.0 到 2.3.0 都使用版本 3，任意两个可互通，只有匹配的一对了解较新的控件。3.0.0 到 3.5.0 使用版本 4，4.0.0 到 4.2.1 使用版本 5，所有 5.x 使用版本 6，6.0.0 使用版本 7；彼此直接拒绝，这是新增帧类型的代价。",
} satisfies Record<keyof typeof en, string>;

export default history;
