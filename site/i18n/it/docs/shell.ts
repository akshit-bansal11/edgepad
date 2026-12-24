import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Documentazione di Edgepad",
  "docs.shell.metaDescription":
    "La guida utente di Edgepad: installazione su Windows, Mac o Linux, associazione del telefono, uso dell’area di controllo, impostazioni, risoluzione dei problemi e limiti noti.",
  "docs.shell.breadcrumb": "Percorso di navigazione",
  "docs.shell.crumbHome": "Home",
  "docs.shell.crumbDocs": "Documentazione",
  "docs.shell.eyebrow": "Documentazione",
  "docs.shell.title": "Tutto ciò che Edgepad fa, e come.",
  "docs.shell.intro":
    "Installa, associa, usa l’area di controllo e risolvi ciò che non funziona. Cerchi il protocollo di comunicazione, l’architettura o il quality gate? È la [documentazione per sviluppatori](developers).",
  "docs.shell.onThisPage": "In questa pagina",
  "docs.shell.groupStart": "Inizia da qui",
  "docs.shell.groupReference": "Riferimento",
  "docs.shell.navOverview": "Che cos’è Edgepad",
  "docs.shell.navInstall": "Download e installazione",
  "docs.shell.navUsing": "Come si usa",
  "docs.shell.navSettings": "Impostazioni",
  "docs.shell.navTroubleshooting": "Risoluzione dei problemi",
  "docs.shell.navDecisions": "Decisioni di progetto",
  "docs.shell.navLimits": "Limiti noti",
  "docs.shell.navHistory": "Cronologia delle versioni",
  "docs.shell.navCredits": "Licenza e crediti",
  "docs.shell.note": "Nota",
  "docs.shell.tableScroll": "Tabella, scorre lateralmente",
  "docs.shell.codeScroll": "{title}, scorre lateralmente",
  "docs.shell.copy": "Copia {label}",
  "docs.shell.copied": "Copiato",
  "docs.shell.copyFailed": "Copia non riuscita. Seleziona il testo invece.",
  "docs.shell.search": "Cerca",
  "docs.shell.searchTitle": "Cerca nella documentazione",
  "docs.shell.searchPlaceholder": "Associazione Bluetooth, gamepad, quality gate…",
  "docs.shell.searchIdle": "Digita per cercare nella documentazione",
  "docs.shell.searchLoading": "Caricamento",
  "docs.shell.searchUnavailable": "La ricerca non è disponibile",
  "docs.shell.searchNone": "Nessun risultato per «{query}»",
  "docs.shell.searchCount": "Risultati: {count}",
  "docs.shell.searchClose": "Chiudi",
} satisfies Record<keyof typeof en, string>;

export default shell;
