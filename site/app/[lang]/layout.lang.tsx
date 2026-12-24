import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { RootDocument, rootMetadata } from "@/components/root-document";
import { isLang, PUBLISHED } from "@/i18n/languages";

export { viewport } from "@/components/root-document";

/*
  The other languages, at /de, /pt-br and so on. A static export refuses a dynamic route
  with no addresses, so these files end in .lang.tsx: next.config.ts only counts that as
  a page while a language besides English is published.
*/
export const dynamicParams = false;

export function generateStaticParams() {
  return PUBLISHED.filter((lang) => lang !== "en").map((lang) => ({ lang }));
}

type Props = { params: Promise<{ lang: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { lang } = await params;
  return isLang(lang) ? rootMetadata(lang) : {};
}

export default async function LanguageLayout({
  children,
  params,
}: Props & { children: React.ReactNode }) {
  const { lang } = await params;
  if (!isLang(lang)) notFound();
  return <RootDocument lang={lang}>{children}</RootDocument>;
}
