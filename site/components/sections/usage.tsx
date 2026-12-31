import { CodeBlock } from "@/components/code-block";
import { Note, P, Section, Sub } from "@/components/section";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { type DocsDictionary, getDocs } from "@/i18n/dictionaries";
import type { Lang } from "@/i18n/languages";
import { md } from "@/i18n/md";
import { DOWNLOADS } from "@/lib/release";

type DocsKey = keyof DocsDictionary;

const SURFACE: { where: DocsKey; touch?: DocsKey; laptop: DocsKey }[] = [
  {
    where: "docs.using.surfaceCornerWhere",
    touch: "docs.using.surfaceCornerSlideTouch",
    laptop: "docs.using.surfaceCornerSlideLaptop",
  },
  {
    where: "docs.using.surfaceCornerWhere",
    touch: "docs.using.surfaceCornerTapTouch",
    laptop: "docs.using.surfaceCornerTapLaptop",
  },
  {
    where: "docs.using.surfaceOneFingerWhere",
    touch: "docs.using.surfaceOneFingerTouch",
    laptop: "docs.using.surfaceOneFingerLaptop",
  },
  {
    where: "docs.using.surfaceTwoWhere",
    touch: "docs.using.surfaceTwoDragTouch",
    laptop: "docs.using.surfaceTwoDragLaptop",
  },
  {
    where: "docs.using.surfaceTwoWhere",
    touch: "docs.using.surfaceTwoPinchTouch",
    laptop: "docs.using.surfaceTwoPinchLaptop",
  },
  {
    where: "docs.using.surfaceTwoWhere",
    touch: "docs.using.surfaceTwoTapTouch",
    laptop: "docs.using.surfaceTwoTapLaptop",
  },
  {
    where: "docs.using.surfaceMultiWhere",
    touch: "docs.using.surfaceMultiTouch",
    laptop: "docs.using.surfaceMultiLaptop",
  },
  {
    where: "docs.using.surfaceShapeWhere",
    touch: "docs.using.surfaceShapeTouch",
    laptop: "docs.using.surfaceShapeLaptop",
  },
  {
    where: "docs.using.surfaceTopWhere",
    touch: "docs.using.surfaceTopTouch",
    laptop: "docs.using.surfaceTopLaptop",
  },
  {
    where: "docs.using.surfaceBackWhere",
    laptop: "docs.using.surfaceBackLaptop",
  },
];

const DEFAULT_GESTURES: { fingers: DocsKey; gesture: DocsKey; does: DocsKey }[] = [
  {
    fingers: "docs.using.fingersThree",
    gesture: "docs.using.gestureLeftRight",
    does: "docs.using.gestureThreeLeftRight",
  },
  {
    fingers: "docs.using.fingersThree",
    gesture: "docs.using.gestureUp",
    does: "docs.using.gestureThreeUp",
  },
  {
    fingers: "docs.using.fingersThree",
    gesture: "docs.using.gestureDown",
    does: "docs.using.gestureThreeDown",
  },
  {
    fingers: "docs.using.fingersThree",
    gesture: "docs.using.gestureTap",
    does: "docs.using.gestureThreeTap",
  },
  {
    fingers: "docs.using.fingersFour",
    gesture: "docs.using.gestureLeftRight",
    does: "docs.using.gestureFourLeftRight",
  },
  {
    fingers: "docs.using.fingersFour",
    gesture: "docs.using.gestureTap",
    does: "docs.using.gestureFourTap",
  },
];

const CAPTURE: { os: string; region: DocsKey; screen: DocsKey; record: DocsKey }[] = [
  {
    os: "Windows",
    region: "docs.using.captureWindowsRegion",
    screen: "docs.using.captureWindowsScreen",
    record: "docs.using.captureWindowsRecord",
  },
  {
    os: "Mac",
    region: "docs.using.captureMacRegion",
    screen: "docs.using.captureMacScreen",
    record: "docs.using.captureMacRecord",
  },
  {
    os: "Linux",
    region: "docs.using.captureLinuxRegion",
    screen: "docs.using.captureLinuxScreen",
    record: "docs.using.captureLinuxRecord",
  },
];

