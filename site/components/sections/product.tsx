import { CodeBlock } from "@/components/code-block";
import { C, ExternalLink, Note, P, Section, Sub } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { type DocsDictionary, getDictionary, getDocs } from "@/i18n/dictionaries";
import type { Lang } from "@/i18n/languages";
import { md } from "@/i18n/md";
import { LATEST_RELEASE } from "@/lib/nav";
import { DOWNLOADS, RELEASE_VERSION } from "@/lib/release";

type DocsKey = keyof DocsDictionary;

const FEATURES: { title: DocsKey; body: DocsKey }[] = [
  {
    title: "docs.overview.featureCornerRulersTitle",
    body: "docs.overview.featureCornerRulersBody",
  },
  {
    title: "docs.overview.featureTrackpadTitle",
    body: "docs.overview.featureTrackpadBody",
  },
  {
    title: "docs.overview.featureMediaTitle",
    body: "docs.overview.featureMediaBody",
  },
  {
    title: "docs.overview.featureKeyboardTitle",
    body: "docs.overview.featureKeyboardBody",
  },
  {
    title: "docs.overview.featureGamepadTitle",
    body: "docs.overview.featureGamepadBody",
  },
  {
    title: "docs.overview.featureShapesTitle",
    body: "docs.overview.featureShapesBody",
  },
  {
    title: "docs.overview.featureMacrosTitle",
    body: "docs.overview.featureMacrosBody",
  },
  {
    title: "docs.overview.featureControlsTitle",
    body: "docs.overview.featureControlsBody",
  },
  {
    title: "docs.overview.featureClipboardTitle",
    body: "docs.overview.featureClipboardBody",
  },
  {
    title: "docs.overview.featureMultiLaptopTitle",
    body: "docs.overview.featureMultiLaptopBody",
  },
  {
    title: "docs.overview.featureAnnotateTitle",
    body: "docs.overview.featureAnnotateBody",
  },
  {
    title: "docs.overview.featureCaptureTitle",
    body: "docs.overview.featureCaptureBody",
  },
  {
    title: "docs.overview.featureSecurityTitle",
    body: "docs.overview.featureSecurityBody",
  },
  {
    title: "docs.overview.featureLiveStateTitle",
    body: "docs.overview.featureLiveStateBody",
  },
  {
    title: "docs.overview.featureSendFilesTitle",
    body: "docs.overview.featureSendFilesBody",
  },
  {
    title: "docs.overview.featureUpdateTitle",
    body: "docs.overview.featureUpdateBody",
  },
  {
    title: "docs.overview.featurePresenterTitle",
    body: "docs.overview.featurePresenterBody",
  },
  {
    title: "docs.overview.featureClipboardHistoryTitle",
    body: "docs.overview.featureClipboardHistoryBody",
  },
  {
    title: "docs.overview.featureStatsTitle",
    body: "docs.overview.featureStatsBody",
  },
  {
    title: "docs.overview.featureOverlaysTitle",
    body: "docs.overview.featureOverlaysBody",
  },
  {
    title: "docs.overview.featureAppProfilesTitle",
    body: "docs.overview.featureAppProfilesBody",
  },
  {
    title: "docs.overview.featureAirMouseTitle",
    body: "docs.overview.featureAirMouseBody",
  },
  {
    title: "docs.overview.featureFloatingDialsTitle",
    body: "docs.overview.featureFloatingDialsBody",
  },
  {
    title: "docs.overview.featurePowerTitle",
    body: "docs.overview.featurePowerBody",
  },
  {
    title: "docs.overview.featureQuickSettingsTitle",
    body: "docs.overview.featureQuickSettingsBody",
  },
  {
    title: "docs.overview.featureLaptopNotificationsTitle",
    body: "docs.overview.featureLaptopNotificationsBody",
  },
  {
    title: "docs.overview.featureAiTitle",
    body: "docs.overview.featureAiBody",
  },
  {
    title: "docs.overview.featureDataTitle",
    body: "docs.overview.featureDataBody",
  },
];

