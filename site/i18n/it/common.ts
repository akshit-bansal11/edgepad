import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: il tuo portatile, anche da lontano",
  "meta.description":
    "Edgepad trasforma un telefono Android in un touchpad, un telecomando multimediale e un pannello di controllo per un portatile Windows, Mac o Linux tramite un collegamento Bluetooth diretto senza nulla in mezzo, con Wi-Fi e USB facoltativi. Nessun account, nessun server, nessuna telemetria. Licenza MIT.",
  "meta.ogDescription":
    "Il telefono come area di controllo per un portatile Windows, Mac o Linux, via Bluetooth per impostazione predefinita, con Wi-Fi e USB facoltativi. Nessun account, nessun server.",
  "meta.imageAlt":
    "Edgepad: il tuo telefono come touchpad, telecomando multimediale e pannello di controllo per un portatile Windows, Mac o Linux. Nessun account, nessun server, nessun cloud.",

  "header.skip": "Vai al contenuto",
  "header.docsBadge": "Docs",
  "header.sections": "Sezioni",
  "header.features": "Cosa fa",
  "header.how": "Come funziona",
  "header.get": "Scarica",
  "header.home": "Home",
  "header.docs": "Documentazione",
  "header.download": "Download",
  "header.menu": "Menu",
  "header.contents": "Indice",
  "header.thisPage": "In questa pagina",
  "header.elsewhere": "Altrove",
  "header.documentation": "Documentazione",

  "theme.system": "Sistema",
  "theme.light": "Chiaro",
  "theme.dark": "Scuro",
  "theme.title": "Tema colore: {current}",
  "theme.label": "Tema colore: {current}. Passa a {next}.",

  "language.label": "Lingua",
  "link.newTab": "(si apre in una nuova scheda)",

  "footer.tagline": "Licenza MIT. Questo sito è generato dal repository che documenta.",
  "footer.documentation": "Documentazione",
  "footer.changelog": "Changelog",
  "footer.protocol": "Protocollo",
  "footer.top": "Torna su",
  "footer.featured": "In evidenza su",
  "footer.signing": "Politica di firma del codice",
} satisfies Record<keyof typeof en, string>;

export default common;