const SETTINGS_CARDS: { title: DocsKey; body: DocsKey }[] = [
  {
    title: "docs.settings.cardSurfaceTitle",
    body: "docs.settings.cardSurfaceBody",
  },
  {
    title: "docs.settings.cardControlsTitle",
    body: "docs.settings.cardControlsBody",
  },
  {
    title: "docs.settings.cardSystemTitle",
    body: "docs.settings.cardSystemBody",
  },
];

/** The phone's own failure messages (android strings.xml), each with its fix. */
const TROUBLE: { says: DocsKey; fix: DocsKey }[] = [
  {
    says: "docs.troubleshooting.hungUpSays",
    fix: "docs.troubleshooting.hungUpFix",
  },
  {
    says: "docs.troubleshooting.refusedSays",
    fix: "docs.troubleshooting.refusedFix",
  },
  {
    says: "docs.troubleshooting.noAnswerSays",
    fix: "docs.troubleshooting.noAnswerFix",
  },
  {
    says: "docs.troubleshooting.unrecognisedSays",
    fix: "docs.troubleshooting.unrecognisedFix",
  },
  {
    says: "docs.troubleshooting.unprovenSays",
    fix: "docs.troubleshooting.unprovenFix",
  },
  {
    says: "docs.troubleshooting.pairingFailedSays",
    fix: "docs.troubleshooting.pairingFailedFix",
  },
  {
    says: "docs.troubleshooting.pairingPausedSays",
    fix: "docs.troubleshooting.pairingPausedFix",
  },
  {
    says: "docs.troubleshooting.tooManyPinsSays",
    fix: "docs.troubleshooting.tooManyPinsFix",
  },
  {
    says: "docs.troubleshooting.unpairedSays",
    fix: "docs.troubleshooting.unpairedFix",
  },
  {
    says: "docs.troubleshooting.noLaptopsSays",
    fix: "docs.troubleshooting.noLaptopsFix",
  },
];

