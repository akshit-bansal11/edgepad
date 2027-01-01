import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: Twój laptop z drugiego końca pokoju",
  "meta.description":
    "Edgepad zamienia telefon z Androidem w touchpad, pilot multimedialny i panel sterowania dla laptopa z systemem Windows, Mac lub Linux – przez bezpośrednie połączenie Bluetooth bez pośredników, opcjonalnie przez Wi-Fi i USB. Bez konta, bez serwera, bez telemetrii. MIT.",
  "meta.ogDescription":
    "Telefon jako powierzchnia sterowania dla laptopa z systemem Windows, Mac lub Linux – domyślnie przez Bluetooth, opcjonalnie przez Wi-Fi i USB. Bez konta, bez serwera.",
  "meta.imageAlt":
    "Edgepad: Twój telefon jako touchpad, pilot multimedialny i panel sterowania dla laptopa z systemem Windows, Mac lub Linux. Bez konta, bez serwera, bez chmury.",

  "header.skip": "Przejdź do treści",
  "header.docsBadge": "Dokumentacja",
  "header.sections": "Sekcje",
  "header.features": "Co potrafi",
  "header.how": "Jak to działa",
  "header.get": "Pobierz",
  "header.home": "Strona główna",
  "header.docs": "Dokumentacja",
  "header.download": "Pobierz",
  "header.menu": "Menu",
  "header.contents": "Spis treści",
  "header.thisPage": "Na tej stronie",
  "header.elsewhere": "W sieci",
  "header.documentation": "Dokumentacja",

  "theme.system": "Systemowy",
  "theme.light": "Jasny",
  "theme.dark": "Ciemny",
  "theme.title": "Motyw kolorystyczny: {current}",
  "theme.label": "Motyw kolorystyczny: {current}. Przełącz na: {next}.",

  "language.label": "Język",
  "link.newTab": "(otwiera się w nowej karcie)",

  "footer.tagline":
    "Na licencji MIT. Ta strona jest generowana z repozytorium, które dokumentuje.",
  "footer.documentation": "Dokumentacja",
  "footer.changelog": "Lista zmian",
  "footer.protocol": "Protokół",
  "footer.top": "Do góry",
  "footer.featured": "Wzmianki",
  "footer.signing": "Zasady podpisywania kodu",
} satisfies Record<keyof typeof en, string>;

export default common;
