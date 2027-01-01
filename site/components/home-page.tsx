import {
  Activity,
  AppWindow,
  ArrowDown,
  ArrowRight,
  Bell,
  Bluetooth,
  Camera,
  ChartColumn,
  ClipboardCopy,
  Download,
  Gamepad2,
  Gauge,
  History,
  Keyboard,
  Laptop,
  LayoutGrid,
  Link2,
  ListChecks,
  MonitorSmartphone,
  Moon,
  MousePointer2,
  Move,
  Music,
  PenLine,
  PictureInPicture2,
  Play,
  Presentation,
  Send,
  ShieldCheck,
  SlidersHorizontal,
  Smartphone,
  Spline,
  Star,
  Terminal,
  ToggleRight,
  Video,
  Webcam,
} from "lucide-react";
import type { Metadata } from "next";
import Link from "next/link";
import { DemoVideo } from "@/components/demo-video";
import { ExternalLink } from "@/components/external-link";
import { HeroDial } from "@/components/landing/hero-dial";
import { Intro } from "@/components/landing/intro";
import { PhoneDemo } from "@/components/landing/phone-demo";
import { DEMO_KEYS, type DemoText } from "@/components/landing/phone-demo/keys";
import { RevealObserver } from "@/components/landing/reveal";
import { LegacyHashRedirect } from "@/components/legacy-hash-redirect";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { Button } from "@/components/ui/button";
import { getDictionary } from "@/i18n/dictionaries";
import { fill, rich } from "@/i18n/fill";
import { LANGUAGES, type Lang } from "@/i18n/languages";
import { alternates, localeHref } from "@/i18n/routing";
import { LATEST_RELEASE } from "@/lib/nav";
import { DOWNLOADS, RELEASE_VERSION } from "@/lib/release";
import { cn } from "@/lib/utils";
import "@/components/landing/landing.css";

/*
  The landing page in every language. Its text is in i18n/<lang>/; a link's address goes
  through localeHref so it stays in the reader's language where that page exists.
*/
export function homeMetadata(lang: Lang): Metadata {
  return { alternates: alternates(lang, "/") };
}

/**
 * In the order the grid shows them. `group` is the filter pills a card answers to; the
 * "core" six are the ones shown first, as large cards with a moving picture each.
 */
const FEATURES = [
  { id: "dials", Icon: Gauge, group: "core control", art: "dial", tags: [] },
  {
    id: "trackpad",
    Icon: MousePointer2,
    group: "core control",
    art: "finger",
    tags: [],
  },
  {
    id: "screens",
    Icon: MonitorSmartphone,
    group: "core screens",
    art: "screen",
    tags: ["Wi-Fi", "USB"],
  },
  { id: "keyboard", Icon: Keyboard, group: "core control", art: "keys", tags: [] },
  {
    id: "files",
    Icon: Send,
    group: "core sharing",
    art: "files",
    tags: ["Bluetooth", "Wi-Fi", "USB"],
  },
  {
    id: "webcam",
    Icon: Webcam,
    group: "core screens",
    art: "cam",
    tags: ["Windows", "Wi-Fi", "USB"],
  },
  { id: "media", Icon: Music, group: "control", art: null, tags: [] },
  { id: "presenter", Icon: Presentation, group: "control", art: null, tags: [] },
  { id: "gamepad", Icon: Gamepad2, group: "control", art: null, tags: [] },
  { id: "macros", Icon: LayoutGrid, group: "control", art: null, tags: [] },
  { id: "shapes", Icon: Spline, group: "control", art: null, tags: [] },
  { id: "bindings", Icon: SlidersHorizontal, group: "control", art: null, tags: [] },
  { id: "dialStyles", Icon: Gauge, group: "control", art: null, tags: [] },
  { id: "keyboardPad", Icon: MousePointer2, group: "control", art: null, tags: [] },
  { id: "autoKeyboard", Icon: Keyboard, group: "control", art: null, tags: [] },
  { id: "airMouse", Icon: Move, group: "control", art: null, tags: [] },
  {
    id: "floating",
    Icon: PictureInPicture2,
    group: "control",
    art: null,
    tags: ["Android"],
  },
  {
    id: "remote",
    Icon: PictureInPicture2,
    group: "control",
    art: null,
    tags: ["Android"],
  },
  { id: "tile", Icon: ToggleRight, group: "control", art: null, tags: ["Android"] },
  { id: "power", Icon: Moon, group: "control", art: null, tags: [] },
  {
    id: "laptopCamera",
    Icon: Video,
    group: "screens",
    art: null,
    tags: ["Windows", "Wi-Fi", "USB"],
  },
  { id: "annotate", Icon: PenLine, group: "screens", art: null, tags: [] },
  { id: "capture", Icon: Camera, group: "screens", art: null, tags: [] },
  { id: "clipboard", Icon: ClipboardCopy, group: "sharing", art: null, tags: [] },
  { id: "history", Icon: History, group: "sharing", art: null, tags: [] },
  {
    id: "notifications",
    Icon: Bell,
    group: "sharing",
    art: null,
    tags: ["Windows", "Linux"],
  },
  { id: "stats", Icon: ChartColumn, group: "more", art: null, tags: [] },
  { id: "overlays", Icon: AppWindow, group: "more", art: null, tags: [] },
  {
    id: "profiles",
    Icon: ToggleRight,
    group: "more",
    art: null,
    tags: ["Windows", "macOS", "Linux"],
  },
  { id: "live", Icon: Activity, group: "more", art: null, tags: [] },
  { id: "laptops", Icon: Laptop, group: "more", art: null, tags: [] },
  { id: "connected", Icon: Link2, group: "more", art: null, tags: [] },
  { id: "security", Icon: ShieldCheck, group: "more", art: null, tags: [] },
  { id: "uses", Icon: ListChecks, group: "more", art: null, tags: [] },
  { id: "update", Icon: Download, group: "more", art: null, tags: [] },
  { id: "ai", Icon: Terminal, group: "more", art: null, tags: [] },
] as const;

