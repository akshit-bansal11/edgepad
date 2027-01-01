import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: je laptop, vanaf de andere kant van de kamer",
  "meta.description":
    "Edgepad maakt van een Android-telefoon een touchpad, een media-afstandsbediening en een bedieningspaneel voor een Windows-, Mac- of Linux-laptop, via een rechtstreekse Bluetooth-verbinding zonder iets ertussen, met Wi-Fi en USB als optie. Geen account, geen server, geen telemetrie. MIT.",
  "meta.ogDescription":
    "Je telefoon als bedieningsvlak voor een Windows-, Mac- of Linux-laptop, standaard via Bluetooth, met Wi-Fi en USB als optie. Geen account, geen server.",
  "meta.imageAlt":
    "Edgepad: je telefoon als touchpad, media-afstandsbediening en bedieningspaneel voor een Windows-, Mac- of Linux-laptop. Geen account, geen server, geen cloud.",

  "header.skip": "Doorgaan naar inhoud",
  "header.docsBadge": "Docs",
  "header.sections": "Secties",
  "header.features": "Wat het doet",
  "header.how": "Hoe het werkt",
  "header.get": "Downloaden",
  "header.home": "Start",
  "header.docs": "Documentatie",
  "header.download": "Download",
  "header.menu": "Menu",
  "header.contents": "Inhoud",
  "header.thisPage": "Op deze pagina",
  "header.elsewhere": "Elders",
  "header.documentation": "Documentatie",

  "theme.system": "Systeem",
  "theme.light": "Licht",
  "theme.dark": "Donker",
  "theme.title": "Kleurthema: {current}",
  "theme.label": "Kleurthema: {current}. Overschakelen naar {next}.",

  "language.label": "Taal",
  "link.newTab": "(opent in een nieuw tabblad)",

  "footer.tagline":
    "MIT-licentie. Deze site wordt gegenereerd vanuit de repository die hij documenteert.",
  "footer.documentation": "Documentatie",
  "footer.changelog": "Wijzigingslog",
  "footer.protocol": "Protocol",
  "footer.top": "Terug naar boven",
  "footer.featured": "Uitgelicht op",
  "footer.signing": "Beleid voor codeondertekening",
} satisfies Record<keyof typeof en, string>;

export default common;
