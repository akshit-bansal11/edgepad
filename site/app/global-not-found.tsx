import type { Metadata } from "next";
import Link from "next/link";
import { RootDocument, rootMetadata } from "@/components/root-document";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { Button } from "@/components/ui/button";

export { viewport } from "@/components/root-document";

// The page skips every layout, so it carries the document and the site's metadata itself.
export const metadata: Metadata = {
  ...rootMetadata("en"),
  title: "Page not found",
  description:
    "That page does not exist. Go back to the Edgepad home page or the documentation.",
  robots: { index: false },
};

export default function GlobalNotFound() {
  return (
    <RootDocument lang="en">
      <div className="min-h-dvh">
        <SiteHeader />
        <main id="main" className="mx-auto max-w-[80rem] px-4 py-20 md:px-6">
          <p className="text-primary mb-2 text-[0.9375rem] font-bold">404</p>
          <h1 className="max-w-[20ch] text-[clamp(2.5rem,1.6rem+3.6vw,3.75rem)] leading-[1.04] font-black tracking-[-0.025em]">
            That page is not here.
          </h1>
          <p className="text-dim mt-5 max-w-[56ch] text-base leading-relaxed md:text-lg">
            The address may be mistyped or out of date. These are the places that exist.
          </p>
          <div className="mt-8 flex flex-wrap items-center gap-3">
            <Button asChild>
              <Link href="/">Home</Link>
            </Button>
            <Button asChild variant="outline">
              <Link href="/docs">Documentation</Link>
            </Button>
            <Button asChild variant="outline">
              <Link href="/#get">Download</Link>
            </Button>
          </div>
        </main>
        <SiteFooter />
      </div>
    </RootDocument>
  );
}
