import { ExternalLink, Note, P, Section, Sub } from "@/components/section";
import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "@/components/ui/accordion";
import { Badge } from "@/components/ui/badge";
import { type DocsDictionary, getDictionary, getDocs } from "@/i18n/dictionaries";
import type { Lang } from "@/i18n/languages";
import { md } from "@/i18n/md";
import { REPO, SUPPORT_EMAIL } from "@/lib/nav";

type DocsKey = keyof DocsDictionary;
type Decision = { id: string; question: DocsKey; answer: DocsKey; rejected?: DocsKey };
type Limit = {
  title: DocsKey;
  body: DocsKey;
  kind: "not built" | "unverified" | "accepted";
};

const HISTORY: { version: string; date?: string; summary: string }[] = [
  {
    version: "6.0.0",
    summary:
      "Screens both ways. The wire protocol moves to version 7, so the phone and the laptop apps must both be on 6.0.0. The phone can show and drive the laptop’s screen, and a Windows laptop can show and control the phone. The phone works as a webcam on Windows 10 and 11 (on Windows 10 the Windows Camera app does not see it), and can watch the Windows laptop’s camera. A second trusted phone can be a second gamepad on Windows and Linux. Windows gets an installer and a regrouped tray menu, and Android gets one Settings with search.",
  },
  {
    version: "5.6.0",
    date: "2026-12-24",
    summary:
      "Fixes and small additions. The wire protocol stays at version 6. Scenes get their own icons, Stay connected is on by default for new installs, the Mac shows a media card for reels, and many file-transfer faults are fixed.",
  },
  {
    version: "5.5.0 and 5.5.1",
    date: "2026-12-22",
    summary:
      "Big files and folders. The wire protocol stays at version 6. Files of any size and whole folders go over Wi-Fi and USB, the laptop gets a drop circle, and the release adds voice typing, notifications both ways, auto-lock, wake from sleep, Bluetooth keyboard and mouse mode and up to 1000 macros with search. 5.5.1 opens the folder when a transfer finishes and fixes the drop circle on Windows.",
  },
  {
    version: "5.4.2 to 5.4.4",
    date: "2026-12-14 to 2026-12-17",
    summary:
      "New overlay styles and overlays as home-screen widgets, then Android 10 and 11 support and fixes. The wire protocol stays at version 6.",
  },
  {
    version: "5.4.1",
    date: "2026-12-06",
    summary:
      "Stats on one page. The wire protocol stays at version 6, and a 5.4.1 half works with a 5.4.0 half. Stats is one page with a Test speed button beside the download and upload speeds; the Network page is gone, and with it the phone's Wi-Fi state permission. The AI usage overlay shows the shortest window and the week side by side, each with when it resets. Email support at support@getedgepad.com, and the site gains /.well-known/security.txt. Fixed: Windows network speeds read 0 KB/s.",
  },
  {
    version: "5.4.0",
    date: "2026-12-05",
    summary:
      "Macro folders and scenes. The wire protocol stays at version 6; the new features need both halves on 5.4.0. A macro can press a recorded shortcut, type a text or run a command, and macros group into up to 12 folders; a folder can be a scene that opens every app in it in one tap. With more than one player open, swipe the media card to switch, with arrows at its sides, and only the progress dot seeks. Annotate gains an eraser, a laser pen in five sizes and a still picture of the laptop screen behind the canvas. Pair a phone shows a QR code that Devices › Scan QR reads. Also a 4 × 1 home-screen media widget, web macros with the site’s icon, overlays down to the bottom edge, and a recordable clipboard history shortcut on Windows and Linux.",
  },
  {
    version: "5.3.1",
    date: "2026-12-04",
    summary:
      "Overlays. The wire protocol stays at version 6. The clock, stats, network, now playing, the media buttons and AI usage become one group of overlays with one full-screen layout editor; hold one for its size, a style slider with a live preview (64 styles) and a switch for each part, and the rest closes up around a hidden part. Seek back and seek forward buttons sit beside previous and next. The Trackpad page puts pointer and scroll speed in one card above 3-finger and 4-finger tabs with a searchable action list, and pages slide in and out. On Windows, pausing VLC from the phone no longer crashes VLC, and a paused player keeps the media card so Play reaches it.",
  },
  {
    version: "5.3.0",
    date: "2026-12-03",
    summary:
      "Easier to use. The wire protocol stays at version 6. The phone can send Back and Forward as the mouse’s side buttons and skip by seconds in what the laptop is playing. Settings is regrouped, with an icon on every row, the connected laptops at the top and a Reduce motion switch, and Settings › Trackpad › One-finger hold chooses Drag or Draw a shape. A Mac now keeps a phone that connects over Wi-Fi or USB after pairing. Devices, the settings pages and the Controls screens are clearer, in all 14 languages. Pairing keys are encrypted on Windows and in the Keychain on a Mac, and Mac and Linux accept phones from local networks only. The Mac’s Notifications control opens Notification Center.",
  },
  {
    version: "5.1.0 to 5.2.9",
    date: "2026-11-24 to 2026-12-02",
    summary:
      "Air mouse drag with one thumb and an opening screen (5.1.0), then a run of small features and fixes, among them a Rows setting on the Controls page. The wire protocol stays at version 6. Each release is listed in the changelog.",
  },
  {
    version: "5.0.0",
    date: "2026-11-23",
    summary:
      "Files, a presenter, stats and developer screens. The wire protocol moves to version 6. Send files either way, up to 2 GB, over a second socket that can only attach to a phone that is already connected. Windows, Mac and Linux update themselves in place after checking a signed list of file hashes. Presenter and a laser pointer, clipboard history, Stats, trackpad widgets, app profiles, an air mouse, floating dials, Sleep when this ends, a Quick Settings tile and laptop notifications on Linux. The optional AI and Git screens read Claude Code, Codex, Gemini CLI and OpenCode sessions and the repositories of seven Git hosts, read-only. What Edgepad uses lists every permission and network destination. Capture’s region is a plain drag, and gesture hints are off by default. The website moves to getedgepad.com. Tested on an Android phone and a Windows laptop; the Mac and Linux apps passed CI only.",
  },
  {
    version: "4.0.0",
    date: "2026-10-31",
    summary:
      "A Linux app, a shared clipboard, several laptops at once, and a laptop that can ask for a PIN. The wire protocol moves to version 5. The Linux tray app joins Windows and the Mac, on a shared core. The clipboard carries text and images from the laptop to the phone at once; to send one from the phone, go back to Edgepad after copying. The phone stays connected to every laptop you connect and stays connected while minimized. Wi-Fi and USB connections are optional on Windows, Linux and the Mac, paired once with a six-digit code and unverified on real devices. Security levels 1 to 3 add a six-digit PIN asked on the phone’s own keypad, with a lock-out after wrong answers. Controls opens the keyboard, the gamepad, macros, Annotate and Capture; Annotate makes the phone an absolute pen for the laptop screen, Sign saves a signature as a transparent PNG, and Capture asks the laptop for its own screenshot or recording tool and can save it to the phone. Split corners gives each corner two dials. The macro deck can be rearranged, has pages, and drops the card behind each button; macros can be added from the phone, and the Mac gets a macro list.",
  },
  {
    version: "3.0.0",
    date: "2026-09-24",
    summary:
      "The gamepad becomes a real controller. The laptop plugs in a virtual Xbox pad through ViGEmBus and copies each PAD_STATE frame onto its report, so sticks and triggers are analog and a game that only reads controllers can be played from the phone; a laptop without the driver falls back to sending keys and says so rather than being quietly dead. Every control on the pad is yours to add, bind, size, label and delete, and layouts are a library kept one per game. Shapes drawn on the trackpad run an action or a macro. A fifth top button focuses the pad or locks it. Settings regroups by the thing each row configures, and Orientation stops speaking for the whole app. The macro grid sizes itself and wraps. The decorative edge rulers are gone. The wire protocol moves to version 4, its first move since 0.6.0.",
  },
  {
    version: "2.0.0",
    date: "2026-09-17",
    summary:
      "Macro buttons: the phone can launch things on the laptop, by slot number. A refresh-rate dial. An on-screen readout on the laptop when a level is set from the phone. Pointer and scroll speed become settings. Per-dial-kind sensitivity. Two-finger gestures become fixed rather than assignable. Three security claims corrected. The wire protocol stayed at version 3.",
  },
  {
    version: "1.0.0",
    date: "2026-09-16",
    summary:
      "The first stable release. Behaviour unchanged from 0.10.0; what changed is the promise around it. The wire protocol settles at version 3 and from here only moves in a major release, and the repository is arranged for someone other than its author to work in. Several duplicated pieces (both layout editors' canvas, the gamepad’s shape rules, the surface’s three buttons, Perimeter’s four corners, the extended-key table) were reduced to one each.",
  },
  {
    version: "0.10.0",
    date: "2026-09-15",
    summary:
      "The phone app is redesigned. A five-page guide, shown one page at a time or all on one scrolling page. JetBrains Mono bundled and used for every piece of text. Settings pages of their own for Corners, Dial feel and Background & pattern. Layout editors that fill the screen so what is laid out has the surface’s proportions.",
  },
  {
    version: "0.6.0",
    date: "earlier",
    summary:
      "Protocol version 3: TEXT kind 3 carries text to type, which is what the phone’s keyboard screen sends.",
  },
  {
    version: "0.3.0",
    date: "earlier",
    summary:
      "Protocol version 2: TEXT kind 2 carries the timeline, and a version mismatch is refused with the laptop’s own version so the phone can name which side is old. The rulers become slide-along rather than turned round a corner point.",
  },
  {
    version: "0.1.0",
    date: "earlier",
    summary: "Protocol version 1: HELLO through STATE. The first release.",
  },
];

