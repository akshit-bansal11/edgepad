import type { MetadataRoute } from "next";
import { SITE } from "@/lib/nav";

// A static export has no server to answer at request time, so the file is written at build.
export const dynamic = "force-static";

export default function robots(): MetadataRoute.Robots {
  // 2026-12-15, owner decision: AI training crawlers are blocked; search and everyone else stay allowed.
  return {
    rules: [
      { userAgent: "*", allow: "/" },
      { userAgent: ["GPTBot", "ClaudeBot", "CCBot", "Google-Extended"], disallow: "/" },
    ],
    sitemap: `${SITE}/sitemap.xml`,
  };
}
