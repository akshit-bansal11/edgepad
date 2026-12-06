import { CodeBlock } from "@/components/code-block";
import { C, ExternalLink, Note, P, Section, Sub } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { LATEST_RELEASE } from "@/lib/nav";
import { DOWNLOADS, RELEASE_VERSION } from "@/lib/release";

const SURFACE: { where: string; touch: string; laptop: string }[] = [
  {
    where: "A corner ruler",
    touch: "slide",
    laptop: "Turns that dial. Clockwise raises.",
  },
  {
    where: "A corner ruler",
    touch: "tap",
    laptop: "The dial’s action: mute, play/pause, task view, reset zoom.",
  },
  {
    where: "Anywhere else, one finger",
    touch: "move / tap / hold still, then move",
    laptop: "Pointer / left click / drag.",
  },
  { where: "Two fingers", touch: "drag", laptop: "Scroll, both axes." },
  { where: "Two fingers", touch: "pinch", laptop: "Zoom (Ctrl+wheel)." },
  { where: "Two fingers", touch: "tap", laptop: "Right click." },
  {
    where: "Three or four fingers",
    touch: "tap, swipe up, down, left, right",
    laptop: "Whatever Settings assigns. Ten slots in all.",
  },
  {
    where: "Anywhere else, two fingers",
    touch: "hold still until it ticks, then draw",
    laptop:
      "The action or macro bound to the shape drawn. An unrecognised stroke does nothing.",
  },
  {
    where: "Top centre",
    touch: "tap one of the four buttons",
    laptop:
      "Settings, Type text, the lock, Controls (keyboard, gamepad, macros, annotate, capture), left to right. The lock stays on the phone.",
  },
  { where: "Back", touch: "", laptop: "Leaves the surface. The link stays up." },
];

const DEFAULT_GESTURES: { fingers: string; gesture: string; does: string }[] = [
  {
    fingers: "Three",
    gesture: "left / right",
    does: "Previous / next virtual desktop",
  },
  { fingers: "Three", gesture: "up", does: "Task view" },
  { fingers: "Three", gesture: "down", does: "Show the desktop" },
  { fingers: "Three", gesture: "tap", does: "Search" },
  {
    fingers: "Four",
    gesture: "left / right",
    does: "Walk the app switcher. Alt stays held while the fingers are down",
  },
  { fingers: "Four", gesture: "tap", does: "Notifications" },
];

const CAPTURE: { os: string; region: string; screen: string; record: string }[] = [
  {
    os: "Windows",
    region: "Win+Shift+S",
    screen: "PrtScn",
    record: "Win+Shift+R (needs a recent Snipping Tool; unverified)",
  },
  {
    os: "Mac",
    region: "Cmd+Shift+4",
    screen: "Cmd+Shift+3",
    record: "Cmd+Shift+5",
  },
  {
    os: "Linux",
    region: "Print",
    screen: "Print",
    record: "Ctrl+Shift+Alt+R on GNOME, Meta+Alt+R on KDE (unverified)",
  },
];

/** The phone's own failure messages (android strings.xml), each with its fix. */
const TROUBLE: { says: string; fix: string }[] = [
  {
    says: "The laptop hung up before the handshake.",
    fix: "Look at the laptop: answer Trust if it asks about this phone, and update Edgepad there if it is older than the phone’s app. If another phone just took over the laptop, try again in 30 seconds.",
  },
  {
    says: "The laptop did not take the connection.",
    fix: "Check that Edgepad is running on the laptop and that its Bluetooth, or its Wi-Fi and USB connections, are on. If a Bluetooth laptop still fails, remove the pairing on both the phone and the laptop, then pair them again.",
  },
  {
    says: "The laptop took the connection and never answered.",
    fix: "Check that Edgepad is running there, then try again.",
  },
  {
    says: "The laptop did not recognise this phone.",
    fix: "Choose Pair again on the phone to pair with a new code.",
  },
  {
    says: "A device answered as this laptop but could not prove it.",
    fix: "Check that the phone is on the right network.",
  },
  {
    says: "Pairing did not finish.",
    fix: "The code was not typed on the laptop in time, or not correctly. Tap the laptop to try again with a new code.",
  },
  {
    says: "The laptop is pairing another phone, or has paused pairing.",
    fix: "It pauses after wrong codes. Try again in a few minutes.",
  },
  {
    says: "Too many wrong PINs.",
    fix: "Wait for the time shown; the lock-out starts at 30 seconds and grows. A forgotten PIN is reset on the laptop, in Security….",
  },
  {
    says: "That laptop is no longer paired with this phone.",
    fix: "Pair it again in the phone’s Bluetooth settings.",
  },
  {
    says: "No laptops found.",
    fix: "Open Edgepad on the laptop, on the same Wi-Fi, or connect by USB and turn on USB tethering. Or turn Bluetooth on and pair it.",
  },
];

