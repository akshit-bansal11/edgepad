// Serves out/ with the headers from ../vercel.json and drives the runner's own Chrome over the DevTools protocol:
// no Content-Security-Policy violation or console error, the pages hydrate, and a wrong address gets the 404 page.
// Run after the build, in CI. Node built-ins only (WebSocket is built in), so the site gains no dependency.
import { spawn } from "node:child_process";
import {
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  statSync,
  writeFileSync,
} from "node:fs";
import { createServer } from "node:http";
import { tmpdir } from "node:os";
import { extname, join, normalize } from "node:path";
import process from "node:process";
import { setTimeout as sleep } from "node:timers/promises";
import { LANGUAGES, TRANSLATED } from "../i18n/languages.ts";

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
async function open(path, width = 1280) {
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
  await tab("Emulation.setDeviceMetricsOverride", {
    width,
    height: 800,
    deviceScaleFactor: 1,
    mobile: width < 500,
  });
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
      const button = document.querySelector("button[data-theme-choice]");
      if (button?.dataset.themeChoice === "light") return true;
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
  // Neither beam loops: the hero's has faded out, and the three on the link figure rest past their paths.
  if (path === "/") {
    await page.until(
      "the hero beam coming to rest",
      `getComputedStyle(document.querySelector('[style*="offset-path"]')).opacity === "0"`,
    );
    await page.evaluate(`document.querySelector("#how figure").scrollIntoView()`);
    await page.until(
      "the link beams coming to rest",
      `(() => {
        const beams = [...document.querySelectorAll("#how linearGradient")];
        return beams.length === 3 &&
          beams.every((beam) => [110, -10].includes(parseFloat(beam.getAttribute("x1"))));
      })()`,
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

// The theme button: the circle runs only when the page will look different, the new theme is in place when the
// browser takes its picture, and without View Transitions or with reduced motion the theme still changes.
async function themeFlip() {
  const page = await open("/");
  const toggle = `document.querySelector("button[data-theme-choice]")`;
  await page.until(
    "the theme toggle loading",
    `document.readyState === "complete" && Boolean(self.__next_f) && Boolean(${toggle})`,
  );
  await page.evaluate(`(() => {
    const native = document.startViewTransition.bind(document);
    window.flips = [];
    document.startViewTransition = (change) => {
      const seen = {};
      window.flips.push(seen);
      const transition = native(() => {
        change();
        seen.dark = document.documentElement.classList.contains("dark");
      });
      transition.ready.then(() => {
        seen.circle = document.getAnimations().some((each) => each.animationName === "theme-flip");
        const box = ${toggle}.getBoundingClientRect();
        const hit = document.elementFromPoint(box.x + box.width / 2, box.y + box.height / 2);
        seen.pressable = ${toggle}.contains(hit);
      }, () => {});
      return transition;
    };
  })()`);
  const press = async (choice, dark, flips) => {
    await page.evaluate(`${toggle}.focus(); ${toggle}.click()`);
    await page.until(
      `the ${choice} theme with ${flips} transitions`,
      `${toggle}.dataset.themeChoice === "${choice}" &&
        document.documentElement.classList.contains("dark") === ${dark} &&
        window.flips.length === ${flips} && document.activeElement === ${toggle}`,
    );
  };
  // Headless Chrome prefers light, so system to light changes nothing that is seen.
  await press("light", false, 0);
  await press("dark", true, 1);
  await sleep(1500);
  process.stdout.write(
    `flip: ${await page.evaluate("JSON.stringify(window.flips[0])")}\n`,
  );
  await page.until(
    "the circle from the button, with the new theme in its picture and the button still pressable",
    `window.flips[0].dark === true && window.flips[0].circle === true && window.flips[0].pressable === true`,
  );
  await page.until(
    "the transition ending",
    `!("themeFlip" in document.documentElement.dataset)`,
  );
  await press("system", false, 2);
  await page.until("the light picture", `window.flips[1].dark === false`);
  await press("light", false, 2);
  await page.tab("Emulation.setEmulatedMedia", {
    features: [{ name: "prefers-reduced-motion", value: "reduce" }],
  });
  await press("dark", true, 2);
  await page.tab("Emulation.setEmulatedMedia", { features: [] });
  await page.evaluate(`document.startViewTransition = undefined`);
  await press("system", false, 2);
  await sleep(500);
  if (errors.length > 0) {
    throw new Error(`theme:\n${errors.map((each) => each.text).join("\n")}`);
  }
  process.stdout.write("ok theme toggle\n");
  await page.close();
}

// What the full-page shot cannot show: the header, lazy images and anything past 9000 px, as a visitor sees them.
async function viewportShots(page, code, width) {
  const save = async (part) => {
    await sleep(500);
    const shot = await page.tab("Page.captureScreenshot", {
      format: "jpeg",
      quality: 80,
    });
    writeFileSync(
      `../screenshots/${code}-${part}-${width}.jpg`,
      Buffer.from(shot.data, "base64"),
    );
  };
  const show = (element, block = "start") =>
    page.evaluate(
      `${element}.scrollIntoView({ behavior: "instant", block: "${block}" })`,
    );
  if (width === 1280) {
    const desk = `document.querySelector('img[src*="setup-desk"]')`;
    await show(desk, "center");
    await page.until(
      "the setup photos loading",
      `[...document.querySelectorAll('img[src*="setup-"]')].every((each) => each.complete && each.naturalWidth > 0)`,
    );
    await save("desk");
    return;
  }
  await page.evaluate(`window.scrollTo({ top: 0, behavior: "instant" })`);
  await save("top");
  await show(`document.querySelector("#proof table")`, "center");
  await save("proof");
  await show(`document.querySelector("#get")`);
  await save("get");
  await show(`document.querySelector("footer")`, "end");
  await save("footer");
  const menu = `[...document.querySelectorAll("details")]
    .find((each) => each.querySelector("a[hreflang]") && each.querySelector("summary").offsetParent)`;
  await page.evaluate(`${menu}.open = true`);
  await show(`${menu}.querySelector("a[hreflang]").parentElement`, "nearest");
  await save("menu");
}

try {
  await check("/");
  await check("/docs", { search: true, copy: true });
  await check("/docs/developers", { search: true, copy: true });
  await check("/planned");
  await check("/no-such-page", { status: 404 });
  await themeFlip();

  // Every published language, the home page and the user guide, on a phone and on a laptop: the right language and
  // direction, no sideways scrolling, the language menu opens, and a search in that language finds something.
  const SHOTS = ["ar", "de", "hi", "ja", "ru", "zh-hans"];
  mkdirSync("../screenshots", { recursive: true });
  const sitemap = await (await fetch(`${origin}/sitemap.xml`)).text();
  // Every page that is too wide is reported at once, not one per run.
  const wide = [];
  for (const code of TRANSLATED) {
    const base = code === "en" ? "" : `/${code}`;
    const { tag, dir } = LANGUAGES[code];
    const folder = code === "en" ? "en" : code;
    const { default: words } = await import(`../i18n/${folder}/docs/install.ts`);
    for (const path of [base || "/", `${base}/docs`]) {
      const loc = new RegExp(`<loc>https://[^/<]+${path === "/" ? "/?" : path}</loc>`);
      if (!loc.test(sitemap)) {
        throw new Error(`sitemap.xml: ${path} is missing`);
      }
      for (const width of [360, 1280]) {
        const page = await open(path, width);
        const what = `at ${width} px`;
        await page.until(
          `loading ${what}`,
          `location.pathname === "${path}" && document.readyState === "complete"`,
        );
        await page.until(
          `lang="${tag}" dir="${dir}"`,
          `document.documentElement.lang === "${tag}" && document.documentElement.dir === "${dir}"`,
        );
        await page.until(
          "hreflang for every language and x-default",
          `document.querySelectorAll('link[rel="alternate"][hreflang]').length === ${TRANSLATED.length + 1}`,
        );
        await sleep(500);
        const sideways = await page.evaluate(`(() => {
          if (document.documentElement.scrollWidth <= ${width}) return "";
          return [...document.querySelectorAll("body *")]
            .filter((each) => each.getBoundingClientRect().right > ${width} + 1)
            .slice(0, 12)
            .map((each) => each.tagName + " " + Math.round(each.getBoundingClientRect().right) + " " + each.getAttribute("class"))
            .join("\\n");
        })()`);
        if (sideways) {
          wide.push(`${path} ${what}: scrolls sideways\n${sideways}`);
        }
        await page.until(
          `the language menu opening inside the window ${what}`,
          `(() => {
            const menu = [...document.querySelectorAll("details")]
              .find((each) => each.querySelector("a[hreflang]") && each.querySelector("summary").offsetParent);
            if (!menu) return false;
            if (!menu.open) { menu.querySelector("summary").click(); return false; }
            const links = [...menu.querySelectorAll("a[hreflang]")];
            return links.length >= ${TRANSLATED.length - 1} && links.every((link) => {
              const box = link.getBoundingClientRect();
              return box.left >= 0 && box.right <= ${width};
            });
          })()`,
        );
        await page.until(
          `Escape closing the language menu ${what}`,
          `(() => {
            const menu = document.querySelector("details[open]");
            if (!menu) return true;
            const link = menu.querySelector("a[hreflang]");
            link.focus();
            link.dispatchEvent(new KeyboardEvent("keydown", { key: "Escape", bubbles: true }));
            return !menu.open && document.activeElement === menu.querySelector("summary");
          })()`,
        );
        if (!path.endsWith("/docs")) {
          await page.until(
            `the Proof section fitting ${what}`,
            `[...document.querySelectorAll("#proof, #proof *:not(.sr-only)")].length > 1 &&
              [...document.querySelectorAll("#proof, #proof [data-slot=card]")].every((each) => {
                const box = each.getBoundingClientRect();
                return box.left >= 0 && box.right <= ${width};
              })`,
          );
        }
        await page.evaluate(
          `document.querySelectorAll("details[open]").forEach((each) => { each.open = false; })`,
        );
        if (path.endsWith("/docs")) {
          await page.until(
            `the search dialog opening ${what}`,
            `(() => {
              const dialog = document.querySelector("#docs-search-input")?.closest("dialog");
              if (dialog?.open) return true;
              dialog?.previousElementSibling.click();
              return false;
            })()`,
          );
          await page.evaluate(`document.querySelector("#docs-search-input").focus()`);
          await page.tab("Input.insertText", { text: words["docs.install.title"] });
          await page.until(
            `a search result for "${words["docs.install.title"]}"`,
            `Boolean(document.querySelector("dialog[open] li a"))`,
          );
          await page.evaluate(`document.querySelector("dialog[open]").close()`);
        }
        await sleep(500);
        if (errors.length > 0) {
          const seen = errors.map((each) => each.text).join("\n");
          throw new Error(`${path} ${what}:\n${seen}`);
        }
        if (SHOTS.includes(code)) {
          // Reduced motion, so that sections below the fold are not waiting to be scrolled into view.
          await page.tab("Emulation.setEmulatedMedia", {
            features: [{ name: "prefers-reduced-motion", value: "reduce" }],
          });
          await page.tab("Page.reload", {});
          await sleep(1500);
          const height = await page.evaluate(`document.documentElement.scrollHeight`);
          const shot = await page.tab("Page.captureScreenshot", {
            format: "jpeg",
            quality: 70,
            captureBeyondViewport: true,
            clip: { x: 0, y: 0, width, height: Math.min(height, 9000), scale: 1 },
          });
          const name = `${code}-${path.endsWith("/docs") ? "docs" : "home"}-${width}.jpg`;
          writeFileSync(`../screenshots/${name}`, Buffer.from(shot.data, "base64"));
          if (!path.endsWith("/docs")) await viewportShots(page, code, width);
        }
        process.stdout.write(`ok ${path} ${what}\n`);
        await page.close();
      }
    }
  }
  if (wide.length > 0) throw new Error(wide.join("\n"));

  // What a visitor of an English page downloads: the HTML and the scripts and styles it names.
  process.stdout.write(
    `size header ${Object.entries(headers).reduce((sum, [key, value]) => sum + key.length + value.length + 4, 0)}\n`,
  );
  for (const file of ["index.html", "docs.html"]) {
    const html = readFileSync(join("out", file), "utf8");
    const assets = [...new Set(html.match(/\/_next\/static\/[^"'\\ ]+\.(?:js|css)/g))];
    const bytes = assets.reduce(
      (sum, each) => sum + statSync(join("out", each)).size,
      0,
    );
    process.stdout.write(
      `size ${file} html ${Buffer.byteLength(html)} assets ${bytes}\n`,
    );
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
