import type { Metadata, Viewport } from "next";
import { JetBrains_Mono, Lato } from "next/font/google";
import { MotionProvider } from "@/components/motion-provider";
import { ThemeProvider } from "@/components/theme-provider";
import { getDictionary } from "@/i18n/dictionaries";
import { LANGUAGES, type Lang } from "@/i18n/languages";
import { localeHref } from "@/i18n/routing";
import { SITE, SOCIAL_IMAGE } from "@/lib/nav";
import "@/app/globals.css";

/*
  Edgepad 2.0 sets every piece of text in Lato, in three weights: 400 for reading, 700
  for labels and buttons, 900 for titles. JetBrains Mono stays for what really is code:
  commands, byte tables, protocol ids.

  `subsets` only picks what is preloaded. The latin-ext files Polish and Turkish need are
  declared by unicode-range and fetched only by a page that draws those letters. Scripts
  Lato has no glyphs for get system fonts in app/globals.css.
*/
const sans = Lato({
  subsets: ["latin"],
  weight: ["400", "700", "900"],
  variable: "--font-sans-family",
  display: "swap",
});

const mono = JetBrains_Mono({
  subsets: ["latin"],
  variable: "--font-mono-family",
  display: "swap",
  // Mono is never in the first viewport, so it is fetched when used, not preloaded.
  preload: false,
});

/** The social card, described in the page's language. */
export function socialImage(lang: Lang) {
  return { ...SOCIAL_IMAGE, alt: getDictionary(lang)["meta.imageAlt"] };
}

/** What both root layouts export as their metadata. */
export function rootMetadata(lang: Lang): Metadata {
  const t = getDictionary(lang);
  return {
    // Every relative URL in metadata (Open Graph, canonical) resolves against this.
    metadataBase: new URL(SITE),
    // The landing page's title is the default; the docs page overrides it. The
    // canonical link is each page's own, so a future page never inherits "/" by accident.
    title: t["meta.title"],
    description: t["meta.description"],
    applicationName: "Edgepad",
    authors: [{ name: "akshit-bansal11" }],
    openGraph: {
      title: t["meta.title"],
      description: t["meta.ogDescription"],
      type: "website",
      url: localeHref(lang, "/"),
      siteName: "Edgepad",
      locale: LANGUAGES[lang].og,
      images: [socialImage(lang)],
    },
    twitter: {
      card: "summary_large_image",
      images: [socialImage(lang)],
    },
  };
}

export const viewport: Viewport = {
  // A meta tag cannot read a CSS variable, so these two are the --ground values from
  // app/globals.css and move with them.
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#f2f3f7" },
    { media: "(prefers-color-scheme: dark)", color: "#0e0f12" },
  ],
};

/** <html> and <body>, shared by every root layout and the 404 page. */
export function RootDocument({
  lang,
  children,
}: Readonly<{ lang: Lang; children: React.ReactNode }>) {
  const { tag, dir } = LANGUAGES[lang];
  return (
    <html lang={tag} dir={dir} suppressHydrationWarning>
      <body className={`${mono.variable} ${sans.variable} font-sans`}>
        <ThemeProvider
          attribute="class"
          defaultTheme="system"
          enableSystem
          disableTransitionOnChange
        >
          <MotionProvider>{children}</MotionProvider>
        </ThemeProvider>
      </body>
    </html>
  );
}
