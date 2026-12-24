import { SITE } from "@/lib/nav";
import { LANGUAGES, type Lang, PUBLISHED } from "./languages";

/** The pages that exist in every published language. Every other page is English only. */
export type LocalizedPath = "/" | "/docs";

/** `href` (a path, with or without a hash) as this language's address. English has no prefix. */
export function localeHref(lang: Lang, href: string): string {
  if (lang === "en") return href;
  return href === "/" ? `/${lang}` : `/${lang}${href.replace(/^\/#/, "#")}`;
}

const languageMap = (path: LocalizedPath, origin: string) => {
  const url = (lang: Lang) => {
    const href = localeHref(lang, path);
    return href === "/" && origin ? origin : `${origin}${href}`;
  };
  return Object.fromEntries([
    ...PUBLISHED.map((lang) => [LANGUAGES[lang].tag, url(lang)]),
    ["x-default", url("en")],
  ]);
};

/** A page's canonical address and its hreflang alternates. */
export function alternates(lang: Lang, path: LocalizedPath) {
  return { canonical: localeHref(lang, path), languages: languageMap(path, "") };
}

/** The sitemap's entries for one translated page: one per language, each listing all. */
export function sitemapEntries(path: LocalizedPath) {
  const languages = languageMap(path, SITE);
  return PUBLISHED.map((lang) => ({
    url: languages[LANGUAGES[lang].tag] ?? SITE,
    alternates: { languages },
  }));
}