const FILTERS = [
  ["control", "filter.control"],
  ["screens", "filter.screens"],
  ["sharing", "filter.sharing"],
  ["more", "features.more"],
  ["all", "filter.all"],
] as const;

const CORE = FEATURES.filter((feature) => feature.art !== null);
const REST = FEATURES.filter((feature) => feature.art === null);

/** The panes beside the headline: where each hangs, how far it drifts, how it leans. */
const FLOATS = [
  {
    id: "dials",
    Icon: Gauge,
    style: { left: "7%", top: "24%", "--z": "40px", "--r": "-6deg" },
  },
  {
    id: "files",
    Icon: Send,
    style: { left: "12%", top: "58%", "--z": "22px", "--r": "4deg" },
  },
  {
    id: "screens",
    Icon: MonitorSmartphone,
    style: { right: "7%", top: "30%", "--z": "30px", "--r": "5deg" },
  },
  {
    id: "keyboard",
    Icon: Keyboard,
    style: { right: "13%", top: "64%", "--z": "48px", "--r": "-4deg" },
  },
] as const;

const PLATFORMS = ["Android", "Windows", "macOS", "Linux"];

const FILE_LINK = "font-bold underline break-words";

const STEPS = ["pair", "send", "report"] as const;

const LIMITS = [
  "link",
  "testing",
  "release",
  "system",
  "requirements",
  "unsigned",
  "gamepad",
  "elevated",
] as const;

/** Chapter starts in seconds, from the narration timings the demo was rendered with. */
const CHAPTERS = [
  { at: 0, id: "what" },
  { at: 20, id: "surface" },
  { at: 37, id: "type" },
  { at: 66, id: "present" },
  { at: 78, id: "move" },
  { at: 98, id: "developers" },
  { at: 113, id: "small" },
  { at: 123, id: "straight" },
  { at: 137, id: "get" },
] as const;

const INSTALL = [
  {
    half: "laptop",
    action: "get.windows",
    download: DOWNLOADS.windows,
    portable: DOWNLOADS.windowsPortable,
    steps: ["get.laptopStep1", "get.laptopStep2", "get.laptopStep3", "get.laptopStep4"],
  },
  {
    half: "phone",
    action: "get.android",
    download: DOWNLOADS.phone,
    portable: null,
    steps: ["get.phoneStep1", "get.phoneStep2", "get.phoneStep3"],
  },
] as const;

/** The links whose response time is shown. */
const TRANSPORTS = ["usb", "wifi", "bluetooth"] as const;

/*
  The quieter figures under the response times, one entry per row: what was measured and
  what it read. A new reading is a new entry here and its two strings.
*/
const MEASURED = [
  ["feature.screen.title", "proof.screenValue"],
  ["feature.webcam.title", "proof.webcamValue"],
  ["proof.files", "proof.filesValue"],
  ["proof.reconnect", "proof.reconnectValue"],
  ["proof.phoneApp", "proof.phoneAppValue"],
] as const;

const WRAP = "lp-wrap";
const SECTION = "lp-section -scroll-mt-4";
const H2 = "lp-h2";
const LEDE = "lp-lede";
const TEXT_LINK =
  "inline-flex min-h-11 items-center gap-1.5 rounded-lg font-bold underline underline-offset-4";

