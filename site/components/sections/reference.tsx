import { C, ExternalLink, Note, P, Section, Sub } from "@/components/section";
import {
  Accordion,
  AccordionContent,
  AccordionItem,
  AccordionTrigger,
} from "@/components/ui/accordion";
import { Badge } from "@/components/ui/badge";
import { REPO } from "@/lib/nav";

type Decision = { id: string; question: string; answer: string; rejected?: string };

const DECISIONS: Decision[] = [
  {
    id: "transport",
    question: "Why Bluetooth Classic RFCOMM?",
    answer:
      "It gives an ordered, encrypted byte stream on both ends between two already-paired devices, with no server and no discovery. Bluetooth was also the requirement. Wi-Fi and USB connections are an optional extra from 4.0.0.",
    rejected:
      "BLE GATT: Windows as a GATT server is unreliable across adapters, and GATT is datagram-shaped where an ordered stream is wanted. Wi-Fi or LAN: needs a shared network and a discovery step, so it is an optional extra rather than the default.",
  },
  {
    id: "csharp",
    question: "Why C# on .NET for the laptop half?",
    answer:
      "The Windows Bluetooth (WinRT), SendInput, Core Audio and WMI APIs are all first-class from .NET, and a self-contained single-file exe needs nothing installed on the laptop. The Linux app is C# too, so it shares the protocol, trust and dispatch code with the Windows one.",
    rejected: "Python, which was left open as a choice.",
  },
  {
    id: "tray",
    question: "Why a tray app rather than a Windows service?",
    answer:
      "Services run in session 0 and can neither inject input into the desktop nor reach the user’s audio session. Edgepad is a per-user tray app that starts at login through the HKCU Run key.",
  },
  {
    id: "binary",
    question: "Why binary fixed-size frames rather than JSON lines?",
    answer:
      "Latency became the priority, so each frame is a 1-byte type plus a payload whose length is fixed by that type. An unknown type closes the connection.",
  },
  {
    id: "semantic",
    question: "Why does the phone send semantic frames instead of keystrokes?",
    answer:
      "The phone recognises gestures; the laptop owns the table of what each action id does. That keeps the two halves independently versionable and makes an unknown id something to drop rather than something to misexecute.",
  },
  {
    id: "fixtures",
    question: "Why are the protocol tables plain text files?",
    answer:
      "Both test suites read protocol/frames.txt and protocol/actions.txt at run time, so one file drives assertions in two codebases and a one-sided codec change fails a test. Plain text rather than JSON because org.json is a stub that throws in JVM unit tests.",
  },
  {
    id: "views",
    question: "Why platform views on Android rather than Compose?",
    answer:
      "AGP 9 compiles Kotlin itself and its migration guide says nothing about the Compose compiler plugin under it. The control surface has to be a custom View either way, for raw MotionEvents and unbuffered dispatch. The result is that JUnit is the app’s only dependency.",
  },
  {
    id: "trust",
    question: "Why trust on first use rather than a pairing code?",
    answer:
      "Bluetooth pairing already happened in the laptop’s own Bluetooth settings, and re-asking for a code at every connection would be a second, weaker version of a step the OS did properly. Each phone is asked about once and remembered by address when the owner says yes; the Security… window lists them, each with Forget, and has Forget all…. Since 4.0.0 the owner can choose level 2 or 3 to add a six-digit PIN on top. It is only a million values, so what stops guessing is the lock-out, and pairing stays the gate.",
  },
  {
    id: "drop",
    question: "Why are unknown ids dropped rather than refused?",
    answer:
      "A malformed frame (bad type, length, magic or flag byte) closes the connection. A well-formed frame naming something this side does not know is dropped and counted. That lets a newer phone talk to an older laptop, and is why new ids do not force a protocol bump.",
  },
  {
    id: "brightness",
    question: "Why does brightness run on its own thread?",
    answer:
      "A WMI call is far slower than a frame. Queueing brightness writes would make a dial drag lag further behind the finger the longer it moved, so the worker keeps only the latest value.",
  },
  {
    id: "release",
    question: "Why does the injector release everything when a session ends?",
    answer:
      "Alt is genuinely held across frames during an app switch. A link dropped mid-gesture would otherwise leave Alt (or a mouse button) stuck down on the laptop.",
  },
  {
    id: "lock",
    question: "Why does Lock call LockWorkStation instead of sending Win+L?",
    answer: "Windows ignores an injected Win+L.",
  },
  {
    id: "placement",
    question: "Why are the dials fixed to corners?",
    answer:
      "Dials were freely placeable along the edge for several releases. They are back in the four corners because eleven kinds competing for four named places is a choice a settings screen can present, where an arbitrary position along an edge is a fiddle. The corner arc follows the display’s own rounding.",
  },
  {
    id: "twofinger",
    question: "Why are two-finger gestures no longer assignable?",
    answer:
      "Drag to scroll, pinch to zoom, tap to right-click are what a hand already expects from a trackpad. A phone that answers them differently reads as broken rather than as configured. Three and four fingers stay assignable.",
  },
  {
    id: "vigem",
    question: "Why does the gamepad need a driver you install yourself?",
    answer:
      "Windows has no way for a user-mode program to present a controller. A game that reads XInput reads a device on the bus, so producing one means a kernel driver, and ViGEmBus is the signed one that already exists. Edgepad references its client library, talks to the driver if it is there, and falls back to sending keyboard keys if it is not, which is the state most laptops are in, and the laptop says which state it is in rather than letting the pad fail silently.",
    rejected:
      "Shipping or installing the driver from Edgepad: a self-contained exe that quietly installs a kernel driver is not something to do to somebody’s laptop, and the exe is not code-signed. Writing our own: an unsigned driver needs test-signing mode, which is the same reason a virtual Precision Touchpad was rejected. Staying with keys: a stick quantised to eight compass sectors cannot be analog, and a game that only reads controllers sees nothing at all.",
  },
  {
    id: "unistroke",
    question: "Why does a shape that matches nothing do nothing?",
    answer:
      "The matcher scores a stroke against every shape you drew and needs both a good enough score and a wide enough margin over the runner-up before it fires. Below either, nothing runs. The alternative is the nearest binding firing on a scrawl, which is worse than no answer: a wrong macro has already opened something.",
    rejected:
      "Always running the nearest match. Also $1's per-axis box fit, which makes a tall I and a round O the same blob, and $1's rotation normalisation, because a C turned around is not a C.",
  },
  {
    id: "layoutnames",
    question: "Why does a colliding gamepad layout name cost a number?",
    answer:
      "Saving a second layout as Elden Ring gives you Elden Ring 2. Overwriting would throw away an arrangement that cannot be got back, and refusing needs somewhere to print an error that a popup over a full-screen canvas does not have. Saving under a built-in name shadows that layout rather than adding a second row of the same name, so Edgepad’s own Xbox can always be got back and can never be renamed away.",
  },
  {
    id: "monogram",
    question: "Why is the playing app a monogram rather than its icon?",
    answer:
      "The laptop sends the app’s name as TEXT kind 1 and the phone draws its first letter in a ring. Sending the icon bitmap means much larger frames over RFCOMM, and Win32 and packaged apps keep their icons in different places. Player logos supplied as SVGs are drawn exactly as given.",
  },
  {
    id: "theme",
    question: "Why does the theme use the system’s per-app night mode?",
    answer:
      "UiModeManager.setApplicationNightMode is remembered by the system, so Edgepad stores no preference of its own for it. The surface is black on white or white on black; there is no accent colour in the product.",
  },
  {
    id: "singleinstance",
    question: "Why does a new laptop copy ask the old one to quit?",
    answer:
      "A named mutex plus a quit event: the new copy sets the event and waits up to ten seconds for the lock, and explains itself if it does not get it. Killing the other process was rejected as heavy-handed, and would also kill a copy you meant to keep.",
  },
  {
    id: "versionednames",
    question: "Why are the release assets named for their version?",
    answer:
      "So several downloads on one phone or laptop can be told apart: Edgepad-4.0.0.apk, not a fourth Edgepad (3).apk. Until September 2026 they had stable names so releases/latest/download/Edgepad.apk always resolved to the newest build, but nothing used that link. CI artifacts were rejected as a distribution channel because they expire and need a GitHub login.",
  },
];

