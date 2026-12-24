import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Informacje",
  "docs.history.title": "Historia wersji",
  "docs.history.lede":
    "Pełny zapis to {changelog}, który stosuje Keep a Changelog. Wersje stosują Semantic Versioning.",
  "docs.history.noteLabel": "Obie połówki, to samo wydanie",
  "docs.history.note":
    "Obie aplikacje odrzucają się nawzajem przy uzgodnieniu połączenia, gdy ich wersje protokołu się różnią, i mówią o tym. Wersje od 1.0.0 do 2.3.0 mówią wersją 3, więc dowolne dwie z nich współpracują, a o nowszych elementach sterowania wie tylko pasująca para. Wersje od 3.0.0 do 3.5.0 mówią wersją 4, od 4.0.0 do 4.2.1 wersją 5, a każde wydanie 5.x wersją 6; każde odrzuca pozostałe od razu, bo tyle właśnie kosztuje nowy typ ramki.",
} satisfies Record<keyof typeof en, string>;

export default history;
