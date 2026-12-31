import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Riferimento",
  "docs.history.title": "Cronologia delle versioni",
  "docs.history.lede":
    "Il registro completo è {changelog}, che segue Keep a Changelog. Le versioni seguono il Semantic Versioning.",
  "docs.history.noteLabel": "Entrambe le metà, stessa versione",
  "docs.history.note":
    "Le due app si rifiutano all’handshake quando le versioni di protocollo differiscono, e lo dicono. Da 1.0.0 a 2.3.0 parlano tutte la versione 3, quindi due qualsiasi interoperano e solo la coppia uguale conosce i controlli nuovi. Da 3.0.0 a 3.5.0 parlano la 4, da 4.0.0 a 4.2.1 la 5, ogni 5.x la 6 e 6.0.0 la 7; ciascuna rifiuta del tutto le altre, ed è il costo di un nuovo tipo di frame.",
} satisfies Record<keyof typeof en, string>;

export default history;
