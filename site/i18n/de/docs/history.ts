import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referenz",
  "docs.history.title": "Versionsverlauf",
  "docs.history.lede":
    "Alles steht in {changelog}, das Keep a Changelog folgt. Die Versionen folgen Semantic Versioning.",
  "docs.history.noteLabel": "Beide Hälften, dieselbe Version",
  "docs.history.note":
    "Die beiden Apps lehnen einander beim Handshake ab, wenn ihre Protokollversionen abweichen, und sagen das. 1.0.0 bis 2.3.0 sprechen alle Version 3, sodass je zwei davon zusammenarbeiten und nur das passende Paar die neueren Steuerungen kennt. 3.0.0 bis 3.5.0 sprechen Version 4, 4.0.0 bis 4.2.1 Version 5, jedes 5.x-Release Version 6 und 6.0.0 Version 7; jede lehnt die anderen rundweg ab, das ist der Preis eines neuen Frame-Typs.",
} satisfies Record<keyof typeof en, string>;

export default history;
