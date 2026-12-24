import { RootDocument, rootMetadata } from "@/components/root-document";

export { viewport } from "@/components/root-document";

export const metadata = rootMetadata("en");

/** The English pages, at the addresses they have always had. */
export default function EnglishLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return <RootDocument lang="en">{children}</RootDocument>;
}
