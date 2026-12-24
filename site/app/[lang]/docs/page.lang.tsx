import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { DocsPage, docsMetadata } from "@/components/docs-page";
import { isLang } from "@/i18n/languages";

type Props = { params: Promise<{ lang: string }> };

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const { lang } = await params;
  return isLang(lang) ? docsMetadata(lang) : {};
}

export default async function Page({ params }: Props) {
  const { lang } = await params;
  if (!isLang(lang)) notFound();
  return <DocsPage lang={lang} />;
}
