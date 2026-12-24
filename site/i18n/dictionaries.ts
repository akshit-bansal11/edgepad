import { ar } from "./ar";
import { de } from "./de";
import { en } from "./en";
import { es } from "./es";
import { fr } from "./fr";
import { hi } from "./hi";
import { it } from "./it";
import { ja } from "./ja";
import { ko } from "./ko";
import type { Lang, TRANSLATED } from "./languages";
import { nl } from "./nl";
import { pl } from "./pl";
import { ptBr } from "./pt-br";
import { ru } from "./ru";
import { tr } from "./tr";
import { zhHans } from "./zh-hans";

export type Dictionary = Record<keyof typeof en, string>;

/** Listing a language here does not publish it: TRANSLATED in languages.ts does. */
const DICTIONARIES: Record<(typeof TRANSLATED)[number], Dictionary> &
  Partial<Record<Lang, Dictionary>> = {
  en,
  ar,
  de,
  es,
  fr,
  hi,
  it,
  ja,
  ko,
  nl,
  pl,
  "pt-br": ptBr,
  ru,
  tr,
  "zh-hans": zhHans,
};

/** English stands in only for a CI test language with no dictionary: a published one must be listed above. */
export function getDictionary(lang: Lang): Dictionary {
  return DICTIONARIES[lang] ?? en;
}
