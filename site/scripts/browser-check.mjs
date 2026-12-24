// Serves out/ with the headers from ../vercel.json and drives the runner's own Chrome over the DevTools protocol:
// no Content-Security-Policy violation or console error, the pages hydrate, and a wrong address gets the 404 page.
// Run after the build, in CI. Node built-ins only (WebSocket is built in), so the site gains no dependency.
import { spawn } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, statSync } from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { extname, join, normalize } from "node:path";
import process from "node:process";
import { setTimeout as sleep } from "node:timers/promises";

const TYPES = {
  ".html": "text/html; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".json": "application/json",
  ".txt": "text/plain; charset=utf-8",
  ".svg": "image/svg+xml",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".webp": "image/webp",
  ".woff2": "font/woff2",
  ".mp4": "video/mp4",
  ".vtt": "text/vtt",
};

const headers = Object.fromEntries(
  JSON.parse(readFileSync("../vercel.json", "utf8"))
    .headers.find((rule) => rule.source === "/(.*)")
    .headers.map((each) => [each.key, each.value]),
);

const isFile = (path) => existsSync(path) && statSync(path).isFile();

// What Vercel does with `cleanUrls`: /docs is docs.html, and anything else unknown is 404.html.
const server = createServer((request, response) => {
  const path = join("out", normalize(new URL(request.url, "http://x").pathname));
  const found = [path, `${path}.html`, join(path, "index.html")].find(isFile);
  const file = found ?? join("out", "404.html");
  response.writeHead(found ? 200 : 404, {
    ...headers,
    "Content-Type": TYPES[extname(file)] ?? "application/octet-stream",
  });
  response.end(readFileSync(file));
});
await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
const origin = `http://127.0.0.1:${server.address().port}`;

const chrome = spawn(
  "google-chrome",
  [
    "--headless=new",
    "--remote-debugging-port=0",
    `--user-data-dir=${mkdtempSync(join(tmpdir(), "chrome-"))}`,
    "about:blank",
  ],
  { stdio: ["ignore", "ignore", "pipe"] },
);

const endpoint = await new Promise((resolve, reject) => {
  let log = "";
  chrome.stderr.on("data", (chunk) => {
    log += chunk;
    const match = /DevTools listening on (\S+)/.exec(log);
    if (match) resolve(match[1]);
  });
  chrome.on("error", reject);
  chrome.on("exit", () => reject(new Error(`Chrome stopped: ${log}`)));
});

const socket = new WebSocket(endpoint);
await new Promise((resolve, reject) => {
  socket.addEventListener("open", resolve);
  socket.addEventListener("error", reject);
});

const waiting = new Map();
let errors = [];
let id = 0;

socket.addEventListener("message", (event) => {
  const message = JSON.parse(event.data);
  const call = waiting.get(message.id);
  if (call) {
    waiting.delete(message.id);
    if (message.error) call.reject(new Error(message.error.message));
    else call.resolve(message.result);
    return;
  }
  const { method, params } = message;
  if (method === "Runtime.exceptionThrown") {
    const { exception, text } = params.exceptionDetails;
    errors.push({ text: exception?.description ?? text });
  } else if (method === "Runtime.consoleAPICalled" && params.type === "error") {
    errors.push({
      text: params.args.map((arg) => arg.value ?? arg.description).join(" "),
    });
  } else if (method === "Log.entryAdded" && params.entry.level === "error") {
    errors.push({ text: params.entry.text, url: params.entry.url });
  }
});

function send(method, params = {}, sessionId = undefined) {
  id += 1;
  socket.send(JSON.stringify({ id, method, params, sessionId }));
  return new Promise((resolve, reject) => waiting.set(id, { resolve, reject }));
}

/** A clean browser profile on [path]; returns `until`, which waits for an expression to be true. */
async function open(path) {
  const { browserContextId } = await send("Target.createBrowserContext");
  await send("Browser.grantPermissions", {
    browserContextId,
    origin,
    permissions: ["clipboardReadWrite", "clipboardSanitizedWrite"],
  });
  const { targetId } = await send("Target.createTarget", {
    url: "about:blank",
    browserContextId,
  });
  const { sessionId } = await send("Target.attachToTarget", {
    targetId,
    flatten: true,
  });
  const tab = (method, params) => send(method, params, sessionId);
  await tab("Runtime.enable");
  await tab("Log.enable");
  await tab("Page.enable");
  await tab("Page.addScriptToEvaluateOnNewDocument", {
    source: `document.addEventListener("securitypolicyviolation", (event) =>
      console.error("CSP violation: " + event.violatedDirective + " " + event.blockedURI));`,
  });
  await tab("Page.bringToFront");
  errors = [];
  await tab("Page.navigate", { url: origin + path });

  const evaluate = async (expression) => {
    const { result } = await tab("Runtime.evaluate", {
      expression,
      returnByValue: true,
      userGesture: true,
    });
    return result.value;
  };
  const until = async (what, expression) => {
    for (let tries = 0; tries < 100; tries += 1) {
      if (await evaluate(expression)) return;
      await sleep(100);
    }
    const seen = errors.map((each) => each.text).join("\n");
    throw new Error(`${path}: ${what} did not happen\n${seen}`);
  };
  const close = () => send("Target.disposeBrowserContext", { browserContextId });
  return { tab, evaluate, until, close };
}

