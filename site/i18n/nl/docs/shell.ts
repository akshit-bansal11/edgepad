import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Documentatie van Edgepad",
  "docs.shell.metaDescription":
    "De gebruikershandleiding van Edgepad: installeren op Windows, Mac of Linux, je telefoon koppelen, het bedieningsvlak gebruiken, instellingen, probleemoplossing en bekende beperkingen.",
  "docs.shell.breadcrumb": "Kruimelpad",
  "docs.shell.crumbHome": "Home",
  "docs.shell.crumbDocs": "Documentatie",
  "docs.shell.eyebrow": "Documentatie",
  "docs.shell.title": "Alles wat Edgepad doet, en hoe.",
  "docs.shell.intro":
    "Installeren, koppelen, het bedieningsvlak gebruiken en oplossen wat misgaat. Zoek je het draadprotocol, de architectuur of de kwaliteitspoort? Dat staat in de [documentatie voor ontwikkelaars](developers).",
  "docs.shell.onThisPage": "Op deze pagina",
  "docs.shell.groupStart": "Begin hier",
  "docs.shell.groupReference": "Referentie",
  "docs.shell.navOverview": "Wat Edgepad is",
  "docs.shell.navInstall": "Downloaden en installeren",
  "docs.shell.navUsing": "In gebruik",
  "docs.shell.navSettings": "Instellingen",
  "docs.shell.navTroubleshooting": "Probleemoplossing",
  "docs.shell.navDecisions": "Ontwerpbeslissingen",
  "docs.shell.navLimits": "Bekende beperkingen",
  "docs.shell.navHistory": "Versiegeschiedenis",
  "docs.shell.navCredits": "Licentie en verantwoording",
  "docs.shell.note": "Opmerking",
  "docs.shell.tableScroll": "Tabel, scrolt zijwaarts",
  "docs.shell.codeScroll": "{title}, scrolt zijwaarts",
  "docs.shell.copy": "{label} kopiëren",
  "docs.shell.copied": "Gekopieerd",
  "docs.shell.copyFailed": "Kopiëren mislukt. Selecteer de tekst in plaats daarvan.",
  "docs.shell.search": "Zoeken",
  "docs.shell.searchTitle": "De documentatie doorzoeken",
  "docs.shell.searchPlaceholder": "Bluetooth-koppeling, gamepad, kwaliteitspoort…",
  "docs.shell.searchIdle": "Typ om de documentatie te doorzoeken",
  "docs.shell.searchLoading": "Laden",
  "docs.shell.searchUnavailable": "Zoeken is niet beschikbaar",
  "docs.shell.searchNone": "Geen resultaten voor “{query}”",
  "docs.shell.searchCount": "Resultaten: {count}",
  "docs.shell.searchClose": "Sluiten",
} satisfies Record<keyof typeof en, string>;

export default shell;
