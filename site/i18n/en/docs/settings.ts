/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Start here",
  "docs.settings.title": "Settings",
  "docs.settings.lede":
    "One SharedPreferences file holds all of it. Dial positions and the gesture map are stored by enum name, so renumbering an action can never silently remap a corner.",

  "docs.settings.intro":
    "Each screen has its own settings behind its own gear, and a feature's settings live only there. Since 4.0.0 the old single settings hub is split that way. The phone's Settings screen is in sections, in this order: Surface, Keyboard, Gamepad, Macros, Presenter, Capture & Annotate, Clipboard & files, Developer, Devices & connection, App appearance, Language, Help, and About and updates. Capture & Annotate also holds the pen colour, width and opacity.",

  "docs.settings.cardSurfaceTitle": "Surface settings",
  "docs.settings.cardSurfaceBody":
    "From the surface’s gear: Trackpad (pointer and scroll speed, natural scrolling, the three- and four-finger map and the on-screen hints, which are off by default), Shapes (draw one, bind it, delete it), One-finger hold, Dials (Corners and Split corners, App profiles, Dial feel (slide sensitivity, shared or per dial kind, dial length and height, haptic ticks, snapping to round numbers, with a live preview), Hide dials and Floating dials) and Display (Overlays, and Background: a control colour, a colour, gradient or image behind the surface, and a grid, dots or checker over it).",

  "docs.settings.cardControlsTitle": "Keyboard, gamepad and macros",
  "docs.settings.cardControlsBody":
    "Each has its own gear and holds everything about its own control: the keyboard’s text size, the gamepad’s canvas and layout library, how many macros show on a page, whether a macro button shows its icon alone or its icon and label, and adding a macro from the laptop’s apps.",

  "docs.settings.cardSystemTitle": "System settings",
  "docs.settings.cardSystemBody":
    "From the Devices screen’s gear or the last row of Surface settings, and only what applies everywhere: the laptop, theme, upright or sideways, Stay connected, Language (15 languages on Android 13 and later), the guide and updates. The guide opens on the first run and again from here.",

  "docs.settings.themeP":
    "The theme is the system's own per-app night mode, set through `UiModeManager.setApplicationNightMode`, so Edgepad stores no preference of its own for it. Media-piece positions are stored as fractions of the surface's width and height, so a layout made in portrait keeps its shape in landscape.",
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
