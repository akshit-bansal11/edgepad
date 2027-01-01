# Edgepad website

Three routes, built from the repository they document: a landing page at `/`, the user
documentation at `/docs`, and the developer documentation at `/docs/developers`.

**Live at [getedgepad.com](https://getedgepad.com).** Deployed to Vercel from the repository root (not from `site/`), because the build reads `../protocol/*.txt` — see _Hosting_ below.

It is **not** part of either app's quality gate: `scripts/check.ps1` covers the Android, shared core, Windows, Linux and Mac apps and not `site/`. Its own gate and build run in `.github/workflows/site.yml` on every push and pull request that touches `site/` or `protocol/`.

## Running it

```bash
cd site
npm install
npm run dev        # http://localhost:3000
```

## The quality gate

One command, three tools, in this order. It exits non-zero on any finding.

```bash
npm run check      # Biome (format + import order + lint) -> ESLint -> tsc
npm run check:ci   # the same, non-mutating: fails on unformatted code
```

`check` writes, because fixing your own formatting is useful. `check:ci` must not write to a branch, so it fails instead of quietly reformatting a pull request. That is the same split `scripts/check.ps1` uses for the two apps.

| Tool       | Owns                                           | Command                 |
| ---------- | ---------------------------------------------- | ----------------------- |
| **Biome**  | Formatting, import order, general JS/TS lint   | `biome check --write .` |
| **ESLint** | React hooks, JSX, accessibility, Next.js rules | `eslint .`              |
| **tsc**    | Type checking                                  | `tsc --noEmit`          |

Individually: `npm run format`, `npm run lint`, `npm run typecheck`.

**The split is deliberate and the overlap is switched off.** Biome and ESLint can both lint JavaScript, and left alone they fight over the same lines. Biome formats and organises imports; ESLint ships no stylistic rules at all (they left ESLint core), so no `eslint-config-prettier` layer is needed. Biome's two React-hook rules (`useExhaustiveDependencies`, `useHookAtTopLevel`) are turned **off** in `biome.json` because `eslint-config-next` already carries `eslint-plugin-react-hooks`.

Two rules in `biome.json` encode project rules rather than defaults: `noExplicitAny` is an error, and `noConsole` is an error that allows `warn` and `error` only.

**Accessibility is checked twice, on purpose.** Biome has a11y rules and `eslint-config-next` brings `jsx-a11y`. They overlap, so some findings are reported by both. That is noisier than switching one off, and switching one off is not a trade worth making for accessibility.

**Stylelint is not used.** With Tailwind 4 nearly all styling lives in `className` attributes; the site has one CSS file of about 170 lines, so Stylelint would guard almost nothing. Biome's CSS formatter and linter are also disabled, because Tailwind 4's `@theme`, `@custom-variant` and `@layer` at-rules are not something an untested CSS parser should be let loose on. `app/globals.css` is formatted by hand.

Node 26.15.1 or later (Active LTS; Node 20 and 18 are past end of security support). CI builds on Node 26.15.1.

### About `.editorconfig`

`site/.editorconfig` adds to the repository root one and does not replace it. The root sets `indent_size = 4` for `[*]`, which is right for Kotlin and C# and wrong here. Biome reads editorconfig, so without that local override it would reformat the entire site to 4-space indents on its first run.

```bash
npm run build      # next build, kept out of the gate
```

## It must be built from inside the repository

`lib/protocol.ts` reads `../protocol/frames.txt` and `../protocol/actions.txt` at build time — the same two golden fixtures both the Kotlin and the C# test suites read at run time. The frame table, the byte table, and the action, control, TEXT-kind, PAD_STATUS and gamepad-button tables on the page are all generated from them.

That is deliberate. A hand-typed copy of those tables would be a third place the protocol is written down, and nothing would check it. As it stands the site cannot drift from the two apps: if a fixture gains a frame, the page grows a row.

The merge is left-joined **from the fixture**. Prose (what a frame means, what an action does) lives in `lib/protocol.ts` because it cannot come from a fixture, and a row that exists in the fixture with no prose fails the build. Prose describing a frame no fixture covers is surfaced on the page as a drift warning.

If the fixtures cannot be parsed at all, `assertParsed` throws and the build fails. A protocol page that renders an empty protocol table would be worse than no page.

## Structure

```
app/
  (en)/               the English root layout and pages, at /, /docs, /docs/developers, /planned
  [lang]/             the same home page and user guide for other languages (*.lang.tsx)
  global-not-found.tsx  the 404 page
i18n/                 languages, dictionaries (en/) and address helpers; see docs/i18n/README.md
  globals.css         the palette and the two font variables
  robots.ts, sitemap.ts   written to robots.txt and sitemap.xml at build
lib/
  protocol.ts         reads and parses ../protocol/*.txt  (the only non-trivial logic)
  nav.ts              the table of contents; every id must exist as a section anchor
  utils.ts            cn()
components/
  sections/           the documentation itself, in four files
  ui/                 shadcn primitives and Magic UI components (see below)
  home-page.tsx       the landing page: hero, features, how it works, limits, install
  docs-page.tsx       the user guide, composed from sections/
  root-document.tsx   fonts, metadata, theme provider
  section.tsx         Section, Sub, P, Note, C
  toc.tsx             sidebar with an IntersectionObserver scroll-spy
  flow-diagram.tsx    the two-column architecture map
  landing/            what only the landing page uses: the logo introduction, the hero's
                      3D dial (a 2D canvas, no library), the scroll and pointer driver, its CSS
  landing/phone-demo/ a working model of the phone and the laptop it drives
  site-header.tsx     shared; `variant` picks the landing menu or the table of contents
  site-footer.tsx     shared
  legacy-hash-redirect.tsx   see below
```

### Anchors that used to live at `/`

Every documentation anchor — `#protocol`, `#install`, `#architecture` and the rest —
was on `/` before the landing page existed. A static export has no server to redirect
them with, so `components/legacy-hash-redirect.tsx` does it on the client: on the
landing page, a hash that appears in `ALL_NAV_IDS` is forwarded to `/docs#<id>` with
`location.replace`, which leaves no history entry to bounce back to and lets the
browser scroll to the anchor itself on the new document.

The allowlist is the table of contents, so a link only leaves the landing page when it
names a section that really is on the other one. The landing page's own three anchors
(`#features`, `#how`, `#get`) are deliberately named nothing in that list — reusing
`#install` on both routes would make the redirect ambiguous.

## Design notes

Near charcoal and a cool off-white, one blue, large type, full width.

**Palette.** The site's own greys (`#121417` dark, `#F5F6F8` light) and the app's blue (`#0068D6` light, `#4DA3FF` dark), kept for the one main action, links and live parts, mapped onto shadcn's CSS variables in `app/globals.css`. `--band` is a full-width section's ground; `--deep` is the one blue section, the install block. The measured contrast ratios are in the stylesheet's header comment.

**Type.** Lato in 400, 700 and 900, sentence case everywhere, no letter-spaced capitals. JetBrains Mono only for what really is code: commands, byte tables, protocol ids.

**Motion.** The landing page ships no animation library: CSS (transform, opacity, stroke-dashoffset), one canvas, and one small driver (`landing/reveal.tsx`) that hides a block only if it is below the fold, so nothing is invisible without JavaScript. It also sets `--p` on scroll scenes (the demo standing up in 3D, the pinned sideways feature rail) and leans cards towards a mouse. Looping art runs only while on screen. The logo introduction plays once per tab session, is skipped by a button or Escape, and is never shown under reduced motion; its inline script is listed in `scripts/flight.mjs`. The documentation still uses `motion` (`Reveal`, the copy button), wrapped in `MotionProvider` by `docs-shell.tsx`. Durations are the `--duration-*` tokens in `app/globals.css`. Reduced motion is handled **in CSS**, never by rendering different markup: the server cannot know the preference.

**Glass and backgrounds.** `.glass` is a lit, see-through pane behind its content. Only the floating `.glass-lens` ones blur, for the sake of weak GPUs, and in Chromium on more than four cores they also bend the page through the `#liquid` filter, whose map is `public/liquid-map.svg`. Patterns and ruler rings are CSS gradients, not images. Reduced transparency turns the panes solid.

**Theme toggle.** `next-themes` with `attribute="class"`, three states (light / dark / system). The dark variant follows the class rather than the media query, so the toggle wins over the OS in both directions. A press that changes what is seen opens the new theme as a circle from the button (View Transitions); it is instant under reduced motion or without the API.

## Two things done by hand

**The older shadcn primitives were written into `components/ui/` by hand** (button, badge, tabs, accordion, table), because this project was first scaffolded without a network install step, and they were restyled for 2.0 in place. Everything added since came from the CLI:

```bash
npx shadcn@latest add card
```

`components.json` registers the `@magicui` namespace, so `npx shadcn@latest add @magicui/<name>` works from here. Installed components are then owned code: `card.tsx` came out of the CLI importing `cn` from an npm package called `cn`, which was removed and the import pointed at `@/lib/utils`.

**Versions in `package.json` are pinned exactly**, read from the npm registry rather than from memory. Two pins are deliberately behind `latest`, and both are load-bearing:

- **`eslint` is pinned to `9.39.5`, not `10.x`.** `eslint-config-next@16.3.5` declares a peer range of `>=9.0.0`, but the `eslint-plugin-react@7.37.5` it bundles calls a context API that ESLint 10 removed. On ESLint 10 every lint run dies with `contextOrFilename.getFilename is not a function` before reporting anything. Do not bump ESLint until `eslint-config-next` ships a plugin set that supports 10.
- **`typescript` is pinned to `5.9.3`, not `7.0.2`.** TypeScript 7 is the new native port. 5.9.3 is what this project was verified against; 7 may well work, but nothing here has run under it.

Both are safe to revisit — just run `npm run check` after.

## Content sources

Everything on both pages traces to something in this repository:

| Section                                                     | Source                                                       |
| ----------------------------------------------------------- | ------------------------------------------------------------ |
| What Edgepad is, install, using it                          | `README.md`                                                  |
| The split, transport, architecture, threads                 | `docs/ARCHITECTURE.md`                                       |
| Wire protocol, actions and controls                         | `protocol/*.txt` (generated) and `docs/PROTOCOL.md`          |
| Security and trust                                          | `SECURITY.md`, `docs/PROTOCOL.md`, `CHANGELOG.md`            |
| Repository layout, prerequisites, gate, tests, contributing | `CONTRIBUTING.md`, `scripts/check.ps1`, `.github/workflows/` |
| Version history                                             | `CHANGELOG.md`                                               |
| The landing page, end to end                                | `README.md`, and the four section files it summarises        |

Two project rules, kept on purpose:

- **Latency figures come only from the app's own round-trip readout on real devices.** The ones on the docs page were read on 17 December 2026 with one Android 13 phone and one Windows laptop. Replace them only with new readings.
- **Nothing is invented to fill a section.** Where something is unverified or not built, the site says so — see the _Known limits_ section, which labels each entry `not built`, `unverified` or `accepted`.

## Hosting

Live at [getedgepad.com](https://getedgepad.com), on Vercel, in a project named `edgepad`.
`vercel.json` 308s `edgepad-docs.vercel.app` to it whenever that host is attached to the
project, because Edgepad.exe through 3.0.1 has that address in its tray menu; releases up
to 3.4.0 link `edgepad.vercel.app` instead. `cleanUrls` there is what makes `/docs` serve
`docs.html` from the export.

The site is a **static export** (`output: "export"` in `next.config.ts`): every page is
prerendered and nothing is read at request time, so it ships as plain files with no
Next.js runtime and no serverless functions. It would serve just as well from GitHub
Pages or any static host.

It deploys from the **repository root**, not from `site/`. That is deliberate:
`lib/protocol.ts` reads `../protocol/*.txt` at build time, so a deploy rooted at `site/`
cannot see the fixtures and the build fails — loudly, by design. The root `vercel.json`
therefore runs the build inside `site/` and points Vercel at `site/out`, and
`.vercelignore` keeps the two apps, their build output and the demo's render workspace
out of the upload.

**Response headers** come from `vercel.json` too, since a static export has no server of
its own to send them: a Content-Security-Policy, `nosniff`, a referrer policy and a
Permissions-Policy that switches off the device APIs the site never asks for. The CSP
allows only this origin for everything, and nothing may frame the site. One part of it
is loose on purpose: `style-src` allows `'unsafe-inline'` because React writes `style`
attributes (the entrance animations, the beams, Radix's accordion heights), and a static
export has no server to issue a nonce. `script-src` has no `'unsafe-inline'`: it lists a
sha256 hash for each inline script left in the pages: next-themes' no-flash theme script,
Turbopack's chunk list and the line that creates the React Server Components queue. The payload
itself is not inline: `scripts/flight.mjs` moves each page's `self.__next_f.push` scripts into
`/_next/static/flight/<sha256>.js`, loaded by one parser-blocking `<script src>` where they were,
so the header does not grow with the number of pages. The build fails on a page with no payload,
on an inline script it does not know, and on a header over 16 KB. `npm run build` regenerates
the hashes with `scripts/csp-hashes.mjs`, CI fails when the committed `vercel.json` differs, and
`scripts/browser-check.mjs` then loads the pages under that header in Chrome. No script
comes from anywhere but this origin, and the site fetches nothing from any other.
`vercel.json` also sends Strict-Transport-Security itself. The CSP is hash-based and has no `strict-dynamic`, unlike the nonce-based CSP the house rules (SEC-15) ask for, because a static export has no server to issue a fresh nonce per response; JSON cannot carry a comment, so the reason is recorded here.
A new external resource (a font, an embed, an analytics script) has to be added to
the policy or the browser will block it.

```bash
vercel deploy --prod     # from the repository root
npm run preview          # or serve the export locally from site/
```
