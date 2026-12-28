import { ChevronRight } from "lucide-react";
import Link from "next/link";
import type { ReactNode } from "react";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { Toc } from "@/components/toc";
import { getDocs } from "@/i18n/dictionaries";
import type { Lang } from "@/i18n/languages";
import type { LocalizedPath } from "@/i18n/routing";
import { type NavGroup, SITE } from "@/lib/nav";

/** One step of the breadcrumb trail; the last is the page itself. */
export type Crumb = { name: string; path: string };

/** The frame both documentation routes share: header, title block, sidebar, footer. */
export function DocsShell({
  lang = "en",
  path,
  groups,
  crumbs,
  eyebrow,
  title,
  intro,
  children,
}: {
  lang?: Lang;
  /** Set on a page that exists in every language, so the language menu can link to it. */
  path?: LocalizedPath;
  groups: NavGroup[];
  crumbs: Crumb[];
  eyebrow: string;
  title: string;
  intro: ReactNode;
  children: ReactNode;
}) {
  const t = getDocs(lang);
  const breadcrumbs = {
    "@context": "https://schema.org",
    "@type": "BreadcrumbList",
    itemListElement: crumbs.map((crumb, index) => ({
      "@type": "ListItem",
      position: index + 1,
      name: crumb.name,
      item: `${SITE}${crumb.path}`,
    })),
  };
  return (
    <div id="top" className="min-h-dvh">
      <script
        type="application/ld+json"
        // biome-ignore lint/security/noDangerouslySetInnerHtml: JSON built from this file\x27s own props
        dangerouslySetInnerHTML={{
          __html: JSON.stringify(breadcrumbs).replaceAll("<", "\\u003c"),
        }}
      />
      <SiteHeader variant="docs" groups={groups} lang={lang} path={path} />

      <main id="main" className="mx-auto scroll-mt-16 max-w-[90rem] px-4 md:px-6">
        {/* No entrance on the title block: it is the first paint, and a fade would
            hide it until the JavaScript arrives. */}
        <div className="py-10 md:py-16">
          <nav aria-label={t["docs.shell.breadcrumb"]} className="mb-4">
            <ol className="text-dim flex flex-wrap items-center gap-x-2 text-[0.9375rem]">
              {crumbs.map((crumb, index) => (
                <li key={crumb.path} className="flex items-center gap-x-2">
                  {index > 0 && (
                    <ChevronRight aria-hidden className="size-4 rtl:-scale-x-100" />
                  )}
                  {index === crumbs.length - 1 ? (
                    <span aria-current="page" className="text-foreground font-bold">
                      {crumb.name}
                    </span>
                  ) : (
                    <Link
                      href={crumb.path}
                      className="hover:text-foreground flex min-h-11 items-center rounded-lg transition-colors"
                    >
                      {crumb.name}
                    </Link>
                  )}
                </li>
              ))}
            </ol>
          </nav>
          <p className="text-primary mb-2 text-[0.9375rem] font-bold">{eyebrow}</p>
          <h1 className="max-w-[28ch] text-[clamp(2.5rem,1.6rem+3.6vw,3.75rem)] leading-[1.04] font-black tracking-[-0.025em]">
            {title}
          </h1>
          <p className="text-dim mt-5 max-w-[64ch] text-base leading-relaxed md:text-lg">
            {intro}
          </p>
        </div>

        {/* Sidebar + body */}
        <div className="lg:grid lg:grid-cols-[17rem_minmax(0,1fr)] lg:gap-12">
          <aside className="hidden lg:block">
            <div className="bg-card shadow-card sticky top-20 max-h-[calc(100dvh-6rem)] overflow-y-auto rounded-[var(--radius-panel)] p-3 pt-4">
              <Toc groups={groups} label={t["docs.shell.onThisPage"]} />
            </div>
          </aside>

          <div className="divide-line min-w-0 divide-y">{children}</div>
        </div>
      </main>

      <SiteFooter lang={lang} path={path} />
    </div>
  );
}
