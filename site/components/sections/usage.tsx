import { CodeBlock } from "@/components/code-block";
import { C, Note, P, Section, Sub } from "@/components/section";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";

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

/** The user guide's second half on /docs: using the surface, the settings, and troubleshooting. */
export function UsageSections() {
  return (
    <>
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
          Sliding past a small slop arms it; there is no hold. The ticks lengthen while
          armed, and one haptic tick fires per notch that passes. A tap without a slide
          runs the dial&apos;s action instead.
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
          that matches nothing does nothing, which is the right answer: the alternative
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
          Up to 1000 macros, named from the laptop&apos;s tray or menu-bar menu, or on
          Linux from a text file. A phone on 5.5 or later loads them a page at a time.
          An older phone gets the first 15, which is what one frame can name: fifteen
          names at sixteen bytes with fourteen separators is 254 of the 255 bytes a{" "}
          <C>TEXT</C> frame carries. A macro saved in the Windows or Mac editor while
          the phone is connected appears at once. Until the laptop has sent its list the
          screen is empty: add macros from Edgepad&apos;s Macros… menu in the tray on
          the laptop (in the menu bar on a Mac), and they appear as soon as it sends the
          list.
        </P>
        <P>
          The screen shows 2 to 10 macros at a time, set with{" "}
          <strong>Macros on screen</strong> in the macro settings (10 by default). The
          laptop&apos;s other macros, up to 1000, continue on further pages that you
          reach by sliding a finger sideways; every page has the same grid, and dots
          under it show which page you are on. A search box finds a macro by name.
          Macros live in Controls. With a laptop that is not on 5.5, the phone shows the
          first 15.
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
          effort.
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
          A file moves either way, with no size limit over Wi-Fi and USB and 2 GB over
          Bluetooth. A folder goes with its sub-folders. On the phone, choose{" "}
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
          <strong>Controls &gt; Stats</strong> is one page, with a device dropdown for
          your laptops and this phone. It shows device info, processor, graphics,
          memory, disks, the battery, and download and upload speeds. Test speed beside
          the speeds runs a speed test, capped at 25 MB down and 10 MB up, only when you
          tap it, and shows the result under them. Turn on System stats in the
          laptop&apos;s Integrations window. A reading a laptop cannot give shows a
          dash, and no page shows a Wi-Fi name.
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
          <C>docs/DATA-AND-PERMISSIONS.md</C>. New in 5.5.0: phone notifications reach
          the laptop only when both sides have their switch on, are shown live and are
          never stored or logged, and use Android&apos;s Notification access. The
          laptop&apos;s hardware address goes to the phone only over Wi-Fi or USB, only
          while the laptop&apos;s wake option is on, and is deleted when you Forget the
          laptop. Auto-lock sends one on or off value. Voice typing uses your
          phone&apos;s own recogniser, which may send audio to its provider; Edgepad has
          no microphone permission. Bluetooth keyboard mode asks for Nearby devices
          (discoverable), and what you type goes only to the device you paired. The
          store build has no updater and neither install permission.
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
              body: "From the surface’s gear: Trackpad (pointer and scroll speed, natural scrolling, the three- and four-finger map and the on-screen hints, which are off by default), Shapes (draw one, bind it, delete it), One-finger hold, Dials (Corners and Split corners, App profiles, Dial feel (slide sensitivity, shared or per dial kind, dial length and height, haptic ticks, snapping to round numbers, with a live preview), Hide dials and Floating dials) and Display (Overlays, and Background: a control colour, a colour, gradient or image behind the surface, and a grid, dots or checker over it).",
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
          Orientation is a toggle (upright or sideways), not free rotation. Since 4.0.0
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
          stay connected when you leave, and you disconnect from that notification. It
          is on by default. Off, they disconnect shortly after you leave the app, and
          file transfers may fail.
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
