import type { Metadata } from "next";
import { DocsShell } from "@/components/docs-shell";
import { LegacyHashRedirect } from "@/components/legacy-hash-redirect";
import { socialImage } from "@/components/root-document";
import { ProductSections } from "@/components/sections/product";
import { ReferenceSections } from "@/components/sections/reference";
import { UsageSections } from "@/components/sections/usage";
import { getDocs } from "@/i18n/dictionaries";
import { LANGUAGES, type Lang } from "@/i18n/languages";
import { md } from "@/i18n/md";
import { alternates, localeHref } from "@/i18n/routing";
import type { NavGroup } from "@/lib/nav";

// A page's openGraph replaces the layout's whole object rather than merging into it,
// hence type, site name and image again here.
export function docsMetadata(lang: Lang): Metadata {
  const t = getDocs(lang);
  const title = t["docs.shell.metaTitle"];
  const description = t["docs.shell.metaDescription"];
  return {
    title,
    description,
    alternates: alternates(lang, "/docs"),
    openGraph: {
      title,
      description,
      type: "website",
      url: localeHref(lang, "/docs"),
      siteName: "Edgepad",
      locale: LANGUAGES[lang].og,
      images: [socialImage(lang)],
    },
  };
}

/** The sidebar of /docs: the ids of lib/nav.ts's DOCS_NAV_IDS, with this language's labels. */
function docsNav(lang: Lang): NavGroup[] {
  const t = getDocs(lang);
  return [
    {
      label: t["docs.shell.groupStart"],
      items: [
        { id: "overview", label: t["docs.shell.navOverview"] },
        { id: "install", label: t["docs.shell.navInstall"] },
        { id: "using", label: t["docs.shell.navUsing"] },
        { id: "settings", label: t["docs.shell.navSettings"] },
        { id: "troubleshooting", label: t["docs.shell.navTroubleshooting"] },
      ],
    },
    {
      label: t["docs.shell.groupReference"],
      items: [
        { id: "decisions", label: t["docs.shell.navDecisions"] },
        { id: "limits", label: t["docs.shell.navLimits"] },
        { id: "history", label: t["docs.shell.navHistory"] },
        { id: "code-signing", label: t["docs.signing.title"] },
        { id: "credits", label: t["docs.shell.navCredits"] },
      ],
    },
  ];
}

export function DocsPage({ lang }: { lang: Lang }) {
  const t = getDocs(lang);
  return (
    <DocsShell
      lang={lang}
      path="/docs"
      groups={docsNav(lang)}
      crumbs={[
        { name: t["docs.shell.crumbHome"], path: localeHref(lang, "/") },
        { name: t["docs.shell.crumbDocs"], path: localeHref(lang, "/docs") },
      ]}
      eyebrow={t["docs.shell.eyebrow"]}
      title={t["docs.shell.title"]}
      intro={md(t["docs.shell.intro"], {
        developers: (text) => (
          <a
            href="/docs/developers"
            hrefLang={lang === "en" ? undefined : "en"}
            className="text-primary decoration-primary/40 hover:decoration-primary rounded-sm font-bold underline underline-offset-4"
          >
            {text}
          </a>
        ),
      })}
    >
      <LegacyHashRedirect from="docs" />
      <ProductSections lang={lang} />
      <UsageSections lang={lang} />
      <ReferenceSections lang={lang} />
    </DocsShell>
  );
}