/** An inline "go deeper" link: bold, with an arrow, in the colour of its place. */
function MoreLink({
  href,
  hrefLang,
  className = "text-primary",
  children,
}: {
  href: string;
  /** Set where a translated page leads to an English-only one. */
  hrefLang?: "en";
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <Link href={href} hrefLang={hrefLang} className={cn(TEXT_LINK, className)}>
      {children}
      <ArrowRight aria-hidden className="size-4 shrink-0 rtl:-scale-x-100" />
    </Link>
  );
}

/** One photo of the setup: 1600 px wide with an 800 px copy in public/, lazy because it is below the fold. */
function SetupImage({
  name,
  height,
  sizes,
  alt,
}: {
  name: string;
  height: number;
  sizes: string;
  alt: string;
}) {
  return (
    <picture className="card bg-faint block overflow-hidden">
      <source
        type="image/webp"
        srcSet={`/${name}-800.webp 800w, /${name}.webp 1600w`}
        sizes={sizes}
      />
      <img
        src={`/${name}.jpg`}
        width={1600}
        height={height}
        loading="lazy"
        decoding="async"
        alt={alt}
        className="h-auto w-full"
      />
    </picture>
  );
}

/** Five stars filled up to `rating`, which is a whole or a half number. */
function Stars({ rating }: { rating: number }) {
  return (
    <span aria-hidden dir="ltr" className="text-primary flex gap-0.5">
      {[1, 2, 3, 4, 5].map((star) => (
        <span key={star} className="relative size-5">
          <Star className="size-5" />
          {star - rating < 1 ? (
            <span
              className={cn(
                "absolute inset-y-0 left-0 overflow-hidden",
                star > rating ? "w-1/2" : "w-full",
              )}
            >
              <Star className="size-5 max-w-none fill-current" />
            </span>
          ) : null}
        </span>
      ))}
    </span>
  );
}

function Art({
  kind,
}: {
  kind: "dial" | "finger" | "screen" | "keys" | "files" | "cam";
}) {
  const index = (k: number) => ({ "--k": k }) as React.CSSProperties;
  return (
    <div aria-hidden dir="ltr" className={cn("art mt-6", `art-${kind}`)}>
      {kind === "dial" ? (
        <svg
          aria-hidden="true"
          viewBox="0 0 100 100"
          className="art-knob"
          fill="none"
          strokeLinecap="round"
        >
          <circle
            cx="50"
            cy="50"
            r="44"
            stroke="var(--dim)"
            strokeWidth="6"
            pathLength="360"
            strokeDasharray="1 14"
          />
          <path d="M50 2v18" stroke="var(--blue)" strokeWidth="5" />
        </svg>
      ) : null}
      {kind === "finger" ? <i className="art-dot" /> : null}
      {kind === "screen" ? (
        <div className="art-monitor">
          <i style={{ top: "20%" }} />
          <i style={{ top: "45%", width: "35%" }} />
        </div>
      ) : null}
      {kind === "keys"
        ? Array.from({ length: 30 }, (_, i) => (
            // biome-ignore lint/suspicious/noArrayIndexKey: thirty identical keys that never move.
            <i key={i} style={index((i * 7) % 30)} />
          ))
        : null}
      {kind === "files"
        ? [0, 1, 2].map((i) => (
            <i key={i} style={{ ...index(i), top: `${1.5 + i * 1.75}rem` }} />
          ))
        : null}
      {kind === "cam" ? (
        <div className="art-lens">
          <i />
        </div>
      ) : null}
    </div>
  );
}

function FeatureText({
  Icon,
  title,
  body,
  tags,
}: {
  Icon: typeof Gauge;
  title: string;
  body: string;
  tags: readonly string[];
}) {
  return (
    <>
      <h3 className="flex items-center gap-3 text-lg leading-snug font-black">
        <span className="bg-accent-soft text-primary grid size-10 shrink-0 place-items-center rounded-xl">
          <Icon aria-hidden className="size-5" />
        </span>
        {title}
      </h3>
      <p className="text-dim mt-3 text-[0.9375rem] leading-relaxed">{body}</p>
      {tags.length > 0 ? (
        <p dir="ltr" className="mt-4 flex flex-wrap gap-1.5">
          {tags.map((tag) => (
            <span
              key={tag}
              className="bg-faint rounded-full px-2.5 py-1 text-xs font-bold"
            >
              {tag}
            </span>
          ))}
        </p>
      ) : null}
    </>
  );
}

