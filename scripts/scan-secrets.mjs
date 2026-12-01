// Fails when a tracked file holds something shaped like a live credential: a private key block, or a token in
// the format a service issues (GitHub, AWS, Google, Slack, Stripe, Anthropic). Node built-ins only, so CI needs
// nothing installed. Run from the repository root: node scripts/scan-secrets.mjs
import { execFileSync } from "node:child_process";
import { readFileSync } from "node:fs";
import process from "node:process";

const PATTERNS = [
  ["private key block", /-----BEGIN (?:RSA |EC |DSA |OPENSSH |PGP )?PRIVATE KEY(?: BLOCK)?-----/],
  ["GitHub token", /\b(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{50,})\b/],
  ["AWS access key id", /\bAKIA[0-9A-Z]{16}\b/],
  ["Google API key", /\bAIza[0-9A-Za-z_-]{35}\b/],
  ["Slack token", /\bxox[abprs]-[0-9A-Za-z-]{10,}\b/],
  ["Stripe live key", /\b(?:sk|rk)_live_[0-9A-Za-z]{20,}\b/],
  ["Anthropic key", /\bsk-ant-[A-Za-z0-9_-]{20,}\b/],
];

const files = execFileSync("git", ["ls-files", "-z"], { encoding: "utf8", maxBuffer: 64 * 1024 * 1024 })
  .split("\0")
  .filter(Boolean);

let found = 0;
for (const file of files) {
  let text;
  try {
    text = readFileSync(file, "utf8");
  } catch {
    continue;
  }
  // A binary file has no readable secrets worth a regex: skip what holds NUL.
  if (text.includes("\0")) continue;
  for (const [name, pattern] of PATTERNS) {
    if (pattern.test(text)) {
      process.stderr.write(`${file}: looks like a ${name}\n`);
      found += 1;
    }
  }
}

if (found > 0) process.exit(1);
process.stdout.write(`No secrets found in ${files.length} tracked files.\n`);
