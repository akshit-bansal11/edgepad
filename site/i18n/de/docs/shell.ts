import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Edgepad-Dokumentation",
  "docs.shell.metaDescription":
    "Das Edgepad-Benutzerhandbuch: Installation unter Windows, Mac oder Linux, das Handy koppeln, die Steuerfläche nutzen, Einstellungen, Fehlerbehebung und bekannte Grenzen.",
  "docs.shell.breadcrumb": "Navigationspfad",
  "docs.shell.crumbHome": "Start",
  "docs.shell.crumbDocs": "Doku",
  "docs.shell.eyebrow": "Dokumentation",
  "docs.shell.title": "Alles, was Edgepad tut, und wie.",
  "docs.shell.intro":
    "Installieren, koppeln, die Steuerfläche nutzen und beheben, was schiefgeht. Du suchst das Übertragungsprotokoll, die Architektur oder das Quality Gate? Das ist die [Entwicklerdokumentation](developers).",
  "docs.shell.onThisPage": "Auf dieser Seite",
  "docs.shell.groupStart": "Hier starten",
  "docs.shell.groupReference": "Referenz",
  "docs.shell.navOverview": "Was Edgepad ist",
  "docs.shell.navInstall": "Herunterladen und installieren",
  "docs.shell.navUsing": "Benutzung",
  "docs.shell.navSettings": "Einstellungen",
  "docs.shell.navTroubleshooting": "Fehlerbehebung",
  "docs.shell.navDecisions": "Designentscheidungen",
  "docs.shell.navLimits": "Bekannte Grenzen",
  "docs.shell.navHistory": "Versionsverlauf",
  "docs.shell.navCredits": "Lizenz und Danksagungen",
  "docs.shell.note": "Hinweis",
  "docs.shell.tableScroll": "Tabelle, seitlich scrollbar",
  "docs.shell.codeScroll": "{title}, seitlich scrollbar",
  "docs.shell.copy": "{label} kopieren",
  "docs.shell.copied": "Kopiert",
  "docs.shell.copyFailed": "Kopieren fehlgeschlagen. Markiere den Text stattdessen.",
  "docs.shell.search": "Suche",
  "docs.shell.searchTitle": "Dokumentation durchsuchen",
  "docs.shell.searchPlaceholder": "Bluetooth-Kopplung, Gamepad, Quality Gate…",
  "docs.shell.searchIdle": "Tippe, um die Dokumentation zu durchsuchen",
  "docs.shell.searchLoading": "Wird geladen",
  "docs.shell.searchUnavailable": "Die Suche ist nicht verfügbar",
  "docs.shell.searchNone": "Keine Ergebnisse für „{query}“",
  "docs.shell.searchCount": "Ergebnisse: {count}",
  "docs.shell.searchClose": "Schließen",
} satisfies Record<keyof typeof en, string>;

export default shell;
