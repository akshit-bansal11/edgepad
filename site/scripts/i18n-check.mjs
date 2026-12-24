// Fails when a translation in i18n/<lang>/ has drifted from the English in i18n/en/: a missing or extra key,
// different {placeholders}, or an English string changed since the translation was stamped in i18n/stamps.json.
//   node scripts/i18n-check.mjs               checks (what CI runs)
//   node scripts/i18n-check.mjs --stamp de    records that German was translated from today's English
// Node built-ins only; Node reads the dictionary .ts files itself, so they import nothing at run time.
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { existsSync, readdirSync, readFileSync, writeFileSync } from "node:fs";
import { basename, join } from "node:path";
import process from "node:process";
import { pathToFileURL } from "node:url";

const ROOT = "i18n";
const STAMPS = join(ROOT, "stamps.json");

const stamp = (text) => createHash("sha256").update(text).digest("hex").slice(0, 12);
const placeholders = (text) =>
  (text.match(/\{\w+\}|\]\(\w+\)/g) ?? []).sort().join(" ");

/** What is wrong with [translated], given the [english] strings and the stamps of its translation. */
function problems(english, translated, stamps) {
  const found = [];
  for (const [key, source] of Object.entries(english)) {
    if (!(key in translated)) found.push(`${key}: missing`);
    else if (placeholders(translated[key]) !== placeholders(source)) {
      found.push(`${key}: placeholders differ from English`);
    } else if (stamps[key] !== stamp(source)) {
      found.push(`${key}: English changed since it was translated`);
    }
  }
  for (const key of Object.keys(translated)) {
    if (!(key in english)) found.push(`${key}: not an English string`);
  }
  return found;
}

// The check checks itself, so that it is proven while no translation exists.
assert.deepEqual(problems({ a: "x {n}" }, { a: "y {n}" }, { a: stamp("x {n}") }), []);
assert.equal(problems({ a: "x" }, {}, {}).length, 1);
assert.equal(problems({ a: "x {n}" }, { a: "y" }, { a: stamp("x {n}") }).length, 1);
assert.equal(problems({ a: "x2" }, { a: "y" }, { a: stamp("x") }).length, 1);
assert.equal(problems({}, { b: "y" }, {}).length, 1);

/** A language that is not published may still lack the documentation; a published one may not. */
function required(found, lang, published) {
  return published.includes(lang)
    ? found
    : found.filter((problem) => !/^docs\..*: missing$/.test(problem));
}
assert.equal(required(["docs.a.b: missing"], "de", []).length, 0);
assert.equal(required(["docs.a.b: missing"], "de", ["de"]).length, 1);
assert.equal(required(["hero.title: missing"], "de", []).length, 1);

/** Every string of one language: the default exports of its files, index.ts aside. */
async function strings(lang) {
  const files = readdirSync(join(ROOT, lang), { recursive: true }).filter(
    (file) => file.endsWith(".ts") && basename(file) !== "index.ts",
  );
  const all = {};
  for (const file of files) {
    const loaded = await import(pathToFileURL(join(ROOT, lang, file)).href);
    Object.assign(all, loaded.default);
  }
  return all;
}

const english = await strings("en");
assert.ok(Object.keys(english).length > 0, "no English strings found");
const stamps = existsSync(STAMPS) ? JSON.parse(readFileSync(STAMPS, "utf8")) : {};

const flag = process.argv.indexOf("--stamp");
if (flag !== -1) {
  const lang = process.argv[flag + 1];
  if (!lang) throw new Error("--stamp needs a language folder, such as de");
  stamps[lang] = Object.fromEntries(
    Object.entries(english).map(([key, text]) => [key, stamp(text)]),
  );
  writeFileSync(STAMPS, `${JSON.stringify(stamps, null, 2)}\n`);
}

const languages = readdirSync(ROOT, { withFileTypes: true })
  .filter((entry) => entry.isDirectory() && entry.name !== "en")
  .map((entry) => entry.name);
const { TRANSLATED } = await import(pathToFileURL(join(ROOT, "languages.ts")).href);
let failed = false;
for (const lang of TRANSLATED) {
  if (lang !== "en" && !languages.includes(lang)) {
    process.stderr.write(`${lang}: published without a dictionary\n`);
    failed = true;
  }
}
for (const lang of languages) {
  const found = problems(english, await strings(lang), stamps[lang] ?? {});
  for (const problem of required(found, lang, TRANSLATED)) {
    process.stderr.write(`${lang}: ${problem}\n`);
    failed = true;
  }
}
if (failed) process.exit(1);
process.stdout.write(
  `i18n: ${Object.keys(english).length} English strings, ${languages.length} translations\n`,
);