async function check(path, { search = false, copy = false, status = 200 } = {}) {
  const answer = await fetch(origin + path);
  if (answer.status !== status) throw new Error(`${path}: status ${answer.status}`);
  const page = await open(path);
  await page.until(
    "loading",
    `location.pathname === "${path}" && document.readyState === "complete"`,
  );
  await page.until(
    "the payload being read",
    "Boolean(self.__next_f) && self.__next_f.push !== Array.prototype.push",
  );
  await page.until(
    "the theme toggle changing the theme",
    `(() => {
      const button = document.querySelector('button[aria-label^="Colour theme"]');
      if (button?.ariaLabel.startsWith("Colour theme: Light")) return true;
      button?.click();
      return false;
    })()`,
  );
  if (search) {
    await page.until(
      "the search dialog opening",
      `(() => {
        const dialog = document.querySelector('dialog[aria-label="Search the docs"]');
        if (dialog?.open) return true;
        [...document.querySelectorAll('button[aria-haspopup="dialog"]')]
          .find((each) => each.textContent.trim() === "Search")?.click();
        return false;
      })()`,
    );
    await page.evaluate(`document.querySelector("#docs-search-input").focus()`);
    await page.tab("Input.insertText", { text: "Bluetooth" });
    await page.until(
      "search results",
      `document.querySelector("dialog[open]").textContent.includes("Results: ")`,
    );
    await page.evaluate(`document.querySelector("dialog[open]").close()`);
  }
  if (copy) {
    await page.evaluate(
      `document.querySelector('button[aria-label^="Copy "]').click()`,
    );
    await page.until(
      "the copy button reporting a copy",
      `document.querySelector('button[aria-label^="Copy "]').parentElement
        .querySelector('[role="status"]').textContent === "Copied"`,
    );
  }
  await sleep(1000);
  // The 404 page's own response is logged as a failed load; that one is expected.
  const bad = errors.filter((each) => !(status === 404 && each.url === origin + path));
  if (bad.length > 0) {
    throw new Error(`${path}:\n${bad.map((each) => each.text).join("\n")}`);
  }
  process.stdout.write(
    `ok ${path} (${status}${search ? ", search" : ""}${copy ? ", copy" : ""})\n`,
  );
  await page.close();
}

try {
  await check("/");
  await check("/docs", { search: true, copy: true });
  await check("/docs/developers", { search: true, copy: true });
  await check("/planned");
  await check("/no-such-page", { status: 404 });

  // The test-only language build (EDGEPAD_I18N_TEST, every unpublished language): each route serves, under the same policy,
  // says which language and direction it is, and offers the language menu.
  for (const code of process.env.EDGEPAD_I18N_TEST?.split(",") ?? []) {
    for (const path of [`/${code}`, `/${code}/docs`]) {
      await check(path);
      const html = await (await fetch(origin + path)).text();
      const dir = code === "ar" ? "rtl" : "ltr";
      // The tag is cased (pt-BR, zh-Hans); the address is not.
      if (!html.toLowerCase().includes(`<html lang="${code}" dir="${dir}"`)) {
        throw new Error(`${path}: <html> does not say lang="${code}" dir="${dir}"`);
      }
      if (!html.includes(`hrefLang="x-default"`) || !html.includes("<details")) {
        throw new Error(`${path}: no hreflang alternates or no language menu`);
      }
    }
  }

  // The check checks itself: an inline script the policy does not list must be reported.
  const page = await open("/");
  await page.until("loading", `document.readyState === "complete"`);
  await page.evaluate(
    `document.body.appendChild(Object.assign(document.createElement("script"), { text: "0" }))`,
  );
  await sleep(500);
  if (!errors.some((each) => each.text.startsWith("CSP violation: script-src"))) {
    throw new Error(
      "an unlisted inline script was not reported: the policy is not applied",
    );
  }
  process.stdout.write("ok an unlisted inline script is refused\n");
} finally {
  chrome.kill();
  server.close();
  socket.close();
}
