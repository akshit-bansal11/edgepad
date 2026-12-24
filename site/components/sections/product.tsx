import { CodeBlock } from "@/components/code-block";
import { C, ExternalLink, Note, P, Section, Sub } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { LATEST_RELEASE } from "@/lib/nav";
import { DOWNLOADS, RELEASE_VERSION } from "@/lib/release";

/** The user guide's first half on /docs: the overview and installing. [UsageSections] carries on from here. */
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
              body: "Up to 1,000 macros the laptop fills in its tray or menu-bar menu (a text file on Linux; a phone older than 5.5 shows the first 15): open an app, a document, a folder or a URL, press a recorded shortcut, type a text or run a command. The phone sends the slot number and never what it runs. Up to 12 folders show as chips on the phone, and a folder can be a scene: one tap opens or brings forward every app in it, and can close the other scenes’ apps first. The screen shows 2 to 10 at a time and the rest sit on pages you slide to. Press and hold a button to drag it into the order you want, or add one from the phone by picking from the laptop’s apps.",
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
              body: "Move a file or a folder either way, any size over Wi-Fi and USB and up to 2 GB over Bluetooth. From the phone: Controls > Send a file, or Share. From a laptop: the tray or menu-bar row Send a file, Send to on Windows, Open With or a drop on the icon on the Mac, edgepad --send on Linux. Several files go one after another with a progress card and Try again for the ones that failed. The SHA-256 is checked and an interrupted transfer resumes.",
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
              body: "Controls > Stats is one page with a device dropdown. It shows processor, graphics, memory, disks, battery, and download and upload speeds. Test speed beside them runs a speed test only when you tap it. Turn on System stats in the laptop’s Integrations window.",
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
          be measured on real hardware. On one Android phone and one Windows laptop it
          read about 8 ms over USB, 15 ms over Wi-Fi and 36 ms over Bluetooth, there and
          back.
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
                driver, which is the state most laptops are in.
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
              <Badge variant="solid">Android 10 or later</Badge>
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
            clipboard starts off and Stay connected starts on; both are shown on first
            run.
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
    </>
  );
}
