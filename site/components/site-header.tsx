import { Download } from "lucide-react";
import Link from "next/link";
import { DocsSearch } from "@/components/docs-search";
import { HeaderMenu } from "@/components/header-menu";
import { DiscordMark } from "@/components/icons/discord";
import { EdgepadLogo } from "@/components/icons/edgepad-logo";
import { GithubMark } from "@/components/icons/github";
import { LanguageMenu } from "@/components/language-menu";
import { ThemeToggle } from "@/components/theme-toggle";
import { Button } from "@/components/ui/button";
import { getDictionary, getDocs } from "@/i18n/dictionaries";
import type { Lang } from "@/i18n/languages";
import { type LocalizedPath, localeHref } from "@/i18n/routing";
import { DISCORD, type NavGroup, REPO } from "@/lib/nav";
import { cn } from "@/lib/utils";

const MENU_LINK =
  "press text-foreground hover:bg-faint flex min-h-11 items-center rounded-xl px-3 text-[0.9375rem]";

function MenuLink({
  href,
  external = false,
  children,
}: {
  href: string;
  external?: boolean;
  children: React.ReactNode;
}) {
  return (
    <li>
      {external ? (
        <a href={href} target="_blank" rel="noreferrer noopener" className={MENU_LINK}>
          {children}
        </a>
      ) : (
        <a href={href} className={MENU_LINK}>
          {children}
        </a>
      )}
    </li>
  );
}

/**
 * Sticky header, shared by both routes.
 *
 * The narrow-screen menu is a plain <details> (HeaderMenu): no portal, and it opens
 * without JavaScript; it closes on Escape, outside press and a followed link. It carries the table of
 * contents on the documentation page and the landing page's own anchors on the
 * landing page, plus whichever buttons the width has dropped. Below `sm` its summary
 * is an icon alone, so the header fits a 360px screen with the theme toggle in it. The
 * language menu is in the header from `sm` up, and in the footer at every width.
 */
