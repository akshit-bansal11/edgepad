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
  Moon,
  MousePointer2,
  Move,
  Music,
  PenLine,
  PictureInPicture2,
  Presentation,
  Send,
  ShieldCheck,
  SlidersHorizontal,
  Smartphone,
  Spline,
  Star,
  Terminal,
  ToggleRight,
} from "lucide-react";
import type { Metadata } from "next";
import Link from "next/link";
import { DemoVideo } from "@/components/demo-video";
import { DiscordMark } from "@/components/icons/discord";
import { GithubMark } from "@/components/icons/github";
import { LegacyHashRedirect } from "@/components/legacy-hash-redirect";
import { LinkBeam } from "@/components/link-beam";
import { ExternalLink } from "@/components/section";
import { SiteFooter } from "@/components/site-footer";
import { SiteHeader } from "@/components/site-header";
import { SurfaceFigure } from "@/components/surface-figure";
import { Badge } from "@/components/ui/badge";
import { BorderBeam } from "@/components/ui/border-beam";
import { Button, buttonVariants } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { GridPattern } from "@/components/ui/grid-pattern";
import { Reveal } from "@/components/ui/reveal";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { type Dictionary, getDictionary } from "@/i18n/dictionaries";
import { fill, rich } from "@/i18n/fill";
import type { Lang } from "@/i18n/languages";
import { alternates, localeHref } from "@/i18n/routing";
import { DISCORD, LATEST_RELEASE, REPO } from "@/lib/nav";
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
] as const;

function FeatureGrid({ core, t }: { core: boolean; t: Dictionary }) {
  return (
    <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      {FEATURES.filter((feature) => feature.core === core).map(({ id, Icon }) => (
        <li key={id}>
          <Card className="h-full gap-0 p-6">
            <span className="bg-accent-soft text-primary grid size-11 place-items-center rounded-xl">
              <Icon aria-hidden className="size-5" />
            </span>
            <h3 className="mt-4 text-lg font-bold">{t[`feature.${id}.title`]}</h3>
            <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
              {t[`feature.${id}.body`]}
            </p>
          </Card>
        </li>
      ))}
    </ul>
  );
}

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
    Icon: Laptop,
    download: DOWNLOADS.windows,
    portable: DOWNLOADS.windowsPortable,
    steps: ["get.laptopStep1", "get.laptopStep2", "get.laptopStep3", "get.laptopStep4"],
  },
  {
    half: "phone",
    Icon: Smartphone,
    download: DOWNLOADS.phone,
    portable: null,
    steps: ["get.phoneStep1", "get.phoneStep2", "get.phoneStep3"],
  },
] as const;

const FILE_LINK = "text-primary font-bold underline";

/** A section's heading block: a short accent eyebrow, a 900 title, a dim lede. */
function Heading({
  eyebrow,
  title,
  children,
}: {
  eyebrow: string;
  title: string;
  children?: React.ReactNode;
}) {
  return (
    <Reveal>
      <p className="text-primary text-[0.9375rem] font-bold">{eyebrow}</p>
      <h2 className="mt-2 max-w-[20ch] text-[clamp(2rem,1.4rem+2.6vw,3rem)] leading-[1.08] font-black tracking-[-0.02em]">
        {title}
      </h2>
      {children ? (
        <p className="text-dim mt-4 max-w-[64ch] text-base leading-relaxed md:text-lg">
          {children}
        </p>
      ) : null}
    </Reveal>
  );
}

/** An inline "go deeper" link: accent, bold, with an arrow. */
function MoreLink({
  href,
  hrefLang,
  children,
}: {
  href: string;
  /** Set where a translated page leads to an English-only one. */
  hrefLang?: "en";
  children: React.ReactNode;
}) {
  return (
    <Link
      href={href}
      hrefLang={hrefLang}
      className="text-primary inline-flex min-h-11 items-center gap-1.5 rounded-lg text-[0.9375rem] font-bold hover:underline hover:underline-offset-4"
    >
      {children}
      <ArrowRight aria-hidden className="size-4 rtl:-scale-x-100" />
    </Link>
  );
}

/** One measured value in the Proof table, with the spread of its readings under it. */
function Reading({ value, range }: { value: string; range?: string }) {
  return (
    <TableCell className="font-bold">
      {value}
      {range ? (
        <span className="text-dim block text-[0.8125rem] font-normal">
          <bdi dir="ltr">{range}</bdi>
        </span>
      ) : null}
    </TableCell>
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
    <picture className="bg-faint shadow-card block overflow-hidden rounded-[var(--radius-panel)]">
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
        className="h-auto w-full lg:h-full lg:object-cover"
      />
    </picture>
  );
}

