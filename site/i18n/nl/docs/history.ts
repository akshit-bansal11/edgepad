import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referentie",
  "docs.history.title": "Versiegeschiedenis",
  "docs.history.lede":
    "Het volledige overzicht staat in {changelog}, dat Keep a Changelog volgt. De versies volgen Semantic Versioning.",
  "docs.history.noteLabel": "Beide helften, dezelfde release",
  "docs.history.note":
    "De twee apps weigeren elkaar bij de handshake wanneer hun protocolversies verschillen, en zeggen dat ook. 1.0.0 tot en met 2.3.0 spreken allemaal versie 3, dus elk tweetal ervan werkt samen, en alleen het passende paar kent de nieuwere bediening. 3.0.0 tot en met 3.5.0 spreken versie 4, 4.0.0 tot en met 4.2.1 spreken versie 5 en elke 5.x-versie spreekt versie 6; elk weigert de andere ronduit, en dat is wat een nieuw type frame kost.",
} satisfies Record<keyof typeof en, string>;

export default history;
