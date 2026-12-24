import { en } from "./en";
import { docs } from "./en/docs";
import type { Lang, TRANSLATED } from "./languages";

export type Dictionary = Record<keyof typeof en, string>;

const DICTIONARIES: Record<(typeof TRANSLATED)[number], Dictionary> &
  Partial<Record<Lang, Dictionary>> = { en };

/** English stands in only for the CI test languages: a published one must be listed above. */
export function getDictionary(lang: Lang): Dictionary {
  return DICTIONARIES[lang] ?? en;
}

/*
  The documentation's own strings, apart from the rest: only /docs needs them, and only on
  the server.
*/
export type DocsDictionary = Record<keyof typeof docs, string>;

const DOCS: Record<(typeof TRANSLATED)[number], DocsDictionary> &
  Partial<Record<Lang, DocsDictionary>> = { en: docs };

export function getDocs(lang: Lang): DocsDictionary {
  return DOCS[lang] ?? docs;
}
