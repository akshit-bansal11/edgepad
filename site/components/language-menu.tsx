import { Languages } from "lucide-react";
import { EscapeDetails } from "@/components/escape-details";
import { getDictionary } from "@/i18n/dictionaries";
import { LANGUAGES, type Lang, PUBLISHED } from "@/i18n/languages";
import { type LocalizedPath, localeHref } from "@/i18n/routing";
import { cn } from "@/lib/utils";

/**
 * The language switcher: a native <details> of plain links, so it opens with no script and
 * works from the keyboard; the script only adds Escape. Each name is written in its own language. Renders nothing
 * while only English is published. Plain <a>, because each language is its own root
 * layout and so a full page load.
 */
export function LanguageMenu({
  lang,
  path,
  up = false,
  className,
}: {
  lang: Lang;
  path: LocalizedPath;
  /** Opens upward, for the footer. */
  up?: boolean;
  className?: string;
}) {
  if (PUBLISHED.length < 2) return null;
  const label = getDictionary(lang)["language.label"];

  return (
    <EscapeDetails className={cn("relative", className)}>
      <summary className="press bg-faint text-foreground flex h-11 min-w-11 cursor-pointer list-none items-center justify-center gap-1.5 rounded-full px-3 text-[0.9375rem] font-bold [&::-webkit-details-marker]:hidden">
        <Languages aria-hidden className="size-4" />
        <span className="sr-only">{label}: </span>
        <span lang={LANGUAGES[lang].tag}>{LANGUAGES[lang].name}</span>
      </summary>
      <ul
        className={cn(
          "bg-card shadow-lift absolute end-0 z-50 max-h-[60dvh] w-56 overflow-y-auto rounded-2xl p-2",
          up ? "bottom-full mb-2" : "mt-2",
        )}
      >
        {PUBLISHED.map((code) => (
          <li key={code}>
            <a
              href={localeHref(code, path)}
              hrefLang={LANGUAGES[code].tag}
              lang={LANGUAGES[code].tag}
              aria-current={code === lang ? "page" : undefined}
              className="press text-foreground hover:bg-faint aria-[current=page]:bg-accent-soft flex min-h-11 items-center rounded-xl px-3 text-[0.9375rem]"
            >
              {LANGUAGES[code].name}
            </a>
          </li>
        ))}
      </ul>
    </EscapeDetails>
  );
}
