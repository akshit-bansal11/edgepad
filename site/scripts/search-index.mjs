// Builds out/search-index.json (and search-index.<lang>.json for each other published
// language) after `next build`: one chunk per documented section and per sub-heading, as
// plain text. Node built-ins only, so the site gains no dependency. A file is fetched by
// components/docs-search.tsx the first time the dialog opens.
import { readFileSync, writeFileSync } from "node:fs";
import process from "node:process";

import { PUBLISHED } from "../i18n/languages.ts";

// `output: "export"` without trailingSlash writes each route as <route>.html.
const ENGLISH_ONLY = [
  { file: "out/docs/developers.html", path: "/docs/developers" },
  { file: "out/planned.html", path: "/planned" },
];
const MAX_TEXT = 1500;
const ENTITIES = {
  amp: "&",
  lt: "<",
  gt: ">",
  quot: '"',
  apos: "'",
  nbsp: " ",
};

function decode(s) {
  return s.replace(/&(?:#x([0-9a-f]+)|#(\d+)|([a-z]+));/gi, (whole, hex, dec, name) => {
    if (hex) return String.fromCodePoint(Number.parseInt(hex, 16));
    if (dec) return String.fromCodePoint(Number.parseInt(dec, 10));
    return ENTITIES[name.toLowerCase()] ?? whole;
  });
}

/** Tags out, entities decoded, whitespace collapsed. */
export function plain(html) {
  const bare = html
    .replace(/<(script|style|template)\b[\s\S]*?<\/\1>/gi, " ")
    .replace(/<[^>]*>/g, " ");
  return decode(bare).replace(/\s+/g, " ").trim();
}

/** The contents list built into a page gives each section id its group name. */
export function groupsOf(html) {
  const out = new Map();
  const blocks = html.matchAll(
    /<p class="label [^"]*">([^<]*)<\/p><ul[^>]*>([\s\S]*?)<\/ul>/g,
  );
  for (const [, group, items] of blocks) {
    for (const [, id] of items.matchAll(/href="#([^"]+)"/g)) out.set(id, decode(group));
  }
  return out;
}

/** html -> [{ u, t, g, x }]: a chunk per section, split further at each <h3 id>. */
export function chunk(html, path, groups) {
  const chunks = [];
  for (const part of html.split(/<section id="/).slice(1)) {
    const id = part.slice(0, part.indexOf('"'));
    const group = groups.get(id) ?? "";
    const title = plain(/<h2\b[\s\S]*?<\/h2>/.exec(part)?.[0] ?? id);
    const pieces = part.split(/<h3 id="/);
    const push = (anchor, heading, body) => {
      const x = plain(body).slice(0, MAX_TEXT);
      if (x) chunks.push({ u: `${path}#${anchor}`, t: heading, g: group, x });
    };
    push(id, title, pieces[0]);
    for (const sub of pieces.slice(1)) {
      const anchor = sub.slice(0, sub.indexOf('"'));
      const h3 = /<h3\b[\s\S]*?<\/h3>/.exec(`<h3 id="${sub}`)?.[0];
      const heading = plain(h3 ?? anchor);
      push(anchor, `${title}: ${heading}`, sub);
    }
  }
  return chunks;
}

if (process.argv[1]?.endsWith("search-index.mjs")) {
  for (const lang of PUBLISHED) {
    const docs =
      lang === "en"
        ? { file: "out/docs.html", path: "/docs" }
        : { file: `out/${lang}/docs.html`, path: `/${lang}/docs` };
    const index = [docs, ...ENGLISH_ONLY].flatMap(({ file, path }) => {
      const html = readFileSync(file, "utf8");
      return chunk(html, path, groupsOf(html));
    });
    if (index.length === 0 || index.some((entry) => !entry.g)) {
      console.error(`search-index: ${lang}: no sections or no groups; markup changed?`);
      process.exit(1);
    }
    const name = lang === "en" ? "search-index" : `search-index.${lang}`;
    writeFileSync(`out/${name}.json`, JSON.stringify(index));
  }
}
