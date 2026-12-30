/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Start here",
  "docs.settings.title": "Settings",
  "docs.settings.lede":
    "One SharedPreferences file holds all of it. Dial positions and the gesture map are stored by enum name, so renumbering an action can never silently remap a corner.",

  "docs.settings.intro":
    "The phone has one Settings screen with a search box, holding every setting. The gear on the trackpad and in Controls opens it; the gear on another screen opens that screen's own page, where it has one. Its groups are Connection, Trackpad and dials, Screens and tools, Look and feel, and Help. Overlays has its own row, first under Look and feel.",

  "docs.settings.cardSurfaceTitle": "Trackpad and dials",
  "docs.settings.cardSurfaceBody":
    "Gestures (what one finger held still does, the three- and four-finger map, Shapes, pointer and scroll speed, natural scrolling), Dials (Corners and Split corners, Dial feel, Hide dials, Floating dials) and App profiles.",

  "docs.settings.cardControlsTitle": "Screens and tools",
  "docs.settings.cardControlsBody":
    "Controls (icon size, labels, controls per page), Keyboard, the gamepad’s layout editor, Macros (how many show on a page, icons and labels, adding one from the laptop’s apps), Capture and Annotate, and Presenter.",

  "docs.settings.cardSystemTitle": "Connection, Look and feel, Help",
  "docs.settings.cardSystemBody":
    "Connection holds your laptops and Sharing (clipboard, notifications, camera, control from the laptop, frame rate). Look and feel holds Overlays, appearance (theme, orientation, language, background) and accessibility. Help holds the guide, Developer mode and About Edgepad, with updates.",

  "docs.settings.themeP":
    "On Android 12 and later the theme is applied through the system’s own per-app night mode, set through `UiModeManager.setApplicationNightMode`; Edgepad also remembers whether you chose System, Dark or Light. Media-piece positions are stored as fractions of the surface’s width and height, so a layout made in portrait keeps its shape in landscape.",
  "docs.settings.orientationP":
    "Orientation is a toggle (upright or sideways), not free rotation. Since 4.0.0 it applies to every screen except the keyboard, the gamepad and the gamepad's editor, which are sideways whatever it says. From 3.0.0 until then it spoke only for the control surface and the two canvases that stand in for it, the media layout editor and the shape canvas; every other screen followed the phone.",

  "docs.settings.devicesHeading": "Devices and connection",
  "docs.settings.devicesP1":
    "Remembered laptops connect when Edgepad opens. Disconnect stops that until you tap the laptop again; with nothing remembered, tap a laptop to connect. You can connect several laptops at once. The active one is the laptop the controls are driving; tap **Make active** to switch. To open the controls, connect to a laptop first.",
  "docs.settings.devicesP2":
    "**Reconnect automatically** connects remembered laptops when Edgepad opens and tries again when a connection drops. **Stay connected in the background** keeps your laptops connected while Edgepad is minimized, with a notification to disconnect; the laptops stay connected when you leave, and you disconnect from that notification. It is on by default. Off, they disconnect shortly after you leave the app, and file transfers may fail.",
  "docs.settings.devicesP3":
    "When a laptop stops answering, the phone says it is out of reach, every control is paused and nothing you press is queued. It shows the retry attempt it is on. After it gives up, check that the laptop is awake with Edgepad running, or go to Devices.",
  "docs.settings.devicesP4":
    "When a Wi-Fi or USB pairing code is on the phone, type it in Edgepad on that laptop; a window opens there, and if not, open Edgepad's menu on the laptop. If the laptop said the code was wrong, tap **They don't match**: another device may be answering in its place.",
  "docs.settings.devicesP5":
    "Updating the phone app from Settings downloads the update and restarts Edgepad, which disconnects your laptops; Android may ask you to confirm. For a major release, update Edgepad on the laptop to the same release too. If Android blocks the update, allow Edgepad to install updates in Android settings, then try again.",

  "docs.settings.filesHeading": "Where the laptop keeps things",
  "docs.settings.filesTitle": "Laptop files",
  "docs.settings.filesCaption": "The log is also in the tray menu, under Open log.",
  // Paths stay as they are; only the descriptions beside them are translated.
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   the trusted phones' Bluetooth addresses, one per line
%LOCALAPPDATA%\\Edgepad\\edgepad.log         connections, refusals, dropped frames,
                                           and input batches Windows refused
~/Library/Application Support/Edgepad/trusted-phone.txt   the same, on a Mac
~/Library/Logs/Edgepad/edgepad.log                        the log, on a Mac
~/.config/edgepad/trusted-phone.txt                       the same, on Linux
~/.local/share/Edgepad/edgepad.log                        the log, on Linux`,
};

export default settings;
