/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Reference",
  "docs.limits.title": "Known limits",
  "docs.limits.lede":
    "What is not built, what is not verified, and what is a deliberate trade. Nothing here is hidden because it is inconvenient.",

  "docs.limits.kindNotBuilt": "not built",
  "docs.limits.kindUnverified": "unverified",
  "docs.limits.kindAccepted": "accepted",

  "docs.limits.rttTitle": "Round trips are measured on one pair of devices",
  "docs.limits.rttBody":
    "On 17 December 2026 the app’s own readout showed about 8 ms over USB, 15 ms over Wi-Fi and 36 ms over Bluetooth, between one Android 13 phone and one Windows laptop. That is a message there and back, not the time from a touch to the pointer moving, and other devices will differ.",

  "docs.limits.feelTitle": "The feel constants are first guesses",
  "docs.limits.feelBody":
    "Pointer gain, scroll units per dp, zoom and switch step sizes in TrackpadRecognizer; base units per dp, units per step and the haptic notch size in Dial; the ruler sizes and hit depths in ControlSurface; the stick dead zone in PadAxis. They are tuned by feel rather than measured, so expect to adjust the sensitivity settings to taste.",

  "docs.limits.shapesTitle":
    "No real stroke has been scored against the shape thresholds",
  "docs.limits.shapesBody":
    "MIN_SCORE and MIN_MARGIN in Shapes decide how close is close enough and by how much the best match must beat the runner-up before it fires. Both are unmeasured guesses, like every other feel constant here, and they are the two numbers worth tuning if shapes fire too readily or not readily enough.",

  "docs.limits.vigemArchivedTitle": "ViGEmBus is archived and unmaintained",
  "docs.limits.vigemArchivedBody":
    "The virtual controller is a third-party signed kernel driver its author archived in November 2023; it receives no updates. It remains signed and installs and works today, and nothing about Edgepad can change that. Edgepad neither ships it nor installs it, works without it, and says on the gamepad screen which of the two modes it is in. A Windows release that stopped accepting the driver would take the controller with it and leave keyboard mode.",

  "docs.limits.vigemReconnectTitle":
    "A ViGEmBus installed mid-session is not noticed until you reconnect",
  "docs.limits.vigemReconnectBody":
    "The driver is looked for once per connection and the answer kept, because the phone sends PAD_ATTACH whenever the gamepad screen opens and retrying an absent driver would be a probe and a log line per press. The cost is one reconnect after an install you are already watching.",

  "docs.limits.layout2xTitle":
    "A gamepad layout saved by 2.x is refused, not migrated",
  "docs.limits.layout2xBody":
    "A 2.x layout has no controller bindings in it to migrate, so migrating would be a lie; the first built-in layout, now a real controller, takes its place. Dragged positions are lost, once. The old single-layout key is still read once on update, so an arrangement already in the 3.0 encoding becomes the first entry in the library rather than being dropped with it.",

  "docs.limits.overlayTitle": "Overlay mode is not built",
  "docs.limits.overlayBody":
    "A mode that draws only the dials over whatever is on screen, kept alive by a foreground service, is planned and does not exist. In overlay mode nothing can be claimed back from Android’s own gestures, so corner drags may be stolen by the assistant gesture or the notification shade.",

  "docs.limits.backlightTitle": "No keyboard-backlight dial",
  "docs.limits.backlightBody":
    "It was asked for. Windows has no general API for a laptop keyboard backlight: it goes through the maker’s own driver and utility. Windows Dynamic Lighting covers only compliant RGB devices, and whether any given laptop’s keyboard is one has not been checked. Left open rather than guessed at.",

  "docs.limits.backGestureTitle": "Android’s back gesture wins some of the edge",
  "docs.limits.backGestureBody":
    "Back-gesture exclusion is requested for every dial, but Android honours at most 200dp per vertical edge and the bottom cannot be claimed at all. With some layouts parts of a ruler will lose to the back gesture under gesture navigation. Immersive mode may soften it; untested.",

  "docs.limits.seekingTitle": "Seeking depends on the player",
  "docs.limits.seekingBody":
    "Media position is read from Windows' system media transport controls and seeking uses TryChangePlaybackPositionAsync, which is dropped where the player does not allow it. Browsers vary by site.",

  "docs.limits.backgroundTabTitle":
    "A background browser tab keeps the browser’s name",
  "docs.limits.backgroundTabBody":
    "Only the front tab titles the window, so a stream playing in a background tab is reported as the browser. A packaged app is matched by its own id instead.",

  "docs.limits.elevatedTitle": "SendInput cannot reach elevated windows",
  "docs.limits.elevatedBody":
    "An elevated window, a UAC prompt or the secure desktop silently refuses injected input. That is Windows protecting them. The refusals are counted and logged once per session.",

  "docs.limits.unsignedExeTitle": "Edgepad.exe is not code-signed",
  "docs.limits.unsignedExeBody":
    "SmartScreen warns on every download. Acceptable for a small audience; it is the largest drop-off point if traffic is ever driven at it.",

  "docs.limits.macAdHocTitle": "The Mac app is ad hoc signed and not notarised",
  "docs.limits.macAdHocBody":
    "The project has no Apple Developer ID, so macOS refuses the app on first launch until you choose Open Anyway, and treats every new version as a different app, so the input-control permission has to be granted again after each update. Check the zip against SHA256SUMS.txt.",

  "docs.limits.macHardwareTitle": "The Mac app has not been run on a real Mac",
  "docs.limits.macHardwareBody":
    "It has been compiled and unit-tested in CI. Nothing that touches Bluetooth, input injection, audio or the display has been exercised on hardware, and it has no now playing, level readout or virtual controller yet.",

  "docs.limits.linuxHardwareTitle":
    "The Linux app has not been seen working on a Linux laptop",
  "docs.limits.linuxHardwareBody":
    "It is built and unit-tested in CI. Nothing that touches BlueZ, uinput, the sound server, the tray or the annotation overlay has been seen working on a Linux laptop. The shortcuts behind task view, show desktop, search, notifications and switching desktops are chosen per desktop for GNOME and KDE and were written from memory, a desktop that is neither drops them, and on Wayland annotate is best effort because the compositor may ignore the overlay’s always-on-top request. docs/LINUX.md lists every unverified item.",

  "docs.limits.artifactSizesTitle": "Artifact sizes",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe is about 58.5 MB as a compressed single file, down from roughly 143 MB uncompressed. Edgepad.apk is about 2.3 MB with R8 off, mostly the Kotlin standard library. Follow-ups, not defects.",

  "docs.limits.notGoalsTitle": "Not goals",
  "docs.limits.notGoalsBody":
    "No account, no server, no telemetry, and no web deployment: Edgepad ships as native apps from GitHub Releases and there is nothing to host. The default Bluetooth link does not reach another room or the internet, and it is not meant to; the optional Wi-Fi link stays on the local network.",
};

export default limits;
