// Fails when a tracked file holds something shaped like a live credential: a private key block, or a token in
// the format a service issues (GitHub, AWS, Google, Slack, Stripe, Anthropic). Node built-ins only, so CI needs
// nothing installed. Run from the repository root: node scripts/scan-secrets.mjs
// With --history it reads every line ever added in any commit instead (git log --all -p), so a secret that was
// committed and later deleted still fails. That needs the full history: actions/checkout with fetch-depth: 0.
import { execFileSync, spawn } from "node:child_process";
import { readFileSync } from "node:fs";
import process from "node:process";
import { createInterface } from "node:readline";

const PATTERNS = [
  ["private key block", /-----BEGIN (?:RSA |EC |DSA |OPENSSH |PGP )?PRIVATE KEY(?: BLOCK)?-----/],
  ["GitHub token", /\b(?:gh[pousr]_[A-Za-z0-9]{36,}|github_pat_[A-Za-z0-9_]{50,})\b/],
  ["AWS access key id", /\bAKIA[0-9A-Z]{16}\b/],
  ["Google API key", /\bAIza[0-9A-Za-z_-]{35}\b/],
  ["Slack token", /\bxox[abprs]-[0-9A-Za-z-]{10,}\b/],
  ["Stripe live key", /\b(?:sk|rk)_live_[0-9A-Za-z]{20,}\b/],
  ["Anthropic key", /\bsk-ant-[A-Za-z0-9_-]{20,}\b/],
];

// Writes a line for each pattern the text holds, "<subject> like a <name>", and returns how many it wrote.
function report(text, subject) {
  let found = 0;
  for (const [name, pattern] of PATTERNS) {
    if (pattern.test(text)) {
      process.stderr.write(`${subject} like a ${name}\n`);
      found += 1;
    }
  }
  return found;
}

function scanTracked() {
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
    found += report(text, `${file}: looks`);
  }

  if (found > 0) process.exit(1);
  process.stdout.write(`No secrets found in ${files.length} tracked files.\n`);
}

// Streams the patch text line by line, so a long history never has to fit in memory at once.
async function scanHistory() {
  // A merge is shown against its first parent, so a line added while resolving a conflict is scanned too.
  const args = ["log", "--all", "-p", "--diff-merges=first-parent", "--no-color", "--no-ext-diff", "--format=commit %H"];
  const git = spawn("git", args, { stdio: ["ignore", "pipe", "inherit"] });
  const lines = createInterface({ input: git.stdout, crlfDelay: Number.POSITIVE_INFINITY });
  let commit = "";
  let commits = 0;
  let found = 0;
  // Only lines inside a hunk are content: the "+++ b/file" header comes before the first "@@", so an added line
  // that itself starts with "++" is still scanned.
  let inHunk = false;
  for await (const line of lines) {
    if (line.startsWith("commit ")) {
      commit = line.slice(7, 19);
      commits += 1;
      inHunk = false;
      continue;
    }
    if (line.startsWith("diff ")) inHunk = false;
    else if (line.startsWith("@@")) inHunk = true;
    if (!inHunk || !line.startsWith("+")) continue;
    found += report(line, `commit ${commit}: an added line looks`);
  }
  const code = await new Promise((resolve) => git.on("close", resolve));
  if (code !== 0) {
    process.stderr.write(`git log exited with ${code}\n`);
    process.exit(1);
  }
  if (found > 0) process.exit(1);
  process.stdout.write(`No secrets found in the added lines of ${commits} commits.\n`);
}

if (process.argv.includes("--history")) await scanHistory();
else scanTracked();
