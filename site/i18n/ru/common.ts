import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: ваш ноутбук — через всю комнату",
  "meta.description":
    "Edgepad превращает телефон на Android в тачпад, пульт для медиа и панель управления для ноутбука на Windows, Mac или Linux по прямому подключению Bluetooth без посредников, а при желании — по Wi-Fi и USB. Без аккаунта, без сервера, без телеметрии. MIT.",
  "meta.ogDescription":
    "Телефон как пульт управления для ноутбука на Windows, Mac или Linux: по умолчанию через Bluetooth, при желании — по Wi-Fi и USB. Без аккаунта и без сервера.",
  "meta.imageAlt":
    "Edgepad: ваш телефон как тачпад, пульт для медиа и панель управления для ноутбука на Windows, Mac или Linux. Без аккаунта, без сервера, без облака.",

  "header.skip": "Перейти к содержимому",
  "header.docsBadge": "Документы",
  "header.sections": "Разделы",
  "header.features": "Возможности",
  "header.how": "Как это работает",
  "header.get": "Скачать",
  "header.home": "Главная",
  "header.docs": "Документация",
  "header.download": "Скачать",
  "header.menu": "Меню",
  "header.contents": "Содержание",
  "header.thisPage": "На этой странице",
  "header.elsewhere": "Другие ссылки",
  "header.documentation": "Документация",

  "theme.system": "Системная",
  "theme.light": "Светлая",
  "theme.dark": "Тёмная",
  "theme.title": "Цветовая тема: {current}",
  "theme.label": "Цветовая тема: {current}. Переключить на: {next}.",

  "language.label": "Язык",
  "link.newTab": "(открывается в новой вкладке)",

  "footer.tagline":
    "Лицензия MIT. Этот сайт создан из того же репозитория, который он описывает.",
  "footer.documentation": "Документация",
  "footer.changelog": "Список изменений",
  "footer.protocol": "Протокол",
  "footer.top": "Наверх",
  "footer.featured": "О нас пишут",
  "footer.signing": "Политика подписи кода",
} satisfies Record<keyof typeof en, string>;

export default common;