/** The user guide on /docs: the overview, installing, and using every part of the apps. */
export function ProductSections() {
  return (
    <>
      <Section
        id="overview"
        eyebrow="Start here"
        title="What Edgepad is"
        lede={
          <>
            Edgepad turns an Android phone into a trackpad, a media remote and a control
            panel for a Windows, Mac or Linux laptop, over a direct Bluetooth link with
            nothing in between. Wi-Fi and USB connections are optional.
          </>
        }
      >
        <P>
          It is for the times the laptop is across the room rather than under your
          hands: plugged into a television, docked on a desk you are not sitting at,
          parked somewhere a mouse dongle will not reach.
        </P>
        <P>
          The alternatives are a remote app that only sends media keys, or a
          remote-desktop app that streams the whole screen and wants an account and a
          network round trip to change the volume. Edgepad is neither. The phone and the
          laptop pair once, the way a headset does, and after that they talk directly:
          no account, no service in between that can be slow or down.
        </P>
        <P>
          The cost of the default link is Bluetooth&apos;s own. Both ends need it, and
          it does not reach another room or the internet. Wi-Fi and USB connections are
          optional, off until you turn them on in the laptop&apos;s menu, and the
          phone&apos;s half of them has not been tried on real devices yet.
        </P>

        <Sub>What it does</Sub>
        <div className="grid gap-3 sm:grid-cols-2">
          {[
            {
              title: "Corner rulers",
              body: "Each corner holds a dial drawn as a ruler that wraps the bend. Slide along it, clockwise to raise. Volume, brightness, media scrub, zoom, app switcher, refresh rate, scroll, desktops, browser tabs or the Devices dial; Surface settings pick what each corner does, how long the rulers are and how tall. Split corners gives each corner two dials, eight in all.",
            },
            {
              title: "Trackpad",
              body: "Everything between the corners moves the laptop’s pointer. One finger moves and clicks, two scroll and pinch, three and four fingers do whatever you assign them.",
            },
            {
              title: "Media",
              body: "The track, the app playing it and where it is, with previous, play/pause and next. Drag the three pieces anywhere on the surface. With more than one player open on the laptop, swipe the card sideways to the next one; arrows at its sides show where another waits. Drag the dot on the progress line to seek.",
            },
            {
              title: "Keyboard",
              body: "A full on-screen keyboard whose modifiers work held or tapped. It opens sideways, and its text size is a setting.",
            },
            {
              title: "Gamepad",
              body: "A real virtual Xbox controller on the laptop, with analog sticks and triggers, where the ViGEmBus driver is installed; the same pad falls back to sending keys where it is not. Every control is yours to place, bind, size and label, and layouts are kept one per game.",
            },
            {
              title: "Shapes",
              body: "Hold two fingers still on the trackpad until the line turns solid, then lift one and draw with the other. The stroke is matched against the shapes drawn in Settings, and the one it matches runs a laptop action, a macro, or the pad’s own focus or lock.",
            },
            {
              title: "Macro buttons",
              body: "Fifteen slots the laptop fills in its tray or menu-bar menu (a text file on Linux): open an app, a document, a folder or a URL, press a recorded shortcut, type a text or run a command. The phone sends the slot number and never what it runs. Up to 12 folders show as chips on the phone, and a folder can be a scene: one tap opens or brings forward every app in it, and can close the other scenes’ apps first. The screen shows 2 to 10 at a time and the rest sit on pages you slide to. Press and hold a button to drag it into the order you want, or add one from the phone by picking from the laptop’s apps.",
            },
            {
              title: "Controls",
              body: "One button on the surface opens a popup of tiles: the keyboard, the gamepad, macros, annotate, capture, clipboard, Presenter, Send a file and Stats, and Developer (AI) once Developer mode is on and a tool is connected. The top row is Controls, Type, Lock and Settings. A laptop shows only what it can do, and Edit under the tiles hides, shows and drags them.",
            },
            {
              title: "Share clipboard",
              body: "Text and images copied on the laptop arrive on the phone at once. Android lets Edgepad read the clipboard only while it is on screen, so to send a copy from the phone, go back to Edgepad after copying.",
            },
            {
              title: "Several laptops",
              body: "The phone stays connected to every laptop you connect, and you choose which one you control from Settings › Devices & connection or the Switch laptop dial. Stay connected keeps the link in a notification while Edgepad is minimized.",
            },
            {
              title: "Annotate and sign",
              body: "Controls > Annotate turns the phone into an absolute pen for the laptop screen: a pen, a highlighter, a line, an arrow, a rectangle and an ellipse in eight colours, an eraser that Undo reverses, and a laser pen whose glowing line fades a second after you lift. The phone can show a still picture of the laptop screen under the canvas. Sign is the same pad as a signature, saved as a transparent PNG.",
            },
            {
              title: "Capture",
              body: "Buttons for a region, the whole screen and a recording press the laptop’s own screenshot shortcut. For a region, point at one corner, tap Region, then drag on the trackpad under the buttons to the opposite corner. No hold is needed.",
            },
            {
              title: "Security levels and a PIN",
              body: "Level 2 also asks each phone for a six-digit PIN the first time, level 3 on every connection, on the phone’s own keypad. It is set on the laptop, and five wrong answers lock a phone out for 30 seconds, then longer.",
            },
            {
              title: "Live state",
              body: "The dials show the laptop’s real volume, mute, brightness and playback position, and follow changes made on the laptop itself.",
            },
            {
              title: "Send files",
              body: "Move a file either way, up to 2 GB. From the phone: Controls > Send a file, or Share. From a laptop: the tray or menu-bar row Send a file, Send to on Windows, Open With or a drop on the icon on the Mac, edgepad --send on Linux. Several files go one after another with a progress card and Try again for the ones that failed. The SHA-256 is checked and an interrupted transfer resumes.",
            },
            {
              title: "Update in place",
              body: "Windows, Mac and Linux check a signed list of file hashes before they replace themselves. The phone offers Later and Skip this version. Install both halves from the same release.",
            },
            {
              title: "Presenter and laser pointer",
              body: "Controls > Presenter has Next and Previous slide, and the volume keys step slides while it is open. The laser pad draws a red dot on the laptop and leaves nothing behind. Settings > Presenter sets the laser size and Show trail.",
            },
            {
              title: "Clipboard history",
              body: "Controls > Clipboard lists the last copies from the laptop and from the phone, each with where it came from and how long ago. Tap one to send it again. On Windows, Win+Alt+V opens a panel of recent copies that Click or Enter pastes from.",
            },
            {
              title: "Stats",
              body: "Controls > Stats has System and Network pages, each with a device dropdown. System shows processor, graphics, memory, disks and battery; Network shows download and upload, ping and a speed test that runs only when you tap it. Turn on System stats in the laptop’s Integrations window.",
            },
            {
              title: "Overlays",
              body: "Clock, stats, network, now playing, the media buttons and AI usage sit on the trackpad as a background that never takes a touch. Each has 10 or more styles, a size and parts you can hide. Turn them on under Surface settings > Display > Overlays.",
            },
            {
              title: "App profiles",
              body: "Dials and gestures switch with the app in front on the laptop. Off by default. Windows, Mac and Linux on X11.",
            },
            {
              title: "Air mouse",
              body: "Tilt the phone to move the pointer while a finger rests on the trackpad. It stops the moment the finger lifts.",
            },
            {
              title: "Floating dials",
              body: "Dials over other apps, using Android’s draw-over-apps permission and Stay connected.",
            },
            {
              title: "Power",
              body: "Lock, sleep, hibernate, restart or shut down the laptop from the Controls popup. Restart and shut down wait 60 seconds, and you can cancel on the phone or the laptop. Each laptop shows only what it can do.",
            },
            {
              title: "Quick Settings tile",
              body: "A tile in Android’s Quick Settings, and play/pause and volume buttons in the Stay connected notification.",
            },
            {
              title: "Laptop notifications",
              body: "Show laptop notifications on the phone. Off by default on both sides, and Linux only.",
            },
            {
              title: "For developers: AI screen",
              body: "Optional, and off until connected in the laptop’s Integrations window. The AI screen shows usage limits (Claude Code and Codex), spend, and open sessions from Claude Code, Codex, Gemini CLI and OpenCode, and lets you answer an approval request from the phone.",
            },
            {
              title: "What Edgepad uses",
              body: "A page listing every permission the apps ask for and every network destination, with what each is for. Open it from Settings > About and updates on the phone.",
            },
          ].map((feature) => (
            <div
              key={feature.title}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <p className="text-base font-bold">{feature.title}</p>
              <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
                {feature.body}
              </p>
            </div>
          ))}
        </div>

        <Note label="On speed">
          Latency is the design priority after correctness, and the app carries a live
          round-trip readout built from <C>PING</C>/<C>PONG</C> so the real number can
          be measured on real hardware. No such measurement has been taken yet, so this
          page quotes no latency figure. It will say one when one exists.
        </Note>
      </Section>

      <Section
        id="install"
        eyebrow="Start here"
        title="Download and install"
        lede={
          <>
            Both halves come from the same release, {RELEASE_VERSION}. The links below
            go straight to each file;{" "}
            <ExternalLink href={LATEST_RELEASE}>all downloads</ExternalLink> are on the
            GitHub release page. Always install both from the same release: the two
            refuse each other at the handshake when their versions differ, and each says
            which one is older.
          </>
        }
      >
        <Note label="In testing">
          <p className="mb-3">
            <strong className="text-foreground">
              Mac and Linux are still in testing. Please use them at your own risk.
            </strong>
          </p>
          <p>
            The Windows app is the one that has been run on a real laptop. The Mac app
            has been compiled and unit-tested in CI, and the Linux app has not been seen
            working on a Linux laptop yet. Expect rough edges, and report what you find.
          </p>
        </Note>

        <Tabs defaultValue="windows">
          <TabsList>
            <TabsTrigger value="windows">Windows</TabsTrigger>
            <TabsTrigger value="mac">Mac</TabsTrigger>
            <TabsTrigger value="linux">Linux</TabsTrigger>
            <TabsTrigger value="android">Phone</TabsTrigger>
          </TabsList>

          <TabsContent value="windows" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">Windows 10 version 2004 or later</Badge>
              <Badge variant="outline">64-bit</Badge>
              <Badge variant="outline">{DOWNLOADS.windows.file}</Badge>
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 pl-5 text-[0.9375rem] leading-relaxed">
              <li>
                Download{" "}
                <ExternalLink href={DOWNLOADS.windows.href}>
                  {DOWNLOADS.windows.file}
                </ExternalLink>
                . It is a single self-contained file; nothing else needs installing, and
                the laptop does not need .NET.
              </li>
              <li>
                Run it. It is not code-signed, so SmartScreen asks first: choose{" "}
                <strong className="text-foreground">More info</strong>, then{" "}
                <strong className="text-foreground">Run anyway</strong>.
              </li>
              <li>
                It lives in the system tray. The menu, top to bottom: whether a phone is
                connected, <strong className="text-foreground">Update available</strong>{" "}
                when there is one, a row for anything that needs your attention (such as{" "}
                <strong className="text-foreground">
                  Allow through Windows Firewall…
                </strong>
                ), then{" "}
                <strong className="text-foreground">Wi-Fi and USB connections</strong>,{" "}
                <strong className="text-foreground">Share clipboard</strong>,{" "}
                <strong className="text-foreground">Start with Windows</strong>,{" "}
                <strong className="text-foreground">Macros…</strong>,{" "}
                <strong className="text-foreground">Security…</strong>,{" "}
                <strong className="text-foreground">Documentation</strong>,{" "}
                <strong className="text-foreground">Open log</strong> and{" "}
                <strong className="text-foreground">Quit Edgepad</strong>. It also has{" "}
                <strong className="text-foreground">Send a file</strong>,{" "}
                <strong className="text-foreground">Clipboard history</strong>,{" "}
                <strong className="text-foreground">Integrations…</strong> and{" "}
                <strong className="text-foreground">Restart as administrator</strong>,
                which lets input reach elevated windows.
              </li>
            </ol>
            <P>
              The app updates itself in place: it checks the release&apos;s signed list
              of file hashes, then replaces itself. Running a newer{" "}
              <C>{DOWNLOADS.windows.file}</C> by hand asks the running copy to quit and
              takes its place. Starting the same version twice shows &ldquo;Edgepad is
              already running&rdquo; and the second copy exits.
            </P>
            <Note label="Optional: ViGEmBus, for the gamepad">
              <p className="mb-3">
                The gamepad works without it. Every control can be bound to a keyboard
                key, and that is what the pad sends when the laptop has no controller
                driver — which is the state most laptops are in.
              </p>
              <p className="mb-3">
                Install{" "}
                <ExternalLink href="https://github.com/nefarius/ViGEmBus/releases/latest">
                  ViGEmBus
                </ExternalLink>{" "}
                and Edgepad plugs a real virtual Xbox controller into Windows instead.
                Games that only ever accepted a controller can then be played from the
                phone, and a stick is a stick rather than four keys: the sticks and
                triggers carry their full analog range. It is a signed kernel driver
                from a third party, installed by you and not by Edgepad.
              </p>
              <p>
                You never have to guess which of the two you are in. The laptop answers
                every request for the controller with a <C>PAD_STATUS</C> token, and the
                gamepad screen says <em>keyboard mode</em> and which of the three
                reasons it was, rather than being quietly dead. A ViGEmBus installed
                while Edgepad is running is noticed on the next reconnect.
              </p>
            </Note>
          </TabsContent>

          <TabsContent value="mac" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">macOS 13 or later</Badge>
              <Badge variant="outline">Apple Silicon and Intel</Badge>
              <Badge variant="outline">{DOWNLOADS.mac.file}</Badge>
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 pl-5 text-[0.9375rem] leading-relaxed">
              <li>
                Download{" "}
                <ExternalLink href={DOWNLOADS.mac.href}>
                  {DOWNLOADS.mac.file}
                </ExternalLink>
                , which holds <C>Edgepad.app</C>. Move it to Applications and open it.
              </li>
              <li>
                It is not notarised, so macOS refuses it at first: choose{" "}
                <strong className="text-foreground">Open Anyway</strong> under System
                Settings &gt; Privacy &amp; Security.
              </li>
              <li>
                It lives in the menu bar. Allow Bluetooth when asked, then choose{" "}
                <strong className="text-foreground">
                  Allow Edgepad to control this Mac…
                </strong>{" "}
                in its menu to open the input-control pane (Accessibility, named Device
                Control and Data Access from macOS 27). Without it macOS silently
                discards every pointer move and key press the app sends.
              </li>
              <li>
                <strong className="text-foreground">Start at login</strong> in the same
                menu keeps it running. If input still does nothing after you grant it,
                quit Edgepad from the menu bar and open it again.
              </li>
            </ol>
            <Note label="After an update">
              The signature is ad hoc, so macOS treats each new version as a different
              app and the input permission has to be granted again after an update.
            </Note>
            <Note label="In testing">
              The Mac app has been compiled and unit-tested in CI but not yet run on a
              real Mac, and it has no virtual controller. It shows now playing and
              position for Music and Spotify. It offers Wi-Fi connections; USB is not
              supported there. The README lists what differs.
            </Note>
          </TabsContent>

          <TabsContent value="linux" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">64-bit Linux with BlueZ</Badge>
              <Badge variant="outline">{DOWNLOADS.linux.file}</Badge>
              {DOWNLOADS.linuxArm && (
                <Badge variant="outline">{DOWNLOADS.linuxArm.file}</Badge>
              )}
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 pl-5 text-[0.9375rem] leading-relaxed">
              <li>
                Download{" "}
                <ExternalLink href={DOWNLOADS.linux.href}>
                  {DOWNLOADS.linux.file}
                </ExternalLink>{" "}
                {DOWNLOADS.linuxArm && (
                  <>
                    (or, on an ARM machine,{" "}
                    <ExternalLink href={DOWNLOADS.linuxArm.href}>
                      {DOWNLOADS.linuxArm.file}
                    </ExternalLink>
                    ){" "}
                  </>
                )}
                and check it against{" "}
                <ExternalLink href={DOWNLOADS.sums.href}>
                  {DOWNLOADS.sums.file}
                </ExternalLink>
                .
              </li>
              <li>Extract it and run the installer as root (commands below).</li>
              <li>
                Log out and back in once so your session gets access to{" "}
                <C>/dev/uinput</C>, then start Edgepad from the launcher or run{" "}
                <C>edgepad</C>.
              </li>
            </ol>
            <CodeBlock
              title="Install on Linux"
              code={`tar xzf ${DOWNLOADS.linux.file}
cd edgepad-${RELEASE_VERSION}
sudo ./install.sh`}
              caption="Then log out and back in once. sudo ./install.sh /opt/edgepad installs under another prefix, and sudo ./install.sh --uninstall removes it."
            />
            <Note label="What the installer does">
              <p className="mb-3">
                <C>install.sh</C> only copies files and loads a module; it downloads
                nothing. It puts <C>edgepad</C> in <C>/usr/local/bin</C>, the launcher
                entry and the icon under <C>/usr/local/share</C>, a udev rule in{" "}
                <C>/etc/udev/rules.d</C> and <C>uinput</C> in <C>/etc/modules-load.d</C>
                , then runs <C>modprobe uinput</C>. <C>--uninstall</C> removes it all
                and leaves your settings in <C>~/.config/edgepad</C>.
              </p>
              <p>
                The app is a self-contained single file, so .NET need not be installed.
                It needs BlueZ for Bluetooth, <C>wpctl</C> (PipeWire) or <C>pactl</C>{" "}
                for the volume dial, systemd-logind for Lock and brightness, and{" "}
                <C>xdg-open</C> for macros that open a file, folder or web address and
                for Open log and Documentation. <C>wl-copy</C> on Wayland or{" "}
                <C>xclip</C> on X11 is optional, for typing text that is not plain
                ASCII. GNOME needs the AppIndicator extension to show the tray icon.
              </p>
            </Note>
            <Note label="In testing">
              On Wayland, annotate runs under XWayland and the compositor may ignore its
              always-on-top request, so it is best effort: the phone shows an Annotate
              tile only when it can work. The shortcuts for task view, show desktop,
              search, notifications and switching desktops differ per desktop; the GNOME
              and KDE tables were written from memory and are unverified, and on any
              other desktop those actions do nothing. <C>docs/LINUX.md</C> in the
              repository lists everything that has not been seen working.
            </Note>
          </TabsContent>

          <TabsContent value="android" className="space-y-4">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="solid">Android 12 or later</Badge>
              <Badge variant="outline">{DOWNLOADS.phone.file}</Badge>
            </div>
            <ol className="text-dim max-w-[68ch] list-decimal space-y-3 pl-5 text-[0.9375rem] leading-relaxed">
              <li>
                Download{" "}
                <ExternalLink href={DOWNLOADS.phone.href}>
                  {DOWNLOADS.phone.file}
                </ExternalLink>{" "}
                on the phone and open it. If the browser warns that this kind of file
                can harm your device, tap{" "}
                <strong className="text-foreground">Download anyway</strong>.
              </li>
              <li>
                If Android says the browser (or Files) may not install apps, tap{" "}
                <strong className="text-foreground">Settings</strong> and allow it to
                install unknown apps, then go back. If Play Protect asks, choose{" "}
                <strong className="text-foreground">Install anyway</strong>. The exact
                prompts differ by Android version and maker.
              </li>
              <li>
                On first run, allow the{" "}
                <strong className="text-foreground">Nearby devices</strong> permission.
                Edgepad uses it to see the laptops already paired over Bluetooth and, if
                you turn Wi-Fi and USB connections on, to find laptops on your network.
              </li>
              <li>
                Later releases install over this one and keep your settings. The phone
                posts a notice and offers{" "}
                <strong className="text-foreground">Later</strong> and{" "}
                <strong className="text-foreground">Skip this version</strong>;{" "}
                <strong className="text-foreground">
                  Settings &gt; About and updates
                </strong>{" "}
                and the laptop&apos;s{" "}
                <strong className="text-foreground">Update available</strong> row also
                tell you. Update both halves together.
              </li>
            </ol>
          </TabsContent>
        </Tabs>

        <Sub>Pairing and first connection</Sub>
        <ol className="text-dim max-w-[68ch] list-decimal space-y-3 pl-5 text-[0.9375rem] leading-relaxed">
          <li>
            For Bluetooth, pair the phone with the laptop once in the laptop&apos;s own
            settings: Windows{" "}
            <strong className="text-foreground">
              Settings &gt; Bluetooth &amp; devices
            </strong>
            , macOS{" "}
            <strong className="text-foreground">System Settings &gt; Bluetooth</strong>,
            or your Linux desktop&apos;s Bluetooth settings. Confirm the code on both
            sides when the OS shows it. Edgepad adds nothing to that step. Wi-Fi and USB
            use their own one-time pairing code instead (see below).
          </li>
          <li>
            Keep Edgepad running in the laptop&apos;s tray, or on a Mac in the menu bar.
            It must already be running before the phone tries to connect: there is no
            discovery or retry on the laptop side.
          </li>
          <li>
            Open Edgepad on the phone and tap the laptop. The first time, the laptop
            asks <strong className="text-foreground">Trust NAME?</strong> (NAME is the
            phone); choose <strong className="text-foreground">Trust</strong> there.
            Every paired phone is asked about once, and each one you trust is
            remembered. To forget phones, open{" "}
            <strong className="text-foreground">Security…</strong> in the tray or
            menu-bar menu: it lists the trusted phones, each with{" "}
            <strong className="text-foreground">Forget</strong>, and has{" "}
            <strong className="text-foreground">Forget all…</strong>. One phone drives
            the laptop at a time: a trusted phone that connects takes over from the
            connected one, and the phone it replaced is refused for 30 seconds before it
            can reconnect with Retry.
          </li>
          <li>
            The phone remembers the laptop and reconnects when the app opens. If the
            link drops after a completed handshake, the phone retries up to ten times,
            two seconds apart, and says so; a{" "}
            <strong className="text-foreground">Stop trying</strong> button ends it
            sooner. Disconnecting on purpose does not retry. The phone stays connected
            to every laptop you connect and you choose which one you control; with Stay
            connected on, a notification holds the link, and keeps retrying with
            &ldquo;Reconnecting to NAME…&rdquo;, while Edgepad is minimized. Share
            clipboard and Stay connected are asked about on first run and stay off until
            you choose.
          </li>
        </ol>

        <Sub>Wi-Fi and USB connections</Sub>
        <P>
          Optional, off until you turn them on. The phone&apos;s half of Wi-Fi and USB
          has not been tried on real phones yet, so expect rough edges.
        </P>
        <ol className="text-dim max-w-[68ch] list-decimal space-y-3 pl-5 text-[0.9375rem] leading-relaxed">
          <li>
            On the laptop, turn on{" "}
            <strong className="text-foreground">Wi-Fi and USB connections</strong> in
            the tray menu (on a Mac,{" "}
            <strong className="text-foreground">Wi-Fi connections</strong>; USB is not
            supported there). On first run the laptop asks{" "}
            <strong className="text-foreground">Let phones find this laptop?</strong>:
            choose <strong className="text-foreground">Allow</strong>.
          </li>
          <li>
            On Windows, allow the firewall prompt, or choose{" "}
            <strong className="text-foreground">Allow through Windows Firewall…</strong>{" "}
            in the menu once. Edgepad listens on port 47321.
          </li>
          <li>
            For Wi-Fi, put both on the same network. For USB, connect the cable and turn
            on <strong className="text-foreground">USB tethering</strong> on the phone.
            Then open Edgepad on the phone, pick the laptop under Devices, and allow{" "}
            <strong className="text-foreground">Nearby devices</strong> if asked. If the
            laptop is not listed, use{" "}
            <strong className="text-foreground">Add by address</strong> and type its
            address (<C>192.168.1.20</C>, or with a port if it is not 47321).
          </li>
          <li>
            The phone shows a six-digit pairing code. Type it into the laptop&apos;s
            pairing window (&ldquo;Type the pairing code shown on the phone:&rdquo;)
            before it expires. On Windows the window has one box per digit, and pasting
            fills them all. Then tap{" "}
            <strong className="text-foreground">Yes, paired</strong> on the phone if the
            laptop said the code matched. After that the laptop is remembered.
          </li>
          <li>
            Or skip the code: choose{" "}
            <strong className="text-foreground">Pair a phone</strong> on the laptop,
            which shows a QR code for two minutes, and scan it from the phone&apos;s{" "}
            <strong className="text-foreground">Devices › Scan QR</strong>. Each QR code
            pairs once.
          </li>
        </ol>
      </Section>

      <Section
        id="using"
        eyebrow="Start here"
        title="Using it"
        lede="The whole phone screen is the control surface. A touch is classified where it starts: inside a corner’s zone it belongs to that dial for its whole life, on a media piece or a top-centre button it is a button press, anywhere else it is the trackpad."
      >
        <Sub>The control surface</Sub>
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Where</TableHead>
              <TableHead>Touch</TableHead>
              <TableHead>The laptop does</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {SURFACE.map((row) => (
              <TableRow key={`${row.where}:${row.touch}`}>
                <TableCell className="font-mono text-[0.8125rem] whitespace-nowrap">
                  {row.where}
                </TableCell>
                <TableCell className="text-dim text-[0.8125rem]">
                  {row.touch || "—"}
                </TableCell>
                <TableCell className="text-[0.875rem]">{row.laptop}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Note label="One and two fingers are fixed">
          One finger: move, tap to click, hold still then move to drag. Two fingers:
          drag to scroll, pinch to zoom, tap to right-click. As of 2.0.0 these are no
          longer assignable: they are what a hand already expects from a trackpad, and a
          phone that answers them differently reads as broken rather than as configured.
          Three and four fingers stay assignable.
        </Note>

        <Sub>Default three- and four-finger gestures</Sub>
        <P>
          Swapped from Windows&apos; own defaults on purpose. Every one of these is
          changed under <strong>Surface settings &gt; Gestures</strong>.
        </P>
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Fingers</TableHead>
              <TableHead>Gesture</TableHead>
              <TableHead>The laptop does</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {DEFAULT_GESTURES.map((row) => (
              <TableRow key={`${row.fingers}:${row.gesture}`}>
                <TableCell className="font-mono text-[0.8125rem]">
                  {row.fingers}
                </TableCell>
                <TableCell className="text-dim text-[0.8125rem]">
                  {row.gesture}
                </TableCell>
                <TableCell className="text-[0.875rem]">{row.does}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Sub>The corner dials</Sub>
        <P>
          A dial is a ruler lying along the screen&apos;s edge, bending round the corner
          along the display&apos;s own rounding. The finger slides the ruler under a
          fixed indicator; clockwise raises the value everywhere, like turning a knob.
          Sliding past a small slop arms it — there is no hold — the ticks lengthen
          while armed, and one haptic tick fires per notch that passes. A tap without a
          slide runs the dial&apos;s action instead.
        </P>
        <P>
          Eleven kinds compete for four places: volume, brightness, media scrub, zoom,
          app switcher, refresh rate, scroll, horizontal scroll, desktops, browser tabs
          and the Devices dial. A corner may also hold nothing. With{" "}
          <strong>Split corners</strong> on, in{" "}
          <strong>Surface settings &gt; Corners</strong>, each corner takes a dial on
          each of the two edges it joins, eight places in all. The dial a corner already
          held stays on its side edge, any place can take any dial, and turning it off
          brings the four single dials back as they were. A dial shows the laptop&apos;s
          real value from <C>STATE</C> frames, and dragging sends absolute <C>SET</C>{" "}
          frames.
        </P>

        <Sub>Focusing and locking the pad</Sub>
        <P>
          The third of the four top buttons is the lock. One tap hides the dials and the
          media and leaves the trackpad. A second tap inside the double-tap window locks
          the trackpad instead and puts the dials and the media back, so the phone can
          sit in a pocket or under a palm and answer only its rulers. Any later tap
          returns the whole surface. A locked pad keeps the lock button drawn in the
          full ink, because a surface that silently swallows every touch reads as a
          crash rather than as a mode.
        </P>
        <P>
          The mode lives in the view: it is neither stored nor offered as a setting,
          since a phone that came back up silently locked would read as broken.
        </P>

        <Sub>Shapes</Sub>
        <P>
          Hold two fingers still on the trackpad until the line turns solid (you also
          feel a tick if haptic feedback is on), then lift one and draw with the other.
          In Surface settings &gt; Shapes, draw one and give it something to run. On
          lift the stroke is matched against the shapes drawn under{" "}
          <strong>Surface settings &gt; Shapes</strong>, and the one it matches runs: a
          laptop action, a macro slot, or the pad&apos;s own focus or lock. A stroke
          that matches nothing does nothing, which is the right answer — the alternative
          is the nearest binding firing on a scrawl.
        </P>
        <P>
          Shape mode will not arm while dragging, and stops the moment a second finger
          lands, so scroll, pinch and the three- and four-finger swipes are untouched. A
          phone with no shapes drawn behaves exactly as it did before there were any.
        </P>
        <P>
          A new shape that is too close to one you already have, or too small to tell
          apart, is refused: draw a more distinct or a larger one. Deleting a shape
          means drawing it no longer runs what it was bound to.
        </P>

        <Sub>Macro buttons</Sub>
        <P>
          Fifteen slots, named from the laptop&apos;s tray or menu-bar menu, or on Linux
          from a text file. Fifteen is what one frame can name — fifteen names at
          sixteen bytes with fourteen separators is 254 of the 255 bytes a <C>TEXT</C>{" "}
          frame carries — so a full grid always arrives labelled rather than trailing
          off into blank buttons. A macro saved in the Windows or Mac editor while the
          phone is connected appears at once. Until the laptop has sent its list the
          screen is empty: add macros from Edgepad&apos;s Macros… menu in the tray on
          the laptop (in the menu bar on a Mac), and they appear as soon as it sends the
          list.
        </P>
        <P>
          The screen shows 2 to 10 macros at a time, set with{" "}
          <strong>Macros on screen</strong> in the macro settings (10 by default). The
          laptop&apos;s other macros, up to its 15, continue on further pages that you
          reach by sliding a finger sideways; every page has the same grid, and dots
          under it show which page you are on. Macros live in Controls.
        </P>
        <P>
          Press and hold a button to lift it, and the others slide out of its way as you
          drag it to a new place within its own page; let go and it settles. A tap still
          runs it, there is no separate edit mode, and TalkBack offers Move earlier and
          Move later on each. The order is kept on the phone, and a button still runs
          the same macro wherever it is placed. The buttons sit straight on the
          background with the press and focus feedback kept, and a last row with fewer
          buttons than the rest sits under the middle of them.
        </P>
        <P>
          The macro settings can list the laptop&apos;s apps to pick from, on Windows,
          Linux and the Mac, so a macro can be added from the phone. Picking an app
          makes a macro that opens it on the laptop. On Windows, an app that is not in
          the list needs adding to the Start menu on the laptop first; then refresh the
          list. An app that is already a macro shows as added, and a laptop that already
          holds its full set of macros asks you to delete one before adding another.
        </P>

        <Sub>Share clipboard</Sub>
        <P>
          Text and images copied on the laptop arrive on the phone at once. Android lets
          Edgepad read the clipboard only while it is on screen, so to send a copy from
          the phone, go back to Edgepad after copying and it goes then; tapping
          Edgepad&apos;s notification does the same. Copying on the phone and pasting on
          the laptop without returning to Edgepad cannot work.
        </P>
        <P>
          Since Android 10 only the app on screen can read the clipboard, so a copy made
          in another app reaches the laptop when you switch back to Edgepad. A{" "}
          <strong className="text-foreground">Share to Edgepad</strong> option in the
          share sheet sends text or an image straight to the active laptop.
        </P>
        <P>
          A large photo is sent smaller, and a password manager&apos;s copy is never
          sent. Only the laptop you are controlling shares, and the phone and the laptop
          each have a switch.
        </P>

        <Sub>Security levels and the PIN</Sub>
        <P>
          Set from the laptop&apos;s tray or menu-bar menu under{" "}
          <strong>Security…</strong>, never from the phone. Level 1, the default, is the
          Trust NAME? question and nothing else. Level 2 also asks each phone for a
          six-digit PIN the first time it connects, and level 3 asks on every
          connection.
        </P>
        <P>
          The phone asks on its own keypad, so no keyboard app sees the digits. It never
          stores the PIN, and the screen cannot be captured. A wrong answer shows the
          attempts left; after five wrong answers the laptop refuses that phone for 30
          seconds, doubling with each further five, up to an hour. The counters are kept
          in memory, so quitting the laptop app resets them, and changing the PIN or the
          level makes every phone enter the PIN again.
        </P>
        <P>
          A forgotten PIN can only be reset on the laptop, with Reset PIN and forget
          phones…, which removes the PIN, goes back to level 1 and forgets every trusted
          phone, so each one is asked Trust NAME? again. A six-digit PIN is only a
          million values, so what stops guessing is the lock-out. It does not protect
          against someone who can copy the laptop&apos;s settings file, and the laptop
          stores only a salted hash of the PIN.
        </P>

        <Sub>Controls, annotate, sign and capture</Sub>
        <P>
          <strong>Controls</strong> on the surface opens a popup headed Controls, with
          the edit pencil beside it. Its top row is Controls, Type, Lock and Settings.
          The tiles fill the popup: Keyboard, Gamepad, Macros, Annotate, Capture,
          Clipboard, Presenter, Send a file and Stats, and Developer (the AI page) once
          Developer mode is on and a tool is connected. A laptop shows only what it can
          do, so a phone shows no Annotate tile when the laptop does not offer it, and
          no Capture tile when it cannot capture. Under the tiles, one row of chips
          holds Hide dials, Hide media, Black out when idle, Air mouse and Floating
          dials. A Power tile holds Lock, Sleep, Hibernate, Restart and Shut down. The
          Edit chip shows every tile; tap one to hide or show it, and hold and drag it
          to move it. Back from the keyboard, the gamepad and Capture returns to
          Controls.
        </P>
        <P>
          Annotate draws on the laptop&apos;s primary display, with the phone as an
          absolute pen: a touch lands at the same place on the laptop, and it works by
          touch only. It has a pen, a highlighter, a line, an arrow, a rectangle and an
          ellipse in eight colours or any colour you pick, at the width and opacity you
          set, plus Undo and Clear. The Sign switch turns the same pad into a signature:
          nothing shows on the laptop, only the pen is offered, and Save signature
          copies a transparent PNG to the clipboard and saves it as{" "}
          <C>signature-yyyyMMdd-HHmmss.png</C> in an <C>Edgepad</C> folder in Pictures,
          never over an earlier one. Clear removes every stroke from the laptop screen
          and cannot be undone. Switching to Sign discards the drawing so far and the
          laptop starts a fresh page; switching back discards a signature that was not
          saved. Annotate works on Windows, on the Mac and on Linux; on Linux it is best
          effort and in testing.
        </P>
        <P>
          Capture presses the laptop&apos;s own screenshot or recording shortcut. For a
          region, point at one corner, tap Region, then drag on the trackpad under the
          buttons to the opposite corner; there is no hold. Until that drag, taps send
          nothing on Windows and Mac, and on Windows Record starts the same way. With
          Save to: Phone, the laptop sends what it just captured to the phone,
          unverified on real laptops.
        </P>
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Laptop</TableHead>
              <TableHead>Region</TableHead>
              <TableHead>Whole screen</TableHead>
              <TableHead>Recording</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {CAPTURE.map((row) => (
              <TableRow key={row.os}>
                <TableCell className="font-mono text-[0.8125rem] whitespace-nowrap">
                  {row.os}
                </TableCell>
                <TableCell className="text-[0.875rem]">{row.region}</TableCell>
                <TableCell className="text-[0.875rem]">{row.screen}</TableCell>
                <TableCell className="text-[0.875rem]">{row.record}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Sub>Send a file</Sub>
        <P>
          A file moves either way, up to 2 GB. On the phone, choose{" "}
          <strong>Controls &gt; Send a file</strong> or use Android&apos;s Share. On a
          laptop, use the tray or menu-bar row Send a file; Windows also has
          Explorer&apos;s Send to, the Mac has Open With and a drop on its icon, and
          Linux has <C>edgepad --send</C> and a Send to phone entry. Several files go
          one after another. The phone shows the file name, &ldquo;2 of 5&rdquo;, a bar
          with percent and speed, and Cancel, then &ldquo;Sent N files&rdquo; or which
          files failed, with Try again for those. Names are made safe, the SHA-256 is
          checked, an interrupted transfer resumes, and one file moves at a time per
          direction. Over Wi-Fi or USB the bytes use a second socket that can only
          attach to a phone that is already connected.
        </P>

        <Sub>Presenter and laser pointer</Sub>
        <P>
          <strong>Controls &gt; Presenter</strong> has Next and Previous slide, and the
          volume keys step slides while the screen is open. The laser pad is always
          shown. The laser pointer draws a bright red dot with a glow on the laptop
          (Windows, Mac, Linux); nothing is left behind, and the laptop clears the dot
          if the link drops. <strong>Settings &gt; Presenter</strong> holds Laser size
          (three steps) and Show trail, a tail that tapers over 250 ms.
        </P>

        <Sub>Clipboard history and Stats</Sub>
        <P>
          <strong>Controls &gt; Clipboard</strong> lists the last copies from the laptop
          and from the phone, each with where it came from and how long ago. Tap one to
          send it again; an empty list says Nothing copied yet. On Windows,{" "}
          <strong>Win+Alt+V</strong> (or Clipboard history in the tray) opens a panel of
          recent copies, newest first: Click or Enter pastes into the app you were in,
          Ctrl+Enter sends it to the phone, Esc closes. It holds text only, 25 items, in
          memory, and only while Share clipboard is on.
        </P>
        <P>
          <strong>Controls &gt; Stats</strong> has System and Network pages, and a
          device dropdown for your laptops and this phone. System shows device info,
          processor, graphics, memory, disks and the battery; Network shows download and
          upload, ping and a speed test, capped at 25 MB down and 10 MB up, that runs
          only when you tap it. Turn on System stats in the laptop&apos;s Integrations
          window. A reading a laptop cannot give shows a dash, and no page shows a Wi-Fi
          name.
        </P>

        <Sub>Overlays, air mouse and more</Sub>
        <P>
          <strong>Overlays</strong> (clock, stats, network, now playing, the media
          buttons, and AI usage once connected) sit behind the trackpad and never take a
          touch: Surface settings &gt; Display &gt; Overlays. In the Overlays layout,
          hold one and let go for its size, its style (64 in all) and the parts it
          shows. <strong>Air mouse</strong> moves the pointer as you tilt the phone
          while a finger rests on the trackpad, in any grip, and stops when the finger
          lifts. <strong>Floating dials</strong> draws the dials over other apps and
          needs Android&apos;s draw-over-apps permission and Stay connected.{" "}
          <strong>App profiles</strong> switch dials and gestures with the app in front
          on the laptop; they are on by default and work on Windows, Mac and Linux on
          X11. <strong>Automatic</strong> profiles follow the kind of app in front
          (media, timeline or browser), and your own profiles win. The laptop sends only
          the kind, never a window title. Controls has its own settings for icon size,
          labels and controls per page. The <strong>Quick Settings tile</strong> and the
          Stay connected notification&apos;s play/pause and volume buttons are on the
          phone. <strong>Laptop notifications</strong> are off until both sides turn
          them on, and work on Linux only.
        </P>

        <Sub>For developers: AI screen</Sub>
        <P>
          It is off until you connect an AI tool in the laptop&apos;s{" "}
          <strong>Integrations…</strong> window (tray, or the Mac menu-bar item), which
          has numbered steps for Claude Code, Codex, Gemini CLI and OpenCode. Its tile
          then appears in Controls. The AI screen lists usage limits (Claude Code and
          Codex), spend for today, 7 days and 30 days, and the context use of each open
          Claude Code, Codex, Gemini CLI or OpenCode session. Approval requests can be
          answered from a sheet over any screen; with no answer in 30 seconds, or on any
          failure, the question stays in the terminal.
        </P>

        <Sub>What Edgepad uses</Sub>
        <P>
          A page listing every permission the apps ask for and every network
          destination, with what each is for. The phone links it on first open and from{" "}
          <strong>Settings &gt; About and updates</strong>; the same content is in{" "}
          <C>docs/DATA-AND-PERMISSIONS.md</C>.
        </P>
      </Section>

      <Section
        id="settings"
        eyebrow="Start here"
        title="Settings"
        lede="One SharedPreferences file holds all of it. Dial positions and the gesture map are stored by enum name, so renumbering an action can never silently remap a corner."
      >
        <P>
          Each screen has its own settings behind its own gear, and a feature&apos;s
          settings live only there. Since 4.0.0 the old single settings hub is split
          that way. The phone&apos;s Settings screen is in sections, in this order:
          Surface, Keyboard, Gamepad, Macros, Presenter, Capture &amp; Annotate,
          Clipboard &amp; files, Developer, Devices &amp; connection, App appearance,
          Language, Help, and About and updates. Capture &amp; Annotate also holds the
          pen colour, width and opacity.
        </P>
        <div className="grid gap-3 sm:grid-cols-2">
          {[
            {
              title: "Surface settings",
              body: "From the surface’s gear: Trackpad (pointer and scroll speed, natural scrolling, the three- and four-finger map and the on-screen hints, which are off by default), Shapes (draw one, bind it, delete it), One-finger hold, Dials (Corners and Split corners, App profiles, Dial feel — slide sensitivity, shared or per dial kind, dial length and height, haptic ticks, snapping to round numbers, with a live preview — Hide dials and Floating dials) and Display (Overlays, and Background: a control colour, a colour, gradient or image behind the surface, and a grid, dots or checker over it).",
            },
            {
              title: "Keyboard, gamepad and macros",
              body: "Each has its own gear and holds everything about its own control: the keyboard’s text size, the gamepad’s canvas and layout library, how many macros show on a page, whether a macro button shows its icon alone or its icon and label, and adding a macro from the laptop’s apps.",
            },
            {
              title: "System settings",
              body: "From the Devices screen’s gear or the last row of Surface settings, and only what applies everywhere: the laptop, theme, upright or sideways, Stay connected, Language (15 languages on Android 13 and later), the guide and updates. The guide opens on the first run and again from here.",
            },
          ].map((item) => (
            <div
              key={item.title}
              className="bg-card shadow-card rounded-[var(--radius-card)] p-5"
            >
              <p className="text-base font-bold">{item.title}</p>
              <p className="text-dim mt-2 text-[0.9375rem] leading-relaxed">
                {item.body}
              </p>
            </div>
          ))}
        </div>

        <P>
          The theme is the system&apos;s own per-app night mode, set through{" "}
          <C>UiModeManager.setApplicationNightMode</C>, so Edgepad stores no preference
          of its own for it. Media-piece positions are stored as fractions of the
          surface&apos;s width and height, so a layout made in portrait keeps its shape
          in landscape.
        </P>
        <P>
          Orientation is a toggle — upright or sideways — not free rotation. Since 4.0.0
          it applies to every screen except the keyboard, the gamepad and the
          gamepad&apos;s editor, which are sideways whatever it says. From 3.0.0 until
          then it spoke only for the control surface and the two canvases that stand in
          for it, the media layout editor and the shape canvas; every other screen
          followed the phone.
        </P>

        <Sub>Devices and connection</Sub>
        <P>
          Remembered laptops connect when Edgepad opens. Disconnect stops that until you
          tap the laptop again; with nothing remembered, tap a laptop to connect. You
          can connect several laptops at once. The active one is the laptop the controls
          are driving; tap <strong>Make active</strong> to switch. To open the controls,
          connect to a laptop first.
        </P>
        <P>
          <strong>Reconnect automatically</strong> connects remembered laptops when
          Edgepad opens and tries again when a connection drops.{" "}
          <strong>Stay connected in the background</strong> keeps your laptops connected
          while Edgepad is minimized, with a notification to disconnect; the laptops
          stay connected when you leave, and you disconnect from that notification. Off,
          they disconnect shortly after you leave the app.
        </P>
        <P>
          When a laptop stops answering, the phone says it is out of reach, every
          control is paused and nothing you press is queued. It shows the retry attempt
          it is on. After it gives up, check that the laptop is awake with Edgepad
          running, or go to Devices.
        </P>
        <P>
          When a Wi-Fi or USB pairing code is on the phone, type it in Edgepad on that
          laptop; a window opens there, and if not, open Edgepad&apos;s menu on the
          laptop. If the laptop said the code was wrong, tap{" "}
          <strong>They don&apos;t match</strong>: another device may be answering in its
          place.
        </P>
        <P>
          Updating the phone app from Settings downloads the update and restarts
          Edgepad, which disconnects your laptops; Android may ask you to confirm. For a
          major release, update Edgepad on the laptop to the same release too. If
          Android blocks the update, allow Edgepad to install updates in Android
          settings, then try again.
        </P>

        <Sub>Where the laptop keeps things</Sub>
        <CodeBlock
          title="Laptop files"
          code={`%APPDATA%\\Edgepad\\trusted-phone.txt   the trusted phones' Bluetooth addresses, one per line
%LOCALAPPDATA%\\Edgepad\\edgepad.log    connections, refusals, dropped frames,
                                      and input batches Windows refused
~/Library/Application Support/Edgepad/trusted-phone.txt   the same, on a Mac
~/Library/Logs/Edgepad/edgepad.log                        the log, on a Mac
~/.config/edgepad/trusted-phone.txt                       the same, on Linux
~/.local/share/Edgepad/edgepad.log                        the log, on Linux`}
          caption="The log is also in the tray menu, under Open log."
        />
      </Section>

      <Section
        id="troubleshooting"
        eyebrow="Start here"
        title="Troubleshooting"
        lede="The phone says why a connection failed. Find its message below; the cause and the fix are on the same row."
      >
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>The phone says</TableHead>
              <TableHead>What it means, and what to do</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {TROUBLE.map((row) => (
              <TableRow key={row.says}>
                <TableCell className="text-[0.875rem]">{row.says}</TableCell>
                <TableCell className="text-dim text-[0.875rem]">{row.fix}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>

        <Sub>Both halves from one release</Sub>
        <P>
          If the laptop is older, the phone says &ldquo;Edgepad on LAPTOP is older than
          this app. Update Edgepad on the laptop.&rdquo; If the phone is older it says
          &ldquo;This app is older than Edgepad on LAPTOP. Update this app in Settings
          &gt; About and updates.&rdquo; The laptop&apos;s menu names the older half the
          same way. Both halves must come from the same release.
        </P>

        <Sub>The gamepad says keyboard mode</Sub>
        <P>
          The laptop has no virtual controller, so the pad sends keyboard keys instead.
          On Windows, install ViGEmBus (see Windows above); the gamepad screen says
          which of three reasons it was. The Mac and Linux apps have no virtual
          controller.
        </P>

        <Sub>Input does nothing on a Mac</Sub>
        <P>
          Choose <strong>Allow Edgepad to control this Mac…</strong> in the menu-bar
          menu and enable Edgepad in the pane that opens. After every update macOS
          treats Edgepad as a new app, so grant it again, then quit and reopen Edgepad.
        </P>

        <Sub>Remove Edgepad</Sub>
        <ul className="text-dim max-w-[68ch] list-disc space-y-2 pl-5 text-[0.9375rem] leading-relaxed">
          <li>
            <strong className="text-foreground">Windows:</strong> turn off{" "}
            <strong className="text-foreground">Start with Windows</strong>, choose{" "}
            <strong className="text-foreground">Quit Edgepad</strong>, then delete the
            .exe. Settings stay in <C>%APPDATA%\Edgepad</C> until you delete that
            folder.
          </li>
          <li>
            <strong className="text-foreground">Mac:</strong> turn off{" "}
            <strong className="text-foreground">Start at login</strong>, quit Edgepad
            from the menu bar and delete <C>Edgepad.app</C>.
          </li>
          <li>
            <strong className="text-foreground">Linux:</strong>{" "}
            <C>sudo ./install.sh --uninstall</C>. Settings stay in{" "}
            <C>~/.config/edgepad</C>.
          </li>
          <li>
            <strong className="text-foreground">Phone:</strong> uninstall Edgepad like
            any app.
          </li>
        </ul>

        <Sub>Forget one laptop, or phones</Sub>
        <P>
          On the phone, <strong>Forget</strong> on a laptop removes it from the list and
          deletes its pairing code; Android&apos;s own Bluetooth pairing stays, so
          remove that in Bluetooth settings too. On the laptop,{" "}
          <strong>Security…</strong> lists the trusted phones, each with{" "}
          <strong>Forget</strong>, and has <strong>Forget all…</strong>.
        </P>
      </Section>
    </>
  );
}
