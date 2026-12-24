import path from "node:path";
import type { NextConfig } from "next";
import { PUBLISHED } from "./i18n/languages";

const config: NextConfig = {
  // Every page is prerendered and nothing is read at request time, so the site ships
  // as plain static files: no Next.js runtime, no serverless functions, and it can be
  // hosted anywhere that serves a directory.
  output: "export",

  // Pages are served without a trailing slash (cleanUrls in vercel.json); canonicals and the sitemap match.
  trailingSlash: false,

  // app/[lang] counts as pages only while a language besides English is published: a static export refuses a
  // dynamic route with no addresses.
  pageExtensions: PUBLISHED.length > 1 ? ["lang.tsx", "tsx", "ts"] : ["tsx", "ts"],

  // Two root layouts (English, and one per language) leave no layout to hang a 404 on: app/global-not-found.tsx.
  experimental: { globalNotFound: true },

  // A fixed build id, so the inline scripts are the same on every build and their hashes in vercel.json (see
  // scripts/csp-hashes.mjs) stay put until the content they carry changes.
  generateBuildId: () => "edgepad",

  // This app lives inside the edgepad monorepo and reads ../protocol/*.txt during the
  // build. Naming the repository root stops Next inferring a different workspace root
  // and warning about it.
  outputFileTracingRoot: path.resolve(process.cwd(), ".."),
};

export default config;
