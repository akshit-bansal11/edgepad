import Link from "next/link";
import { LanguageMenu } from "@/components/language-menu";
import { getDictionary } from "@/i18n/dictionaries";
import type { Lang } from "@/i18n/languages";
import { type LocalizedPath, localeHref } from "@/i18n/routing";
import { DISCORD, REPO, SUPPORT_EMAIL } from "@/lib/nav";
import { cn } from "@/lib/utils";

const LINK =
  "press text-dim hover:text-foreground flex min-h-11 items-center rounded-lg transition-colors";

const FEATURED = [
  { name: "Aura++", href: "https://auraplusplus.com/projects/edgepad" },
  {
    name: "ScrollLaunch",
    href: "https://www.scrolllaunch.com/products/edgepad?ref=badge",
  },
  {
    name: "Canal WINchester (YouTube)",
    href: "https://www.youtube.com/watch?v=WMgWtFNndXM",
  },
];

/** Shared by the landing page and the documentation page. */
export function SiteFooter({
  lang = "en",
  path,
  landing = false,
}: {
  lang?: Lang;
  /** Set on a page that exists in every language, so the language menu can link to it. */
  path?: LocalizedPath;
  /** The landing page ends on its own band and uses its narrower grid. */
  landing?: boolean;
}) {
  const t = getDictionary(lang);
  const wide = landing ? "md:px-[clamp(1.5rem,4vw,5rem)]" : "max-w-[90rem]";
  return (
    <footer className={cn("border-line border-t", !landing && "mt-16")}>
      <div
        className={cn(
          "mx-auto flex flex-col gap-4 px-4 py-8 text-[0.9375rem] md:flex-row md:items-center md:justify-between md:px-6",
          wide,
        )}
      >
        <div>
          <p translate="no" className="text-lg font-black">
            Edgepad
          </p>
          <p className="text-dim mt-1">{t["footer.tagline"]}</p>
        </div>
        <div className="relative flex flex-wrap gap-x-5">
          <Link href={localeHref(lang, "/docs")} className={LINK}>
            {t["footer.documentation"]}
          </Link>
          <Link href={localeHref(lang, "/docs#code-signing")} className={LINK}>
            {t["footer.signing"]}
          </Link>
          <a href={REPO} target="_blank" rel="noreferrer noopener" className={LINK}>
            GitHub
          </a>
          <a href={DISCORD} target="_blank" rel="noreferrer noopener" className={LINK}>
            Discord
          </a>
          <a href={`mailto:${SUPPORT_EMAIL}`} className={LINK}>
            {SUPPORT_EMAIL}
          </a>
          <a
            href={`${REPO}/blob/main/CHANGELOG.md`}
            target="_blank"
            rel="noreferrer noopener"
            className={LINK}
          >
            {t["footer.changelog"]}
          </a>
          <a
            href={`${REPO}/blob/main/docs/PROTOCOL.md`}
            target="_blank"
            rel="noreferrer noopener"
            className={LINK}
          >
            {t["footer.protocol"]}
          </a>
          <a href="#top" className={LINK}>
            {t["footer.top"]}
          </a>
          {path ? (
            <LanguageMenu lang={lang} path={path} up className="max-sm:static" />
          ) : null}
        </div>
      </div>
      {/* Launch directories look for a link back in this page's HTML. */}
      <div
        className={cn(
          "text-dim mx-auto flex flex-wrap items-center gap-x-5 px-4 pb-8 text-[0.9375rem] md:px-6",
          wide,
        )}
      >
        <span>{t["footer.featured"]}</span>
        {FEATURED.map(({ name, href }) => (
          <a
            key={name}
            href={href}
            target="_blank"
            rel="noreferrer noopener"
            className={LINK}
          >
            <bdi>{name}</bdi>
          </a>
        ))}
      </div>
      {landing ? (
        <p
          aria-hidden
          translate="no"
          dir="ltr"
          className="text-faint overflow-hidden text-center text-[23vw] leading-[0.75] font-black tracking-[-0.05em] select-none"
        >
          Edgepad
        </p>
      ) : null}
    </footer>
  );
}
