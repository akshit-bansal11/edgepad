import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referentie",
  "docs.history.title": "Versiegeschiedenis",
  "docs.history.lede":
    "Het volledige overzicht staat in {changelog}, dat Keep a Changelog volgt. De versies volgen Semantic Versioning.",
  "docs.history.noteLabel": "Beide helften, dezelfde release",
  "docs.history.note":
    "De twee apps weigeren elkaar bij de handshake als hun protocolversies verschillen, en zeggen dat. 1.0.0 tot en met 2.3.0 spreken allemaal versie 3, dus elke twee werken samen en alleen het gelijke paar kent de nieuwere bediening. 3.0.0 tot en met 3.5.0 spreken versie 4, 4.0.0 tot en met 4.2.1 versie 5, elke 5.x versie 6 en 6.0.0 versie 7; elke weigert de andere zonder meer, dat kost een nieuw frametype.",
} satisfies Record<keyof typeof en, string>;

export default history;