/** The user guide's second half on /docs: using the surface, the settings, and troubleshooting. */
export function UsageSections({ lang }: { lang: Lang }) {
  const t = getDocs(lang);
  const tableLabel = t["docs.shell.tableScroll"];

  return (
    <>
      <Section
        id="using"
        eyebrow={t["docs.using.eyebrow"]}
        title={t["docs.using.title"]}
        lede={t["docs.using.lede"]}
      >
        <Sub id="the-control-surface">{t["docs.using.surfaceHeading"]}</Sub>
        <Table label={tableLabel}>
          <TableHeader>
            <TableRow>
              <TableHead>{t["docs.using.colWhere"]}</TableHead>
              <TableHead>{t["docs.using.colTouch"]}</TableHead>
              <TableHead>{t["docs.using.colLaptopDoes"]}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {SURFACE.map((row) => (
              <TableRow key={`${row.where}:${row.touch ?? ""}`}>
                <TableCell className="font-mono text-[0.8125rem] whitespace-nowrap">
                  {t[row.where]}
                </TableCell>
                <TableCell className="text-dim text-[0.8125rem]">
                  {row.touch ? t[row.touch] : "—"}
                </TableCell>
                <TableCell className="text-[0.875rem]">{t[row.laptop]}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Note label={t["docs.using.twoFingerNoteLabel"]}>
          {t["docs.using.twoFingerNote"]}
        </Note>

        <Sub id="default-three-and-four-finger-gestures">
          {t["docs.using.gesturesHeading"]}
        </Sub>
        <P>{md(t["docs.using.gesturesIntro"], {}, "plain")}</P>
        <Table label={tableLabel}>
          <TableHeader>
            <TableRow>
              <TableHead>{t["docs.using.colFingers"]}</TableHead>
              <TableHead>{t["docs.using.colGesture"]}</TableHead>
              <TableHead>{t["docs.using.colLaptopDoes"]}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {DEFAULT_GESTURES.map((row) => (
              <TableRow key={`${row.fingers}:${row.gesture}`}>
                <TableCell className="font-mono text-[0.8125rem]">
                  {t[row.fingers]}
                </TableCell>
                <TableCell className="text-dim text-[0.8125rem]">
                  {t[row.gesture]}
                </TableCell>
                <TableCell className="text-[0.875rem]">{t[row.does]}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Sub id="the-corner-dials">{t["docs.using.dialsHeading"]}</Sub>
        <P>{t["docs.using.dialsP1"]}</P>
        <P>{md(t["docs.using.dialsP2"], {}, "plain")}</P>

        <Sub id="focusing-and-locking-the-pad">{t["docs.using.focusHeading"]}</Sub>
        <P>{t["docs.using.focusP1"]}</P>
        <P>{t["docs.using.focusP2"]}</P>

        <Sub id="shapes">{t["docs.using.shapesHeading"]}</Sub>
        <P>{md(t["docs.using.shapesP1"], {}, "plain")}</P>
        <P>{t["docs.using.shapesP2"]}</P>
        <P>{t["docs.using.shapesP3"]}</P>

        <Sub id="macro-buttons">{t["docs.using.macrosHeading"]}</Sub>
        <P>{md(t["docs.using.macrosP1"], {}, "plain")}</P>
        <P>{md(t["docs.using.macrosP2"], {}, "plain")}</P>
        <P>{t["docs.using.macrosP3"]}</P>
        <P>{t["docs.using.macrosP4"]}</P>

        <Sub id="share-clipboard">{t["docs.using.clipboardHeading"]}</Sub>
        <P>{t["docs.using.clipboardP1"]}</P>
        <P>{md(t["docs.using.clipboardP2"])}</P>
        <P>{t["docs.using.clipboardP3"]}</P>

        <Sub id="security-levels-and-the-pin">{t["docs.using.securityHeading"]}</Sub>
        <P>{md(t["docs.using.securityP1"], {}, "plain")}</P>
        <P>{t["docs.using.securityP2"]}</P>
        <P>{t["docs.using.securityP3"]}</P>

        <Sub id="controls-annotate-sign-and-capture">
          {t["docs.using.controlsHeading"]}
        </Sub>
        <P>{md(t["docs.using.controlsP1"], {}, "plain")}</P>
        <P>{md(t["docs.using.screensP1"], {}, "plain")}</P>
        <P>{md(t["docs.using.screensP2"], {}, "plain")}</P>
        <P>{md(t["docs.using.controlsP2"], {}, "plain")}</P>
        <P>{t["docs.using.controlsP3"]}</P>
        <Table label={tableLabel}>
          <TableHeader>
            <TableRow>
              <TableHead>{t["docs.using.colLaptop"]}</TableHead>
              <TableHead>{t["docs.using.colRegion"]}</TableHead>
              <TableHead>{t["docs.using.colWholeScreen"]}</TableHead>
              <TableHead>{t["docs.using.colRecording"]}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {CAPTURE.map((row) => (
              <TableRow key={row.os}>
                <TableCell className="font-mono text-[0.8125rem] whitespace-nowrap">
                  {row.os}
                </TableCell>
                <TableCell className="text-[0.875rem]">{t[row.region]}</TableCell>
                <TableCell className="text-[0.875rem]">{t[row.screen]}</TableCell>
                <TableCell className="text-[0.875rem]">{t[row.record]}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Sub id="send-a-file">{t["docs.using.sendFileHeading"]}</Sub>
        <P>{md(t["docs.using.sendFileP1"], {}, "plain")}</P>

        <Sub id="presenter-and-laser-pointer">{t["docs.using.presenterHeading"]}</Sub>
        <P>{md(t["docs.using.presenterP1"], {}, "plain")}</P>

        <Sub id="clipboard-history-and-stats">
          {t["docs.using.historyStatsHeading"]}
        </Sub>
        <P>{md(t["docs.using.historyStatsP1"], {}, "plain")}</P>
        <P>{md(t["docs.using.historyStatsP2"], {}, "plain")}</P>

        <Sub id="overlays-air-mouse-and-more">{t["docs.using.overlaysHeading"]}</Sub>
        <P>{md(t["docs.using.overlaysP1"], {}, "plain")}</P>

        <Sub id="for-developers-ai-screen">{t["docs.using.aiHeading"]}</Sub>
        <P>{md(t["docs.using.aiP1"], {}, "plain")}</P>

        <Sub id="what-edgepad-uses">{t["docs.using.dataHeading"]}</Sub>
        <P>{md(t["docs.using.dataP1"], {}, "plain")}</P>
      </Section>

      <Section
        id="settings"
        eyebrow={t["docs.settings.eyebrow"]}
        title={t["docs.settings.title"]}
        lede={t["docs.settings.lede"]}
      >
        <P>{t["docs.settings.intro"]}</P>
        <div className="grid gap-3 sm:grid-cols-2">
          {SETTINGS_CARDS.map((item) => (
            <div
              key={item.title}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <p className="text-base font-bold">{t[item.title]}</p>
              <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
                {t[item.body]}
              </p>
            </div>
          ))}
        </div>

        <P>{md(t["docs.settings.themeP"])}</P>
        <P>{t["docs.settings.orientationP"]}</P>

        <Sub id="devices-and-connection">{t["docs.settings.devicesHeading"]}</Sub>
        <P>{md(t["docs.settings.devicesP1"], {}, "plain")}</P>
        <P>{md(t["docs.settings.devicesP2"], {}, "plain")}</P>
        <P>{t["docs.settings.devicesP3"]}</P>
        <P>{md(t["docs.settings.devicesP4"], {}, "plain")}</P>
        <P>{t["docs.settings.devicesP5"]}</P>

        <Sub id="where-the-laptop-keeps-things">{t["docs.settings.filesHeading"]}</Sub>
        <CodeBlock
          lang={lang}
          title={t["docs.settings.filesTitle"]}
          code={t["docs.settings.filesCode"]}
          caption={t["docs.settings.filesCaption"]}
        />
      </Section>

      <Section
        id="troubleshooting"
        eyebrow={t["docs.troubleshooting.eyebrow"]}
        title={t["docs.troubleshooting.title"]}
        lede={t["docs.troubleshooting.lede"]}
      >
        <Table label={tableLabel}>
          <TableHeader>
            <TableRow>
              <TableHead>{t["docs.troubleshooting.colSays"]}</TableHead>
              <TableHead>{t["docs.troubleshooting.colFix"]}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {TROUBLE.map((row) => (
              <TableRow key={row.says}>
                <TableCell className="text-[0.875rem]">{t[row.says]}</TableCell>
                <TableCell className="text-dim text-[0.875rem]">{t[row.fix]}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Sub id="both-halves-from-one-release">
          {t["docs.troubleshooting.mismatchHeading"]}
        </Sub>
        <P>{t["docs.troubleshooting.mismatchP"]}</P>

        <Sub id="the-gamepad-says-keyboard-mode">
          {t["docs.troubleshooting.gamepadHeading"]}
        </Sub>
        <P>{t["docs.troubleshooting.gamepadP"]}</P>

        <Sub id="input-does-nothing-on-a-mac">
          {t["docs.troubleshooting.macInputHeading"]}
        </Sub>
        <P>{md(t["docs.troubleshooting.macInputP"], {}, "plain")}</P>

        <Sub id="remove-edgepad">{t["docs.troubleshooting.removeHeading"]}</Sub>
        <ul className="text-dim max-w-[68ch] list-disc space-y-2 ps-5 text-[0.9375rem] leading-relaxed">
          {DOWNLOADS.windowsPortable && (
            <li>{md(t["docs.troubleshooting.removeWindowsSetup"])}</li>
          )}
          <li>{md(t["docs.troubleshooting.removeWindows"])}</li>
          <li>{md(t["docs.troubleshooting.removeMac"])}</li>
          <li>{md(t["docs.troubleshooting.removeLinux"])}</li>
          <li>{md(t["docs.troubleshooting.removePhone"])}</li>
        </ul>

        <Sub id="forget-one-laptop-or-phones">
          {t["docs.troubleshooting.forgetHeading"]}
        </Sub>
        <P>{md(t["docs.troubleshooting.forgetP"], {}, "plain")}</P>
      </Section>
    </>
  );
}
