/** The landing page, its demo video and its two figures. */
const home = {
  "hero.pill": "Phone · Bluetooth, Wi-Fi, USB · Windows, Mac, Linux",
  "hero.title": "Your laptop, from across the room.",
  "hero.lede":
    "Edgepad turns an Android phone into a trackpad, a media remote and a control panel for a Windows, Mac or Linux laptop, over a direct Bluetooth link with nothing in between; Wi-Fi and USB are optional. The two pair once, the way a headset does, and after that they talk straight to each other. Over Wi-Fi or USB, each can also show the other’s screen or use its camera, where the laptop supports it.",
  "hero.download": "Download",
  "hero.docs": "Read the docs",
  "hero.source": "Source",
  "hero.without": "What it does not need",
  "hero.noAccount": "No account",
  "hero.noServer": "No server",
  "hero.noTelemetry": "No telemetry",
  "hero.mit": "MIT licensed",

  "facts.transport": "Transport",
  "facts.transportValue": "Bluetooth, Wi-Fi and USB",
  "facts.protocol": "Protocol",
  "facts.protocolValue": "Version {protocol}",
  "facts.phone": "Phone",
  "facts.phoneValue": "Kotlin, Android 9+",
  "facts.laptop": "Laptop",
  "facts.laptopValue": "Windows, Mac and Linux",

  "demo.eyebrow": "Demo, 2:35",
  "demo.title": "A tour of an earlier version, in under three minutes.",
  "demo.captions": "English (same as the captions in the picture)",
  "demo.fallback": "Download the demo video",
  "demo.chaptersNav": "Demo chapters",
  "demo.chapters": "Chapters",
  "demo.download": "Download the demo (MP4, 13 MB)",
  "demo.chapter.what": "What it is",
  "demo.chapter.surface": "The surface",
  "demo.chapter.type": "Type and play",
  "demo.chapter.present": "Present and capture",
  "demo.chapter.move": "Move things",
  "demo.chapter.developers": "For developers",
  "demo.chapter.small": "Small things",
  "demo.chapter.straight": "Straight talk",
  "demo.chapter.get": "Get it",

  "setup.eyebrow": "Developer's setup",
  "setup.title": "The desk Edgepad is built at.",
  "setup.lede":
    "The phone stands in the keyboard's slot with the volume, the track playing, the laptop's load, its network speed and AI usage limits on one screen.",
  "setup.deskAlt":
    "A dark desk with a monitor, a laptop, a keyboard and a mouse. A phone running Edgepad stands in the slot above the keyboard.",
  "setup.phoneAlt":
    "The phone up close, showing Edgepad's corner dials, clock, usage rings, network speed, CPU and memory rings, and media buttons.",
  "setup.screenAlt":
    "A screenshot of the same Edgepad screen: volume 35, zoom, apps and tabs dials in the corners, and a song playing in the middle.",

  "features.eyebrow": "What it does",
  "features.title": "The whole phone screen is the control surface.",
  "features.lede":
    "A touch is classified where it starts: inside a corner's zone it belongs to that dial for its whole life, on a media piece or a top button it is a button press, anywhere else it is the trackpad.",
  "features.more": "More features",
  "feature.dials.title": "Corner dials",
  "feature.dials.body":
    "Slide along a ruler in any corner to change volume, brightness, zoom and more. Clockwise raises.",
  "feature.trackpad.title": "Trackpad",
  "feature.trackpad.body":
    "Everything between the corners moves the pointer. One finger clicks, two scroll and right-click, three and four do what you assign.",
  "feature.media.title": "Media",
  "feature.media.body":
    "See what is playing and where it is. Previous, play/pause and next sit where you put them. With more than one player open, swipe the card to switch.",
  "feature.keyboard.title": "Keyboard",
  "feature.keyboard.body":
    "A full on-screen keyboard. Hold or tap the modifier keys. It opens sideways.",
  "feature.files.title": "Send files",
  "feature.files.body":
    "Move a file or a folder either way, any size over Wi-Fi and USB and up to 2 GB over Bluetooth, from Controls › Send, the share sheet, or the laptop’s tray and Send to. Many files go one after another, and a broken transfer resumes.",
  "feature.presenter.title": "Presenter and laser pointer",
  "feature.presenter.body":
    "Next and previous slide from the phone, with the volume keys too. The laser pad draws a red dot on the laptop and leaves nothing behind.",
  "feature.stats.title": "Stats",
  "feature.stats.body":
    "Controls › Stats shows a laptop’s or this phone’s processor, memory, disks and battery, plus network speed and a speed test you start yourself. Turn on System stats in the laptop’s Integrations window.",
  "feature.history.title": "Clipboard history",
  "feature.history.body":
    "The last copies from the laptop and the phone. Tap one to send it again. Windows also has a clipboard panel on Win+Alt+V.",
  "feature.overlays.title": "Overlays",
  "feature.overlays.body":
    "Clock, stats, network and now playing sit behind the trackpad and never take a touch, each in 10 or more styles. Settings › Look and feel › Overlays.",
  "feature.profiles.title": "App profiles",
  "feature.profiles.body":
    "Dials and gestures switch with the app in front on the laptop. Automatic profiles are on by default. Windows, Mac and Linux on X11.",
  "feature.airMouse.title": "Air mouse",
  "feature.airMouse.body":
    "Tilt the phone to move the pointer while a finger rests on the trackpad. It stops when the finger lifts.",
  "feature.floating.title": "Floating dials",
  "feature.floating.body":
    "Keep the dials over other apps on the phone. Needs Android’s draw-over-apps permission and Stay connected.",
  "feature.power.title": "Power",
  "feature.power.body":
    "Lock, sleep, hibernate, restart or shut down the laptop from the Controls popup. Restart and shut down wait 60 seconds, and you can cancel on the phone or the laptop. Each laptop shows only what it can do.",
  "feature.tile.title": "Quick Settings tile",
  "feature.tile.body":
    "A tile in Android’s quick settings, and play/pause and volume buttons in the Stay connected notification.",
  "feature.update.title": "Update in place",
  "feature.update.body":
    "The phone offers Later and Skip this version. Windows, Mac and Linux check a signed list of file hashes before replacing themselves.",
  "feature.notifications.title": "Laptop notifications",
  "feature.notifications.body":
    "Show a Windows or Linux laptop’s notifications on the phone, and the phone’s on the laptop. Both are off until you turn them on.",
  "feature.ai.title": "For developers: Developer screen",
  "feature.ai.body":
    "Optional, off until connected in the laptop’s Integrations window. See limits and spend for Claude Code, Codex, Gemini CLI and OpenCode sessions and approve their requests from the phone.",
  "feature.uses.title": "What Edgepad uses",
  "feature.uses.body":
    "A page listing every permission the apps ask for and every network destination, and what each is for. Settings › About and updates.",
  "feature.gamepad.title": "Gamepad",
  "feature.gamepad.body":
    "Play games from across the room. With ViGEmBus on Windows it is a real Xbox controller; without it, it sends keyboard keys and says so.",
  "feature.bindings.title": "Your pad, your bindings",
  "feature.bindings.body":
    "Place, size, label and bind every control. Layouts are kept one per game.",
  "feature.shapes.title": "Shapes",
  "feature.shapes.body":
    "Press and hold, then draw a shape to run an action or a macro. A stroke that matches nothing does nothing.",
  "feature.macros.title": "Macros",
  "feature.macros.body":
    "Buttons that open an app, a document, a folder or a web address, press a shortcut, type text or run a command. Group them into folders, or make a folder a scene that opens all its apps in one tap. You choose them on the laptop; the phone only presses them.",
  "feature.annotate.title": "Annotate and sign",
  "feature.annotate.body":
    "Draw on the laptop screen with the phone as a pen, erase, or point with a fading laser pen over a picture of the screen. Or sign and save a transparent PNG.",
  "feature.capture.title": "Capture",
  "feature.capture.body":
    "Take a screenshot or start a recording with the laptop’s own shortcut, and drag out the region from the phone.",
  "feature.clipboard.title": "Share clipboard",
  "feature.clipboard.body":
    "Copy on one, paste on the other: text and images. Off until you choose it on first run.",
  "feature.laptops.title": "Several laptops",
  "feature.laptops.body":
    "Stay connected to more than one laptop and switch with the Switch laptop dial.",
  "feature.connected.title": "Stay connected",
  "feature.connected.body":
    "A notification keeps the link while Edgepad is minimized. On by default; turn it off in Settings.",
  "feature.security.title": "Security levels and a PIN",
  "feature.security.body":
    "Trust a phone once, or also ask for a PIN: once per phone, or on every connection.",
  "feature.live.title": "Live state",
  "feature.live.body":
    "The dials show the laptop’s real volume, mute and brightness, and follow changes made on the laptop.",

  "how.eyebrow": "How it works",
  "how.title": "Two programs, one seam, nothing in the middle.",
  "how.lede":
    "The usual alternatives are a remote app that only sends media keys, or a remote-desktop app that wants an account and a server to change the volume. Edgepad is a control surface first: screen and camera views are extras that run between your own two devices.",
  "how.pair.title": "Pair once, like a headset",
  "how.pair.body":
    "Pair the phone in the laptop’s own Bluetooth settings and confirm the code on both sides. There is no account. Wi-Fi and USB are optional, off until you turn them on in the laptop’s menu, and use a one-time pairing code. The laptop asks Trust NAME? once; you can forget a phone later in Security….",
  "how.send.title": "The phone sends touches, the laptop acts",
  "how.send.body":
    "The phone turns a touch into a small message such as move, click or scroll. The laptop decides what each message does, so a phone can ask for an action but never invent one. A paired phone is a trusted input device: only trust your own.",
  "how.report.title": "The laptop reports back",
  "how.report.body":
    "Volume, brightness and what is playing come back, so the dials stay in step with the laptop. The protocol details are in the docs.",
  "how.transport.title": "The transport",
  "how.transport.body":
    "Bluetooth Classic RFCOMM by default: an ordered, encrypted byte stream between two already-paired devices, with no server and no discovery. The optional Wi-Fi and USB connections listen on port 47321 and pair once with a six-digit code. Frames are 2 to 258 bytes and go out in a single write per batch; a backlog of pointer moves collapses into one before it is sent, so a slow link catches up instead of lagging.",
  "how.protocol": "The wire protocol, byte by byte",

  "beam.phone": "Phone",
  "beam.phoneDetail": "Recognises the touch",
  "beam.link": "Link",
  "beam.linkDetail": "Bluetooth, or Wi-Fi and USB when on",
  "beam.laptop": "Laptop",
  "beam.laptopDetail": "Runs the action",
  "beam.caption":
    "Frames go to the laptop. Volume, mute, brightness and what is playing come back.",

  "figure.label":
    "The phone’s control surface: a dial wrapping each of the four corners, four buttons along the top, the media pieces in the middle, and the trackpad filling everything else.",
  "figure.title": "The phone's control surface",
  "figure.volume": "VOL",
  "figure.brightness": "BRI",
  "figure.scrub": "SCRUB",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Trackpad",

  "limits.eyebrow": "The cost",
  "limits.title": "What it will not do.",
  "limits.lede":
    "The default Bluetooth link's own limits are the price of having no server in the middle. Nothing here is hidden because it is inconvenient.",
  "limits.link":
    "The default link is Bluetooth, so both ends need it, and it does not reach another room or the internet. Wi-Fi and USB connections are optional, tried with one Android phone and one Windows laptop, not with a Mac or Linux laptop.",
  "limits.testing":
    "Mac and Linux are still in testing. Please use them at your own risk. The Android phone and Windows laptop apps have been used on real devices; the Mac and Linux apps are mostly checked by automated tests in CI, and the Linux arm64 build has never been run on a device.",
  "limits.release":
    "Phone and laptop must come from the same release. A 6.x half speaks protocol 7, refuses an older half and says which side to update.",
  "limits.system":
    "Some features depend on the system: the phone shows laptop notifications from Windows and Linux only, on Android 9 the phone cannot send its sound to the laptop, app profiles work on Windows, Mac and Linux on X11, and the Win+Alt+V clipboard panel is on Windows. On Windows 10 the webcam is a camera that Zoom, Teams and browsers see, but the Windows Camera app does not.",
  "limits.requirements":
    "The laptop half needs Windows 10 version 2004 or later (64-bit), macOS 13 or later, or a 64-bit Linux laptop with BlueZ. The phone half needs Android 9 or later.",
  "limits.unsigned":
    "Edgepad.exe is not code-signed, so SmartScreen warns the first time you run it.",
  "limits.gamepad":
    "The gamepad’s virtual controller needs ViGEmBus, a third-party signed kernel driver you install yourself. It was archived by its author in November 2023 and receives no updates, though it remains signed and working. Without it the gamepad sends keyboard keys instead, and the laptop tells the phone which of the two it is in.",
  "limits.elevated":
    "Task Manager, and anything running as administrator, ignores the phone unless Edgepad runs as administrator too. The lock screen, UAC prompts and Ctrl+Alt+Del cannot be reached at all.",
  "limits.all": "Every known limit, labelled",

  "proof.eyebrow": "Proof",
  "proof.title": "Two users' words and a video.",
  "proof.video": "Video on YouTube",
  "proof.videoLanguage": "In Portuguese",
  "proof.numbers": "Measured numbers",
  "proof.measure": "Measure",
  "proof.response": "Response time there and back (median and range)",
  "proof.reconnect": "Reconnecting after a tap (3 tries)",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "Bluetooth",
  "proof.about11": "about 11 ms",
  "proof.underHalf": "under 0.5 s",
  "proof.aboutHalf": "about 0.5 s",
  "proof.app":
    "The phone app opens in about 0.22 s (3 starts) and used 51–65 MB of memory while connected.",
  "proof.conditions":
    "One phone (Samsung Galaxy M42 5G, Android 13) on 2.4 GHz Wi-Fi, one Windows 11 laptop, a 5.6.1 test build, 24 December 2026. Your devices and Wi-Fi will differ.",
  "review.label": "From a user",
  "review.stars": "5 out of 5",
  "review.credit":
    "{author}, a daily user, on GitHub, shared with permission. {source}",
  "review.source": "Source",
  "review.redditCredit": "A daily user, on Reddit",

  "get.eyebrow": "Get it",
  "get.title": "Both halves, from release {version}.",
  "get.lede":
    "Always install both from the same one: the two refuse each other at the handshake when their protocol versions differ, and say so. Protocol version {protocol} is what this release speaks.",
  "get.laptop": "Laptop",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1":
    "Download it. One self-contained 64-bit file; the laptop does not need .NET.",
  "get.laptopStep2": "Run it. SmartScreen asks first: More info, then Run anyway.",
  "get.laptopStep3":
    "It lives in the system tray. Turn on Wi-Fi and USB connections there if you want them: Wi-Fi and USB steps are in the install guide.",
  "get.laptopStep4":
    "Optional: install ViGEmBus if you want the gamepad to drive a real controller. Everything else works without it.",
  "get.phone": "Phone",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "Download it and open it. If the browser or Android warns, allow it: Download anyway, then Settings to allow installing, then Install anyway if Play Protect asks.",
  "get.phoneStep2":
    "Allow Nearby devices on first run. It shows the laptops already paired over Bluetooth and, if you turn Wi-Fi and USB on, finds laptops on your network.",
  "get.phoneStep3": "Open it, tap the laptop, and the surface is there.",
  "get.testingTitle":
    "Mac and Linux are still in testing. Please use them at your own risk.",
  "get.testingBody":
    "The Windows app is the one that has been run on a real laptop. The Mac app has been compiled and unit-tested in CI, and the Linux app has not been seen working on a Linux laptop yet. Expect rough edges, and report what you find. On a Mac the laptop half is {mac}; macOS refuses it at first, so choose Open Anyway under System Settings > Privacy & Security. On Linux it is {linux}{arm}, installed with sudo ./install.sh.",
  "get.testingArm": "(or {file} on an ARM machine)",
  "get.testingSteps": "Mac and Linux install steps",
  "get.windows": "Download for Windows",
  "get.android": "Download for Android",
  "get.all": "All downloads",
  "get.guide": "Full install guide",
  "get.free":
    "Free and MIT licensed. There is no account to make, no server to reach and nothing reported back: both halves are in the repository, and the release is built from it by GitHub Actions.",
};

export default home;