const SECTION = "mx-auto max-w-[80rem] scroll-mt-20 px-4 py-14 md:px-6 md:py-20";

export function HomePage({ lang }: { lang: Lang }) {
  // The protocol version is read at build time from ../protocol/actions.txt, the same
  // fixture both test suites read, so the number on this page cannot drift from the
  // number the two apps refuse each other over.
  const protocol = loadProtocol();
  const t = getDictionary(lang);
  const docs = (hash = "") => localeHref(lang, `/docs${hash}`);

  const facts = [
    { term: t["facts.transport"], value: t["facts.transportValue"] },
    {
      term: t["facts.protocol"],
      value: fill(t["facts.protocolValue"], { protocol: protocol.version }),
    },
    { term: t["facts.phone"], value: t["facts.phoneValue"] },
    { term: t["facts.laptop"], value: t["facts.laptopValue"] },
  ];

  // Users' own words, shown as they wrote them; nothing in a credit is translated.
  const reviews = [
    {
      id: "github",
      stars: true,
      quote:
        "For years I looked for a way to sync the clipboard between my phone and my laptop over Bluetooth, and never found one I was happy with — until Edgepad. It treats the Bluetooth link as a first-class part of the product, and the features built on top of it are inventive, genuinely useful, and put together in a way that feels coherent and looks good. It went far beyond what I expected.",
      name: "Haujet Zhao",
      handle: "HaujetZhao",
      source:
        "https://github.com/akshit-bansal11/edgepad/issues/63#issuecomment-6854915197",
    },
    {
      id: "second",
      stars: false,
      quote:
        "Thanks, this is a good app. My laptop keyboard died and this is now the only way I can use my PC, so I'm in it every day. I was going to make my own app for copying between my phone and PC. Luckily I don't have to. You are way better than Unified Remote.",
      name: "Nitesh",
      handle: "nitesh28688",
    },
  ];

  return (
    <div id="top" className="min-h-dvh">
      <LegacyHashRedirect from="landing" docsPath={docs()} />
      <SiteHeader lang={lang} />

      <main id="main" className="scroll-mt-16">
        {/* Hero, on the app's own surface grid, faded out towards the edges */}
        <section className="relative overflow-hidden">
          <GridPattern
            width={35}
            height={35}
            className="fill-transparent stroke-line [mask-image:radial-gradient(ellipse_70%_60%_at_60%_30%,black,transparent)]"
          />
          <div className="relative mx-auto grid max-w-[80rem] gap-14 px-4 pt-12 pb-16 md:px-6 md:pt-20 md:pb-24 lg:grid-cols-[minmax(0,1fr)_auto] lg:items-center lg:gap-20">
            {/* No entrance on the headline: it is the largest paint on the page, and a
                fade would leave it invisible until the JavaScript arrives. */}
            <div>
              <p className="bg-card shadow-card inline-flex rounded-full px-4 py-1.5 text-sm font-bold">
                {t["hero.pill"]}
              </p>
              <h1 className="mt-6 max-w-[20ch] text-[clamp(2.75rem,2rem+4vw,4.5rem)] leading-[1.02] font-black tracking-[-0.025em]">
                {t["hero.title"]}
              </h1>
              <p className="text-dim mt-6 max-w-[56ch] text-lg leading-relaxed md:text-xl">
                {t["hero.lede"]}
              </p>

              <div className="mt-8 flex flex-wrap items-center gap-3">
                <Button asChild>
                  <a href="#get">{t["hero.download"]}</a>
                </Button>
                <Button asChild variant="outline">
                  <Link href={docs()}>
                    {t["hero.docs"]}
                    <ArrowRight aria-hidden className="size-4 rtl:-scale-x-100" />
                  </Link>
                </Button>
                <Button asChild variant="ghost">
                  <a href={REPO} target="_blank" rel="noreferrer noopener">
                    <GithubMark className="size-4" />
                    {t["hero.source"]}
                  </a>
                </Button>
                <Button asChild variant="ghost">
                  <a href={DISCORD} target="_blank" rel="noreferrer noopener">
                    <DiscordMark className="size-4" />
                    Discord
                  </a>
                </Button>
              </div>

              <ul aria-label={t["hero.without"]} className="mt-8 flex flex-wrap gap-2">
                {(["noAccount", "noServer", "noTelemetry", "mit"] as const).map(
                  (id) => (
                    <li key={id}>
                      <Badge variant="outline">{t[`hero.${id}`]}</Badge>
                    </li>
                  ),
                )}
              </ul>
            </div>

            <Reveal>
              {/* The radius is the figure's own 44/411 of its width, so the beam runs
                  exactly along the phone’s edge at both sizes. */}
              <div className="shadow-lift relative mx-auto w-64 rounded-[27.4px] lg:w-[21rem] lg:rounded-[36px]">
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
                <BorderBeam
                  size={140}
                  duration={5}
                  borderWidth={2}
                  colorFrom="var(--blue)"
                  colorTo="var(--blue-soft)"
                />
              </div>
            </Reveal>
          </div>
        </section>

        {/* The facts, stated rather than claimed */}
        <div className="mx-auto max-w-[80rem] px-4 md:px-6">
          <Reveal>
            <dl className="bg-line shadow-card grid gap-px overflow-hidden rounded-[var(--radius-panel)] sm:grid-cols-2 lg:grid-cols-4">
              {facts.map((fact) => (
                <div key={fact.term} className="bg-card px-5 py-4">
                  <dt className="label">{fact.term}</dt>
                  <dd className="mt-1 text-base font-bold">{fact.value}</dd>
                </div>
              ))}
            </dl>
          </Reveal>
        </div>

        {/* The demo */}
        <section id="demo" className={SECTION}>
          <Heading eyebrow={t["demo.eyebrow"]} title={t["demo.title"]} />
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
        </section>

        {/* The developer's own desk. The monitor and laptop screens are blurred in the photo on purpose. */}
        <section id="setup" className={SECTION}>
          <Heading eyebrow={t["setup.eyebrow"]} title={t["setup.title"]}>
            {t["setup.lede"]}
          </Heading>
          <Reveal className="mt-10">
            <div className="grid gap-4 lg:grid-cols-[3fr_2fr]">
              <SetupImage
                name="setup-desk"
                height={1200}
                sizes="(min-width: 64rem) 46rem, 100vw"
                alt={t["setup.deskAlt"]}
              />
              <div className="grid content-start gap-4">
                <SetupImage
                  name="setup-phone"
                  height={1066}
                  sizes="(min-width: 64rem) 31rem, 100vw"
                  alt={t["setup.phoneAlt"]}
                />
                <SetupImage
                  name="setup-screen"
                  height={720}
                  sizes="(min-width: 64rem) 31rem, 100vw"
                  alt={t["setup.screenAlt"]}
                />
              </div>
            </div>
          </Reveal>
        </section>

        {/* What it does */}
        <section id="features" className={SECTION}>
          <Heading eyebrow={t["features.eyebrow"]} title={t["features.title"]}>
            {t["features.lede"]}
          </Heading>

          <Reveal className="mt-10">
            <FeatureGrid core t={t} />

            {/* A native disclosure: keyboard and screen-reader operable with no script. */}
            <details className="group mt-4">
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
              <div className="mt-4">
                <FeatureGrid core={false} t={t} />
              </div>
            </details>
          </Reveal>
        </section>

        {/* How it works */}
        <section id="how" className={SECTION}>
          <Heading eyebrow={t["how.eyebrow"]} title={t["how.title"]}>
            {t["how.lede"]}
          </Heading>

          <Reveal className="mt-10">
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

          <ol className="mt-4 grid gap-4 md:grid-cols-3">
            {STEPS.map((id, index) => (
              <li key={id}>
                <Card className="h-full px-6 py-6">
                  <span className="bg-primary text-primary-foreground grid size-9 place-items-center rounded-full text-[0.9375rem] font-black">
                    {index + 1}
                  </span>
                  <div>
                    <h3 className="text-lg leading-snug font-bold">
                      {t[`how.${id}.title`]}
                    </h3>
                    <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
                      {t[`how.${id}.body`]}
                    </p>
                  </div>
                </Card>
              </li>
            ))}
          </ol>

          <Reveal>
            <Card className="bg-accent-soft mt-4 px-6 py-6 shadow-none">
              <div>
                <h3 className="text-lg font-bold">{t["how.transport.title"]}</h3>
                {/* Ink on the tint, not dim: dim on accent-soft is 4.4:1 in light. */}
                <p className="mt-2 max-w-[76ch] text-[0.9375rem] leading-relaxed">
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
            </Card>
          </Reveal>
        </section>

        {/* What it will not do */}
        <section className={SECTION}>
          <div className="grid gap-10 lg:grid-cols-[minmax(0,24rem)_minmax(0,1fr)] lg:gap-16">
            <Heading eyebrow={t["limits.eyebrow"]} title={t["limits.title"]}>
              {t["limits.lede"]}
            </Heading>

            <Reveal>
              <ul className="bg-card shadow-card divide-line divide-y rounded-[var(--radius-panel)] px-5">
                {LIMITS.map((id) => (
                  <li key={id} className="py-4 text-[0.9375rem] leading-relaxed">
                    {t[`limits.${id}`]}
                  </li>
                ))}
              </ul>
              <p className="mt-3 px-1">
                <MoreLink href={docs("#limits")}>{t["limits.all"]}</MoreLink>
              </p>
            </Reveal>
          </div>
        </section>

        {/* Proof: two users' words, quoted verbatim and given with permission, and
            another channel's video as a plain link, so the page loads nothing from
            YouTube. The quotes and the video's title stay in English. No review structured
            data. The table below holds our own readings. */}
        <section id="proof" className={SECTION}>
          <Heading eyebrow={t["proof.eyebrow"]} title={t["proof.title"]} />

          <Reveal className="mt-10">
            <div className="grid gap-4 lg:grid-cols-[3fr_2fr]">
              <div className="flex flex-col gap-4">
                {reviews.map(({ id, stars, quote, name, handle, source }) => (
                  <Card key={id} className="gap-0 p-6 md:p-8">
                    <figure className="m-0">
                      <p className="label">{t["review.label"]}</p>
                      {stars ? (
                        <p className="mt-4 flex items-center gap-2">
                          <span aria-hidden className="text-primary flex gap-0.5">
                            {[1, 2, 3, 4, 5].map((star) => (
                              <Star key={star} className="size-5 fill-current" />
                            ))}
                          </span>
                          {source ? (
                            <ExternalLink href={source} newTab={t["link.newTab"]}>
                              <span aria-hidden dir="ltr" className="text-[0.9375rem]">
                                5/5
                              </span>
                              <span className="sr-only">
                                {t["review.stars"]}, {t["review.source"]}
                              </span>
                            </ExternalLink>
                          ) : (
                            <>
                              <span
                                aria-hidden
                                dir="ltr"
                                className="text-[0.9375rem] font-bold"
                              >
                                5/5
                              </span>
                              <span className="sr-only">{t["review.stars"]}</span>
                            </>
                          )}
                        </p>
                      ) : null}
                      <blockquote
                        lang="en"
                        dir="ltr"
                        className="mt-4 text-lg leading-relaxed md:text-xl"
                      >
                        <p>{quote}</p>
                      </blockquote>
                      <figcaption className="text-dim mt-4 text-[0.9375rem]">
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
                  </Card>
                ))}
              </div>

              <Card className="gap-0 p-6 md:p-8">
                <p className="label">{t["proof.video"]}</p>
                <p className="mt-4 text-lg leading-relaxed md:text-xl">
                  <ExternalLink
                    href="https://www.youtube.com/watch?v=WMgWtFNndXM"
                    newTab={t["link.newTab"]}
                  >
                    <span lang="pt-BR" dir="ltr">
                      MEU CELULAR AGORA CONTROLA TUDO NO MEU PC!
                    </span>
                  </ExternalLink>
                </p>
                <p className="text-dim mt-4 text-[0.9375rem]">
                  <span lang="pt-BR" dir="ltr">
                    Canal WINchester
                  </span>
                  {" · "}
                  {t["proof.videoLanguage"]}
                </p>
              </Card>
            </div>
          </Reveal>

          <Reveal className="mt-10">
            <h3 className="mb-4 text-lg font-bold">{t["proof.numbers"]}</h3>
            <Table label={t["proof.numbers"]}>
              <TableHeader>
                <TableRow>
                  <TableHead>{t["proof.measure"]}</TableHead>
                  <TableHead>USB</TableHead>
                  <TableHead>{t["proof.wifi"]}</TableHead>
                  <TableHead>{t["proof.bluetooth"]}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                <TableRow>
                  <TableCell>{t["proof.response"]}</TableCell>
                  <Reading value="7 ms" range="6–7" />
                  <Reading value={t["proof.about11"]} range="5–27" />
                  <Reading value="33 ms" range="29–44" />
                </TableRow>
                <TableRow>
                  <TableCell>{t["proof.reconnect"]}</TableCell>
                  <Reading value={t["proof.underHalf"]} />
                  <Reading value={t["proof.underHalf"]} />
                  <Reading value={t["proof.aboutHalf"]} range="0.31–0.56" />
                </TableRow>
              </TableBody>
            </Table>
            <p className="mt-4 text-[0.9375rem] leading-relaxed">{t["proof.app"]}</p>
            <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
              {t["proof.conditions"]}
            </p>
          </Reveal>
        </section>

        {/* Get it */}
        <section id="get" className={SECTION}>
          <Heading
            eyebrow={t["get.eyebrow"]}
            title={fill(t["get.title"], { version: RELEASE_VERSION })}
          >
            {fill(t["get.lede"], { protocol: protocol.version })}
          </Heading>

          <div className="mt-10 grid gap-4 md:grid-cols-2">
            {INSTALL.map(({ half, Icon, download, portable, steps }) => (
              <Card key={half} className="h-full">
                <CardHeader className="flex items-center gap-4 px-6">
                  <span className="bg-accent-soft text-primary grid size-12 shrink-0 place-items-center rounded-2xl">
                    <Icon aria-hidden className="size-6" />
                  </span>
                  <div className="min-w-0">
                    <CardTitle className="text-xl font-black">
                      {t[`get.${half}`]}
                    </CardTitle>
                    <div className="mt-1.5 flex flex-wrap gap-2">
                      {/* Badges do not wrap, so these stay short enough to fit a narrow
                          card. The full requirement is in the steps and the limits. */}
                      <Badge variant="solid">{t[`get.${half}Requirement`]}</Badge>
                      <Badge variant="outline" asChild>
                        <a
                          href={download.href}
                          className="relative after:absolute after:inset-x-0 after:-inset-y-1.5"
                        >
                          {download.file}
                        </a>
                      </Badge>
                      {portable && (
                        <Badge variant="outline" asChild>
                          <a
                            href={portable.href}
                            className="relative after:absolute after:inset-x-0 after:-inset-y-1.5"
                          >
                            {portable.file}
                          </a>
                        </Badge>
                      )}
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="px-6">
                  <ol className="divide-line divide-y">
                    {steps.map((step, stepIndex) => (
                      <li key={step} className="flex gap-3 py-3 first:pt-0 last:pb-0">
                        <span className="text-primary w-4 shrink-0 text-[0.9375rem] font-black">
                          {stepIndex + 1}
                        </span>
                        <span className="text-dim text-[0.9375rem] leading-relaxed">
                          {t[step]}
                        </span>
                      </li>
                    ))}
                  </ol>
                </CardContent>
              </Card>
            ))}
          </div>

          <Reveal>
            <Card className="bg-accent-soft mt-4 px-6 py-6 shadow-none">
              <div>
                <h3 className="text-lg font-bold">{t["get.testingTitle"]}</h3>
                <p className="mt-2 max-w-[76ch] text-[0.9375rem] leading-relaxed">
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
                <p className="mt-2">
                  <MoreLink href={docs("#install")}>{t["get.testingSteps"]}</MoreLink>
                </p>
              </div>
            </Card>
          </Reveal>

          <Reveal>
            <div className="mt-10 flex flex-wrap items-center gap-3">
              <Button asChild>
                <a href={DOWNLOADS.windows.href}>{t["get.windows"]}</a>
              </Button>
              <Button asChild>
                <a href={DOWNLOADS.phone.href}>{t["get.android"]}</a>
              </Button>
              <Button asChild variant="outline">
                <a href={LATEST_RELEASE}>{t["get.all"]}</a>
              </Button>
              <Button asChild variant="outline">
                <Link href={docs("#install")}>
                  {t["get.guide"]}
                  <ArrowRight aria-hidden className="size-4 rtl:-scale-x-100" />
                </Link>
              </Button>
            </div>
            <p className="text-dim mt-4 max-w-[68ch] text-[0.9375rem] leading-relaxed">
              {t["get.free"]}
            </p>
          </Reveal>
        </section>
      </main>

      <SiteFooter lang={lang} path="/" />
    </div>
  );
}
