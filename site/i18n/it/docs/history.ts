import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Riferimento",
  "docs.history.title": "Cronologia delle versioni",
  "docs.history.lede":
    "Il registro completo è {changelog}, che segue Keep a Changelog. Le versioni seguono il Semantic Versioning.",
  "docs.history.noteLabel": "Entrambe le metà, stessa versione",
  "docs.history.note":
    "Le due app si rifiutano a vicenda durante lo scambio iniziale quando le loro versioni del protocollo sono diverse, e lo dicono. Dalla 1.0.0 alla 2.3.0 parlano tutte la versione 3, quindi due qualsiasi di esse interoperano, e solo la coppia che combacia conosce i controlli più recenti. Dalla 3.0.0 alla 3.5.0 parlano la versione 4, dalla 4.0.0 alla 4.2.1 parlano la versione 5 e ogni versione 5.x parla la versione 6; ognuna rifiuta le altre senza mezzi termini, ed è il prezzo di un nuovo tipo di frame.",
} satisfies Record<keyof typeof en, string>;

export default history;
