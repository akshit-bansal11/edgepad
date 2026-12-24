import { en } from "./en";
import type { Lang, TRANSLATED } from "./languages";

export type Dictionary = Record<keyof typeof en, string>;

const DICTIONARIES: Record<(typeof TRANSLATED)[number], Dictionary> &
  Partial<Record<Lang, Dictionary>> = { en };

/** English stands in only for the CI test languages: a published one must be listed above. */
export function getDictionary(lang: Lang): Dictionary {
  return DICTIONARIES[lang] ?? en;
}
