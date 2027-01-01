import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: dein Laptop, quer durch den Raum",
  "meta.description":
    "Edgepad macht aus einem Android-Handy ein Touchpad, eine Medienfernbedienung und ein Steuerfeld für einen Windows-, Mac- oder Linux-Laptop – über eine direkte Bluetooth-Verbindung ohne etwas dazwischen, auf Wunsch auch über WLAN und USB. Ohne Konto, ohne Server, ohne Telemetrie. MIT.",
  "meta.ogDescription":
    "Handy als Steuerfläche für einen Windows-, Mac- oder Linux-Laptop – standardmäßig über Bluetooth, optional über WLAN und USB. Ohne Konto, ohne Server.",
  "meta.imageAlt":
    "Edgepad: dein Handy als Touchpad, Medienfernbedienung und Steuerfeld für einen Windows-, Mac- oder Linux-Laptop. Ohne Konto, ohne Server, ohne Cloud.",

  "header.skip": "Zum Inhalt springen",
  "header.docsBadge": "Doku",
  "header.sections": "Abschnitte",
  "header.features": "Funktionen",
  "header.how": "So funktioniert es",
  "header.get": "Download",
  "header.home": "Start",
  "header.docs": "Doku",
  "header.download": "Download",
  "header.menu": "Menü",
  "header.contents": "Inhalt",
  "header.thisPage": "Auf dieser Seite",
  "header.elsewhere": "Anderswo",
  "header.documentation": "Dokumentation",

  "theme.system": "System",
  "theme.light": "Hell",
  "theme.dark": "Dunkel",
  "theme.title": "Farbdesign: {current}",
  "theme.label": "Farbdesign: {current}. Zu {next} wechseln.",

  "language.label": "Sprache",
  "link.newTab": "(öffnet in neuem Tab)",

  "footer.tagline":
    "MIT-lizenziert. Diese Website wird aus dem Repository generiert, das sie dokumentiert.",
  "footer.documentation": "Dokumentation",
  "footer.changelog": "Änderungsprotokoll",
  "footer.protocol": "Protokoll",
  "footer.top": "Nach oben",
  "footer.featured": "Vorgestellt auf",
  "footer.signing": "Richtlinie zur Codesignierung",
} satisfies Record<keyof typeof en, string>;

export default common;
