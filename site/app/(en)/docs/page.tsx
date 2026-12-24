import { DocsPage, docsMetadata } from "@/components/docs-page";

export const metadata = docsMetadata("en");

export default function Page() {
  return <DocsPage lang="en" />;
}
