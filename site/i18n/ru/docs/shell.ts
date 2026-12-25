import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Документация Edgepad",
  "docs.shell.metaDescription":
    "Руководство пользователя Edgepad: установка в Windows, Mac или Linux, сопряжение телефона, работа с пультом, настройки, устранение неполадок и известные ограничения.",
  "docs.shell.breadcrumb": "Навигационная цепочка",
  "docs.shell.crumbHome": "Главная",
  "docs.shell.crumbDocs": "Документация",
  "docs.shell.eyebrow": "Документация",
  "docs.shell.title": "Всё, что умеет Edgepad, и как.",
  "docs.shell.intro":
    "Установите, сопрягите, пользуйтесь пультом и исправляйте то, что идёт не так. Ищете протокол обмена, архитектуру или проверку качества? Это [документация для разработчиков](developers).",
  "docs.shell.onThisPage": "На этой странице",
  "docs.shell.groupStart": "Начните здесь",
  "docs.shell.groupReference": "Справочник",
  "docs.shell.navOverview": "Что такое Edgepad",
  "docs.shell.navInstall": "Скачать и установить",
  "docs.shell.navUsing": "Как пользоваться",
  "docs.shell.navSettings": "Настройки",
  "docs.shell.navTroubleshooting": "Устранение неполадок",
  "docs.shell.navDecisions": "Решения по проектированию",
  "docs.shell.navLimits": "Известные ограничения",
  "docs.shell.navHistory": "История версий",
  "docs.shell.navCredits": "Лицензия и благодарности",
  "docs.shell.note": "Примечание",
  "docs.shell.tableScroll": "Таблица, прокручивается вбок",
  "docs.shell.codeScroll": "{title}, прокручивается вбок",
  "docs.shell.copy": "Скопировать {label}",
  "docs.shell.copied": "Скопировано",
  "docs.shell.copyFailed": "Не удалось скопировать. Выделите текст вручную.",
  "docs.shell.search": "Поиск",
  "docs.shell.searchTitle": "Поиск по документации",
  "docs.shell.searchPlaceholder":
    "Сопряжение по Bluetooth, геймпад, проверка качества…",
  "docs.shell.searchIdle": "Начните вводить текст, чтобы искать по документации",
  "docs.shell.searchLoading": "Загрузка",
  "docs.shell.searchUnavailable": "Поиск недоступен",
  "docs.shell.searchNone": "Ничего не найдено по запросу «{query}»",
  "docs.shell.searchCount": "Результаты: {count}",
  "docs.shell.searchClose": "Закрыть",
} satisfies Record<keyof typeof en, string>;

export default shell;
