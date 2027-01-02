# User guide

Everything about using Edgepad that the [README](../README.md) leaves out: install steps for each platform, connecting, the control surface, security levels, annotate, sign and capture, the Mac, troubleshooting and settings. The full documentation is also at [getedgepad.com/docs](https://getedgepad.com/docs).

## Install

Both apps come from the [latest release](https://github.com/akshit-bansal11/edgepad/releases/latest), under **Assets**. Each file is named for its release, so `Edgepad-6.0.0.exe` and `Edgepad-6.0.0.apk` are the two halves of 6.0.0; on a Mac the laptop half is `Edgepad-<version>-mac.zip`, from 3.4.0, and on Linux `Edgepad-<version>-linux-x64.tar.gz` (or `-linux-arm64.tar.gz` on an ARM laptop, from 5.0.0), from 4.0.0. Always install both from the same release: the two refuse each other at the handshake when their protocol versions differ, and say so. 3.0.0 moved the protocol from version 3 to version 4, so a 2.x app on either side will not talk to a 3.x one — update both halves together or neither connects. 4.0.0 moved it to version 5, and 5.0.0 moved it to version 6 and 6.0.0 moves it to version 7, so a 5.x app will not talk to a 6.x one. Releases after 3.1.1 also carry `SHA256SUMS.txt` (signed from 5.0.0, see [UPDATES.md](UPDATES.md)), and `gh attestation verify Edgepad-<version>.apk --repo akshit-bansal11/edgepad` checks that a file was built by this repository's release workflow.

### Laptop (Windows 10 version 2004 or later, 64-bit)

On Windows 10 the webcam is a DirectShow camera (see below), and Edgepad's menu, clipboard panel and notification cards have square corners.

1. Download `Edgepad-<version>-setup.exe`. It installs Edgepad for your account into `%LOCALAPPDATA%\Programs\Edgepad`, with no administrator rights; remove it in **Settings > Apps > Installed apps**, which keeps your settings. Or download `Edgepad-<version>.exe`, the same app as one portable file that needs no installing. Both are in releases from 6.0.0.
2. Run it. It is not code-signed, so SmartScreen asks first: choose **More info**, then **Run anyway**.
3. It lives in the system tray, and a left or a right click on its icon opens the same menu. The menu shows whether a phone is connected (**Waiting for your phone**, or **Connected to NAME · Bluetooth**), then **Update available: VERSION** when a newer release exists, a row for whatever needs doing (**Open Bluetooth settings** while no phone is trusted, a Wi-Fi or USB problem, **Allow through Windows Firewall…** while Wi-Fi and USB connections are on). Below them: **Show phone screen** and **Show phone camera**, **Send** (Files… or Folder…), **Transfers** while one runs, **Clipboard history**, **Macros…**, then the submenus **Cameras** (the phone as this laptop's camera, this laptop's camera on phones, webcam setup), **Clipboard** (Share clipboard and the history shortcut), **Notifications** (phone notifications, file transfer notifications, laptop notifications to the phone), then **Pair a phone**, **Connections** (Wi-Fi and USB connections, wake from sleep, Security…, Pair with a QR code, Second phone joins as player 2), **Integrations** (Stats…, Developer mode, For developers…) and **Settings** (Start with Windows, Drop circle, Send to phone in right-click menu, the update checks, Open log, Documentation, Discord, Email support and, when it can be used, Restart as administrator), and **Quit Edgepad**. Forgetting a trusted phone is in **Security…**, per phone, with **Forget all…**. It follows Windows' light or dark app mode.

Running a newer release's exe asks the running copy to quit and takes its place. Running the same version again shows "Edgepad is already running. Find it in the taskbar corner." and exits. **Share clipboard** starts off; the first run asks about it together with **Let phones find this laptop?**, and offers **Start with Windows**, unticked (existing installs keep their value). From 3.3.0 the tray app asks GitHub once a day whether a newer release exists (**Check for updates daily** switches it off), and shows an **Update available** row at the top of its menu when one does.

**Optional, for the gamepad: ViGEmBus.** The gamepad works without it — every control can be bound to a keyboard key, and keys are what the pad sends on a laptop with no controller driver, which is the state most laptops are in. Install [ViGEmBus](https://github.com/nefarius/ViGEmBus/releases/latest) and Edgepad plugs a virtual Xbox controller into Windows instead, so the sticks and triggers carry their full analog range and a game that only ever accepted a controller can be played from the phone. It is a third-party kernel driver, signed as Windows requires of one, and you install it yourself; Edgepad neither bundles nor installs it. Its author retired it in November 2023 and archived the project, so it gets no further fixes; keyboard mode needs no driver at all. You never have to guess which of the two you are in: the laptop answers every request for the controller, and the gamepad screen says **keyboard mode** and which of the three reasons it was, rather than being quietly dead. If you install ViGEmBus while a phone is connected, the gamepad screen finds it the next time that screen opens; no reconnect is needed.

### Laptop (Mac, macOS 13 or later)

One download covers Apple Silicon and Intel. The Mac app was compiled and unit-tested in CI before its first run on a real Mac, so expect rough edges and report them.

1. Download `Edgepad-<version>-mac.zip` and unzip it. It holds `Edgepad.app`; move that to Applications.
2. Open it. It is ad hoc signed and not notarised, because the project has no Apple Developer ID, so macOS refuses an app it does not recognise. Open **System Settings > Privacy & Security** and choose **Open Anyway** for Edgepad.
3. It lives in the menu bar, at the right; hold Command and drag to reorder its icon. The first launch shows a welcome alert that says what macOS is about to ask for, then it asks for **Bluetooth**, to listen for the paired phone, and for input control (**System Settings > Privacy & Security > Device Control and Data Access**, named Accessibility before macOS 27). Without it macOS silently discards every pointer move and key press the app sends, and the menu shows **Allow Edgepad to control this Mac…** until it is granted. On macOS 27 the system never lists the app on its own: in that pane click **+**, add Edgepad, and switch it on (including its Events switch where one is shown). If input still does nothing after you grant the permission, quit Edgepad from the menu bar and open it again.
4. The menu shows whether a phone is connected, then **Update available: VERSION** when a newer release exists, the **Allow Edgepad to control this Mac…** row while input is not granted, then **Send a file…**, **Transfers** while one runs, **Macros…**, then the submenus **Clipboard** (Share clipboard), **Connections** (Wi-Fi connections, as there is no USB on a Mac, Security…, Pair with a QR code, wake from sleep), **Integrations** (Stats…, Developer mode, For developers…) and **Settings** (Start at login, Check for updates daily, Show phone notifications, Show file transfer notifications, Drop circle, Documentation, Email support, Open log, About Edgepad), and **Quit Edgepad**. Forgetting a trusted phone is in **Security…**, per phone, with **Forget all**. **Share clipboard** starts off and the first run asks about it and offers **Start at login**, unticked. Opening the same version a second time shows "Edgepad is already running." and exits; a different version takes over. The app asks GitHub once at start and once a day whether a newer release exists, and downloads nothing.

Because the signature is ad hoc, macOS treats every new version as a different app, so the Device Control permission has to be granted again after each update: remove the old Edgepad entry in the list, then add the new one.

### Laptop (Linux, 64-bit)

**Still in testing; use it at your own risk.** [docs/LINUX.md](LINUX.md) lists everything that has not been seen working.

1. Download `Edgepad-<version>-linux-x64.tar.gz`, or `Edgepad-<version>-linux-arm64.tar.gz` on an ARM laptop, and check it against `SHA256SUMS.txt`. The arm64 build has never run on a device.
2. Extract it and run the installer as root:

   ```sh
   tar xzf Edgepad-<version>-linux-x64.tar.gz   # or -linux-arm64.tar.gz
   cd edgepad-<version>
   sudo ./install.sh            # or: sudo ./install.sh /opt/edgepad  to install under another prefix
   ```

3. **Log out and back in once**, so your session gets access to `/dev/uinput`. Then start Edgepad from the launcher, or run `edgepad`. Turn on **Start at login** in its menu to have it ready after every boot.

The tray menu has the status, **Update available: VERSION**, **Send a file**, **Macros…**, then the submenus **Clipboard** (Share clipboard), **Connections** (Wi-Fi and USB connections, Security…, Pair with a QR code, wake from sleep), **Integrations** (Stats…, Developer mode, For developers…) and **Settings** (the two notification switches, Start at login, Drop circle, Check for updates daily, Documentation, Email support, Open log), and **Quit Edgepad**. Starting the same version twice shows a notification and exits; a different version takes over.

`install.sh` only copies files and loads a module; it downloads nothing, and it ends by printing the next step. It puts `edgepad` in `<prefix>/bin` (the prefix defaults to `/usr/local`), the launcher entry in `<prefix>/share/applications`, the icon in `<prefix>/share/icons/hicolor/scalable/apps`, a udev rule in `/etc/udev/rules.d/60-edgepad-uinput.rules` and `uinput` in `/etc/modules-load.d/edgepad.conf`, then runs `modprobe uinput` and reloads udev. Uninstall with `sudo ./install.sh --uninstall` (same prefix, if you gave one); your settings in `~/.config/edgepad` stay.

The app is a self-contained single file, so .NET need not be installed. It does need:

- **BlueZ** (`bluetoothd`) for the Bluetooth link.
- **PipeWire's `wpctl`, or `pactl`**, for the volume dial.
- **systemd-logind** (`loginctl`) for Lock and for brightness, and **`xdg-open`** (`xdg-utils`) for macros that open a file, folder or web address and for the tray's Open log and Documentation.
- Optional: **`wl-copy`** (`wl-clipboard`) on Wayland or **`xclip`** on X11, for typing text that is not plain ASCII.
- **GNOME needs the AppIndicator extension** to show the tray icon. Without a tray host Edgepad opens a window with the same switches, **Macros…**, **Security…** and **Quit Edgepad**; closing it minimises it, and the app keeps serving phones.

On Wayland, the layer annotate draws on runs under XWayland and the compositor may ignore its always-on-top request, so annotate is best effort: Edgepad offers it to the phone only when it can work, and the phone hides the Annotate tile otherwise. The shortcuts behind task view, show desktop, search, notifications and switching desktops differ per desktop; the GNOME and KDE tables were written from memory and are unverified, and on any other desktop those actions do nothing. Macros are edited under **Macros…** in the tray menu.

### Phone (Android 9 or later)

On Android 9 a few things differ:

- The phone's sound does not reach the laptop: Android can capture what it plays only from 10. Everything else about showing the phone works.
- The first save asks for storage access (files from the laptop, captures, camera photos and recordings). If you refuse, nothing is saved; tap the save again, or allow it in Android's app settings. A file the laptop sends while another question is up, or while the laptop controls the phone, puts no question up: the laptop is told it was not saved, a notification asks for the access, and sending the file again carries on from what arrived.
- Android 9 has no thermal status, so Stats works it out from the battery's temperature.
- The Quick Settings tile has no second line, as on 10 and 11.
- Android's screen capture question offers **Don't show again**. Edgepad still asks you itself before every share a laptop requests.

The store build, `Edgepad-<version>-store.apk` (the one F-Droid and IzzyOnDroid serve), is the same app without the updater and without the install permissions; the store updates it.

1. Download `Edgepad-<version>.apk` on the phone and open it. Allow installing from this source if asked.
2. On first run, allow the **Nearby devices** permission (Android 12 and later; on Android 9 to 11 Bluetooth is granted with the app). Edgepad uses it to see the laptops already paired over Bluetooth and, if you turn Wi-Fi and USB on, to find laptops on your network.
3. Every later release installs over the previous one; settings are kept. From 3.3.0 the app fetches them itself: **Settings › About Edgepad** says when a newer release exists, and a tap downloads and installs it. Update the laptop app to the same release.

## Use

1. Pair the phone with the laptop once, in Windows **Settings > Bluetooth & devices**, macOS **System Settings > Bluetooth** or your Linux desktop's Bluetooth settings, and confirm the code on both sides.
2. Keep Edgepad running in the laptop's tray, or on a Mac in the menu bar. On Linux the tray needs a desktop that shows StatusNotifier icons; GNOME needs the AppIndicator extension.
3. Open Edgepad on the phone and tap the laptop. The first time, the laptop asks **Trust this phone?**; choose **Trust** there (no answer within a minute counts as no). Every paired phone is asked about once, and each one you trust is remembered; the laptop's **Security…** window lists them, each with **Forget**, and has **Forget all…**. On the phone, a laptop's **Forget** removes it from the list and deletes its pairing code; Android's own Bluetooth pairing stays, so remove that in Bluetooth settings. One phone drives the laptop at a time: a trusted phone that connects takes over from the connected one, and the phone it replaced is refused for 30 seconds, so the two do not take the laptop back and forth. After that it can reconnect with Retry.
4. The phone remembers the laptop and reconnects when the app opens. **Disconnect** on Devices stops that until you tap the laptop again. If the link drops, the phone retries up to ten times, two seconds apart, and says so; **Stop trying** ends it early. With Stay connected on it keeps retrying while Edgepad is minimized, with a "Reconnecting to NAME…" notification. The phone stays connected to every laptop you connect, and you choose which one you control from Settings › Devices or the Switch laptop dial.
5. **Share clipboard** starts off and **Stay connected** starts on. The phone shows both on one screen after the first successful connection, and each laptop asks about the clipboard on its first run; an install that already chose keeps its choice. With Stay connected on, a notification keeps the link while Edgepad is minimized, with Send copied and Disconnect buttons. With it off, file transfers may fail when you leave the app.

### Wi-Fi and USB connections

Bluetooth stays the default. On Windows and Linux the tray **Wi-Fi and USB connections** switch, and on the Mac the menu-bar **Wi-Fi connections** switch (off until you turn it on; the first run asks "Let phones find this laptop?") makes the laptop listen on port 47321, or a free port the menu shows, and announce itself on the local network. A phone pairs once: it shows a pairing code and you type it into the window the laptop opens, one box per digit (paste fills them all); after that it reconnects without asking. Or choose **Pair a phone** on the laptop, which shows a QR code for two minutes, and on the phone tap **Devices › Scan QR**: the phone pairs without a code. Each QR code works once. On Windows, **Allow through Windows Firewall…** adds the inbound rule; on Linux a firewall may need `ufw allow 47321/tcp` and `ufw allow 5353/udp`. USB tethering is not supported on a Mac. The phone's half of this has been tried with one Android 13 phone and one Windows 11 laptop, not with a Mac or Linux laptop.

### The control surface

| Where | Touch | Laptop does |
| --- | --- | --- |
| A corner ruler | slide | turns that dial: clockwise raises |
| A corner ruler | tap | the dial's action: mute, play/pause, task view, reset zoom |
| A corner ruler | hold still | nothing on the laptop: opens the dial's popup on the phone |
| Anywhere else, one finger | move / tap / double-tap and move | pointer / left click / drag |
| Anywhere else, two fingers | hold still until the line turns solid, then draw | what that shape is bound to: an action, a macro, or the pad's own focus or lock |
| Two fingers | drag | scroll both axes |
| Two fingers | pinch / tap | zoom / right click, or what Settings assigns |
| Three or four fingers | tap, swipe up, down, left, right | what Settings assigns |
| Top centre | tap one of the four buttons | Left to right: Controls (keyboard, gamepad, macros, annotate, capture), Type text, Settings, the lock |
| Back | | leaves the surface; the link stays up |

Out of the box, three fingers left and right switch desktops, three up opens task view, three down shows the desktop, four fingers left and right walk the app switcher (Alt stays held while the fingers are down), and tapping searches or opens notifications. Every one of those is changed under **Settings › Trackpad**.

**Dragging and holding.** To drag, tap, then press again and move. Holding a finger still never presses the button. **Settings › Trackpad › One-finger hold** is **Nothing** unless you switch it to **Draw a shape**. A shape hold, with one finger or two, takes a full second.

**Changing a dial.** Hold a finger still on a dial to open its popup: **Controls** picks what the dial is, **Height** sets the height of this dial alone, and **Remove** takes it off, with **Undo**. Add a removed dial again under **Settings › Dials › Corners**. Moving **Dial height** on the Dial feel page sets every dial and drops the single heights. Not on a locked trackpad or with Air mouse. While an app profile sets the dial, change it under **App profiles**. With TalkBack, use the action **Change this dial**.

**Dial style.** At the top of **Settings › Dials › Corners**: **Corners**, **Vertical** (the four dials on the left and right edges), **Horizontal** (on the top and bottom edges) or **All 8** (two to a corner, which turns app profiles off). Going back to a style gives back what was there.

**Navigation buttons.** **Settings › Trackpad › Display › Show navigation buttons**, off by default, keeps the phone's Back, Home and Recents bar on the trackpad.

**Back and Forward.** A gesture can be set to Back or Forward, which the laptop treats as the mouse's side buttons. It works on Windows, Mac and Linux laptops running 5.3.0 or later; an older laptop does nothing with it.

**Skip by seconds.** In **Media layout**, the switch **Skip buttons jump by seconds** makes the skip back and skip forward buttons jump 10 and 30 seconds by default (5 to 120 when you change it) in what the laptop is playing: on Windows and Linux, and in Music or Spotify on a Mac. It needs a laptop on 5.3.0 or later.

The lock in the middle of that row is the one button that changes the surface instead of opening a screen. One tap hides the dials and the media and leaves the trackpad; a second tap straight after locks the trackpad instead and puts the dials and the media back, so the phone can sit in a pocket or under a palm and answer only its rulers. Any later tap returns the whole surface. The mode is not stored: a phone that came back up silently locked would read as broken.

### Security levels and the PIN

Set in the laptop's tray or menu-bar menu under **Security…**, never from the phone. The level shows by name there: Trust only, PIN once per phone, PIN on every connection.

1. **Level 1, the default.** You say yes to a phone once, as above.
2. **Level 2.** Each phone also enters a six-digit PIN the first time it connects.
3. **Level 3.** The phone enters the PIN on every connection.

The phone asks on its own keypad, so no keyboard app sees the digits; it never stores the PIN, and the screen cannot be captured. A wrong answer shows the attempts left; after five wrong answers the laptop refuses that phone for 30 seconds, doubling with each further five, up to an hour. The counters are kept in memory, so quitting the laptop app resets them. Changing the PIN or the level makes every phone enter the PIN again.

**A forgotten PIN can only be reset on the laptop**, with **Reset PIN and forget phones…**. That removes the PIN, goes back to level 1 and forgets every trusted phone, so each one is asked **Trust this phone?** again. A six-digit PIN is only a million values, so what stops guessing is the lock-out; it does not protect against someone who can copy the laptop's settings file. The laptop stores only a salted hash of it.

### Controls, annotate, sign and capture

**Controls** on the surface opens a popup with the heading **Controls** and, beside it, the edit pencil. Its top row is Controls, Type, Lock, Settings. The tiles are Keyboard, Gamepad, Macros, Annotate, Capture, Clipboard, Presenter, Send, Power, Mirror, Camera, Stats and, with Developer mode on (the Developer mode row in Settings) and a tool connected on the laptop, Developer, which opens the AI page. Under them are chips: Edit, Hide dials, Hide media, Black out when idle, Air mouse and Floating dials. A laptop shows only what it can do, so a phone shows no Annotate tile when the laptop does not offer it, and no Power option the laptop cannot run. Each one is described below.

**Mirror** shows the laptop's screen on the phone. Pinch to zoom in, up to 5 times; while zoomed in, two fingers move the picture, and otherwise they scroll. Back, the phone button and the speaker stay on the screen. In the Windows tray, **Cameras**, **Let phones see this screen** is on by default; off ends a view and refuses Mirror and the screen picture behind Annotate for every phone; a capture a phone asks for stays on the laptop, and copied pictures no longer go to the phone by themselves. **Camera** shows the Windows laptop's camera, with Photo and Record; photos and recordings (no sound) are saved on the phone in `Pictures/Edgepad` and `Movies/Edgepad`.

The popup is larger than before. Its **gear** opens **Settings**, where the **Controls** page has four settings: **Icon size** (Small, Medium or Large), **Show labels** (on or off), **Controls per page** (2 to 12, 9 by default) and **Rows** (Auto, or 1 to 6). More tiles than fit on one page are split across pages, with dots under the grid.

#### Typing

**The keyboard opens by itself** when you click a text box on the laptop from the trackpad: the keyboard you used last, the Keyboard screen or the phone's own (Type). Close it and it stays closed until the next click on a text box. One that opened by itself also closes when your next click, on its trackpad, is not in a text box. **Keyboard settings › Open the keyboard on text boxes** turns this off; it is on by default. The laptop must be on 6.0.0; on Linux the desktop needs an accessibility bus, and an app that has not turned its accessibility on (some Qt and Chromium apps) is not noticed.

**Keyboard and trackpad**, under **Keyboard settings › Shows** or the trackpad button on the keyboard's bar, puts a trackpad on the right of the keys (below them on a tablet held upright). On a screen too narrow for the chosen keyboard size it keeps the keyboard alone and says so.

#### Annotate and sign

**Annotate** draws on the laptop's primary display, with the phone as an absolute pen. **Sign** is the same pad without the overlay; **Save signature** copies a transparent PNG to the clipboard and saves it as `signature-yyyyMMdd-HHmmss.png` in an `Edgepad` folder, never overwriting an earlier one:

| | Saved in | Notes |
| --- | --- | --- |
| Windows | `Pictures\Edgepad` | |
| Mac | `~/Pictures/Edgepad` | The clipboard gets the PNG and a TIFF. |
| Linux | `Pictures/Edgepad` (your `XDG_PICTURES_DIR`) | Annotate is best effort and in testing; see [docs/LINUX.md](LINUX.md). |

The Annotate toolbar also has the **eraser**, which removes every stroke your finger passes over (Undo brings them back), and the **laser pen**, a glowing red line that fades about a second after you lift your finger. The laptop's screen can show behind your drawing as a still picture, your ink included; on a Mac this needs the Screen Recording permission. Annotate's settings are under **More**.

#### Capture

Capture presses the laptop's own screenshot shortcut; the phone has a trackpad under the buttons to drag out the region. **Save to: Laptop | Phone** chooses where the file ends up: with Phone, the laptop sends what its own tool just saved and deletes its copy only once the phone has saved it (Pictures/Edgepad or Movies/Edgepad) with a matching SHA-256. Images over 50 MB and videos over 200 MB stay on the laptop. On Windows 10 a region shot only reaches the clipboard, so it is sent only with Share clipboard on. Unverified on real laptops.

| | Region | Whole screen | Recording |
| --- | --- | --- | --- |
| Windows | Win+Shift+S | PrtScn; Windows 10: Win+PrtScn | Windows 11: Win+Shift+R; Windows 10: Win+Alt+R, the Game Bar records the window in front (unverified) |
| Mac | Cmd+Shift+4 | Cmd+Shift+3 | Cmd+Shift+5 |
| Linux | Print | Print | Ctrl+Shift+Alt+R on GNOME, Meta+Alt+R on KDE (unverified) |

#### Send files

On the phone, **Controls › Send** asks for Files or Folder; Files picks one or several, and the Android share sheet takes several. On the laptop, use **Send** in the Windows tray menu, or the menu-bar or tray **Send a file** row on Mac and Linux, **Send to phone with Edgepad** in Windows' right-click menu (several files or folders), a file dropped on the Mac app, or on Linux `edgepad --send FILE` and the Send to phone desktop entry. Files go one after another. Over Wi-Fi and USB there is no size limit; over Bluetooth a file can be up to 2 GB. A big file takes a while to check at the end, and the transfer waits for it. The name is made safe, the SHA-256 is checked, an interrupted transfer resumes where it stopped, and one file moves at a time per direction.

A **folder** goes with its sub-folders, from **Controls › Send** on the phone and from the laptop's Send or Send a file row; on Windows, the right-click item works on a folder too. The folder arrives under its own name. Folders need Edgepad 5.5 on both sides.

On Windows 11 the right-click item is under **Show more options** (or Shift+right-click): a program that is not a signed package can only add to the classic menu. **Settings › Send to phone in right-click menu** in the tray menu takes it away; switch it off before you delete Edgepad.

A folder, or several files sent together, shows as one transfer: the folder's name or the number of files, the file moving now with its place in the batch, and one bar over all the bytes. Loose files arriving on the other device still show one by one, because no total is sent for them.

When a transfer finishes, **Open folder** on the card or notification shows what arrived; the laptop that sent it has no such action. Linux opens the folder without picking the file out. A phone that sent files has no such action.

#### The drop circle

On Windows, Mac and Linux (X11 sessions), **Drop circle** in the tray or menu-bar menu shows a circle at the left edge of the screen while you drag a file. Drop the file on it and it goes to the phone. It has its own switch in that menu. On Linux it is not there under Wayland, which does not let an app see another app's drag. It does not appear while Edgepad runs as administrator, since Windows does not let a file be dropped on it then. On Windows it appears when an app shows the picture a drag carries, goes shortly after the button is let go, and goes at once on Escape. A drag of text or a link from some apps shows it too, since nothing can be read before it reaches the circle; the circle still accepts files only. Over Wi-Fi or USB the bytes use a second socket that can only attach to a phone that is already connected. It needs a connected laptop.

The phone shows a card with the file name, "2 of 5", a progress bar, how much has gone and how fast, and buttons to pause and stop. At the end it says "Sent N files", or which files failed and why, with **Try again**, which re-sends only the failed ones. A card with failures stays until you close it. After a lost connection **Try again** appears once the same laptop is back over the same kind of link (Wi-Fi or USB, or Bluetooth); a folder's remaining files then arrive in a new folder. Windows shows the same as a toast near the tray; the Mac and Linux transfer cards have pause, stop and close. A file that fails does not stop the rest; stopping the transfer or a lost link does.

#### Macros

**Controls › Macros** runs up to 1000 macros made in the laptop's macro editor. The phone loads them a page at a time, up to 15 to a page, with scenes first, then folders, then the other macros in one grid; page dots show only when there are two pages or more. The magnifier beside the gear opens a search that finds a macro by name in every folder (its X clears the text, then closes it); the macro editor has one too (on the Mac it selects the first match). Each side must be on 5.5; with an older laptop the phone shows the first 15. Closing a macro's windows works only for the first 255 macros. A macro opens an app, file, folder or web address (shown with the site's own icon), presses a shortcut you record, types a text you write, or runs a command such as `pwsh` as the Windows Run box would (a shell on Mac and Linux); the keys, text and command stay on the laptop. In the editor's **Folders**, group macros into up to 12 folders, which the phone shows as tiles in the grid; tap one to open it, and Back returns. A folder can be a **scene**: on the phone, tap its tile to open or bring forward every app in it, 1.5 seconds apart, and with **Close the other scenes' apps** on it closes those first. Hold a scene's tile to launch it, see its macros, or choose an icon for it in place of the play button, so scenes can be told apart; the choice is kept on that phone for that laptop.

When more than one player is open on the laptop, swipe the media card on the surface to move between them; each player is a card of its own, and the arrows at its sides show which way there is another. When another player starts playing, its card slides in. On Android 12 and later a home-screen widget shows what plays and the media keys.

On a Mac, an Instagram reel or a Facebook reel or Watch page gets a card with play and pause only while that browser is in front and neither Music nor Spotify is open; not in Firefox, and the Mac cannot tell whether the video is playing.

#### Send to laptop

To send text without opening Edgepad, select it in any app and choose **Send to laptop** in the menu over the selection (on some phones it is behind the three dots). Edgepad shows the text and the laptop's name, and sends after you tap **Send**. It needs a connected laptop, and **Share clipboard** on, on both sides. Apps with a text menu of their own may not offer it.

#### Send copied

Copy text or a picture, pull down the notification shade and tap **Send copied** on Edgepad's notification. It is there while a laptop is connected and **Stay connected** is on. It sends what is on the clipboard at once to the laptop you control, also when **Share clipboard** is off on the phone; the laptop's own switch must be on. A copy marked private, such as a password from a password manager, is never sent. On a locked phone Android asks you to unlock first. **Send copied** is also a Quick Settings tile of its own.

#### Clipboard history

**Controls › Clipboard** lists the last copies from the laptop and from this phone, each with where it came from and how long ago; tap one to send it again. An empty list says **Nothing copied yet**. It records copies only while **Share clipboard** is on, and keeps text only, in memory only. On Windows, **Win+Alt+V** opens the same history as a panel: click or Enter pastes into the app you were in, Ctrl+Enter sends the item to the phone, and Esc closes it. The panel is also in the tray menu as **Clipboard history**. If another app owns Win+Alt+V, the tray row still opens the panel, and you can record another shortcut for it.

#### Presenter and laser pointer

**Controls › Presenter** always shows the laser pad, with Next slide and Previous slide as tall columns at the sides in landscape and a row below in portrait. The volume keys change slides only while this screen is open. The **Laser pointer** draws a bright red dot with a glow on the laptop (Windows, Mac and Linux) and leaves nothing behind; if the link drops, the laptop clears the dot. **Laser size** in Presenter settings has five steps, and a short red tail follows when **Show trail** is on.

#### Air mouse and Floating dials

**Controls › Air mouse**: tilt the phone to move the pointer while a finger rests on the trackpad. It works in any grip (flat, held like a remote, or upright) and stops the moment the finger lifts. The gyroscope is read only then. While it is on, a held finger does not drag; taps still click. With Air mouse on, the trackpad screen shows only the pad, a small "Air mouse · Off" pill at the top (tap it to turn Air mouse off and bring the dials, top row and media back) and two drag buttons, **Left** and **Right**: along the bottom edge upright, or down the right edge sideways. To drag a window, file or icon, hold one button and tilt, using the same thumb; lift it to drop. Resting a finger anywhere else on the pad only aims.

**Controls › Floating dials** shows the dials over other apps. It asks for Android's "draw over other apps" permission and needs a connected laptop and **Stay connected**.

#### Power

**Controls › Power** acts on the laptop: **Lock**, **Sleep**, **Hibernate**, **Restart** and **Shut down**. Restart and Shut down start a 60 second countdown; **Cancel** stops it on the phone or on the laptop. Each laptop shows only what it can do:

- **Windows:** Hibernate only when hibernation is on.
- **Mac:** no Hibernate.
- **Linux:** only what logind allows without a password.

#### Stats

**Controls › Stats** is one page with a device dropdown listing your laptops and this phone. It shows device info, processor, graphics card, memory, download and upload speed, every disk, and the battery. **Test speed**, beside the download and upload speeds, runs a speed test against Cloudflare, only when you tap it, and writes the result under them. Turn on **Show system stats on the phone** on the laptop, under **Integrations > Stats…**. While it is off there, the phone cannot switch its Stats or Network overlay on (one that is already on can still be switched off), and the overlay and home-screen widget say that stats are off on your laptop. The AI usage overlay, clipboard sharing and both kinds of notification switch work the same way: while the laptop has its own switch off, the phone says where to turn it on. Readings run only while the page or an overlay is on show, and a reading a laptop cannot give shows a dash. No page shows a Wi-Fi name.

#### Trackpad widgets

**Settings › Overlays** puts a clock, system and network (and AI usage, once connected) behind the trackpad. They never take a touch.

#### App profiles

**Settings › App profiles › Switch dials and gestures by app**. On by default; a turned-off setting stays off. The laptop tells the phone which app is in front, only while this is on.

**Automatic** switches the dials to the kind of app in front: media, timeline or browser. The laptop sends only that kind, never a window title. Your own app profiles win over Automatic. On the Mac, media is detected only for Music and Spotify. Linux only under X11; not on a Wayland session.

**Add the app in front** in the profiles list works even when no profile exists yet.

#### Laptop notifications

**Settings › Sharing** on the phone, plus **Notifications › Send laptop notifications to phone** in the Windows tray menu or **Settings › Show notifications on the phone** in the Linux tray. Off until both sides turn it on, sent only while connected, and never logged. Windows and Linux only: macOS has no public way to do it.

#### Phone notifications on the laptop

**Settings › Sharing › Send phone notifications to laptop** on the phone, and **Show phone notifications** in the laptop's tray or menu-bar menu (on Windows, in its own Notifications submenu). Both are off until you turn them on, and the phone asks Android for Notification access. Each notification shows on the laptop as its app, title and short text, and is not stored or logged. Where the phone offers a reply, the laptop shows a reply box. Windows, Mac and Linux show them; on Linux the reply needs a desktop that supports notification actions, and without one the notification shows with no reply. On a Mac the banners stay in Notification Center after the phone disconnects. The Mac cannot send its own notifications to the phone.

**Show file transfer notifications**, beside it in the laptop's menu, is on by default. Turn it off to hide the card for a transfer in progress or finished; a transfer that fails still shows why, with **Try again** on Windows. The **Transfers** row still opens the card of a running transfer.

#### Lock the laptop when the phone drops

**Settings › Connection › Lock laptop when the phone drops**, off until you turn it on. When the link is lost without the phone saying goodbye (the phone went out of range, switched off or died), the laptop shows a 30 second countdown and then locks. A phone that only goes quiet, as one lying idle with its screen off can, is given longer: the countdown starts about a minute and a half after it was last heard, so the laptop locks 2 minutes after, and a phone heard again in that time cancels it. If the laptop sleeps during that extra wait or the countdown, the wait starts again after it wakes. A connection lost within a minute of the laptop sleeping or waking also gets that 60 second wait before the countdown, and so does one whose laptop network drops then. Locking or unlocking the laptop stops the wait and the countdown; on Linux this needs a desktop that tells the system when the screen is locked, as GNOME and KDE do. Tapping Disconnect or closing Edgepad on the phone never locks it. With **Stay connected** off, the phone lets go of the link 30 seconds after Edgepad leaves the screen, and that counts as losing it, so the laptop still locks when you walk away with the phone in your pocket; moving the laptop's mouse stops the countdown. It works over Bluetooth, Wi-Fi and USB. **Cancel** in the countdown stops it, and so does the phone coming back, over the same link or another, and using the phone or the laptop. On Linux under Wayland Edgepad cannot see the laptop's own keys or pointer, so there a connection lost within a minute of the laptop sleeping or waking does not start auto-lock at all; keep the system's sign-in on wake switched on. If the countdown window cannot open, the laptop locks at once.

#### Wake the laptop

Tick **Let your phone wake this laptop from sleep** in the laptop's menu. On Windows this changes the network adapters' wake setting once, behind Windows' administrator prompt, and un-ticking it puts the setting back. On a Mac, turn on "Wake for network access" in System Settings. On Linux Edgepad shows the command to run once. Then, with the laptop asleep and the phone on the same Wi-Fi, **Wake laptop** on the phone's lost-link page sends the wake signal. The laptop shares its hardware address with the phone over Wi-Fi or USB while the option is on; Forget removes it.

#### Voice typing

A mic button in **Type text** and on the keyboard bar uses the phone's own speech recogniser. Edgepad does not record the microphone for it. The recogniser may send the audio to its provider.

#### Bluetooth keyboard and mouse

In the laptop picker, **Use as Bluetooth keyboard and mouse** makes the phone a standard keyboard, mouse and media remote for a PC, Mac or TV that does not run Edgepad. Tap **Make discoverable**, then pair from that device's Bluetooth settings; the phone asks for Nearby devices the first time. A character with no key on a US keyboard is skipped, and the phone says how many.

#### Quick Settings tile

Add **Edgepad** from your phone's Quick Settings edit screen. Tap it to play or pause, or to open Edgepad when no laptop is connected. A second tile, **Send copied**, does what the notification's button does. A long press on either opens the remote panel.

#### The connection notification and the remote panel

The stay-connected notification shows three buttons when collapsed: back, play or pause, and forward, moving by your **Media layout** seconds. A player that cannot be moved in shows volume down and up beside play instead. Opened, it also has volume, mute, **Remote**, **Send copied** and **Disconnect**. The play and volume buttons work from the lock screen.

**Remote** opens a panel at the bottom of the screen over whatever app is open: what plays, the media and volume buttons, a trackpad with your own gestures (drawn shapes are left to the trackpad screen), **Type text** and **Open Edgepad**. Close it with Back, a swipe down or a touch outside. A locked phone asks to unlock first, and while a laptop controls the phone the panel takes nothing from it.

#### The phone as a webcam

On a Windows laptop, over Wi-Fi or USB, choose **Edgepad Camera** in the program you meet or record in. Windows asks for administrator permission once, to add the camera. While no picture arrives it shows a still picture with the Edgepad mark.

On Windows 11 it is a Windows virtual camera. On Windows 10 (version 2004 and later) it is a DirectShow camera, installed for 64-bit and 32-bit programs: Zoom, Teams, Chrome, Edge, Firefox and OBS use DirectShow cameras. Programs that use only Media Foundation do not list it, the Windows Camera app among them. A program that was open while the camera was added may need a restart to see it. After an upgrade to Windows 11, Edgepad asks once more and replaces it with the Windows 11 camera.

#### The phone's screen on the laptop

On a Windows laptop, **Show phone screen** in the tray menu (or starting it on the phone) shows the phone in a window, over Wi-Fi or USB. To use the phone from that window, turn on **Control from the laptop** in Edgepad's Settings on the phone. Then click and drag, scroll with the wheel or touchpad, and type. Shift and the wheel scrolls sideways. On Edgepad's own trackpad area the laptop's mouse does nothing. A right click is Back and a middle click is Home. Escape is Back; close the window with its cross or Alt+F4. Ctrl+V types the laptop's clipboard text, up to 16 KB. It ends with the share, when the phone locks and when you turn the switch off. On Android 14 and later the switch must be on before the screen is shared: turn it on, then show the screen again. On Android 9 to 12, typing in password fields does not work.

A bar above the picture has Back, Home, Recent apps, Notifications, the phone's volume and brightness (a slider under each button, or the mouse wheel over it), Screenshot, full screen and, while the phone offers its sound, the speaker button. The first six need **Control from the laptop**, and brightness also needs Android's **Modify system settings** permission, which the phone asks for in a notification. F6 puts the keyboard on the bar. F11 or its button fills the monitor; the bar comes back when the mouse reaches the top edge. Without Control from the laptop, Escape first leaves full screen, and only a second one closes the window; with it, Escape stays Back.

**Show phone camera** in the tray menu shows the phone's camera in the same window, with Photo, Record and full screen. Screenshots and photos are saved as PNG in `Pictures\Edgepad`, recordings (picture only, no sound) as MP4 in `Videos\Edgepad`.

#### Edit Controls

Tap **Edit**, the first chip under the tiles in the Controls popup. Tap a tile to hide it or show it again; hidden tiles are dimmed and say **Hidden**. Hold and drag a tile to move it. Tap **Done** when finished. If every tile is hidden, the popup says so and **Edit** brings them back.

#### For developers: Developer screen

Optional, off until you connect something in the laptop's **Integrations…** window (tray, or the menu-bar icon on a Mac). Its tile appears in Controls only after that. Claude Code, Codex, Gemini CLI and OpenCode sessions are supported; usage limits are shown for Claude Code and Codex. Approval requests can be answered from a sheet over any screen, with the full command and Deny and Allow; no answer in 30 seconds, or any failure, leaves the question in the terminal. The step-by-step connect instructions for each tool are in the [README](../README.md#optional-extras).

#### What Edgepad uses

The phone links this page on first open and from **Settings › About Edgepad**. It lists every permission the apps ask for and every network destination, with what each is for; the same content is in [DATA-AND-PERMISSIONS.md](DATA-AND-PERMISSIONS.md).

#### Update in place

The phone's **Settings › About Edgepad** offers **Later** and **Skip this version**, and posts a notice when a newer release exists. Windows, Mac and Linux check the signed list of file hashes before replacing themselves; with no signing key in the build they open the release page instead. Details: [UPDATES.md](UPDATES.md). Phone and laptop must both be 6.x (protocol 7): a 6.x half and a 5.x half refuse each other at the handshake. On Windows the tray also has **Restart as administrator**, so input reaches elevated windows such as Task Manager.

### On a Mac

Pointer, click, drag, scroll, typing, the on-screen keyboard, the corner dials for volume, brightness and refresh rate, play/pause, next, previous and lock all work as on Windows. What differs is by design:

- **The keyboard maps by position.** The wire still carries Windows virtual-key codes, so Win is Command, Ctrl is Control and Alt is Option. Copy from the phone's keyboard is Win+C, not Ctrl+C. The Menu key has no Mac equivalent and is dropped.
- **Actions are macOS's default shortcuts.** If one was changed or switched off in **System Settings > Keyboard > Keyboard Shortcuts**, the gesture does whatever that shortcut now does, or nothing.

| Action | On a Mac |
| --- | --- |
| Task view | Mission Control (Control+Up) |
| Show desktop | F11 |
| Search | Spotlight (Command+Space) |
| Desktop left / right | Control+Left / Control+Right |
| App switcher | Command held, Tab |
| Zoom | Command+plus / Command+minus per notch |
| Zoom reset | Command+0 |
| Lock | Control+Command+Q |
| Notifications | nothing; macOS has no default shortcut |

- **Mute, volume and media keys go out as the Mac's own media keys**, so macOS shows its own readout. A level set from a dial goes through Core Audio and shows none.
- **Brightness** uses a private macOS framework, DisplayServices, loaded at run time. Where it is missing or there is no built-in display, the brightness dial has nothing to show and brightness up and down fall back to the brightness keys.
- **Levels changed on the Mac itself** reach the phone within half a second: the app polls twice a second rather than subscribing.
- **Trust.** Windows binds its socket so the link layer refuses unpaired devices. The Mac app checks that the phone is paired and explicitly authenticates its Bluetooth connection before starting a session. The socket settings the phone asks for are not a protection, since an attacker chooses their own socket. The laptop-side gates are that the phone is paired, that the link authenticates (on a Mac `requestAuthentication()` succeeds and the log says how long it took; on Windows the socket's `BluetoothEncryptionWithAuthentication` protection level), and the owner's yes. Every phone you trust has full keyboard-level control, so trust only your own. On both, **Forget** and **Forget all…** in the Security window hang up on the connected phone and takes no connection while it asks, nor for 30 seconds after a yes. The Mac's trust question shows the phone's own name in quotes beside the address, which is the part being trusted.

**Macros** are edited under **Macros…** in the menu bar: add, edit, remove, reorder, browse for an app or file, and an optional icon. Files, folders and web addresses are opened; for an `.app`, arguments are split on spaces with no quoting.

**Not in the Mac app yet:** now playing outside Music and Spotify, the on-screen level readout, and the virtual game controller (the gamepad screen says **keyboard mode**, because there is no driver; controls bound to keys work).

### When the laptop ignores the phone

The laptop app logs to `%LOCALAPPDATA%\Edgepad\edgepad.log` (also in the tray menu): connections, refusals, dropped frames, and input batches Windows refused because an elevated window had focus.

On a Mac the log is `~/Library/Logs/Edgepad/edgepad.log` (also **Open log** in the menu). The usual cause of a connected phone that moves nothing is that input control (**Device Control and Data Access**) has not been granted, or has to be granted again after an update: see the Mac install steps above.

If the phone says the laptop hung up before the handshake (an older phone app shows `read failed, socket might closed or timeout, RET:-1`) and the Mac log says `the link is not encrypted (mode 0)`, update the Mac app. The old encryption check can reject an encrypted connection on macOS 27; pairing again does not fix that check.

**Task Manager, and anything run as administrator, ignores the phone** unless Edgepad itself runs as administrator: Windows blocks input from an ordinary program into an elevated one. Quit Edgepad from its tray icon, then right-click the exe › **Run as administrator**. Macros then open programs as administrator too. **The lock screen, UAC prompts and Ctrl+Alt+Del cannot be reached at all:** they run on Windows' secure desktop, which no program can send input to, elevated or not.

### Frame rate of a screen view

**Settings › Sharing › Flexible frame rate** on the phone is for both directions: the laptop's screen on the phone, and the phone's screen on a Windows laptop.

- **On** (the default): the rate moves between 24 and 120 pictures a second with the connection and with how busy the sending machine is.
- **Off**: a slider holds one rate, from 24 up to what the phone's screen does, at most 120. Only the picture quality then follows the connection.

What limits it: the screen being shown (a 60 Hz screen gives at most 60), the screen it is shown on, the phone's video chip, and the connection (USB and 5 GHz Wi-Fi carry more than 2.4 GHz). A still screen sends nothing. From the phone: at most 30 while it is hot or saving its battery. From Windows: at most 30 if the graphics card cannot make the video itself. From a Mac: as above. From Linux: the rate changes less often, as `ffmpeg` has to be started again for it.

### Settings

Settings holds every setting. The gear on the trackpad and in Controls opens it, and the gear on the keyboard, macros, Capture, Annotate or Presenter opens that screen's own page of it; Back returns to the screen you were on. The search on Settings looks through every setting. On each page of Settings it searches that page, and a button beside the field switches it to all settings. It finds a setting by its name, page, group or what it holds, and forgives a typing mistake in a longer word. **Devices**, **App profiles**, **Overlays**, **Gamepad layout** and **Developer mode** are rows of Settings itself; the rest sit on pages.

| Group | Page | What is on it |
| --- | --- | --- |
| Connection | **Connection** | Reconnect automatically, Stay connected in the background (on by default), Lock laptop when the phone drops |
| Connection | **Sharing** | Share clipboard, laptop and phone notifications, Use this phone's camera on the laptop, Control from the laptop, Flexible frame rate |
| Trackpad and dials | **Trackpad** | One-finger hold, gestures, shapes, pointer and scroll speed, natural scrolling, black out when idle, hide media, navigation buttons |
| Trackpad and dials | **Dials** | Corners (with Dial style), Dial feel, Hide dials, Floating dials |
| Screens and tools | **Controls** | Icon size, labels, controls per page, rows |
| Screens and tools | **Keyboard** | Function keys, size, key text size |
| Screens and tools | **Macros** | Add from the laptop, layout, labels, icon size |
| Screens and tools | **Capture and Annotate** | Save captures to the phone, pen colour, width and opacity |
| Screens and tools | **Presenter** | Laser size, trail, volume keys |
| Look and feel | **Appearance** | Theme, orientation, language, control colour, background, pattern |
| Look and feel | **Accessibility** | Sounds, haptic ticks, gesture hints, Remove animations, Air mouse |
| Help | **Guide & help** | Guide, Documentation, Discord, support |
| Help | **About Edgepad** | Version, crash log, what's new, updates, What Edgepad uses, licences, source |

Language is the app's 15 languages, on every supported Android. The Windows app follows the Windows display language, and the Mac and Linux apps follow the system language.

## How it works, in more words

The phone recognises gestures and sends small semantic frames: move the pointer by so much, press a button, scroll, run action 3, set control 0 to 55, here is the whole controller. The laptop owns the table of what each action does and executes it with the platform's input, audio, display and media APIs (Windows', or on a Mac CGEvent and Core Audio), so a macro slot can never be repointed from the phone and an id the laptop does not know is dropped rather than misexecuted. That table is a versioning seam, not a wall: the keyboard screen sends raw Windows virtual-key codes and the characters you type, and the laptop injects both directly, so a paired phone can do anything the laptop's own keyboard can. What keeps that safe is the Bluetooth pairing and the trusted phone above — [SECURITY.md](../SECURITY.md) sets out both boundaries in full. The laptop sends its own state back (volume, mute, brightness, what is playing) so the dials show real values.

The default transport is Bluetooth Classic RFCOMM (IOBluetooth on a Mac): an ordered, encrypted byte stream between two already-paired devices, with no server, no discovery and no network. The optional Wi-Fi and USB connections instead listen on port 47321 on the laptop, and a phone pairs once with a six-digit code. Frames are 2 to 258 bytes and go out in a single write per batch; a backlog of pointer moves collapses into one before it is sent, so a slow link catches up instead of lagging.
