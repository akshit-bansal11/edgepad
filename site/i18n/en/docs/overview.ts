/** The "What Edgepad is" section on /docs. */
const overview = {
  "docs.overview.eyebrow": "Start here",
  "docs.overview.title": "What Edgepad is",
  "docs.overview.lede":
    "Edgepad turns an Android phone into a trackpad, a media remote and a control panel for a Windows, Mac or Linux laptop, over a direct Bluetooth link with nothing in between. Wi-Fi and USB connections are optional.",

  "docs.overview.p1":
    "It is for the times the laptop is across the room rather than under your hands: plugged into a television, docked on a desk you are not sitting at, parked somewhere a mouse dongle will not reach.",
  "docs.overview.p2":
    "The usual alternatives are a remote app that only sends media keys, or a remote-desktop app that wants an account and a server to change the volume. Edgepad is a control surface first. The phone and the laptop pair once, the way a headset does, and after that they talk directly: no account, no service in between that can be slow or down.",
  "docs.overview.p3":
    "The cost of the default link is Bluetooth's own. Both ends need it, and it does not reach another room or the internet. Wi-Fi and USB connections are optional, off until you turn them on in the laptop's menu, tried with one Android phone and one Windows laptop, not with a Mac or Linux laptop.",

  "docs.overview.featuresHeading": "What it does",

  "docs.overview.featureCornerRulersTitle": "Corner rulers",
  "docs.overview.featureCornerRulersBody":
    "Each corner holds a dial drawn as a ruler that wraps the bend. Slide along it, clockwise to raise. Volume, brightness, media scrub, zoom, app switcher, refresh rate, scroll, desktops, browser tabs or the Devices dial; Surface settings pick what each corner does, how long the rulers are and how tall. Split corners gives each corner two dials, eight in all.",
  "docs.overview.featureTrackpadTitle": "Trackpad",
  "docs.overview.featureTrackpadBody":
    "Everything between the corners moves the laptop’s pointer. One finger moves and clicks, two scroll and pinch, three and four fingers do whatever you assign them.",
  "docs.overview.featureMediaTitle": "Media",
  "docs.overview.featureMediaBody":
    "The track, the app playing it and where it is, with previous, play/pause and next. Drag the three pieces anywhere on the surface. With more than one player open on the laptop, swipe the card sideways to the next one; arrows at its sides show where another waits. Drag the dot on the progress line to seek.",
  "docs.overview.featureKeyboardTitle": "Keyboard",
  "docs.overview.featureKeyboardBody":
    "A full on-screen keyboard whose modifiers work held or tapped. It opens sideways, and its text size is a setting.",
  "docs.overview.featureGamepadTitle": "Gamepad",
  "docs.overview.featureGamepadBody":
    "A real virtual Xbox controller on the laptop, with analog sticks and triggers, where the ViGEmBus driver is installed; the same pad falls back to sending keys where it is not. Every control is yours to place, bind, size and label, and layouts are kept one per game.",
  "docs.overview.featureShapesTitle": "Shapes",
  "docs.overview.featureShapesBody":
    "Hold two fingers still on the trackpad until the line turns solid, then lift one and draw with the other. The stroke is matched against the shapes drawn in Settings, and the one it matches runs a laptop action, a macro, or the pad’s own focus or lock.",
  "docs.overview.featureMacrosTitle": "Macro buttons",
  "docs.overview.featureMacrosBody":
    "Up to 1,000 macros the laptop fills in its tray or menu-bar menu (a text file on Linux; a phone older than 5.5 shows the first 15): open an app, a document, a folder or a URL, press a recorded shortcut, type a text or run a command. The phone sends the slot number and never what it runs. Up to 12 folders sit on the phone, and a folder can be a scene: one tap opens or brings forward every app in it, and can close the other scenes’ apps first. The screen shows up to 15 at a time and the rest sit on pages you slide to. Press and hold a button to drag it into the order you want, or add one from the phone by picking from the laptop’s apps.",
  "docs.overview.featureControlsTitle": "Controls",
  "docs.overview.featureControlsBody":
    "One button on the surface opens a popup of tiles: the keyboard, the gamepad, macros, annotate, capture, clipboard, Presenter, Send, Mirror, Camera, Act as display and Stats, and Developer once Developer mode is on and a tool is connected. The top row is Controls, Type, Lock and Settings. A laptop shows only what it can do, and Edit under the tiles hides, shows and drags them.",
  "docs.overview.featureClipboardTitle": "Share clipboard",
  "docs.overview.featureClipboardBody":
    "Text and images copied on the laptop arrive on the phone at once. Android lets Edgepad read the clipboard only while it is on screen, so to send a copy from the phone, go back to Edgepad after copying.",
  "docs.overview.featureMultiLaptopTitle": "Several laptops",
  "docs.overview.featureMultiLaptopBody":
    "The phone stays connected to every laptop you connect, and you choose which one you control from Settings › Devices & connection or the Switch laptop dial. Stay connected keeps the link in a notification while Edgepad is minimized.",
  "docs.overview.featureAnnotateTitle": "Annotate and sign",
  "docs.overview.featureAnnotateBody":
    "Controls > Annotate turns the phone into an absolute pen for the laptop screen: a pen, a highlighter, a line, an arrow, a rectangle and an ellipse in eight colours, an eraser that Undo reverses, and a laser pen whose glowing line fades a second after you lift. The phone can show a still picture of the laptop screen under the canvas. Sign is the same pad as a signature, saved as a transparent PNG.",
  "docs.overview.featureCaptureTitle": "Capture",
  "docs.overview.featureCaptureBody":
    "Buttons for a region, the whole screen and a recording press the laptop’s own screenshot shortcut. For a region, point at one corner, tap Region, then drag on the trackpad under the buttons to the opposite corner. No hold is needed.",
  "docs.overview.featureSecurityTitle": "Security levels and a PIN",
  "docs.overview.featureSecurityBody":
    "Level 2 also asks each phone for a six-digit PIN the first time, level 3 on every connection, on the phone’s own keypad. It is set on the laptop, and five wrong answers lock a phone out for 30 seconds, then longer.",
  "docs.overview.featureLiveStateTitle": "Live state",
  "docs.overview.featureLiveStateBody":
    "The dials show the laptop’s real volume, mute, brightness and playback position, and follow changes made on the laptop itself.",
  "docs.overview.featureSendFilesTitle": "Send files",
  "docs.overview.featureSendFilesBody":
    "Move a file or a folder either way, any size over Wi-Fi and USB and up to 2 GB over Bluetooth. From the phone: Controls > Send, or Share. From a laptop: the tray or menu-bar row for sending, Send to on Windows, Open With or a drop on the icon on the Mac, edgepad --send on Linux. Several files go one after another with a progress card and Try again for the ones that failed. The SHA-256 is checked and an interrupted transfer resumes.",
  "docs.overview.featureUpdateTitle": "Update in place",
  "docs.overview.featureUpdateBody":
    "Windows, Mac and Linux check a signed list of file hashes before they replace themselves. The phone offers Later and Skip this version. Install both halves from the same release.",
  "docs.overview.featurePresenterTitle": "Presenter and laser pointer",
  "docs.overview.featurePresenterBody":
    "Controls > Presenter has Next and Previous slide, and the volume keys step slides while it is open. The laser pad draws a red dot on the laptop and leaves nothing behind. Settings > Presenter sets the laser size and Show trail.",
  "docs.overview.featureClipboardHistoryTitle": "Clipboard history",
  "docs.overview.featureClipboardHistoryBody":
    "Controls > Clipboard lists the last copies from the laptop and from the phone, each with where it came from and how long ago. Tap one to send it again. On Windows, Win+Alt+V opens a panel of recent copies that Click or Enter pastes from.",
  "docs.overview.featureStatsTitle": "Stats",
  "docs.overview.featureStatsBody":
    "Controls > Stats is one page with a device dropdown. It shows processor, graphics, memory, disks, battery, and download and upload speeds. Test speed beside them runs a speed test only when you tap it. Turn on System stats in the laptop’s Integrations window.",
  "docs.overview.featureOverlaysTitle": "Overlays",
  "docs.overview.featureOverlaysBody":
    "Clock, stats, network, now playing, the media buttons and AI usage sit on the trackpad as a background that never takes a touch. Each has 10 or more styles, a size and parts you can hide. Turn them on under Settings > Look and feel > Overlays.",
  "docs.overview.featureAppProfilesTitle": "App profiles",
  "docs.overview.featureAppProfilesBody":
    "Dials and gestures switch with the app in front on the laptop. Automatic profiles are on by default. Windows, Mac and Linux on X11.",
  "docs.overview.featureAirMouseTitle": "Air mouse",
  "docs.overview.featureAirMouseBody":
    "Tilt the phone to move the pointer while a finger rests on the trackpad. It stops the moment the finger lifts.",
  "docs.overview.featureFloatingDialsTitle": "Floating dials",
  "docs.overview.featureFloatingDialsBody":
    "Dials over other apps, using Android’s draw-over-apps permission and Stay connected.",
  "docs.overview.featurePowerTitle": "Power",
  "docs.overview.featurePowerBody":
    "Lock, sleep, hibernate, restart or shut down the laptop from the Controls popup. Restart and shut down wait 60 seconds, and you can cancel on the phone or the laptop. Each laptop shows only what it can do.",
  "docs.overview.featureQuickSettingsTitle": "Quick Settings tile",
  "docs.overview.featureQuickSettingsBody":
    "A tile in Android’s Quick Settings, and play/pause and volume buttons in the Stay connected notification.",
  "docs.overview.featureLaptopNotificationsTitle": "Laptop notifications",
  "docs.overview.featureLaptopNotificationsBody":
    "Show a Windows or Linux laptop’s notifications on the phone, and the phone’s notifications on the laptop. Both are off until you turn them on.",
  "docs.overview.featureAiTitle": "For developers: Developer screen",
  "docs.overview.featureAiBody":
    "Optional, and off until connected in the laptop’s Integrations window. The Developer screen shows usage limits (Claude Code and Codex), spend, and open sessions from Claude Code, Codex, Gemini CLI and OpenCode, and lets you answer an approval request from the phone.",
  "docs.overview.featureDataTitle": "What Edgepad uses",
  "docs.overview.featureDataBody":
    "A page listing every permission the apps ask for and every network destination, with what each is for. Open it from Settings > About and updates on the phone.",

  "docs.overview.speedNoteLabel": "On speed",
  "docs.overview.speedNote":
    "Latency is the design priority after correctness, and the app carries a live round-trip readout built from `PING`/`PONG` so the real number can be measured on real hardware. On one Android phone and one Windows laptop it read about 7 ms over USB, 11 ms over Wi-Fi and 33 ms over Bluetooth, there and back.",
};

export default overview;
