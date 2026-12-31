import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Справочник",
  "docs.history.title": "История версий",
  "docs.history.lede":
    "Полная история — {changelog}, которая следует Keep a Changelog. Версии следуют Semantic Versioning.",
  "docs.history.noteLabel": "Обе половины, один выпуск",
  "docs.history.note":
    "Приложения отклоняют друг друга при рукопожатии, если версии протокола различаются, и говорят об этом. Все от 1.0.0 до 2.3.0 говорят на версии 3, поэтому любые две совместимы, а новые элементы знает только одинаковая пара. От 3.0.0 до 3.5.0 — версия 4, от 4.0.0 до 4.2.1 — версия 5, все 5.x — версия 6, а 6.0.0 — версия 7; каждая наотрез отклоняет остальные, такова цена нового типа кадра.",
} satisfies Record<keyof typeof en, string>;

export default history;
