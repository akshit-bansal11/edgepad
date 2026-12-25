import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Dokumentacja Edgepada",
  "docs.shell.metaDescription":
    "Przewodnik użytkownika Edgepada: instalacja w Windowsie, na Macu i Linuksie, parowanie telefonu, korzystanie z powierzchni sterowania, ustawienia, rozwiązywanie problemów i znane ograniczenia.",
  "docs.shell.breadcrumb": "Ścieżka nawigacji",
  "docs.shell.crumbHome": "Strona główna",
  "docs.shell.crumbDocs": "Dokumentacja",
  "docs.shell.eyebrow": "Dokumentacja",
  "docs.shell.title": "Wszystko, co robi Edgepad, i jak.",
  "docs.shell.intro":
    "Zainstaluj, sparuj, używaj powierzchni sterowania i napraw to, co się psuje. Szukasz protokołu komunikacyjnego, architektury albo bramki jakości? To [dokumentacja dla programistów](developers).",
  "docs.shell.onThisPage": "Na tej stronie",
  "docs.shell.groupStart": "Zacznij tutaj",
  "docs.shell.groupReference": "Informacje",
  "docs.shell.navOverview": "Czym jest Edgepad",
  "docs.shell.navInstall": "Pobieranie i instalacja",
  "docs.shell.navUsing": "Korzystanie",
  "docs.shell.navSettings": "Ustawienia",
  "docs.shell.navTroubleshooting": "Rozwiązywanie problemów",
  "docs.shell.navDecisions": "Decyzje projektowe",
  "docs.shell.navLimits": "Znane ograniczenia",
  "docs.shell.navHistory": "Historia wersji",
  "docs.shell.navCredits": "Licencje i podziękowania",
  "docs.shell.note": "Uwaga",
  "docs.shell.tableScroll": "Tabela, przewija się w bok",
  "docs.shell.codeScroll": "{title}, przewija się w bok",
  "docs.shell.copy": "Kopiuj {label}",
  "docs.shell.copied": "Skopiowano",
  "docs.shell.copyFailed": "Kopiowanie nie udało się. Zaznacz tekst ręcznie.",
  "docs.shell.search": "Szukaj",
  "docs.shell.searchTitle": "Przeszukaj dokumentację",
  "docs.shell.searchPlaceholder": "Parowanie Bluetooth, gamepad, bramka jakości…",
  "docs.shell.searchIdle": "Wpisz, żeby przeszukać dokumentację",
  "docs.shell.searchLoading": "Wczytywanie",
  "docs.shell.searchUnavailable": "Wyszukiwanie jest niedostępne",
  "docs.shell.searchNone": "Brak wyników dla „{query}”",
  "docs.shell.searchCount": "Wyniki: {count}",
  "docs.shell.searchClose": "Zamknij",
} satisfies Record<keyof typeof en, string>;

export default shell;