export function SiteHeader({
  variant = "landing",
  groups = [],
  lang = "en",
  path = variant === "landing" ? "/" : undefined,
  glass = false,
}: {
  variant?: "landing" | "docs";
  groups?: NavGroup[];
  lang?: Lang;
  /** Unset on an English-only page, which then has no language menu. */
  path?: LocalizedPath;
  /** A floating pane of glass in place of the bar: the landing page's. */
  glass?: boolean;
}) {
  const docs = variant === "docs";
  const t = getDictionary(lang);
  // The search dialog speaks the page's language; an English-only page's is English.
  const d = getDocs(lang);
  const home = localeHref(lang, "/");
  const get = localeHref(lang, "/#get");
  const other = docs ? home : localeHref(lang, "/docs");
  // The landing page's own anchors. The docs page uses NAV instead.
  const landingLinks = [
    { href: localeHref(lang, "/#try"), label: t["header.try"] },
    { href: localeHref(lang, "/#features"), label: t["header.features"] },
    { href: localeHref(lang, "/#how"), label: t["header.how"] },
    { href: get, label: t["header.get"] },
  ];

  return (
    <>
      {/* The first thing a keyboard reaches: past the header and its menus, to the page's
          own <main id="main">. Hidden until focused. */}
      <a
        href="#main"
        className="bg-card text-foreground shadow-lift sr-only z-50 rounded-xl px-4 font-bold focus:not-sr-only focus:fixed focus:start-2 focus:top-2 focus:flex focus:min-h-11 focus:items-center"
      >
        {t["header.skip"]}
      </a>
      <header
        className={cn(
          "sticky top-0 z-40",
          glass ? "px-2 py-1.5 sm:px-3" : "border-line bg-background border-b",
          !docs && !glass && "header-veil",
        )}
      >
        <div
          className={cn(
            "mx-auto flex items-center gap-1.5 sm:gap-2 md:gap-3",
            glass
              ? "glass glass-lens h-13 rounded-full ps-4 pe-1.5"
              : "h-16 px-4 md:px-6",
            docs ? "max-w-[90rem]" : !glass && "md:px-[clamp(1.5rem,4vw,5rem)]",
          )}
        >
          <Link
            href={home}
            className={cn(
              "flex min-h-11 items-center gap-2 rounded-lg text-xl font-black tracking-[-0.01em]",
              !docs && "min-[360px]:text-2xl",
            )}
          >
            <EdgepadLogo className="size-7 shrink-0" />
            <span translate="no" className="max-[359px]:sr-only">
              Edgepad
            </span>
            {docs ? (
              <span className="text-dim hidden text-[0.9375rem] font-bold sm:inline">
                {t["header.docsBadge"]}
              </span>
            ) : null}
          </Link>

          <div className="flex-1" />

          {docs ? null : (
            <nav
              aria-label={t["header.sections"]}
              className="hidden items-center gap-1 lg:flex"
            >
              {landingLinks.map((link) => (
                <a
                  key={link.href}
                  href={link.href}
                  className="press text-dim hover:text-foreground flex min-h-11 items-center rounded-full px-3 text-sm font-bold transition-colors"
                >
                  {link.label}
                </a>
              ))}
            </nav>
          )}

          {docs ? (
            <DocsSearch
              lang={lang}
              text={{
                button: d["docs.shell.search"],
                title: d["docs.shell.searchTitle"],
                placeholder: d["docs.shell.searchPlaceholder"],
                idle: d["docs.shell.searchIdle"],
                loading: d["docs.shell.searchLoading"],
                unavailable: d["docs.shell.searchUnavailable"],
                none: d["docs.shell.searchNone"],
                count: d["docs.shell.searchCount"],
                close: d["docs.shell.searchClose"],
              }}
            />
          ) : null}

          <Button asChild size="sm" variant="ghost" className="hidden sm:inline-flex">
            <Link href={other}>{docs ? t["header.home"] : t["header.docs"]}</Link>
          </Button>

          <Button asChild size="icon" variant="ghost" className="hidden md:inline-flex">
            <a
              href={REPO}
              target="_blank"
              rel="noreferrer noopener"
              aria-label="GitHub"
              title="GitHub"
            >
              <GithubMark className="size-5" />
            </a>
          </Button>

          <Button asChild size="icon" variant="ghost" className="hidden lg:inline-flex">
            <a
              href={DISCORD}
              target="_blank"
              rel="noreferrer noopener"
              aria-label="Discord"
              title="Discord"
            >
              <DiscordMark className="size-5" />
            </a>
          </Button>

          {path ? (
            <LanguageMenu lang={lang} path={path} className="hidden sm:block" />
          ) : null}

          <ThemeToggle
            text={{
              system: t["theme.system"],
              light: t["theme.light"],
              dark: t["theme.dark"],
              title: t["theme.title"],
              label: t["theme.label"],
            }}
          />

          <Button asChild size="sm" className="px-3 sm:px-4">
            <Link href={get}>
              {lang === "en" ? (
                t["header.download"]
              ) : (
                <>
                  {/* A longer word than "Download" does not fit a 360px screen. */}
                  <Download aria-hidden className="size-4 sm:hidden" />
                  <span className="sr-only sm:not-sr-only">{t["header.download"]}</span>
                </>
              )}
            </Link>
          </Button>

          <HeaderMenu label={docs ? t["header.contents"] : t["header.menu"]}>
            {docs ? (
              groups.map((group) => (
                <div key={group.label} className="mb-2">
                  <p className="label px-3 pt-2 pb-1">{group.label}</p>
                  <ul>
                    {group.items.map((item) => (
                      <MenuLink key={item.id} href={`#${item.id}`}>
                        {item.label}
                      </MenuLink>
                    ))}
                  </ul>
                </div>
              ))
            ) : (
              <div className="mb-2">
                <p className="label px-3 pt-2 pb-1">{t["header.thisPage"]}</p>
                <ul>
                  {landingLinks.map((link) => (
                    <MenuLink key={link.href} href={link.href}>
                      {link.label}
                    </MenuLink>
                  ))}
                </ul>
              </div>
            )}

            <div>
              <p className="label px-3 pt-2 pb-1">{t["header.elsewhere"]}</p>
              <ul>
                <li>
                  <Link href={other} className={MENU_LINK}>
                    {docs ? t["header.home"] : t["header.documentation"]}
                  </Link>
                </li>
                <MenuLink href={REPO} external>
                  GitHub
                </MenuLink>
                <MenuLink href={DISCORD} external>
                  Discord
                </MenuLink>
                <MenuLink href={get}>{t["header.download"]}</MenuLink>
              </ul>
            </div>
          </HeaderMenu>
        </div>
      </header>
    </>
  );
}
