import type { Metadata } from "next";
import { DocsShell } from "@/components/docs-shell";
import { LegacyHashRedirect } from "@/components/legacy-hash-redirect";
import { socialImage } from "@/components/root-document";
import { ProductSections } from "@/components/sections/product";
import { ReferenceSections } from "@/components/sections/reference";
import { UsageSections } from "@/components/sections/usage";
import { LANGUAGES, type Lang } from "@/i18n/languages";
import { alternates, localeHref } from "@/i18n/routing";
import { DOCS_NAV } from "@/lib/nav";

/* The documentation's own text is still English in every language. */
const TITLE = "Edgepad documentation";
const DESCRIPTION =
  "The Edgepad user guide: install on Windows, Mac or Linux, pair your phone, use the control surface, settings, troubleshooting and known limits.";

// A page's openGraph replaces the layout's whole object rather than merging into it,
// hence type, site name and image again here.
export function docsMetadata(lang: Lang): Metadata {
  return {
    title: TITLE,
    description: DESCRIPTION,
    alternates: alternates(lang, "/docs"),
    openGraph: {
      title: TITLE,
      description: DESCRIPTION,
      type: "website",
      url: localeHref(lang, "/docs"),
      siteName: "Edgepad",
      locale: LANGUAGES[lang].og,
      images: [socialImage(lang)],
    },
  };
}

export function DocsPage({ lang }: { lang: Lang }) {
  return (
    <DocsShell
      lang={lang}
      path="/docs"
      groups={DOCS_NAV}
      crumbs={[
        { name: "Home", path: localeHref(lang, "/") },
        { name: "Docs", path: localeHref(lang, "/docs") },
      ]}
      eyebrow="Documentation"
      title="Everything Edgepad does, and how."
      intro={
        <>
          Install, pair, use the control surface and fix what goes wrong. Looking for
          the wire protocol, the architecture or the quality gate? That is the{" "}
          <a
            href="/docs/developers"
            className="text-primary decoration-primary/40 hover:decoration-primary rounded-sm font-bold underline underline-offset-4"
          >
            developer documentation
          </a>
          .
        </>
      }
    >
      <LegacyHashRedirect from="docs" />
      <ProductSections />
      <UsageSections />
      <ReferenceSections />
    </DocsShell>
  );
}