type Limit = {
  title: string;
  body: string;
  kind: "not built" | "unverified" | "accepted";
};

const LIMITS: Limit[] = [
  {
    title: "Round trips are measured on one pair of devices",
    body: "On 17 December 2026 the app’s own readout showed about 8 ms over USB, 15 ms over Wi-Fi and 36 ms over Bluetooth, between one Android 13 phone and one Windows laptop. That is a message there and back, not the time from a touch to the pointer moving, and other devices will differ.",
    kind: "accepted",
  },
  {
    title: "The feel constants are first guesses",
    body: "Pointer gain, scroll units per dp, zoom and switch step sizes in TrackpadRecognizer; base units per dp, units per step and the haptic notch size in Dial; the ruler sizes and hit depths in ControlSurface; the stick dead zone in PadAxis. They are tuned by feel rather than measured, so expect to adjust the sensitivity settings to taste.",
    kind: "unverified",
  },
  {
    title: "No real stroke has been scored against the shape thresholds",
    body: "MIN_SCORE and MIN_MARGIN in Shapes decide how close is close enough and by how much the best match must beat the runner-up before it fires. Both are unmeasured guesses, like every other feel constant here, and they are the two numbers worth tuning if shapes fire too readily or not readily enough.",
    kind: "unverified",
  },
  {
    title: "ViGEmBus is archived and unmaintained",
    body: "The virtual controller is a third-party signed kernel driver its author archived in November 2023; it receives no updates. It remains signed and installs and works today, and nothing about Edgepad can change that. Edgepad neither ships it nor installs it, works without it, and says on the gamepad screen which of the two modes it is in. A Windows release that stopped accepting the driver would take the controller with it and leave keyboard mode.",
    kind: "accepted",
  },
  {
    title: "A ViGEmBus installed mid-session is not noticed until you reconnect",
    body: "The driver is looked for once per connection and the answer kept, because the phone sends PAD_ATTACH whenever the gamepad screen opens and retrying an absent driver would be a probe and a log line per press. The cost is one reconnect after an install you are already watching.",
    kind: "accepted",
  },
  {
    title: "A gamepad layout saved by 2.x is refused, not migrated",
    body: "A 2.x layout has no controller bindings in it to migrate, so migrating would be a lie; the first built-in layout, now a real controller, takes its place. Dragged positions are lost, once. The old single-layout key is still read once on update, so an arrangement already in the 3.0 encoding becomes the first entry in the library rather than being dropped with it.",
    kind: "accepted",
  },
  {
    title: "Overlay mode is not built",
    body: "A mode that draws only the dials over whatever is on screen, kept alive by a foreground service, is planned and does not exist. In overlay mode nothing can be claimed back from Android’s own gestures, so corner drags may be stolen by the assistant gesture or the notification shade.",
    kind: "not built",
  },
  {
    title: "No keyboard-backlight dial",
    body: "It was asked for. Windows has no general API for a laptop keyboard backlight: it goes through the maker’s own driver and utility. Windows Dynamic Lighting covers only compliant RGB devices, and whether any given laptop’s keyboard is one has not been checked. Left open rather than guessed at.",
    kind: "not built",
  },
  {
    title: "Android’s back gesture wins some of the edge",
    body: "Back-gesture exclusion is requested for every dial, but Android honours at most 200dp per vertical edge and the bottom cannot be claimed at all. With some layouts parts of a ruler will lose to the back gesture under gesture navigation. Immersive mode may soften it; untested.",
    kind: "accepted",
  },
  {
    title: "Seeking depends on the player",
    body: "Media position is read from Windows' system media transport controls and seeking uses TryChangePlaybackPositionAsync, which is dropped where the player does not allow it. Browsers vary by site.",
    kind: "accepted",
  },
  {
    title: "A background browser tab keeps the browser’s name",
    body: "Only the front tab titles the window, so a stream playing in a background tab is reported as the browser. A packaged app is matched by its own id instead.",
    kind: "accepted",
  },
  {
    title: "SendInput cannot reach elevated windows",
    body: "An elevated window, a UAC prompt or the secure desktop silently refuses injected input. That is Windows protecting them. The refusals are counted and logged once per session.",
    kind: "accepted",
  },
  {
    title: "Edgepad.exe is not code-signed",
    body: "SmartScreen warns on every download. Acceptable for a small audience; it is the largest drop-off point if traffic is ever driven at it.",
    kind: "accepted",
  },
  {
    title: "The Mac app is ad hoc signed and not notarised",
    body: "The project has no Apple Developer ID, so macOS refuses the app on first launch until you choose Open Anyway, and treats every new version as a different app, so the input-control permission has to be granted again after each update. Check the zip against SHA256SUMS.txt.",
    kind: "accepted",
  },
  {
    title: "The Mac app has not been run on a real Mac",
    body: "It has been compiled and unit-tested in CI. Nothing that touches Bluetooth, input injection, audio or the display has been exercised on hardware, and it has no now playing, level readout or virtual controller yet.",
    kind: "accepted",
  },
  {
    title: "The Linux app has not been seen working on a Linux laptop",
    body: "It is built and unit-tested in CI. Nothing that touches BlueZ, uinput, the sound server, the tray or the annotation overlay has been seen working on a Linux laptop. The shortcuts behind task view, show desktop, search, notifications and switching desktops are chosen per desktop for GNOME and KDE and were written from memory, a desktop that is neither drops them, and on Wayland annotate is best effort because the compositor may ignore the overlay’s always-on-top request. docs/LINUX.md lists every unverified item.",
    kind: "unverified",
  },
  {
    title: "Artifact sizes",
    body: "Edgepad.exe is about 58.5 MB as a compressed single file, down from roughly 143 MB uncompressed. Edgepad.apk is about 2.3 MB with R8 off, mostly the Kotlin standard library. Follow-ups, not defects.",
    kind: "accepted",
  },
];

