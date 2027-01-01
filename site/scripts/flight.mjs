// Moves each exported page's React Server Components payload (the inline `self.__next_f.push` scripts) into one
// external file under out/_next/static/flight/, named for its sha256, so vercel.json's Content-Security-Policy
// does not need a hash per payload script. Run after `next build`, before csp-hashes.mjs. Node built-ins only.
//
// The one <script src> it writes is a plain parser-blocking one, where the payload was: it runs before
// DOMContentLoaded, which is when Next closes the payload stream, and Next's client reads what was pushed both
// before and after its own chunks started.
import { createHash } from "node:crypto";
import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { pages } from "./csp-hashes.mjs";

const OUT = "out";
const PUBLIC = "/_next/static/flight";
const PAYLOAD = "self.__next_f.push(";

/** The inline scripts that stay in the page, and are hashed. Anything else stops the build. */
const KEPT = [
  // next-themes: sets the theme class before first paint.
  (body) => body.startsWith("((") && body.includes("prefers-color-scheme"),
  // Turbopack's list of the chunks the page needs.
  (body) => body.startsWith('(globalThis["TURBOPACK"]'),
  // Creates the queue the payload is pushed to.
  (body) => body === "(self.__next_f=self.__next_f||[]).push([0])",
  // The landing page's introduction (components/landing/intro.tsx): skips a repeat visit.
  (body) => body.includes('"ep-intro"'),
];

mkdirSync(join(OUT, "_next/static/flight"), { recursive: true });

for (const file of pages(OUT)) {
  const html = readFileSync(file, "utf8");
  const payload = [];
  for (const match of html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script\b[^>]*>/gi)) {
    const [whole, attributes, body] = match;
    // JSON-LD is data: it never runs, so the policy needs no hash for it.
    if (/\bsrc=|application\/ld\+json/i.test(attributes)) continue;
    if (body.startsWith(PAYLOAD)) {
      payload.push({ body, start: match.index, end: match.index + whole.length });
    } else if (!KEPT.some((known) => known(body))) {
      throw new Error(`${file}: unknown inline script: ${body.slice(0, 120)}`);
    }
  }
  if (payload.length === 0) throw new Error(`${file}: no payload script found`);
  // Moving a script past markup or another script would change when it runs.
  if (payload.some((each, i) => i > 0 && each.start !== payload[i - 1].end)) {
    throw new Error(`${file}: the payload scripts are no longer next to each other`);
  }

  const source = `${payload.map((each) => each.body).join(";\n")}\n`;
  const name = `${createHash("sha256").update(source).digest("hex")}.js`;
  writeFileSync(join(OUT, "_next/static/flight", name), source);
  const before = html.slice(0, payload[0].start);
  const after = html.slice(payload[payload.length - 1].end);
  writeFileSync(file, `${before}<script src="${PUBLIC}/${name}"></script>${after}`);
}
