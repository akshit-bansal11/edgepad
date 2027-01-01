import {
  Activity,
  AppWindow,
  ArrowRight,
  Bell,
  Camera,
  ChartColumn,
  ChevronDown,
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
  Monitor,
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
import { HeroStage } from "@/components/hero-stage";
import { LegacyHashRedirect } from "@/components/legacy-hash-redirect";
import { LinkBeam } from "@/components/link-beam";
import { ExternalLink } from "@/components/section";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { SurfaceFigure } from "@/components/surface-figure";
import { Button, buttonVariants } from "@/components/ui/button";
import { Reveal } from "@/components/ui/reveal";
import { getDictionary } from "@/i18n/dictionaries";
import { fill, rich } from "@/i18n/fill";
import { LANGUAGES, type Lang } from "@/i18n/languages";
import { alternates, localeHref } from "@/i18n/routing";
import { LATEST_RELEASE } from "@/lib/nav";
import { loadProtocol } from "@/lib/protocol";
import { DOWNLOADS, RELEASE_VERSION } from "@/lib/release";
import { cn } from "@/lib/utils";

/*
  The landing page in every language. Its text is in i18n/<lang>/; a link's address goes
  through localeHref so it stays in the reader's language where that page exists.
*/
export function homeMetadata(lang: Lang): Metadata {
  return { alternates: alternates(lang, "/") };
}

/** In the order the grid shows them; `core` ones are visible without opening the rest. */
const FEATURES = [
  { id: "dials", Icon: Gauge, core: true },
  { id: "trackpad", Icon: MousePointer2, core: true },
  { id: "media", Icon: Music, core: false },
  { id: "keyboard", Icon: Keyboard, core: true },
  { id: "files", Icon: Send, core: true },
  { id: "presenter", Icon: Presentation, core: true },
  { id: "stats", Icon: ChartColumn, core: true },
  { id: "history", Icon: History, core: false },
  { id: "overlays", Icon: AppWindow, core: false },
  { id: "profiles", Icon: ToggleRight, core: false },
  { id: "airMouse", Icon: Move, core: false },
  { id: "floating", Icon: PictureInPicture2, core: false },
  { id: "power", Icon: Moon, core: false },
  { id: "tile", Icon: ToggleRight, core: false },
  { id: "update", Icon: Download, core: false },
  { id: "notifications", Icon: Bell, core: false },
  { id: "ai", Icon: Terminal, core: false },
  { id: "uses", Icon: ListChecks, core: false },
  { id: "gamepad", Icon: Gamepad2, core: false },
  { id: "bindings", Icon: SlidersHorizontal, core: false },
  { id: "shapes", Icon: Spline, core: false },
  { id: "macros", Icon: LayoutGrid, core: false },
  { id: "annotate", Icon: PenLine, core: false },
  { id: "capture", Icon: Camera, core: false },
  { id: "clipboard", Icon: ClipboardCopy, core: false },
  { id: "laptops", Icon: Laptop, core: false },
  { id: "connected", Icon: Link2, core: false },
  { id: "security", Icon: ShieldCheck, core: false },
  { id: "live", Icon: Activity, core: false },
  { id: "screen", Icon: Monitor, core: false },
  { id: "phoneScreen", Icon: MonitorSmartphone, core: false },
  { id: "webcam", Icon: Webcam, core: false },
  { id: "laptopCamera", Icon: Video, core: false },
] as const;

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

const WRAP = "mx-auto w-full max-w-[80rem] px-4 md:px-6";
/* The header is 4rem and html keeps 5rem clear above an anchor. */
const SECTION = "-scroll-mt-4 py-16 md:py-28";
const H2 =
  "max-w-[24ch] text-[clamp(2rem,1.3rem+3vw,3.75rem)] leading-[1.08] font-black tracking-[-0.02em] text-balance";
const LEDE = "mt-5 max-w-[64ch] text-base leading-relaxed text-pretty";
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
    <picture className="bg-faint block overflow-hidden rounded-[var(--radius-panel)]">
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

export function HomePage({ lang }: { lang: Lang }) {
  // The protocol version is read at build time from ../protocol/actions.txt, the same
  // fixture both test suites read, so the number on this page cannot drift from the
  // number the two apps refuse each other over.
  const protocol = loadProtocol();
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

  return (
    <div id="top" className="min-h-dvh">
      <LegacyHashRedirect from="landing" docsPath={docs()} />
      <SiteHeader lang={lang} />

      <main id="main" className="scroll-mt-16">
        {/* Hero. No entrance on the headline, the line or the button: they are the
            largest paint, and a fade would hide them until the JavaScript arrives. */}
        <section className="overflow-hidden pt-10 pb-12 md:pt-16">
          <div className={cn(WRAP, "text-center")}>
            <h1 className="display mx-auto max-w-[14em] font-black">
              {t["hero.title"]}
            </h1>
            <p className="text-dim mx-auto mt-6 max-w-[48ch] text-lg leading-relaxed text-balance md:text-xl">
              {t["hero.sub"]}
            </p>
            <div className="mt-8 flex flex-wrap items-center justify-center gap-x-6 gap-y-3">
              <Button asChild>
                <a href="#get">{t["hero.download"]}</a>
              </Button>
              <a href="#demo" className={cn(TEXT_LINK, "text-primary")}>
                {t["hero.demo"]}
              </a>
            </div>
          </div>
          <div className={cn(WRAP, "mt-10 md:mt-14 lg:max-w-[72rem]")}>
            <HeroStage
              text={{ volume: t["figure.volumeRange"], hint: t["stage.hint"] }}
            >
              <SurfaceFigure
                className="block h-auto w-full"
                text={{
                  label: t["figure.label"],
                  title: t["figure.title"],
                  volume: t["figure.volume"],
                  brightness: t["figure.brightness"],
                  scrub: t["figure.scrub"],
                  zoom: t["figure.zoom"],
                  trackpad: t["figure.trackpad"],
                }}
              />
            </HeroStage>
          </div>
        </section>

        <section id="demo" className={SECTION}>
          <div className={WRAP}>
            <h2 className={H2}>{t["demo.title"]}</h2>
            <Reveal className="mt-10">
              <DemoVideo
                chapters={CHAPTERS.map(({ at, id }) => ({
                  at,
                  title: t[`demo.chapter.${id}`],
                }))}
                text={{
                  captions: t["demo.captions"],
                  fallback: t["demo.fallback"],
                  nav: t["demo.chaptersNav"],
                  heading: t["demo.chapters"],
                  download: t["demo.download"],
                }}
              />
            </Reveal>
          </div>
        </section>

        {/* What it does */}
        <section id="features" className={SECTION}>
          <div className={WRAP}>
            <h2 className={H2}>{t["features.title"]}</h2>
            <p className={cn(LEDE, "text-dim")}>{t["features.lede"]}</p>

            <Reveal className="mt-10">
              <SetupImage
                name="setup-screen"
                height={720}
                sizes="(min-width: 80rem) 77rem, 100vw"
                alt={t["setup.screenAlt"]}
              />
            </Reveal>

            <ul className="mt-12 grid gap-x-16 md:grid-cols-2">
              {FEATURES.filter((feature) => feature.core).map(({ id, Icon }) => (
                <li key={id} className="border-line border-t pt-6 pb-8">
                  <h3 className="flex items-center gap-3 text-xl font-bold">
                    <Icon aria-hidden className="text-primary size-5 shrink-0" />
                    {t[`feature.${id}.title`]}
                  </h3>
                  <p className="text-dim mt-3 max-w-[60ch] text-base leading-relaxed">
                    {t[`feature.${id}.body`]}
                  </p>
                </li>
              ))}
            </ul>

            {/* A native disclosure: keyboard and screen-reader operable with no script. */}
            <details className="group">
              <summary
                className={cn(
                  buttonVariants({ variant: "outline" }),
                  "cursor-pointer list-none [&::-webkit-details-marker]:hidden",
                )}
              >
                {t["features.more"]}
                <ChevronDown
                  aria-hidden
                  className="size-4 transition-transform group-open:rotate-180"
                />
              </summary>
              <ul className="mt-8 grid gap-x-10 sm:grid-cols-2 lg:grid-cols-3">
                {FEATURES.filter((feature) => !feature.core).map(({ id, Icon }) => (
                  <li key={id} className="border-line border-t pt-4 pb-6">
                    <h3 className="flex items-center gap-2 text-base font-bold">
                      <Icon aria-hidden className="text-primary size-4 shrink-0" />
                      {t[`feature.${id}.title`]}
                    </h3>
                    <p className="text-dim mt-2 text-sm leading-relaxed">
                      {t[`feature.${id}.body`]}
                    </p>
                  </li>
                ))}
              </ul>
            </details>
          </div>
        </section>

        {/* Two users' words, quoted verbatim and given with permission, and another
            channel's video as a plain link, so the page loads nothing from YouTube. The
            quotes and the video's title stay in English. No review structured data. */}
        <section id="proof" className={cn(SECTION, "bg-band")}>
          <div className={WRAP}>
            <h2 className={H2}>{t["proof.title"]}</h2>

            <Reveal className="mt-12">
              <div className="grid gap-x-16 gap-y-12 lg:grid-cols-12">
                {reviews.map(({ id, rating, quote, name, handle, source }) => {
                  const shown = `${number.format(rating)}/${number.format(5)}`;
                  const spoken = fill(t["review.rating"], {
                    rating: number.format(rating),
                  });
                  return (
                    <figure
                      key={id}
                      className={cn("m-0", source ? "lg:col-span-7" : "lg:col-span-5")}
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
                className="press border-line group mt-14 flex items-center gap-5 border-y py-6"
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
            </Reveal>
          </div>
        </section>

        {/* Our own readings. */}
        <section id="measured" className={SECTION}>
          <div className={WRAP}>
            <h2 className={H2}>{t["proof.numbers"]}</h2>
            <Reveal className="mt-10">
              <p className="text-dim text-base">{t["proof.response"]}</p>
              <dl className="mt-4 grid gap-x-8 sm:grid-cols-3">
                {TRANSPORTS.map((id) => {
                  const { name, value, range, note } = response[id];
                  return (
                    <div key={id} className="border-line flex flex-col border-t py-6">
                      <dt className="order-2 mt-3 text-xl font-bold">{name}</dt>
                      <dd className="order-1 text-[clamp(2.75rem,5.5vw,5rem)] leading-none font-black tracking-[-0.03em]">
                        <bdi dir="ltr">{value}</bdi>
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
            </Reveal>
          </div>
        </section>

        {/* How it works */}
        <section id="how" className={cn(SECTION, "bg-band")}>
          <div className={WRAP}>
            <h2 className={H2}>{t["how.title"]}</h2>
            <p className={cn(LEDE, "text-dim")}>{t["how.lede"]}</p>
            <p className={cn(LEDE, "text-dim")}>{t["how.facts"]}</p>

            <Reveal className="mx-auto mt-6 max-w-[56rem]">
              <LinkBeam
                text={{
                  phone: t["beam.phone"],
                  phoneDetail: t["beam.phoneDetail"],
                  link: t["beam.link"],
                  linkDetail: t["beam.linkDetail"],
                  laptop: t["beam.laptop"],
                  laptopDetail: t["beam.laptopDetail"],
                  caption: t["beam.caption"],
                }}
              />
            </Reveal>

            <ol className="mt-14 grid gap-x-10 md:grid-cols-3">
              {STEPS.map((id, index) => (
                <li key={id} className="border-line border-t pt-5 pb-8">
                  <span
                    aria-hidden
                    className="text-dim text-[3rem] leading-none font-black"
                  >
                    {number.format(index + 1)}
                  </span>
                  <h3 className="mt-4 text-xl font-bold">{t[`how.${id}.title`]}</h3>
                  <p className="text-dim mt-3 text-base leading-relaxed">
                    {t[`how.${id}.body`]}
                  </p>
                </li>
              ))}
            </ol>

            <div className="border-line mt-4 border-t pt-8">
              <h3 className="text-xl font-bold">{t["how.transport.title"]}</h3>
              <p className="text-dim mt-3 max-w-[68ch] text-base leading-relaxed">
                {t["how.transport.body"]}
              </p>
              <p className="mt-2">
                <MoreLink
                  href="/docs/developers#protocol"
                  hrefLang={lang === "en" ? undefined : "en"}
                >
                  {t["how.protocol"]}
                </MoreLink>
              </p>
            </div>
          </div>
        </section>

        {/* The developer's own desk. The monitor and laptop screens are blurred in the photo on purpose. */}
        <section id="setup" className={SECTION}>
          <div className={WRAP}>
            <h2 className={H2}>{t["setup.title"]}</h2>
            <p className={cn(LEDE, "text-dim")}>{t["setup.lede"]}</p>
            <Reveal className="mt-10">
              <div className="grid items-end gap-4 md:grid-cols-[2fr_1fr]">
                <SetupImage
                  name="setup-desk"
                  height={1200}
                  sizes="(min-width: 48rem) 52rem, 100vw"
                  alt={t["setup.deskAlt"]}
                />
                <SetupImage
                  name="setup-phone"
                  height={1066}
                  sizes="(min-width: 48rem) 26rem, 100vw"
                  alt={t["setup.phoneAlt"]}
                />
              </div>
            </Reveal>
          </div>
        </section>

        {/* What it will not do */}
        <section className="border-line border-t py-16 md:py-24">
          <div
            className={cn(
              WRAP,
              "grid gap-10 lg:grid-cols-[minmax(0,2fr)_minmax(0,3fr)]",
            )}
          >
            <div>
              <h2 className={H2}>{t["limits.title"]}</h2>
              <p className={cn(LEDE, "text-dim")}>{t["limits.lede"]}</p>
            </div>
            <Reveal>
              <ul>
                {LIMITS.map((id) => (
                  <li
                    key={id}
                    className="border-line border-t py-4 text-base leading-relaxed"
                  >
                    {t[`limits.${id}`]}
                  </li>
                ))}
              </ul>
              <p className="border-line border-t pt-3">
                <MoreLink href={docs("#limits")}>{t["limits.all"]}</MoreLink>
              </p>
            </Reveal>
          </div>
        </section>

        {/* Get it */}
        <section id="get" className={cn(SECTION, "deep")}>
          <div className={WRAP}>
            <h2 className={H2}>{fill(t["get.title"], { version: RELEASE_VERSION })}</h2>
            <p className={LEDE}>
              {fill(t["get.lede"], { protocol: protocol.version })}
            </p>

            <div className="mt-10 grid items-start gap-4 md:grid-cols-2">
              {INSTALL.map(({ half, action, download, portable, steps }) => (
                <div
                  key={half}
                  className="bg-card rounded-[var(--radius-panel)] p-6 md:p-8"
                >
                  <h3 className="text-xl font-black">{t[`get.${half}`]}</h3>
                  <p className="text-dim mt-1 text-sm">
                    <bdi>{t[`get.${half}Requirement`]}</bdi>
                  </p>
                  <Button asChild className="mt-5">
                    <a href={download.href}>{t[action]}</a>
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

            <div className="mt-12 max-w-[76ch]">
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
              <p className="mt-4 text-sm leading-relaxed">{t["get.free"]}</p>
            </div>
          </div>
        </section>
      </main>

      <SiteFooter lang={lang} path="/" landing />
    </div>
  );
}
