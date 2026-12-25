import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Référence",
  "docs.history.title": "Historique des versions",
  "docs.history.lede":
    "Le relevé complet est {changelog}, qui suit Keep a Changelog. Les versions suivent Semantic Versioning.",
  "docs.history.noteLabel": "Les deux moitiés, une même version",
  "docs.history.note":
    "Les deux applis se refusent à l'échange initial quand leurs versions de protocole diffèrent, et le disent. De la version 1.0.0 à la 2.3.0, toutes parlent la version 3, donc n'importe quelle paire fonctionne ensemble, et seule la paire qui correspond connaît les commandes plus récentes. De la version 3.0.0 à la 3.5.0, elles parlent la version 4, de la 4.0.0 à la 4.2.1 la version 5, et chaque version 5.x parle la version 6 ; chacune refuse les autres d'emblée, et c'est le prix d'un nouveau type de trame.",
} satisfies Record<keyof typeof en, string>;

export default history;