const LIMIT_VARIANT: Record<Limit["kind"], "default" | "outline" | "solid"> = {
  "not built": "default",
  unverified: "solid",
  accepted: "outline",
};

/**
 * The reference sections that close /docs: decisions, limits, history, and the licence
 * and credits.
 */
export function ReferenceSections({ lang }: { lang: Lang }) {
  const t = getDocs(lang);
  const newTab = getDictionary(lang)["link.newTab"];

  const decisions: Decision[] = [
    {
      id: "transport",
      question: "docs.decisions.transportQ",
      answer: "docs.decisions.transportA",
      rejected: "docs.decisions.transportR",
    },
    {
      id: "csharp",
      question: "docs.decisions.csharpQ",
      answer: "docs.decisions.csharpA",
      rejected: "docs.decisions.csharpR",
    },
    {
      id: "tray",
      question: "docs.decisions.trayQ",
      answer: "docs.decisions.trayA",
    },
    {
      id: "binary",
      question: "docs.decisions.binaryQ",
      answer: "docs.decisions.binaryA",
    },
    {
      id: "semantic",
      question: "docs.decisions.semanticQ",
      answer: "docs.decisions.semanticA",
    },
    {
      id: "fixtures",
      question: "docs.decisions.fixturesQ",
      answer: "docs.decisions.fixturesA",
    },
    {
      id: "views",
      question: "docs.decisions.viewsQ",
      answer: "docs.decisions.viewsA",
    },
    {
      id: "trust",
      question: "docs.decisions.trustQ",
      answer: "docs.decisions.trustA",
    },
    {
      id: "drop",
      question: "docs.decisions.dropQ",
      answer: "docs.decisions.dropA",
    },
    {
      id: "brightness",
      question: "docs.decisions.brightnessQ",
      answer: "docs.decisions.brightnessA",
    },
    {
      id: "release",
      question: "docs.decisions.releaseQ",
      answer: "docs.decisions.releaseA",
    },
    {
      id: "lock",
      question: "docs.decisions.lockQ",
      answer: "docs.decisions.lockA",
    },
    {
      id: "placement",
      question: "docs.decisions.placementQ",
      answer: "docs.decisions.placementA",
    },
    {
      id: "twofinger",
      question: "docs.decisions.twofingerQ",
      answer: "docs.decisions.twofingerA",
    },
    {
      id: "vigem",
      question: "docs.decisions.vigemQ",
      answer: "docs.decisions.vigemA",
      rejected: "docs.decisions.vigemR",
    },
    {
      id: "unistroke",
      question: "docs.decisions.unistrokeQ",
      answer: "docs.decisions.unistrokeA",
      rejected: "docs.decisions.unistrokeR",
    },
    {
      id: "layoutnames",
      question: "docs.decisions.layoutnamesQ",
      answer: "docs.decisions.layoutnamesA",
    },
    {
      id: "monogram",
      question: "docs.decisions.monogramQ",
      answer: "docs.decisions.monogramA",
    },
    {
      id: "theme",
      question: "docs.decisions.themeQ",
      answer: "docs.decisions.themeA",
    },
    {
      id: "singleinstance",
      question: "docs.decisions.singleinstanceQ",
      answer: "docs.decisions.singleinstanceA",
    },
    {
      id: "versionednames",
      question: "docs.decisions.versionednamesQ",
      answer: "docs.decisions.versionednamesA",
    },
  ];

  const limits: Limit[] = [
    {
      title: "docs.limits.rttTitle",
      body: "docs.limits.rttBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.feelTitle",
      body: "docs.limits.feelBody",
      kind: "unverified",
    },
    {
      title: "docs.limits.shapesTitle",
      body: "docs.limits.shapesBody",
      kind: "unverified",
    },
    {
      title: "docs.limits.vigemArchivedTitle",
      body: "docs.limits.vigemArchivedBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.vigemReconnectTitle",
      body: "docs.limits.vigemReconnectBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.layout2xTitle",
      body: "docs.limits.layout2xBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.backlightTitle",
      body: "docs.limits.backlightBody",
      kind: "not built",
    },
    {
      title: "docs.limits.backGestureTitle",
      body: "docs.limits.backGestureBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.seekingTitle",
      body: "docs.limits.seekingBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.backgroundTabTitle",
      body: "docs.limits.backgroundTabBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.elevatedTitle",
      body: "docs.limits.elevatedBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.unsignedExeTitle",
      body: "docs.limits.unsignedExeBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.macAdHocTitle",
      body: "docs.limits.macAdHocBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.macHardwareTitle",
      body: "docs.limits.macHardwareBody",
      kind: "accepted",
    },
    {
      title: "docs.limits.linuxHardwareTitle",
      body: "docs.limits.linuxHardwareBody",
      kind: "unverified",
    },
  ];

  const limitLabel: Record<Limit["kind"], string> = {
    "not built": t["docs.limits.kindNotBuilt"],
    unverified: t["docs.limits.kindUnverified"],
    accepted: t["docs.limits.kindAccepted"],
  };

  return (
    <>
      <Section
        id="decisions"
        eyebrow={t["docs.decisions.eyebrow"]}
        title={t["docs.decisions.title"]}
        lede={t["docs.decisions.lede"]}
      >
        <Accordion
          type="multiple"
          className="bg-card shadow-card rounded-[var(--radius-panel)] px-5"
        >
          {decisions.map((decision) => (
            <AccordionItem key={decision.id} value={decision.id}>
              <AccordionTrigger>{t[decision.question]}</AccordionTrigger>
              <AccordionContent>
                <p>{t[decision.answer]}</p>
                {decision.rejected ? (
                  <p className="mt-3">
                    <span className="label">{t["docs.decisions.rejected"]}</span>{" "}
                    <span className="ms-1">{t[decision.rejected]}</span>
                  </p>
                ) : null}
              </AccordionContent>
            </AccordionItem>
          ))}
        </Accordion>
      </Section>

      <Section
        id="limits"
        eyebrow={t["docs.limits.eyebrow"]}
        title={t["docs.limits.title"]}
        lede={t["docs.limits.lede"]}
      >
        <div className="grid gap-3">
          {limits.map((limit) => (
            <div
              key={limit.title}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <div className="flex flex-wrap items-start justify-between gap-3">
                <p className="text-base font-bold">{t[limit.title]}</p>
                <Badge variant={LIMIT_VARIANT[limit.kind]}>
                  {limitLabel[limit.kind]}
                </Badge>
              </div>
              <p className="text-dim mt-2 max-w-[70ch] text-[0.9375rem] leading-relaxed">
                {t[limit.body]}
              </p>
            </div>
          ))}
        </div>

        <Sub id="not-goals">{t["docs.limits.notGoalsTitle"]}</Sub>
        <P>{t["docs.limits.notGoalsBody"]}</P>
      </Section>

      <Section
        id="history"
        eyebrow={t["docs.history.eyebrow"]}
        title={t["docs.history.title"]}
        lede={md(t["docs.history.lede"], {
          changelog: (
            <ExternalLink href={`${REPO}/blob/main/CHANGELOG.md`} newTab={newTab}>
              CHANGELOG.md
            </ExternalLink>
          ),
        })}
      >
        <div
          className="grid gap-3"
          lang={lang === "en" ? undefined : "en"}
          dir={lang === "en" ? undefined : "ltr"}
        >
          {HISTORY.map((entry) => (
            <div
              key={entry.version}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <div className="flex flex-wrap items-baseline gap-3">
                <p className="text-lg font-bold">{entry.version}</p>
                {entry.date && <span className="label">{entry.date}</span>}
              </div>
              <p className="text-dim mt-2 max-w-[70ch] text-[0.9375rem] leading-relaxed">
                {entry.summary}
              </p>
            </div>
          ))}
        </div>

        <Note label={t["docs.history.noteLabel"]}>{t["docs.history.note"]}</Note>
      </Section>

      <Section
        id="code-signing"
        eyebrow={t["docs.credits.eyebrow"]}
        title={t["docs.signing.title"]}
      >
        <P>{md(t["docs.signing.status"])}</P>
        <P>
          {md(t["docs.signing.applying"], {
            signpathIo: (text) => (
              <ExternalLink href="https://about.signpath.io" newTab={newTab}>
                {text}
              </ExternalLink>
            ),
            signpath: (text) => (
              <ExternalLink href="https://signpath.org" newTab={newTab}>
                {text}
              </ExternalLink>
            ),
          })}
        </P>
        <P>
          {md(t["docs.signing.scope"], {
            repo: (text) => (
              <ExternalLink href={REPO} newTab={newTab}>
                {text}
              </ExternalLink>
            ),
          })}
        </P>
        <P>
          {md(t["docs.signing.roles"], {
            maintainer: (text) => (
              <ExternalLink href="https://github.com/akshit-bansal11" newTab={newTab}>
                {text}
              </ExternalLink>
            ),
          })}
        </P>
        <P>
          {md(t["docs.signing.privacy"], {
            data: (text) => (
              <ExternalLink
                href={`${REPO}/blob/main/docs/DATA-AND-PERMISSIONS.md`}
                newTab={newTab}
              >
                {text}
              </ExternalLink>
            ),
          })}
        </P>
        <P>
          {md(t["docs.signing.report"], {
            advisory: (text) => (
              <ExternalLink href={`${REPO}/security/advisories/new`} newTab={newTab}>
                {text}
              </ExternalLink>
            ),
            email: <a href={`mailto:${SUPPORT_EMAIL}`}>{SUPPORT_EMAIL}</a>,
          })}
        </P>
      </Section>

      <Section
        id="credits"
        eyebrow={t["docs.credits.eyebrow"]}
        title={t["docs.credits.title"]}
        lede={t["docs.credits.lede"]}
      >
        <ul className="text-dim max-w-[70ch] list-disc space-y-2 ps-5 text-[0.9375rem] leading-relaxed">
          <li>
            {md(t["docs.credits.icons"], {
              lucide: (
                <ExternalLink href="https://lucide.dev" newTab={newTab}>
                  Lucide
                </ExternalLink>
              ),
            })}
          </li>
          <li>
            {md(t["docs.credits.typeface"], {
              lato: (
                <ExternalLink href="https://www.latofonts.com" newTab={newTab}>
                  Lato
                </ExternalLink>
              ),
              jetbrainsMono: (
                <ExternalLink
                  href="https://github.com/JetBrains/JetBrainsMono"
                  newTab={newTab}
                >
                  JetBrains Mono
                </ExternalLink>
              ),
            })}
          </li>
          <li>{t["docs.credits.logos"]}</li>
          <li>
            {md(t["docs.credits.deps"], {
              vigemClient: (
                <ExternalLink
                  href="https://github.com/nefarius/ViGEm.NET"
                  newTab={newTab}
                >
                  Nefarius.ViGEm.Client
                </ExternalLink>
              ),
              androidSvg: (
                <ExternalLink
                  href="https://github.com/BigBadaboom/androidsvg"
                  newTab={newTab}
                >
                  AndroidSVG
                </ExternalLink>
              ),
            })}
          </li>
          <li>
            {md(t["docs.credits.linux"], {
              avalonia: (
                <ExternalLink href="https://avaloniaui.net" newTab={newTab}>
                  Avalonia
                </ExternalLink>
              ),
            })}
          </li>
          <li>
            {md(t["docs.credits.vigemBus"], {
              vigemBus: (
                <ExternalLink
                  href="https://github.com/nefarius/ViGEmBus"
                  newTab={newTab}
                >
                  ViGEmBus
                </ExternalLink>
              ),
            })}
          </li>
        </ul>
      </Section>
    </>
  );
}
