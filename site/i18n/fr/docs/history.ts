import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Référence",
  "docs.history.title": "Historique des versions",
  "docs.history.lede":
    "Le relevé complet est {changelog}, qui suit Keep a Changelog. Les versions suivent Semantic Versioning.",
  "docs.history.noteLabel": "Les deux moitiés, une même version",
  "docs.history.note":
    "Les deux applications se refusent à la poignée de main quand leurs versions de protocole diffèrent, et le disent. De 1.0.0 à 2.3.0, toutes parlent la version 3 : deux quelconques fonctionnent ensemble, et seule la paire identique connaît les commandes récentes. De 3.0.0 à 3.5.0 elles parlent la version 4, de 4.0.0 à 4.2.1 la 5, chaque version 5.x la 6 et 6.0.0 la 7 ; chacune refuse net les autres, c’est le prix d’un nouveau type de trame.",
} satisfies Record<keyof typeof en, string>;

export default history;