const HISTORY: { version: string; date: string; summary: string }[] = [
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
export function ReferenceSections() {
  return (
    <>
      <Section
        id="decisions"
        eyebrow="Reference"
        title="Design decisions"
        lede="Each of these had a real alternative that was considered and rejected. The reason is kept with the rule, because a rule stripped of its reasoning gets re-litigated by the next person who reads it."
      >
        <Accordion
          type="multiple"
          className="bg-card shadow-card rounded-[var(--radius-panel)] px-5"
        >
          {DECISIONS.map((decision) => (
            <AccordionItem key={decision.id} value={decision.id}>
              <AccordionTrigger>{decision.question}</AccordionTrigger>
              <AccordionContent>
                <p>{decision.answer}</p>
                {decision.rejected ? (
                  <p className="mt-3">
                    <span className="label">Rejected</span>{" "}
                    <span className="ml-1">{decision.rejected}</span>
                  </p>
                ) : null}
              </AccordionContent>
            </AccordionItem>
          ))}
        </Accordion>
      </Section>

      <Section
        id="limits"
        eyebrow="Reference"
        title="Known limits"
        lede="What is not built, what is not verified, and what is a deliberate trade. Nothing here is hidden because it is inconvenient."
      >
        <div className="grid gap-3">
          {LIMITS.map((limit) => (
            <div
              key={limit.title}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <div className="flex flex-wrap items-start justify-between gap-3">
                <p className="text-base font-bold">{limit.title}</p>
                <Badge variant={LIMIT_VARIANT[limit.kind]}>{limit.kind}</Badge>
              </div>
              <p className="text-dim mt-2 max-w-[70ch] text-[0.9375rem] leading-relaxed">
                {limit.body}
              </p>
            </div>
          ))}
        </div>

        <Sub>Not goals</Sub>
        <P>
          No account, no server, no telemetry, and no web deployment: Edgepad ships as
          native apps from GitHub Releases and there is nothing to host. The default
          Bluetooth link does not reach another room or the internet, and it is not
          meant to; the optional Wi-Fi link stays on the local network.
        </P>
      </Section>

      <Section
        id="history"
        eyebrow="Reference"
        title="Version history"
        lede={
          <>
            The full record is{" "}
            <ExternalLink href={`${REPO}/blob/main/CHANGELOG.md`}>
              CHANGELOG.md
            </ExternalLink>
            , which follows Keep a Changelog. Versions follow Semantic Versioning.
          </>
        }
      >
        <div className="grid gap-3">
          {HISTORY.map((entry) => (
            <div
              key={entry.version}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <div className="flex flex-wrap items-baseline gap-3">
                <p className="text-lg font-bold">{entry.version}</p>
                <span className="label">{entry.date}</span>
              </div>
              <p className="text-dim mt-2 max-w-[70ch] text-[0.9375rem] leading-relaxed">
                {entry.summary}
              </p>
            </div>
          ))}
        </div>

        <Note label="Both halves, same release">
          The two apps refuse each other at the handshake when their protocol versions
          differ, and say so. 1.0.0 through 2.3.0 all speak version 3, so any two of
          them interoperate, and only the matching pair knows about the newer controls.
          3.0.0 through 3.5.0 speak version 4, 4.0.0 through 4.2.1 speak version 5 and
          every 5.x release speaks version 6; each refuses the others outright, which is
          what a new frame type costs.
        </Note>
      </Section>

      <Section id="credits" eyebrow="Reference" title="Licence and credits" lede="MIT.">
        <ul className="text-dim max-w-[70ch] list-disc space-y-2 pl-5 text-[0.9375rem] leading-relaxed">
          <li>
            The phone app&apos;s icons are Edgepad&apos;s own, drawn for it. The desktop
            apps&apos; icons are{" "}
            <ExternalLink href="https://lucide.dev">Lucide</ExternalLink>, ISC licence;
            the few that came from Feather are MIT. The desktop apps draw Lucide&apos;s
            own paths, and the licence text ships inside the exe beside the icons. The
            APK also carries it as <C>assets/licenses/Lucide-LICENSE.txt</C>, because
            the app logo&apos;s music note is still Lucide&apos;s.
          </li>
          <li>
            The typeface is{" "}
            <ExternalLink href="https://www.latofonts.com">Lato</ExternalLink>, by
            Łukasz Dziedzic, SIL Open Font License 1.1. Both apps bundle it, and its
            licence ships inside the APK as <C>assets/licenses/Lato-OFL.txt</C> and
            inside the exe beside the fonts. This site also sets code in{" "}
            <ExternalLink href="https://github.com/JetBrains/JetBrainsMono">
              JetBrains Mono
            </ExternalLink>
            , under the same licence.
          </li>
          <li>
            The media players&apos; logos (Spotify, Netflix, YouTube and the rest) are
            trademarks of their owners. The phone shows one only to say which app is
            playing on the laptop; that implies no endorsement by, or affiliation with,
            any of them. The SVG files were supplied by the maintainer and are drawn as
            supplied.
          </li>
          <li>
            The Mac app has no third-party dependencies. The Windows laptop app depends
            on NAudio (for volume, MIT), <C>System.Management</C> (for WMI brightness)
            and{" "}
            <ExternalLink href="https://github.com/nefarius/ViGEm.NET">
              Nefarius.ViGEm.Client
            </ExternalLink>{" "}
            (the client for the virtual controller, MIT), and nothing else. The phone
            app depends on{" "}
            <ExternalLink href="https://github.com/BigBadaboom/androidsvg">
              AndroidSVG
            </ExternalLink>{" "}
            (to draw the mark and the logos, Apache 2.0), and on JUnit for its tests
            only.
          </li>
          <li>
            The Linux app depends on{" "}
            <ExternalLink href="https://avaloniaui.net">Avalonia</ExternalLink>,
            Avalonia.Desktop and Avalonia.Themes.Fluent (all 12.2.1, for the tray and
            the windows, MIT) and Tmds.DBus.Protocol (0.95.2, for D-Bus, which BlueZ
            speaks, MIT). Avalonia in turn brings SkiaSharp (3.119.4) and HarfBuzzSharp
            (8.3.1.3) with their Linux native libraries, all MIT, which are bundled into
            the app; those packages&apos; own THIRD-PARTY-NOTICES.txt lists the code
            compiled into the native libraries (Skia, HarfBuzz, FreeType, libpng, zlib
            and others) under its own licences. Each licence was read from the
            package&apos;s own nuspec.
          </li>
          <li>
            The virtual controller itself is{" "}
            <ExternalLink href="https://github.com/nefarius/ViGEmBus">
              ViGEmBus
            </ExternalLink>
            , BSD 3-Clause licence, by Benjamin Höglinger-Stelzer. It is a separate
            install and is not distributed with Edgepad.
          </li>
        </ul>
      </Section>
    </>
  );
}
