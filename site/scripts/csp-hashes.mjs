// Keeps the script-src of the site's Content-Security-Policy (../vercel.json) to the inline scripts the build
// actually emits, as sha256 hashes, so the policy needs no 'unsafe-inline' for scripts. Run after `next build`:
//   node scripts/csp-hashes.mjs          rewrites vercel.json when the hashes changed
//   node scripts/csp-hashes.mjs --check  fails when vercel.json is out of date (what CI runs)
// Node built-ins only. Every page edit that changes an inline script changes a hash, so a site change that
// shows up here has to commit the regenerated vercel.json with it.
import { createHash } from "node:crypto";
import { readdirSync, readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import process from "node:process";

const OUT = "out";
const CONFIG = "../vercel.json";
// Far under the 32,768 characters Vercel's schema allows; reaching it means the hashes are piling up again.
const MAX_HEADER = 16 * 1024;

export function pages(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) return pages(path);
    return entry.name.endsWith(".html") ? [path] : [];
  });
}

/** Bodies of the inline (no src) scripts in [html], found by scanning rather than by regexp. */
function inlineScripts(html) {
  const lower = html.toLowerCase();
  const bodies = [];
  let at = lower.indexOf("<script");
  while (at !== -1) {
    const open = lower.indexOf(">", at);
    if (open === -1) break;
    const close = lower.indexOf("</script", open);
    if (close === -1) break;
    const attributes = lower.slice(at + 7, open);
    const body = html.slice(open + 1, close);
    // A JSON-LD block is data and never runs, so it needs no hash.
    const skipped = /\bsrc=|application\/ld\+json/.test(attributes);
    if (!skipped && body.length > 0) bodies.push(body);
    at = lower.indexOf("<script", close);
  }
  return bodies;
}

/** The sorted, unique 'sha256-...' sources of every inline script in the built pages. */
export function hashes(files) {
  const found = new Set();
  for (const file of files) {
    const html = readFileSync(file, "utf8");
    for (const body of inlineScripts(html)) {
      found.add(`'sha256-${createHash("sha256").update(body).digest("base64")}'`);
    }
  }
  return [...found].sort();
}

/** [policy] with its script-src replaced by 'self' and the given hashes. */
export function withHashes(policy, sources) {
  return policy
    .split(";")
    .map((part) =>
      part.trim().startsWith("script-src")
        ? ` script-src 'self' ${sources.join(" ")}`
        : part,
    )
    .join(";")
    .trim();
}

function main() {
  const config = JSON.parse(readFileSync(CONFIG, "utf8"));
  const header = config.headers
    .flatMap((rule) => rule.headers)
    .find((each) => each.key === "Content-Security-Policy");
  if (!header) throw new Error("vercel.json has no Content-Security-Policy header");
  const sources = hashes(pages(OUT));
  const next = withHashes(header.value, sources);
  if (next.length > MAX_HEADER) {
    throw new Error(
      `Content-Security-Policy is ${next.length} characters, over ${MAX_HEADER}`,
    );
  }
  if (next === header.value) return;
  if (process.argv.includes("--check")) {
    console.error(
      "vercel.json's script-src is out of date. Run `npm run build` in site/ and commit vercel.json.",
    );
    process.exit(1);
  }
  header.value = next;
  writeFileSync(CONFIG, `${JSON.stringify(config, null, 2)}\n`);
  process.stdout.write(`vercel.json: script-src now holds ${sources.length} hashes\n`);
}

if (process.argv[1]?.endsWith("csp-hashes.mjs")) main();
