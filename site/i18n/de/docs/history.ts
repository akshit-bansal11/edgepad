import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referenz",
  "docs.history.title": "Versionsverlauf",
  "docs.history.lede":
    "Alles steht in {changelog}, das Keep a Changelog folgt. Die Versionen folgen Semantic Versioning.",
  "docs.history.noteLabel": "Beide Hälften, dieselbe Version",
  "docs.history.note":
    "Die beiden Apps lehnen sich beim Handshake gegenseitig ab, wenn ihre Protokollversionen verschieden sind, und sagen es auch. 1.0.0 bis 2.3.0 sprechen alle Version 3, also arbeiten zwei beliebige davon zusammen, und nur das passende Paar kennt die neueren Bedienelemente. 3.0.0 bis 3.5.0 sprechen Version 4, 4.0.0 bis 4.2.1 sprechen Version 5 und jede 5.x-Version spricht Version 6; jede lehnt die anderen rundheraus ab, und das ist der Preis für einen neuen Frame-Typ.",
} satisfies Record<keyof typeof en, string>;

export default history;
