import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Справочник",
  "docs.history.title": "История версий",
  "docs.history.lede":
    "Полная история — {changelog}, которая следует Keep a Changelog. Версии следуют Semantic Versioning.",
  "docs.history.noteLabel": "Обе половины, один выпуск",
  "docs.history.note":
    "Два приложения отказывают друг другу при рукопожатии, когда их версии протокола различаются, и сообщают об этом. Версии от 1.0.0 до 2.3.0 все говорят на версии 3, поэтому любые две из них совместимы, и только подходящая пара знает о новых элементах управления. Версии от 3.0.0 до 3.5.0 говорят на версии 4, от 4.0.0 до 4.2.1 — на версии 5, и каждый выпуск 5.x говорит на версии 6; каждый наотрез отказывает остальным — вот чего стоит новый тип кадра.",
} satisfies Record<keyof typeof en, string>;

export default history;
