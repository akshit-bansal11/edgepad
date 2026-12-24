import { ar } from "./ar";
import { docs as arDocs } from "./ar/docs";
import { de } from "./de";
import { docs as deDocs } from "./de/docs";
import { en } from "./en";
import { docs } from "./en/docs";
import { es } from "./es";
import { docs as esDocs } from "./es/docs";
import { fr } from "./fr";
import { docs as frDocs } from "./fr/docs";
import { hi } from "./hi";
import { docs as hiDocs } from "./hi/docs";
import { it } from "./it";
import { docs as itDocs } from "./it/docs";
import { ja } from "./ja";
import { docs as jaDocs } from "./ja/docs";
import { ko } from "./ko";
import { docs as koDocs } from "./ko/docs";
import type { Lang, TRANSLATED } from "./languages";
import { nl } from "./nl";
import { docs as nlDocs } from "./nl/docs";
import { pl } from "./pl";
import { docs as plDocs } from "./pl/docs";
import { ptBr } from "./pt-br";
import { docs as ptBrDocs } from "./pt-br/docs";
import { ru } from "./ru";
import { docs as ruDocs } from "./ru/docs";
import { tr } from "./tr";
import { docs as trDocs } from "./tr/docs";
import { zhHans } from "./zh-hans";
import { docs as zhHansDocs } from "./zh-hans/docs";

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

/*
  The documentation's own strings, apart from the rest: only /docs needs them, and only on
  the server.
*/
export type DocsDictionary = Record<keyof typeof docs, string>;

const DOCS: Record<(typeof TRANSLATED)[number], DocsDictionary> &
  Partial<Record<Lang, DocsDictionary>> = {
  en: docs,
  ar: arDocs,
  de: deDocs,
  es: esDocs,
  fr: frDocs,
  hi: hiDocs,
  it: itDocs,
  ja: jaDocs,
  ko: koDocs,
  nl: nlDocs,
  pl: plDocs,
  "pt-br": ptBrDocs,
  ru: ruDocs,
  tr: trDocs,
  "zh-hans": zhHansDocs,
};

export function getDocs(lang: Lang): DocsDictionary {
  return DOCS[lang] ?? docs;
}
