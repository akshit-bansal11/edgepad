/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "Start here",
  "docs.using.title": "Using it",
  "docs.using.lede":
    "The whole phone screen is the control surface. A touch is classified where it starts: inside a corner’s zone it belongs to that dial for its whole life, on a media piece or a top-centre button it is a button press, anywhere else it is the trackpad.",

  "docs.using.surfaceHeading": "The control surface",
  "docs.using.colWhere": "Where",
  "docs.using.colTouch": "Touch",
  "docs.using.colLaptopDoes": "The laptop does",

  "docs.using.surfaceCornerWhere": "A corner ruler",
  "docs.using.surfaceCornerSlideTouch": "slide",
  "docs.using.surfaceCornerSlideLaptop": "Turns that dial. Clockwise raises.",
  "docs.using.surfaceCornerTapTouch": "tap",
  "docs.using.surfaceCornerTapLaptop":
    "The dial’s action: mute, play/pause, task view, reset zoom.",
  "docs.using.surfaceOneFingerWhere": "Anywhere else, one finger",
  "docs.using.surfaceOneFingerTouch": "move / tap / hold still, then move",
  "docs.using.surfaceOneFingerLaptop": "Pointer / left click / drag.",
  "docs.using.surfaceTwoWhere": "Two fingers",
  "docs.using.surfaceTwoDragTouch": "drag",
  "docs.using.surfaceTwoDragLaptop": "Scroll, both axes.",
  "docs.using.surfaceTwoPinchTouch": "pinch",
  "docs.using.surfaceTwoPinchLaptop": "Zoom (Ctrl+wheel).",
  "docs.using.surfaceTwoTapTouch": "tap",
  "docs.using.surfaceTwoTapLaptop": "Right click.",
  "docs.using.surfaceMultiWhere": "Three or four fingers",
  "docs.using.surfaceMultiTouch": "tap, swipe up, down, left, right",
  "docs.using.surfaceMultiLaptop": "Whatever Settings assigns. Ten slots in all.",
  "docs.using.surfaceShapeWhere": "Anywhere else, two fingers",
  "docs.using.surfaceShapeTouch": "hold still until it ticks, then draw",
  "docs.using.surfaceShapeLaptop":
    "The action or macro bound to the shape drawn. An unrecognised stroke does nothing.",
  "docs.using.surfaceTopWhere": "Top centre",
  "docs.using.surfaceTopTouch": "tap one of the four buttons",
  "docs.using.surfaceTopLaptop":
    "Controls (keyboard, gamepad, macros, annotate, capture), Type text, Settings and the lock, left to right. The lock stays on the phone.",
  "docs.using.surfaceBackWhere": "Back",
  "docs.using.surfaceBackLaptop": "Leaves the surface. The link stays up.",

  "docs.using.twoFingerNoteLabel": "One and two fingers are fixed",
  "docs.using.twoFingerNote":
    "One finger: move, tap to click, hold still then move to drag. Two fingers: drag to scroll, pinch to zoom, tap to right-click. As of 2.0.0 these are no longer assignable: they are what a hand already expects from a trackpad, and a phone that answers them differently reads as broken rather than as configured. Three and four fingers stay assignable.",

  "docs.using.gesturesHeading": "Default three- and four-finger gestures",
  "docs.using.gesturesIntro":
    "Swapped from Windows' own defaults on purpose. Every one of these is changed under **Settings > Gestures**.",
  "docs.using.colFingers": "Fingers",
  "docs.using.colGesture": "Gesture",
  "docs.using.fingersThree": "Three",
  "docs.using.fingersFour": "Four",
  "docs.using.gestureLeftRight": "left / right",
  "docs.using.gestureUp": "up",
  "docs.using.gestureDown": "down",
  "docs.using.gestureTap": "tap",
  "docs.using.gestureThreeLeftRight": "Previous / next virtual desktop",
  "docs.using.gestureThreeUp": "Task view",
  "docs.using.gestureThreeDown": "Show the desktop",
  "docs.using.gestureThreeTap": "Search",
  "docs.using.gestureFourLeftRight":
    "Walk the app switcher. Alt stays held while the fingers are down",
  "docs.using.gestureFourTap": "Notifications",

  "docs.using.dialsHeading": "The corner dials",
  "docs.using.dialsP1":
    "A dial is a ruler lying along the screen's edge, bending round the corner along the display's own rounding. The finger slides the ruler under a fixed indicator; clockwise raises the value everywhere, like turning a knob. Sliding past a small slop arms it; there is no hold. The ticks lengthen while armed, and one haptic tick fires per notch that passes. A tap without a slide runs the dial's action instead.",
  "docs.using.dialsP2":
    "Eleven kinds compete for four places: volume, brightness, media scrub, zoom, app switcher, refresh rate, scroll, horizontal scroll, desktops, browser tabs and the Devices dial. A corner may also hold nothing. With **Split corners** on, in **Settings > Corners**, each corner takes a dial on each of the two edges it joins, eight places in all. The dial a corner already held stays on its side edge, any place can take any dial, and turning it off brings the four single dials back as they were. A dial shows the laptop's real value from `STATE` frames, and dragging sends absolute `SET` frames.",

  "docs.using.focusHeading": "Focusing and locking the pad",
  "docs.using.focusP1":
    "The last of the four top buttons is the lock. One tap hides the dials and the media and leaves the trackpad. A second tap inside the double-tap window locks the trackpad instead and puts the dials and the media back, so the phone can sit in a pocket or under a palm and answer only its rulers. Any later tap returns the whole surface. A locked pad keeps the lock button drawn in the full ink, because a surface that silently swallows every touch reads as a crash rather than as a mode.",
  "docs.using.focusP2":
    "The mode lives in the view: it is neither stored nor offered as a setting, since a phone that came back up silently locked would read as broken.",

  "docs.using.shapesHeading": "Shapes",
  "docs.using.shapesP1":
    "Hold two fingers still on the trackpad until the line turns solid (you also feel a tick if haptic feedback is on), then lift one and draw with the other. In **Settings > Shapes**, draw one and give it something to run. On lift the stroke is matched against the shapes you drew, and the one it matches runs: a laptop action, a macro, or the pad’s own focus or lock. A stroke that matches nothing does nothing, which is the right answer: the alternative is the nearest binding firing on a scrawl.",
  "docs.using.shapesP2":
    "Shape mode will not arm while dragging, and stops the moment a second finger lands, so scroll, pinch and the three- and four-finger swipes are untouched. A phone with no shapes drawn behaves exactly as it did before there were any.",
  "docs.using.shapesP3":
    "A new shape that is too close to one you already have, or too small to tell apart, is refused: draw a more distinct or a larger one. Deleting a shape means drawing it no longer runs what it was bound to.",

  "docs.using.macrosHeading": "Macro buttons",
  "docs.using.macrosP1":
    "Up to 1000 macros, named from the laptop's tray or menu-bar menu, or on Linux from a text file. A phone on 5.5 or later loads them a page at a time. An older phone gets the first 15, which is what one frame can name: fifteen names at sixteen bytes with fourteen separators is 254 of the 255 bytes a `TEXT` frame carries. A macro saved in the Windows or Mac editor while the phone is connected appears at once. Until the laptop has sent its list the screen is empty: add macros from Edgepad's Macros… menu in the tray on the laptop (in the menu bar on a Mac), and they appear as soon as it sends the list.",
  "docs.using.macrosP2":
    "The screen shows up to 15 macros at a time, set with **Macros on screen** under **Settings > Macros** (15 by default). The laptop's other macros, up to 1000, continue on further pages that you reach by sliding a finger sideways; every page has the same grid, and dots under it show which page you are on. A search box finds a macro by name. Macros live in Controls. With a laptop older than 5.5, the phone shows the first 15.",
  "docs.using.macrosP3":
    "Press and hold a button to lift it, and the others slide out of its way as you drag it to a new place within its own page; let go and it settles. A tap still runs it, there is no separate edit mode, and TalkBack offers Move earlier and Move later on each. The order is kept on the phone, and a button still runs the same macro wherever it is placed. The buttons sit straight on the background with the press and focus feedback kept, and a last row with fewer buttons than the rest sits under the middle of them.",
  "docs.using.macrosP4":
    "The macro settings can list the laptop's apps to pick from, on Windows, Linux and the Mac, so a macro can be added from the phone. Picking an app makes a macro that opens it on the laptop. On Windows, an app that is not in the list needs adding to the Start menu on the laptop first; then refresh the list. An app that is already a macro shows as added, and a laptop that already holds its full set of macros asks you to delete one before adding another.",

  "docs.using.clipboardHeading": "Share clipboard",
  "docs.using.clipboardP1":
    "Text and images copied on the laptop arrive on the phone at once. Android lets Edgepad read the clipboard only while it is on screen, so to send a copy from the phone, go back to Edgepad after copying and it goes then; tapping Edgepad's notification does the same. Copying on the phone and pasting on the laptop without returning to Edgepad cannot work.",
  "docs.using.clipboardP2":
    "Since Android 10 only the app on screen can read the clipboard, so a copy made in another app reaches the laptop when you switch back to Edgepad. A **Share to Edgepad** option in the share sheet sends text or an image straight to the active laptop.",
  "docs.using.clipboardP3":
    "A large photo is sent smaller, and a password manager's copy is never sent. Only the laptop you are controlling shares, and the phone and the laptop each have a switch.",

  "docs.using.securityHeading": "Security levels and the PIN",
  "docs.using.securityP1":
    "Set from the laptop's tray or menu-bar menu under **Security…**, never from the phone. Level 1, the default, is the Trust NAME? question and nothing else. Level 2 also asks each phone for a six-digit PIN the first time it connects, and level 3 asks on every connection.",
  "docs.using.securityP2":
    "The phone asks on its own keypad, so no keyboard app sees the digits. It never stores the PIN, and the screen cannot be captured. A wrong answer shows the attempts left; after five wrong answers the laptop refuses that phone for 30 seconds, doubling with each further five, up to an hour. The counters are kept in memory, so quitting the laptop app resets them, and changing the PIN or the level makes every phone enter the PIN again.",
  "docs.using.securityP3":
    "A forgotten PIN can only be reset on the laptop, with Reset PIN and forget phones…, which removes the PIN, goes back to level 1 and forgets every trusted phone, so each one is asked Trust NAME? again. A six-digit PIN is only a million values, so what stops guessing is the lock-out. It does not protect against someone who can copy the laptop's settings file, and the laptop stores only a salted hash of the PIN.",

  "docs.using.controlsHeading": "Controls, annotate, sign and capture",
  "docs.using.controlsP1":
    "**Controls** on the surface opens a popup headed Controls, with the edit pencil beside it. Its top row is Controls, Type, Lock and Settings. The tiles fill the popup: Keyboard, Gamepad, Macros, Annotate, Capture, Clipboard, Presenter, Send, Mirror, Camera, Act as display and Stats, and Developer once Developer mode is on and a tool is connected. A laptop shows only what it can do, so a phone shows no Annotate tile when the laptop does not offer it, and no Capture tile when it cannot capture. Under the tiles, one row of chips holds Hide dials, Hide media, Black out when idle, Air mouse and Floating dials. A Power tile holds Lock, Sleep, Hibernate, Restart and Shut down. The Edit chip shows every tile; tap one to hide or show it, and hold and drag it to move it. Back from the keyboard, the gamepad and Capture returns to Controls.",
  "docs.using.controlsP2":
    "Annotate draws on the laptop's primary display, with the phone as an absolute pen: a touch lands at the same place on the laptop, and it works by touch only. It has a pen, a highlighter, a line, an arrow, a rectangle and an ellipse in eight colours or any colour you pick, at the width and opacity you set, plus Undo and Clear. The Sign switch turns the same pad into a signature: nothing shows on the laptop, only the pen is offered, and Save signature copies a transparent PNG to the clipboard and saves it as `signature-yyyyMMdd-HHmmss.png` in an `Edgepad` folder in Pictures, never over an earlier one. Clear removes every stroke from the laptop screen and cannot be undone. Switching to Sign discards the drawing so far and the laptop starts a fresh page; switching back discards a signature that was not saved. Annotate works on Windows, on the Mac and on Linux; on Linux it is best effort.",
  "docs.using.controlsP3":
    "Capture presses the laptop's own screenshot or recording shortcut. For a region, point at one corner, tap Region, then drag on the trackpad under the buttons to the opposite corner; there is no hold. Until that drag, taps send nothing on Windows and Mac, and on Windows Record starts the same way. With Save to: Phone, the laptop sends what it just captured to the phone, unverified on real laptops.",

  "docs.using.colLaptop": "Laptop",
  "docs.using.colRegion": "Region",
  "docs.using.colWholeScreen": "Whole screen",
  "docs.using.colRecording": "Recording",
  "docs.using.captureWindowsRegion": "Win+Shift+S",
  "docs.using.captureWindowsScreen": "PrtScn",
  "docs.using.captureWindowsRecord":
    "Win+Shift+R (needs a recent Snipping Tool; unverified)",
  "docs.using.captureMacRegion": "Cmd+Shift+4",
  "docs.using.captureMacScreen": "Cmd+Shift+3",
  "docs.using.captureMacRecord": "Cmd+Shift+5",
  "docs.using.captureLinuxRegion": "Print",
  "docs.using.captureLinuxScreen": "Print",
  "docs.using.captureLinuxRecord":
    "Ctrl+Shift+Alt+R on GNOME, Meta+Alt+R on KDE (unverified)",

  "docs.using.screensP1":
    "**Mirror** shows the laptop's screen on the phone. **Camera** shows the Windows laptop's camera, with Photo and Record; photos and recordings (no sound) are saved on the phone in Pictures/Edgepad and Movies/Edgepad. **Act as display** turns the phone into a second screen for a Windows laptop, over Wi-Fi or USB. Extend and Phone only are Windows only and need Edgepad's display driver, which is not on every laptop yet: it is not signed, so no release carries it. Duplicate works without it.",
  "docs.using.screensP2":
    "On a Windows laptop, **Show phone screen** and **Show phone camera** in the tray menu open the phone in a window. A bar above the phone's screen has Back, Home, Recent apps, Notifications, the phone's volume and brightness, Screenshot, full screen and, while the phone offers its sound, the speaker button; for the camera it has Photo, Record and full screen. Back through brightness need **Control from the laptop** on the phone, and brightness also needs Android's Modify system settings permission, which the phone asks for in a notification. F11 enters or leaves full screen, where the bar comes back when the mouse reaches the top edge. Without Control from the laptop, Escape also leaves full screen; with it, Escape is Back on the phone. Screenshots and photos are saved on the laptop in Pictures\\Edgepad, recordings (no sound) in Videos\\Edgepad.",

  "docs.using.sendFileHeading": "Send files",
  "docs.using.sendFileP1":
    "A file moves either way, with no size limit over Wi-Fi and USB and 2 GB over Bluetooth. A folder goes with its sub-folders. On the phone, choose **Controls > Send** or use Android's Share. On a laptop, use **Send** in the tray or menu-bar menu; Windows also has Explorer's Send to, the Mac has Open With and a drop on its icon, and Linux has `edgepad --send` and a Send to phone entry. Several files go one after another. A card shows the file name, progress and speed, then what became of it, with Try again for files that failed. Names are made safe, the SHA-256 is checked, an interrupted transfer resumes, and one file moves at a time per direction. Over Wi-Fi or USB the bytes use a second socket that can only attach to a phone that is already connected.",

  "docs.using.presenterHeading": "Presenter and laser pointer",
  "docs.using.presenterP1":
    "**Controls > Presenter** has Next and Previous slide, and the volume keys step slides while the screen is open. The laser pad is always shown. The laser pointer draws a bright red dot with a glow on the laptop (Windows, Mac, Linux); nothing is left behind, and the laptop clears the dot if the link drops. **Settings > Presenter** holds Laser size (five steps) and Show trail, a tail that tapers over 250 ms.",

  "docs.using.historyStatsHeading": "Clipboard history and Stats",
  "docs.using.historyStatsP1":
    "**Controls > Clipboard** lists the last copies from the laptop and from the phone, each with where it came from and how long ago. Tap one to send it again; an empty list says Nothing copied yet. On Windows, **Win+Alt+V** (or Clipboard history in the tray) opens a panel of recent copies, newest first: Click or Enter pastes into the app you were in, Ctrl+Enter sends it to the phone, Esc closes. It holds text only, 25 items, in memory, and only while Share clipboard is on.",
  "docs.using.historyStatsP2":
    "**Controls > Stats** is one page, with a device dropdown for your laptops and this phone. It shows device info, processor, graphics, memory, disks, the battery, and download and upload speeds. Test speed beside the speeds runs a speed test, capped at 25 MB down and 10 MB up, only when you tap it, and shows the result under them. Turn on System stats in the laptop's Integrations window. A reading a laptop cannot give shows a dash, and no page shows a Wi-Fi name.",

  "docs.using.overlaysHeading": "Overlays, air mouse and more",
  "docs.using.overlaysP1":
    "**Overlays** (clock, stats, network, now playing, the media buttons, and AI usage once connected) sit behind the trackpad and never take a touch: **Settings > Look and feel > Overlays**. In the Overlays layout, double-tap one for its size, its style (64 in all) and the parts it shows. **Air mouse** moves the pointer as you tilt the phone while a finger rests on the trackpad, in any grip, and stops when the finger lifts. **Floating dials** draws the dials over other apps and needs Android's draw-over-apps permission and Stay connected. **App profiles** switch dials and gestures with the app in front on the laptop; automatic profiles are on by default and work on Windows, Mac and Linux on X11. **Automatic** profiles follow the kind of app in front (media, timeline or browser), and your own profiles win. The laptop sends only the kind, never a window title. Controls has its own settings for icon size, labels and controls per page. The **Quick Settings tile** and the Stay connected notification's play/pause and volume buttons are on the phone. **Laptop notifications** are off until both sides turn them on, and come from Windows and Linux laptops.",

  "docs.using.aiHeading": "For developers: Developer screen",
  "docs.using.aiP1":
    "It is off until Developer mode is on and you connect an AI tool in Edgepad on the laptop, which has numbered steps for Claude Code, Codex, Gemini CLI and OpenCode. The Developer tile then appears in Controls. The screen lists usage limits (Claude Code and Codex), spend for today, 7 days and 30 days, and the context use of each open session. Approval requests can be answered from a sheet over any screen; with no answer in 30 seconds, or on any failure, the question stays in the terminal.",

  "docs.using.dataHeading": "What Edgepad uses",
  "docs.using.dataP1":
    "A page listing every permission the apps ask for and every network destination, with what each is for. The phone links it on first open and from **Settings > About and updates**; the same content is in `docs/DATA-AND-PERMISSIONS.md`. New in 5.5.0: phone notifications reach the laptop only when both sides have their switch on, are shown live and are never stored or logged, and use Android's Notification access. The laptop's hardware address goes to the phone only over Wi-Fi or USB, only while the laptop's wake option is on, and is deleted when you Forget the laptop. Auto-lock sends one on or off value. Voice typing uses your phone's own recogniser, which may send audio to its provider; Edgepad has no microphone permission. Bluetooth keyboard mode asks for Nearby devices (discoverable), and what you type goes only to the device you paired. The store build has no updater and neither install permission. New in 6.0.0: clicks and typing in the window that shows the phone’s screen on a Windows laptop reach the phone only while Control from the laptop is on, and are never logged. **Control from the laptop** also needs Android’s Accessibility switch, and is off until you turn it on. It taps, scrolls and types only while the laptop shows the phone’s screen. Android 10 to 12 let it read window content, of which it reads only the text field you are typing in, and typing in password fields does not work there; from Android 13 it reads no window content.",
};

export default using;
