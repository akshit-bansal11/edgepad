/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Reference",
  "docs.decisions.title": "Design decisions",
  "docs.decisions.lede":
    "Each of these had a real alternative that was considered and rejected. The reason is kept with the rule, because a rule stripped of its reasoning gets re-litigated by the next person who reads it.",
  "docs.decisions.rejected": "Rejected",

  "docs.decisions.transportQ": "Why Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "It gives an ordered, encrypted byte stream on both ends between two already-paired devices, with no server and no discovery. Bluetooth was also the requirement. Wi-Fi and USB connections are an optional extra from 4.0.0.",
  "docs.decisions.transportR":
    "BLE GATT: Windows as a GATT server is unreliable across adapters, and GATT is datagram-shaped where an ordered stream is wanted. Wi-Fi or LAN: needs a shared network and a discovery step, so it is an optional extra rather than the default.",

  "docs.decisions.csharpQ": "Why C# on .NET for the laptop half?",
  "docs.decisions.csharpA":
    "The Windows Bluetooth (WinRT), SendInput, Core Audio and WMI APIs are all first-class from .NET, and a self-contained single-file exe needs nothing installed on the laptop. The Linux app is C# too, so it shares the protocol, trust and dispatch code with the Windows one.",
  "docs.decisions.csharpR": "Python, which was left open as a choice.",

  "docs.decisions.trayQ": "Why a tray app rather than a Windows service?",
  "docs.decisions.trayA":
    "Services run in session 0 and can neither inject input into the desktop nor reach the user’s audio session. Edgepad is a per-user tray app that starts at login through the HKCU Run key.",

  "docs.decisions.binaryQ":
    "Why binary fixed-size frames rather than JSON lines?",
  "docs.decisions.binaryA":
    "Latency became the priority, so each frame is a 1-byte type plus a payload whose length is fixed by that type. An unknown type closes the connection.",

  "docs.decisions.semanticQ":
    "Why does the phone send semantic frames instead of keystrokes?",
  "docs.decisions.semanticA":
    "The phone recognises gestures; the laptop owns the table of what each action id does. That keeps the two halves independently versionable and makes an unknown id something to drop rather than something to misexecute.",

  "docs.decisions.fixturesQ": "Why are the protocol tables plain text files?",
  "docs.decisions.fixturesA":
    "Both test suites read protocol/frames.txt and protocol/actions.txt at run time, so one file drives assertions in two codebases and a one-sided codec change fails a test. Plain text rather than JSON because org.json is a stub that throws in JVM unit tests.",

  "docs.decisions.viewsQ": "Why platform views on Android rather than Compose?",
  "docs.decisions.viewsA":
    "AGP 9 compiles Kotlin itself and its migration guide says nothing about the Compose compiler plugin under it. The control surface has to be a custom View either way, for raw MotionEvents and unbuffered dispatch. The result is that JUnit is the app’s only dependency.",

  "docs.decisions.trustQ":
    "Why trust on first use rather than a pairing code?",
  "docs.decisions.trustA":
    "Bluetooth pairing already happened in the laptop’s own Bluetooth settings, and re-asking for a code at every connection would be a second, weaker version of a step the OS did properly. Each phone is asked about once and remembered by address when the owner says yes; the Security… window lists them, each with Forget, and has Forget all…. Since 4.0.0 the owner can choose level 2 or 3 to add a six-digit PIN on top. It is only a million values, so what stops guessing is the lock-out, and pairing stays the gate.",

  "docs.decisions.dropQ": "Why are unknown ids dropped rather than refused?",
  "docs.decisions.dropA":
    "A malformed frame (bad type, length, magic or flag byte) closes the connection. A well-formed frame naming something this side does not know is dropped and counted. That lets a newer phone talk to an older laptop, and is why new ids do not force a protocol bump.",

  "docs.decisions.brightnessQ": "Why does brightness run on its own thread?",
  "docs.decisions.brightnessA":
    "A WMI call is far slower than a frame. Queueing brightness writes would make a dial drag lag further behind the finger the longer it moved, so the worker keeps only the latest value.",

  "docs.decisions.releaseQ":
    "Why does the injector release everything when a session ends?",
  "docs.decisions.releaseA":
    "Alt is genuinely held across frames during an app switch. A link dropped mid-gesture would otherwise leave Alt (or a mouse button) stuck down on the laptop.",

  "docs.decisions.lockQ":
    "Why does Lock call LockWorkStation instead of sending Win+L?",
  "docs.decisions.lockA": "Windows ignores an injected Win+L.",

  "docs.decisions.placementQ": "Why are the dials fixed to corners?",
  "docs.decisions.placementA":
    "Dials were freely placeable along the edge for several releases. They are back in the four corners because eleven kinds competing for four named places is a choice a settings screen can present, where an arbitrary position along an edge is a fiddle. The corner arc follows the display’s own rounding.",

  "docs.decisions.twofingerQ":
    "Why are two-finger gestures no longer assignable?",
  "docs.decisions.twofingerA":
    "Drag to scroll, pinch to zoom, tap to right-click are what a hand already expects from a trackpad. A phone that answers them differently reads as broken rather than as configured. Three and four fingers stay assignable.",

  "docs.decisions.vigemQ":
    "Why does the gamepad need a driver you install yourself?",
  "docs.decisions.vigemA":
    "Windows has no way for a user-mode program to present a controller. A game that reads XInput reads a device on the bus, so producing one means a kernel driver, and ViGEmBus is the signed one that already exists. Edgepad references its client library, talks to the driver if it is there, and falls back to sending keyboard keys if it is not, which is the state most laptops are in, and the laptop says which state it is in rather than letting the pad fail silently.",
  "docs.decisions.vigemR":
    "Shipping or installing the driver from Edgepad: a self-contained exe that quietly installs a kernel driver is not something to do to somebody’s laptop, and the exe is not code-signed. Writing our own: an unsigned driver needs test-signing mode, which is the same reason a virtual Precision Touchpad was rejected. Staying with keys: a stick quantised to eight compass sectors cannot be analog, and a game that only reads controllers sees nothing at all.",

  "docs.decisions.unistrokeQ":
    "Why does a shape that matches nothing do nothing?",
  "docs.decisions.unistrokeA":
    "The matcher scores a stroke against every shape you drew and needs both a good enough score and a wide enough margin over the runner-up before it fires. Below either, nothing runs. The alternative is the nearest binding firing on a scrawl, which is worse than no answer: a wrong macro has already opened something.",
  "docs.decisions.unistrokeR":
    "Always running the nearest match. Also $1's per-axis box fit, which makes a tall I and a round O the same blob, and $1's rotation normalisation, because a C turned around is not a C.",

  "docs.decisions.layoutnamesQ":
    "Why does a colliding gamepad layout name cost a number?",
  "docs.decisions.layoutnamesA":
    "Saving a second layout as Elden Ring gives you Elden Ring 2. Overwriting would throw away an arrangement that cannot be got back, and refusing needs somewhere to print an error that a popup over a full-screen canvas does not have. Saving under a built-in name shadows that layout rather than adding a second row of the same name, so Edgepad’s own Xbox can always be got back and can never be renamed away.",

  "docs.decisions.monogramQ":
    "Why is the playing app a monogram rather than its icon?",
  "docs.decisions.monogramA":
    "The laptop sends the app’s name as TEXT kind 1 and the phone draws its first letter in a ring. Sending the icon bitmap means much larger frames over RFCOMM, and Win32 and packaged apps keep their icons in different places. Player logos supplied as SVGs are drawn exactly as given.",

  "docs.decisions.themeQ":
    "Why does the theme use the system’s per-app night mode?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode is remembered by the system, so Edgepad stores no preference of its own for it. The surface is black on white or white on black; there is no accent colour in the product.",

  "docs.decisions.singleinstanceQ":
    "Why does a new laptop copy ask the old one to quit?",
  "docs.decisions.singleinstanceA":
    "A named mutex plus a quit event: the new copy sets the event and waits up to ten seconds for the lock, and explains itself if it does not get it. Killing the other process was rejected as heavy-handed, and would also kill a copy you meant to keep.",

  "docs.decisions.versionednamesQ":
    "Why are the release assets named for their version?",
  "docs.decisions.versionednamesA":
    "So several downloads on one phone or laptop can be told apart: Edgepad-4.0.0.apk, not a fourth Edgepad (3).apk. Until September 2026 they had stable names so releases/latest/download/Edgepad.apk always resolved to the newest build, but nothing used that link. CI artifacts were rejected as a distribution channel because they expire and need a GitHub login.",
};

export default decisions;