export function HomePage({ lang }: { lang: Lang }) {
  const t = getDictionary(lang);
  const docs = (hash = "") => localeHref(lang, `/docs${hash}`);
  const number = new Intl.NumberFormat(LANGUAGES[lang].tag);

  // Users' own words, shown as they wrote them; nothing in a credit is translated.
  const reviews = [
    {
      id: "github",
      rating: 5,
      quote:
        "For years I looked for a way to sync the clipboard between my phone and my laptop over Bluetooth, and never found one I was happy with — until Edgepad. It treats the Bluetooth link as a first-class part of the product, and the features built on top of it are inventive, genuinely useful, and put together in a way that feels coherent and looks good. It went far beyond what I expected.",
      name: "Haujet Zhao",
      handle: "HaujetZhao",
      source:
        "https://github.com/akshit-bansal11/edgepad/issues/63#issuecomment-6854915197",
    },
    {
      id: "second",
      rating: 4.5,
      quote:
        "Thanks, this is a good app. My laptop keyboard died and this is now the only way I can use my PC, so I'm in it every day. I was going to make my own app for copying between my phone and PC. Luckily I don't have to. You are way better than Unified Remote.",
      name: "Nitesh",
      handle: "nitesh28688",
    },
  ];

  // The response there and back, one figure per transport, in TRANSPORTS' order.
  const response = {
    usb: { name: "USB", value: "7 ms", range: "6–7", note: null },
    wifi: {
      name: t["proof.wifi5"],
      value: "6 ms",
      range: "4–7",
      note: fill(t["proof.wifi24"], { range: "5–27" }),
    },
    bluetooth: {
      name: t["proof.bluetooth"],
      value: "33 ms",
      range: "29–44",
      note: null,
    },
  };

  const demoText = Object.fromEntries(
    DEMO_KEYS.map((key) => [key, t[key]]),
  ) as DemoText;

  const beam = [
    { Icon: Smartphone, title: t["beam.phone"], detail: t["beam.phoneDetail"] },
    { Icon: Bluetooth, title: t["beam.link"], detail: t["beam.linkDetail"] },
    { Icon: Laptop, title: t["beam.laptop"], detail: t["beam.laptopDetail"] },
  ];

  return (
    <div id="top" className="lp min-h-dvh">
      <Intro skip={t["intro.skip"]} />
      <div className="progress" aria-hidden />
      <LegacyHashRedirect from="landing" docsPath={docs()} />
      <RevealObserver />
      <SiteHeader lang={lang} glass />
      {/* The lens the glass panes bend the page through. */}
      <svg aria-hidden="true" className="absolute size-0">
        <filter
          id="liquid"
          x="0"
          y="0"
          width="100%"
          height="100%"
          colorInterpolationFilters="sRGB"
        >
          <feImage
            href="/liquid-map.svg"
            x="0"
            y="0"
            width="100%"
            height="100%"
            preserveAspectRatio="none"
            result="map"
          />
          <feDisplacementMap
            in="SourceGraphic"
            in2="map"
            scale="40"
            xChannelSelector="R"
            yChannelSelector="G"
          />
        </filter>
      </svg>

      <main id="main" className="scroll-mt-16">
        {/* The headline is never faded in: it is the largest paint. */}
        <section className="hero bg-grid bg-beam isolate" data-tilt>
          {FLOATS.map(({ Icon, id, style }) => (
            <span
              key={id}
              aria-hidden
              className="float glass glass-lens"
              style={style as React.CSSProperties}
            >
              <Icon />
              {t[`feature.${id}.title`]}
            </span>
          ))}
          <div className="rings" aria-hidden>
            <svg
              aria-hidden="true"
              viewBox="-500 -500 1000 1000"
              fill="none"
              stroke="var(--dim)"
              strokeLinecap="round"
            >
              <circle
                r="490"
                strokeWidth="18"
                pathLength="1440"
                strokeDasharray="1 11"
                opacity="0.28"
              />
              <circle r="380" strokeWidth="1.5" opacity="0.25" />
              <circle
                r="250"
                strokeWidth="10"
                pathLength="720"
                strokeDasharray="1 9"
                opacity="0.22"
              />
            </svg>
            <svg
              aria-hidden="true"
              viewBox="-500 -500 1000 1000"
              fill="none"
              strokeLinecap="round"
            >
              <circle
                r="435"
                stroke="var(--dim)"
                strokeWidth="8"
                pathLength="1080"
                strokeDasharray="1 14"
                opacity="0.25"
              />
              <circle
                r="435"
                stroke="var(--blue)"
                strokeWidth="6"
                pathLength="1080"
                strokeDasharray="120 960"
                opacity="0.8"
              />
              <circle
                r="315"
                stroke="var(--blue)"
                strokeWidth="4"
                pathLength="1080"
                strokeDasharray="60 480"
                opacity="0.6"
              />
            </svg>
          </div>
          <div className="hero-dial">
            <HeroDial label={t["figure.volume"]} />
          </div>

          <div className={cn(WRAP, "flex flex-col items-center")}>
            <h1 className="hero-title rise">{t["hero.title"]}</h1>
            <p
              className="text-dim rise mt-4 max-w-[56ch] text-base leading-relaxed text-balance md:text-lg"
              style={{ "--i": 1 } as React.CSSProperties}
            >
              {t["hero.sub"]}
            </p>
            <div
              className="rise mt-6 flex flex-wrap items-center justify-center gap-3"
              style={{ "--i": 2 } as React.CSSProperties}
            >
              <Button
                asChild
                className="cta min-h-11 rounded-full px-6 text-[0.9375rem]"
              >
                <a href="#get">
                  {t["hero.download"]}
                  <ArrowDown aria-hidden className="size-4" />
                </a>
              </Button>
              <Button
                asChild
                variant="outline"
                className="cta min-h-11 rounded-full px-6 text-[0.9375rem]"
              >
                <a href="#try">{t["header.try"]}</a>
              </Button>
              <a href="#demo" className={cn(TEXT_LINK, "text-primary px-2")}>
                {t["hero.demo"]}
              </a>
            </div>
            <ul
              className="rise mt-6 flex flex-wrap justify-center gap-2"
              style={{ "--i": 3 } as React.CSSProperties}
            >
              {([t["badge.free"], t["badge.account"], t["badge.server"]] as const).map(
                (badge) => (
                  <li key={badge} className="pill">
                    {badge}
                  </li>
                ),
              )}
              <li className="pill text-dim">
                <bdi>{PLATFORMS.join(" · ")}</bdi>
              </li>
            </ul>
          </div>
        </section>

        <section id="try" className="lp-section pt-0!">
          {/* The product speaks for itself on screen; the words are for a screen reader. */}
          <div className="sr-only">
            <h2>{t["try.title"]}</h2>
            <p>{t["try.lede"]}</p>
          </div>
          <div className={cn(WRAP, "stage")} data-scroll="enter">
            <PhoneDemo text={demoText} />
          </div>
        </section>

        <section id="demo" className={SECTION}>
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {t["demo.title"]}
            </h2>
            <div className="mt-10" data-reveal="">
              <DemoVideo
                chapters={CHAPTERS.map(({ at, id }) => ({
                  at,
                  title: t[`demo.chapter.${id}`],
                }))}
                text={{
                  earlier: t["demo.earlier"],
                  captions: t["demo.captions"],
                  fallback: t["demo.fallback"],
                  nav: t["demo.chaptersNav"],
                  heading: t["demo.chapters"],
                  download: t["demo.download"],
                }}
              />
            </div>
          </div>
        </section>

        <section id="features" className="rail-pin bg-band" data-scroll="pin">
          <div className="rail-hold bg-grid bg-beam py-4">
            <i aria-hidden className="deco deco-end" />
            <div className={WRAP}>
              <h2 className={H2}>{t["features.title"]}</h2>
              <p className={LEDE}>{t["features.lede"]}</p>
            </div>
            <ul className="rail" data-rail data-watch>
              {CORE.map(({ id, Icon, art, tags }, index) => (
                <li
                  key={id}
                  style={{ "--n": index } as React.CSSProperties}
                  className="feature card glass"
                >
                  <FeatureText
                    Icon={Icon}
                    title={t[`feature.${id}.title`]}
                    body={t[`feature.${id}.body`]}
                    tags={tags}
                  />
                  {art ? <Art kind={art} /> : null}
                </li>
              ))}
            </ul>
          </div>
        </section>

        <section className={cn(SECTION, "features bg-dots")}>
          <i aria-hidden className="deco deco-start" />
          <div className={WRAP}>
            <fieldset
              className="filters glass glass-lens mx-auto flex w-fit max-w-full flex-wrap gap-2 rounded-3xl p-2"
              data-reveal=""
            >
              <legend className="sr-only">{t["filter.label"]}</legend>
              {FILTERS.map(([value, label]) => (
                <label key={value} className="pill">
                  <input
                    type="radio"
                    name="feature-filter"
                    value={value}
                    defaultChecked={value === "control"}
                  />
                  {t[label]}
                </label>
              ))}
            </fieldset>

            <ul className="feature-grid mt-8">
              {REST.map(({ id, Icon, group, tags }, index) => (
                <li
                  key={id}
                  data-group={group}
                  data-reveal=""
                  data-tilt
                  style={{ "--i": index % 4 } as React.CSSProperties}
                  className="feature card card-lift"
                >
                  <FeatureText
                    Icon={Icon}
                    title={t[`feature.${id}.title`]}
                    body={t[`feature.${id}.body`]}
                    tags={tags}
                  />
                </li>
              ))}
            </ul>
          </div>
        </section>

        {/* How it works */}
        <section id="how" className={cn(SECTION, "bg-grid bg-beam")}>
          <i aria-hidden className="deco deco-end" />
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {t["how.title"]}
            </h2>
            <div className="grid gap-x-16 lg:grid-cols-2">
              <p className={LEDE} data-reveal="">
                {t["how.lede"]}
              </p>
              <p className={LEDE} data-reveal="">
                {t["how.facts"]}
              </p>
            </div>

            <figure
              className="card m-0 mt-12 px-3 py-8 sm:px-10 sm:py-12"
              data-reveal=""
            >
              <div className="flow" data-watch dir="ltr">
                {beam.map(({ Icon, title, detail }, i) => (
                  <div key={title} className="contents">
                    {i > 0 ? (
                      <div className="wire" aria-hidden>
                        <i
                          style={{ "--d": `${(i - 1) * 0.6}s` } as React.CSSProperties}
                        />
                        <i
                          className="back"
                          style={{ "--d": `${1.4 - i * 0.4}s` } as React.CSSProperties}
                        />
                      </div>
                    ) : null}
                    <div className="min-w-0 text-center" dir="auto">
                      <span className="bg-accent-soft text-primary mx-auto grid size-14 place-items-center rounded-2xl sm:size-20">
                        <Icon aria-hidden className="size-6 sm:size-9" />
                      </span>
                      <p className="mt-3 text-base font-black sm:text-xl">{title}</p>
                      <p className="text-dim mt-1 text-xs leading-snug sm:text-sm">
                        {detail}
                      </p>
                    </div>
                  </div>
                ))}
              </div>
              <figcaption className="text-dim mt-8 text-center text-sm">
                {t["beam.caption"]}
              </figcaption>
            </figure>

            <ol className="mt-4 grid gap-4 md:grid-cols-3">
              {STEPS.map((id, index) => (
                <li
                  key={id}
                  data-reveal=""
                  data-tilt
                  style={{ "--i": index } as React.CSSProperties}
                  className="card card-lift glass p-6 md:p-8"
                >
                  <span
                    aria-hidden
                    className="bg-primary text-primary-foreground grid size-10 place-items-center rounded-full text-lg font-black"
                  >
                    {number.format(index + 1)}
                  </span>
                  <h3 className="mt-5 text-xl font-black">{t[`how.${id}.title`]}</h3>
                  <p className="text-dim mt-3 text-base leading-relaxed">
                    {t[`how.${id}.body`]}
                  </p>
                </li>
              ))}
            </ol>

            <p className="mt-6 flex justify-center">
              <MoreLink
                href="/docs/developers#protocol"
                hrefLang={lang === "en" ? undefined : "en"}
              >
                {t["how.protocol"]}
              </MoreLink>
            </p>
          </div>
        </section>

        {/* Two users' words, quoted verbatim and given with permission, and another
            channel's video as a plain link, so the page loads nothing from YouTube. The
            quotes and the video's title stay in English. No review structured data. */}
        <section id="proof" className={cn(SECTION, "bg-band bg-beam")}>
          <i aria-hidden className="deco deco-start" />
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {t["proof.title"]}
            </h2>

            <div className="mt-12" data-reveal="">
              <div className="grid gap-4 lg:grid-cols-12">
                {reviews.map(({ id, rating, quote, name, handle, source }) => {
                  const shown = `${number.format(rating)}/${number.format(5)}`;
                  const spoken = fill(t["review.rating"], {
                    rating: number.format(rating),
                  });
                  return (
                    <figure
                      key={id}
                      className={cn(
                        "card card-lift m-0 p-6 md:p-10",
                        source ? "lg:col-span-7" : "lg:col-span-5",
                      )}
                    >
                      <p className="flex items-center gap-3">
                        <Stars rating={rating} />
                        {source ? (
                          <ExternalLink href={source} newTab={t["link.newTab"]}>
                            <span aria-hidden dir="ltr" className="text-sm">
                              {shown}
                            </span>
                            <span className="sr-only">
                              {spoken}, {t["review.source"]}
                            </span>
                          </ExternalLink>
                        ) : (
                          <>
                            <span aria-hidden dir="ltr" className="text-sm font-bold">
                              {shown}
                            </span>
                            <span className="sr-only">{spoken}</span>
                          </>
                        )}
                      </p>
                      <blockquote
                        lang="en"
                        dir="ltr"
                        className={cn(
                          "mt-5 text-pretty",
                          source
                            ? "text-[clamp(1.375rem,1rem+1.4vw,2.125rem)] leading-snug"
                            : "text-xl leading-relaxed",
                        )}
                      >
                        <p>{quote}</p>
                      </blockquote>
                      <figcaption className="text-dim mt-5 text-base">
                        <bdi dir="ltr">
                          {name} (
                          <ExternalLink
                            href={`https://github.com/${handle}`}
                            newTab={t["link.newTab"]}
                          >
                            @{handle}
                          </ExternalLink>
                          )
                        </bdi>
                      </figcaption>
                    </figure>
                  );
                })}
              </div>

              <a
                href="https://www.youtube.com/watch?v=WMgWtFNndXM"
                target="_blank"
                rel="noreferrer noopener"
                className="press card card-lift group mt-4 flex items-center gap-5 p-6"
              >
                <Play
                  aria-hidden
                  className="text-primary size-8 shrink-0 fill-current"
                />
                <span className="min-w-0">
                  <span
                    lang="pt-BR"
                    dir="ltr"
                    className="block text-xl font-bold group-hover:underline group-hover:underline-offset-4"
                  >
                    MEU CELULAR AGORA CONTROLA TUDO NO MEU PC!
                  </span>
                  <span className="text-dim mt-1 block text-sm">
                    <bdi lang="pt-BR">Canal WINchester</bdi>
                    {" · "}
                    {t["proof.video"]}
                    {" · "}
                    {t["proof.videoLanguage"]}
                  </span>
                </span>
                <span className="sr-only">{t["link.newTab"]}</span>
              </a>
            </div>
          </div>
        </section>

        {/* Our own readings. */}
        <section id="measured" className={cn(SECTION, "bg-band")}>
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {t["proof.numbers"]}
            </h2>
            <div className="mt-10" data-reveal="">
              <p className="text-dim text-base">{t["proof.response"]}</p>
              <dl className="mt-4 grid gap-4 sm:grid-cols-3">
                {TRANSPORTS.map((id) => {
                  const { name, value, range, note } = response[id];
                  return (
                    <div
                      key={id}
                      className="card card-lift glass flex flex-col p-6 md:p-10"
                    >
                      <dt className="order-2 mt-3 text-xl font-bold">{name}</dt>
                      <dd className="text-primary order-1 text-[clamp(2.75rem,5vw,4.5rem)] leading-none font-black tracking-[-0.03em]">
                        <bdi dir="ltr" data-count={Number.parseInt(value, 10)}>
                          {value}
                        </bdi>
                      </dd>
                      <dd className="text-dim order-3 mt-1 text-sm">
                        <bdi dir="ltr">{range}</bdi>
                      </dd>
                      {note ? (
                        <dd className="text-dim order-4 mt-1 text-sm">{note}</dd>
                      ) : null}
                    </div>
                  );
                })}
              </dl>

              <dl className="mt-10">
                {MEASURED.map(([label, value]) => (
                  <div
                    key={label}
                    className="border-line grid gap-x-8 gap-y-1 border-t py-4 md:grid-cols-[2fr_3fr]"
                  >
                    <dt className="text-base font-bold">{t[label]}</dt>
                    <dd className="text-dim text-base leading-relaxed">{t[value]}</dd>
                  </div>
                ))}
              </dl>

              <p className="text-dim border-line border-t pt-4 text-sm leading-relaxed">
                {t["proof.conditions"]}
              </p>
            </div>
          </div>
        </section>

        {/* The developer's own desk. The monitor and laptop screens are blurred in the photo on purpose. */}
        <section id="setup" className={cn(SECTION, "bg-dots")}>
          <i aria-hidden className="deco deco-end" />
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {t["setup.title"]}
            </h2>
            <p className={LEDE} data-reveal="">
              {t["setup.lede"]}
            </p>
            <div className="mt-10" data-reveal="">
              <div className="grid items-end gap-4 md:grid-cols-[2fr_1fr]">
                <SetupImage
                  name="setup-desk"
                  height={1200}
                  sizes="(min-width: 48rem) 66vw, 100vw"
                  alt={t["setup.deskAlt"]}
                />
                <SetupImage
                  name="setup-phone"
                  height={1066}
                  sizes="(min-width: 48rem) 33vw, 100vw"
                  alt={t["setup.phoneAlt"]}
                />
              </div>
              <div className="mt-4">
                <SetupImage
                  name="setup-screen"
                  height={720}
                  sizes="100vw"
                  alt={t["setup.screenAlt"]}
                />
              </div>
            </div>
          </div>
        </section>

        {/* What it will not do */}
        <section className={cn(SECTION, "bg-band")}>
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {t["limits.title"]}
            </h2>
            <p className={LEDE} data-reveal="">
              {t["limits.lede"]}
            </p>
            <ul className="mt-10 grid gap-4 md:grid-cols-2 2xl:grid-cols-4">
              {LIMITS.map((id, index) => (
                <li
                  key={id}
                  data-reveal=""
                  style={{ "--i": index % 2 } as React.CSSProperties}
                  className="card text-dim p-6 text-base leading-relaxed"
                >
                  {t[`limits.${id}`]}
                </li>
              ))}
            </ul>
            <p className="mt-6 flex justify-center">
              <MoreLink href={docs("#limits")}>{t["limits.all"]}</MoreLink>
            </p>
          </div>
        </section>

        {/* Get it */}
        <section id="get" className={cn(SECTION, "deep bg-grid bg-beam")}>
          <div className={WRAP}>
            <h2 className={H2} data-reveal="">
              {fill(t["get.title"], { version: RELEASE_VERSION })}
            </h2>
            <p className={LEDE}>{t["get.lede"]}</p>

            <div className="mt-10 grid items-start gap-4 md:grid-cols-2">
              {INSTALL.map(({ half, action, download, portable, steps }) => (
                <div key={half} data-reveal="" className="card glass p-6 md:p-10">
                  <h3 className="text-xl font-black">{t[`get.${half}`]}</h3>
                  <p className="text-dim mt-1 text-sm">
                    <bdi>{t[`get.${half}Requirement`]}</bdi>
                  </p>
                  <Button asChild className="cta mt-5 min-h-14 rounded-full px-8">
                    <a href={download.href}>
                      {t[action]}
                      <Download aria-hidden className="size-5" />
                    </a>
                  </Button>
                  <ol className="mt-6">
                    {steps.map((step, index) => (
                      <li key={step} className="border-line flex gap-3 border-t py-3">
                        <span className="text-primary w-4 shrink-0 text-base font-black">
                          {number.format(index + 1)}
                        </span>
                        <span className="text-dim text-base leading-relaxed">
                          {t[step]}
                        </span>
                      </li>
                    ))}
                  </ol>
                  {portable ? (
                    <a
                      href={portable.href}
                      className={cn(TEXT_LINK, "text-primary text-sm")}
                    >
                      <bdi dir="ltr" className="break-all">
                        {portable.file}
                      </bdi>
                    </a>
                  ) : null}
                </div>
              ))}
            </div>

            <div className="mt-12 max-w-[76ch]" data-reveal="">
              <h3 className="text-xl font-bold">{t["get.testingTitle"]}</h3>
              <p className="mt-3 text-base leading-relaxed">
                {rich(t["get.testingBody"], {
                  mac: (
                    <a className={FILE_LINK} href={DOWNLOADS.mac.href}>
                      {DOWNLOADS.mac.file}
                    </a>
                  ),
                  linux: (
                    <a className={FILE_LINK} href={DOWNLOADS.linux.href}>
                      {DOWNLOADS.linux.file}
                    </a>
                  ),
                  arm: DOWNLOADS.linuxArm && (
                    <>
                      {" "}
                      {rich(t["get.testingArm"], {
                        file: (
                          <a className={FILE_LINK} href={DOWNLOADS.linuxArm.href}>
                            {DOWNLOADS.linuxArm.file}
                          </a>
                        ),
                      })}
                    </>
                  ),
                })}
              </p>
              <div className="mt-4 flex flex-wrap gap-x-8">
                <MoreLink href={docs("#install")} className="">
                  {t["get.testingSteps"]}
                </MoreLink>
                <a href={LATEST_RELEASE} className={TEXT_LINK}>
                  {t["get.all"]}
                </a>
                <MoreLink href={docs("#install")} className="">
                  {t["get.guide"]}
                </MoreLink>
              </div>
              <p className="mt-4 text-sm leading-relaxed">
                {t["get.free"]}{" "}
                <Link href={docs("#code-signing")} className={FILE_LINK}>
                  {t["footer.signing"]}
                </Link>
              </p>
            </div>
          </div>
        </section>
      </main>

      <SiteFooter lang={lang} path="/" landing />
    </div>
  );
}
