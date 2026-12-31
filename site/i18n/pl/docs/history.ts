import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Informacje",
  "docs.history.title": "Historia wersji",
  "docs.history.lede":
    "Pełny zapis to {changelog}, który stosuje Keep a Changelog. Wersje stosują Semantic Versioning.",
  "docs.history.noteLabel": "Obie połówki, to samo wydanie",
  "docs.history.note":
    "Obie aplikacje odrzucają się przy uzgadnianiu, gdy wersje protokołu się różnią, i mówią o tym. Od 1.0.0 do 2.3.0 wszystkie używają wersji 3, więc dowolne dwie współpracują, a tylko zgodna para zna nowsze sterowanie. Od 3.0.0 do 3.5.0 to wersja 4, od 4.0.0 do 4.2.1 wersja 5, każde 5.x wersja 6, a 6.0.0 wersja 7; każda bezwzględnie odrzuca pozostałe, tyle kosztuje nowy typ ramki.",
} satisfies Record<keyof typeof en, string>;

export default history;