/** The user guide's first half on /docs: the overview and installing. [UsageSections] carries on from here. */
export function ProductSections({ lang }: { lang: Lang }) {
  const t = getDocs(lang);
  const newTab = getDictionary(lang)["link.newTab"];

  return (
    <>
      <Section
        id="overview"
        eyebrow={t["docs.overview.eyebrow"]}
        title={t["docs.overview.title"]}
        lede={t["docs.overview.lede"]}
      >
        <P>{t["docs.overview.p1"]}</P>
        <P>{t["docs.overview.p2"]}</P>
        <P>{t["docs.overview.p3"]}</P>

        <Sub id="what-it-does">{t["docs.overview.featuresHeading"]}</Sub>
        <div className="grid gap-3 sm:grid-cols-2">
          {FEATURES.map((feature) => (
            <div
              key={feature.title}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <p className="text-base font-bold">{t[feature.title]}</p>
              <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
                {t[feature.body]}
              </p>
            </div>
          ))}
        </div>

        <Note label={t["docs.overview.speedNoteLabel"]}>
          {md(t["docs.overview.speedNote"])}
        </Note>
      </Section>

      <Section
        id="install"
        eyebrow={t["docs.install.eyebrow"]}
        title={t["docs.install.title"]}
        lede={md(t["docs.install.lede"], {
          version: RELEASE_VERSION,
          allDownloads: (text) => (
            <ExternalLink href={LATEST_RELEASE} newTab={newTab}>
              {text}
            </ExternalLink>
          ),
        })}
      >
        <Note label={t["docs.install.testingNoteLabel"]}>
          <p className="mb-3">{md(t["docs.install.testingNoteP1"])}</p>
          <p>{t["docs.install.testingNoteP2"]}</p>
        </Note>

        <Tabs defaultValue="windows">
          <TabsList>
            <TabsTrigger value="windows">Windows</TabsTrigger>
            <TabsTrigger value="mac">Mac</TabsTrigger>
            <TabsTrigger value="linux">Linux</TabsTrigger>
            <TabsTrigger value="android">{t["docs.install.tabPhone"]}</TabsTrigger>
          </TabsList>

          <TabsContent value="windows" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">{t["docs.install.windowsVersionBadge"]}</Badge>
              <Badge variant="outline">{t["docs.install.windowsArchBadge"]}</Badge>
              <Badge variant="outline">{DOWNLOADS.windows.file}</Badge>
              {DOWNLOADS.windowsPortable && (
                <Badge variant="outline">{DOWNLOADS.windowsPortable.file}</Badge>
              )}
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 ps-5 text-[0.9375rem] leading-relaxed">
              <li>
                {md(
                  t[
                    DOWNLOADS.windowsPortable
                      ? "docs.install.windowsStep1Setup"
                      : "docs.install.windowsStep1"
                  ],
                  {
                    file: (
                      <ExternalLink href={DOWNLOADS.windows.href} newTab={newTab}>
                        {DOWNLOADS.windows.file}
                      </ExternalLink>
                    ),
                    portable: DOWNLOADS.windowsPortable && (
                      <ExternalLink
                        href={DOWNLOADS.windowsPortable.href}
                        newTab={newTab}
                      >
                        {DOWNLOADS.windowsPortable.file}
                      </ExternalLink>
                    ),
                  },
                )}
              </li>
              <li>{md(t["docs.install.windowsStep2"])}</li>
              <li>{md(t["docs.install.windowsStep3"])}</li>
            </ol>
            <P>
              {md(t["docs.install.windowsUpdateP"], {
                file: <C>{DOWNLOADS.windows.file}</C>,
              })}
            </P>
            <Note label={t["docs.install.vigemNoteLabel"]}>
              <p className="mb-3">{t["docs.install.vigemNoteP1"]}</p>
              <p className="mb-3">
                {md(t["docs.install.vigemNoteP2"], {
                  vigemBus: (
                    <ExternalLink
                      href="https://github.com/nefarius/ViGEmBus/releases/latest"
                      newTab={newTab}
                    >
                      ViGEmBus
                    </ExternalLink>
                  ),
                })}
              </p>
              <p>{md(t["docs.install.vigemNoteP3"])}</p>
            </Note>
          </TabsContent>

          <TabsContent value="mac" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">{t["docs.install.macVersionBadge"]}</Badge>
              <Badge variant="outline">{t["docs.install.macArchBadge"]}</Badge>
              <Badge variant="outline">{DOWNLOADS.mac.file}</Badge>
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 ps-5 text-[0.9375rem] leading-relaxed">
              <li>
                {md(t["docs.install.macStep1"], {
                  file: (
                    <ExternalLink href={DOWNLOADS.mac.href} newTab={newTab}>
                      {DOWNLOADS.mac.file}
                    </ExternalLink>
                  ),
                })}
              </li>
              <li>{md(t["docs.install.macStep2"])}</li>
              <li>{md(t["docs.install.macStep3"])}</li>
              <li>{md(t["docs.install.macStep4"])}</li>
            </ol>
            <Note label={t["docs.install.macAfterUpdateLabel"]}>
              {t["docs.install.macAfterUpdateNote"]}
            </Note>
            <Note label={t["docs.install.testingNoteLabel"]}>
              {t["docs.install.macTestingNote"]}
            </Note>
          </TabsContent>

          <TabsContent value="linux" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">{t["docs.install.linuxBadge"]}</Badge>
              <Badge variant="outline">{DOWNLOADS.linux.file}</Badge>
              {DOWNLOADS.linuxArm && (
                <Badge variant="outline">{DOWNLOADS.linuxArm.file}</Badge>
              )}
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 ps-5 text-[0.9375rem] leading-relaxed">
              <li>
                {DOWNLOADS.linuxArm
                  ? md(t["docs.install.linuxStep1WithArm"], {
                      file: (
                        <ExternalLink href={DOWNLOADS.linux.href} newTab={newTab}>
                          {DOWNLOADS.linux.file}
                        </ExternalLink>
                      ),
                      armFile: (
                        <ExternalLink href={DOWNLOADS.linuxArm.href} newTab={newTab}>
                          {DOWNLOADS.linuxArm.file}
                        </ExternalLink>
                      ),
                      sums: (
                        <ExternalLink href={DOWNLOADS.sums.href} newTab={newTab}>
                          {DOWNLOADS.sums.file}
                        </ExternalLink>
                      ),
                    })
                  : md(t["docs.install.linuxStep1"], {
                      file: (
                        <ExternalLink href={DOWNLOADS.linux.href} newTab={newTab}>
                          {DOWNLOADS.linux.file}
                        </ExternalLink>
                      ),
                      sums: (
                        <ExternalLink href={DOWNLOADS.sums.href} newTab={newTab}>
                          {DOWNLOADS.sums.file}
                        </ExternalLink>
                      ),
                    })}
              </li>
              <li>{t["docs.install.linuxStep2"]}</li>
              <li>{md(t["docs.install.linuxStep3"])}</li>
            </ol>
            <CodeBlock
              lang={lang}
              title={t["docs.install.linuxCodeTitle"]}
              code={`tar xzf ${DOWNLOADS.linux.file}
cd edgepad-${RELEASE_VERSION}
sudo ./install.sh`}
              caption={t["docs.install.linuxCodeCaption"]}
            />
            <Note label={t["docs.install.linuxInstallerLabel"]}>
              <p className="mb-3">{md(t["docs.install.linuxInstallerP1"])}</p>
              <p>{md(t["docs.install.linuxInstallerP2"])}</p>
            </Note>
            <Note label={t["docs.install.testingNoteLabel"]}>
              {md(t["docs.install.linuxTestingNote"])}
            </Note>
          </TabsContent>

          <TabsContent value="android" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">{t["docs.install.phoneVersionBadge"]}</Badge>
              <Badge variant="outline">{DOWNLOADS.phone.file}</Badge>
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 ps-5 text-[0.9375rem] leading-relaxed">
              <li>
                {md(t["docs.install.phoneStep1"], {
                  file: (
                    <ExternalLink href={DOWNLOADS.phone.href} newTab={newTab}>
                      {DOWNLOADS.phone.file}
                    </ExternalLink>
                  ),
                })}
              </li>
              <li>{md(t["docs.install.phoneStep2"])}</li>
              <li>{md(t["docs.install.phoneStep3"])}</li>
              <li>{md(t["docs.install.phoneStep4"])}</li>
            </ol>
          </TabsContent>
        </Tabs>

        <Sub id="pairing-and-first-connection">{t["docs.install.pairingHeading"]}</Sub>
        <ol className="text-dim max-w-[68ch] list-decimal space-y-3 ps-5 text-[0.9375rem] leading-relaxed">
          <li>{md(t["docs.install.pairingStep1"])}</li>
          <li>{t["docs.install.pairingStep2"]}</li>
          <li>{md(t["docs.install.pairingStep3"])}</li>
          <li>{md(t["docs.install.pairingStep4"])}</li>
        </ol>

        <Sub id="wi-fi-and-usb-connections">{t["docs.install.wifiHeading"]}</Sub>
        <P>{t["docs.install.wifiIntro"]}</P>
        <ol className="text-dim max-w-[68ch] list-decimal space-y-3 ps-5 text-[0.9375rem] leading-relaxed">
          <li>{md(t["docs.install.wifiStep1"])}</li>
          <li>{md(t["docs.install.wifiStep2"])}</li>
          <li>{md(t["docs.install.wifiStep3"])}</li>
          <li>{md(t["docs.install.wifiStep4"])}</li>
          <li>{md(t["docs.install.wifiStep5"])}</li>
        </ol>
      </Section>
    </>
  );
}
