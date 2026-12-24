/**
 * Every language the site is meant for: the app's fifteen. The key is the URL segment
 * (/de, /pt-br); `tag` is what goes in `lang` and hreflang; `name` is the language in itself.
 */
export const LANGUAGES = {
  en: { tag: "en", name: "English", dir: "ltr", og: "en_US" },
  ar: { tag: "ar", name: "العربية", dir: "rtl", og: "ar_AR" },
  de: { tag: "de", name: "Deutsch", dir: "ltr", og: "de_DE" },
  es: { tag: "es", name: "Español", dir: "ltr", og: "es_ES" },
  fr: { tag: "fr", name: "Français", dir: "ltr", og: "fr_FR" },
  hi: { tag: "hi", name: "हिन्दी", dir: "ltr", og: "hi_IN" },
  it: { tag: "it", name: "Italiano", dir: "ltr", og: "it_IT" },
  ja: { tag: "ja", name: "日本語", dir: "ltr", og: "ja_JP" },
  ko: { tag: "ko", name: "한국어", dir: "ltr", og: "ko_KR" },
  nl: { tag: "nl", name: "Nederlands", dir: "ltr", og: "nl_NL" },
  pl: { tag: "pl", name: "Polski", dir: "ltr", og: "pl_PL" },
  "pt-br": { tag: "pt-BR", name: "Português (Brasil)", dir: "ltr", og: "pt_BR" },
  ru: { tag: "ru", name: "Русский", dir: "ltr", og: "ru_RU" },
  tr: { tag: "tr", name: "Türkçe", dir: "ltr", og: "tr_TR" },
  "zh-hans": { tag: "zh-Hans", name: "简体中文", dir: "ltr", og: "zh_CN" },
} as const;

export type Lang = keyof typeof LANGUAGES;

export function isLang(value: string): value is Lang {
  return Object.hasOwn(LANGUAGES, value);
}

/**
 * The languages that are live. This one list drives the routes, the language menu,
 * hreflang and the sitemap. Add a code here only together with its dictionary
 * (i18n/dictionaries.ts fails the type check without it).
 */
export const TRANSLATED = ["en"] as const satisfies readonly Lang[];

/*
  CI only, never set for a deploy: EDGEPAD_I18N_TEST="ar,pl,..." also builds those routes,
  to prove the [lang] tree and the dictionaries of languages that are not live yet.
*/
const test = process.env.EDGEPAD_I18N_TEST?.split(",").filter(isLang) ?? [];

export const PUBLISHED: readonly Lang[] = [...TRANSLATED, ...test];
