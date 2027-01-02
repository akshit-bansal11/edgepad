# Changelog

All notable changes to Edgepad. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). From 1.0 the wire protocol only changes in a major version. Both apps must still be installed from the same release: they refuse each other at the handshake when their protocol versions differ, and say so.

## [Unreleased]

### Changed

- **Phone: an overlay's Size slider rests in the middle at 0** and reaches −75% to the left and +300% to the right.
- **Phone: an overlay's Font size slider also rests at 0**, and goes 40% either way.
- **Phone: the overlay panel has larger headings**, and sets the fonts and the Show switches in cards.
- **Phone: the overlay panel only offers the Show switches its style draws.**
- **Phone: the skip back and forward buttons are switched on by default**, each with its seconds under its switch in the Media buttons panel.
- **Phone: Now playing shows its progress line unless a dial scrubs**, with no switch of its own.

### Fixed

- **Phone: a charging battery always has its bolt**, drawn on the battery itself.
- **Phone: the keyboard's keys are as tall as they are wide by default**, with a Keyboard height slider in its settings.
- **Phone: the opening screen's logo draws itself**: seven lines fly in and outline it, it fills, and the dial moves.
- **Phone: Stats leaves out a processor or laptop battery temperature the laptop cannot read** instead of showing a dash.
- **Phone: each settings search on one page says "Search this page"** until it searches all settings.
- **Phone: on the settings pages** the lines under Share clipboard and the keyboard-on-text-boxes switch stand under their rows, Flexible frame rate says what it does, Control colour is named, the capture switch says where captures go, the Appearance preview follows the clock overlay's 12 or 24 h, and the laser size lines up with the other values.
- **Phone: on a tablet, Settings' two columns are about equally high** and a settings page stays a readable width.
- **Phone: the Developer page's reset times wrap instead of shrinking, and the Power rows have icons.**
- **Phone: the opening screen and the introduction's top are sized to the screen**: larger on a tablet, a little smaller on a short screen.
- **Phone: on a tablet the trackpad's battery strip and top buttons are larger**, as is their touch area.
- **Phone: in the gamepad editor a control's size is a slider** that resizes it as it moves.
- **Phone: on a tablet the app calls and draws this device a tablet.**
- **Phone: on a tablet the untouched gamepad layouts, the Controls tiles, the macros, the keyboard's legends and the presenter's arrows are larger.**
- **Phone: the Presenter's slide buttons are calmer, and its pointing area is as tall as they are.**
- **Phone: corrections to the introduction**: Skip lines up with the cards, sideways the page dots stay in the middle, and the text on macros and corner dials matches the app.
- **Phone: the overlay panel's Layout and 12 h / 24 h switches are larger** and never wrap their words.
- **Phone: the overlay panel's Colours heading shows that it opens**, and says whether it is open.
- **Phone, app store build: Settings › About no longer says the phone checks for updates**, and says how to update instead.

## [6.0.0] - 2027-01-02

### Added

- **A remote panel on the phone**: **Remote** in the connection notification, or a long press on a Quick Settings tile, opens what plays, media and volume buttons, a trackpad and Type text at the bottom of the screen over any app. It needs the phone unlocked.
- **Seek and mute in the connection notification**: collapsed it shows back, play or pause and forward (volume down and up where the player cannot be moved in), and opened it adds mute and Remote.
- **A Send copied Quick Settings tile**.
- **The phone's keyboard opens by itself when you click a text box on the laptop**, from the trackpad. The laptop says only that a text box has the focus, never what is in it. On by default, under Keyboard settings. Linux needs a desktop with an accessibility bus.
- **Keyboard and trackpad on one screen**, like a laptop's: choose it under Keyboard settings or with the button on the keyboard's bar.
- **Phone: hold a dial to change it**: what it does, its height alone, or remove it, with Undo.
- **Phone: Dial style on the Corners page**: the dials in the corners, vertical, horizontal or all 8, in place of Split corners.
- **Phone: Show navigation buttons** (Settings › Trackpad › Display) keeps Back, Home and Recents on the trackpad, and everything drawn moves clear of them.
- **The AI usage reset time shows days, hours and minutes**, on the overlay, the home-screen widget and the AI screen.
- **A switch the laptop has off is now said on the phone**, with where to turn it on: stats and network overlays, AI usage, clipboard sharing, both kinds of notifications, and the laptop's screen, second screen and camera (Windows). The laptop also says when the phone's own notification switch is off, and when the phone does not give its camera. A phone switch cannot be turned on until then.
- **Turning clipboard sharing on or off on the laptop now reaches a linked phone at once** (Windows and Mac).

- **Phone: a corner dial's number no longer runs into the top buttons** with tall dials or large text.
- **Search on every settings page**: it finds the settings of that page, a button beside the field switches it to all settings, and a typing mistake no longer means no result.
- **Send to laptop in the phone's text selection menu**: select text in any app and send it, without opening Edgepad first.
- **Send copied on the connection notification**: one tap sends the copied text or picture to the laptop, also with the phone's Share clipboard off, never one marked private.
- **A tray switch, Let phones see this screen** (Windows), on by default. Stop on the laptop now ends only the view that is on; this switch is what lasts.
- **Phone: Android 9 is supported.** The minimum is now Android 9 (API 28). Saving asks for storage access there, at the first save. There the phone's own sound reaches a laptop over Bluetooth, on a Windows laptop only: pair the two in Windows' Bluetooth settings, then press the speaker button on the phone's window. Stats works out the thermal state there from the battery's temperature.
- **The home-screen widgets work on Android 9 to 11 too.** Before, they needed Android 12.
- **The app's language can be chosen in Edgepad on Android 9 to 12 too**, under Settings > Appearance. Before, it needed Android 13.
- **A keyboard of Edgepad's own for typing from the laptop on Android 9 to 12**, off until you turn it on under Control from the laptop: Enter, Tab and password fields work through it.
- **Screen recording and screenshots from the phone's Capture page work on Windows 10**: Record starts and stops Windows' Game Bar on the window in front, saved in Videos\Captures, and Full screen is saved as a file (Win+PrtScn). Region only reaches the clipboard there, so it is sent with Share clipboard on, and the laptop says so when it is off.
- **Notifications from the phone opens the action centre on Windows 10** (Win+A) instead of doing nothing.
- **On Android 9 and 10 the phone asks its panel for the view's frame rate too**, as it does from Android 11.
- **Mirror and Camera** are tiles on Controls. Camera takes a photo of the laptop's camera into Pictures/Edgepad and records it into Movies/Edgepad, without sound. Mirror shows only the laptop's screen and Camera only its camera, and their buttons stay on the screen with a soft shadow behind them.
- **The laptop can set the phone's media volume and brightness and open its notifications** while Control from the laptop is on. Brightness also needs Android's Modify system settings: press the laptop's brightness button and the phone shows a notification that opens it.
- **A control bar on the phone's window** (Windows laptop): Back, Home, Recent apps, Notifications, the phone's volume and brightness, Screenshot and full screen (F11), with the speaker button at the far end.
- **The phone's camera in a window** (Windows laptop): **Show phone camera** in the tray menu, with Photo, Record, Switch camera (back or front, for Edgepad Camera too) and full screen. Photos go to Pictures\Edgepad, recordings (no sound) to Videos\Edgepad.
- **Sound both ways while a screen is shown** (Windows laptop): hear the laptop on the phone, its speakers muted meanwhile, or the phone in its window on the laptop, behind a speaker button. Off until you turn it on each time. On Android 14 and later the phone's sound is sent only when Control from the laptop is switched on, because only then does Android share the whole screen for certain; Android 13 and earlier always share the whole screen.
- **Pinch to zoom in Mirror**, up to 5 times. While zoomed in, two fingers move the picture; otherwise they scroll.
- **Small signs that something is happening**: the reconnecting page has a turning loader that only dims and brightens with animations removed, a capture button reads Sent, macros load as still tiles, and a first pairing shows a drawn tick.
- **More device batteries on the phone, from a Windows laptop**: besides Bluetooth devices Windows keeps a level for, it lists connected USB and 2.4 GHz devices with a standard battery field, Bluetooth Low Energy devices and the Cosmic Byte Helios mouse. A device that does not tell its level is not listed.
- **Screen views at 24 to 120 pictures a second, both ways.** **Flexible frame rate**, in the phone's Settings under Sharing, is on: the rate starts at 60, climbs on a good connection and drops on a poor one or a busy machine. Turn it off to hold one rate from 24 up to what the phone's screen does, at most 120. A view never goes above the screen it shows, and a still screen sends nothing. A hot phone, or one saving its battery, sends at most 30 of its own screen. A Windows laptop keeps the picture on the graphics card; where it cannot, it sends at most 30, and if that way once ends Edgepad it stays off until Edgepad or a graphics driver is updated. A Mac follows the same rules. A Linux laptop changes rate less often and does not measure its encoding time.
- **Two fingers scroll the laptop's screen more smoothly**, and a quick flick keeps going.
- **The phone's screen in the Windows window at up to 120 pictures a second**, as far as the monitor it is on goes: the graphics card decodes, scales and shows each picture. A laptop whose card cannot do that draws it with the processor as before, and if the card's way once ends Edgepad it stays off until Edgepad or a graphics driver is updated.
- **A Windows installer**, `Edgepad-<version>-setup.exe`, beside the portable `Edgepad-<version>.exe`: it installs for your account without administrator rights, updates itself and uninstalls from Windows Settings.
- Updates are no longer installed while Edgepad runs as administrator on Windows: start it normally and update again.
- **The Windows tray menu is grouped by what you are doing**: what needs attention, then things to do (Show phone screen, Send, Clipboard history, Macros), then what is shared with the phone, phones, and setup. A row that cannot be used is dimmed and says why.
- **The phone as a webcam** (Windows 10 and 11), on by default: choose Edgepad Camera in Zoom, Meet, Teams or OBS. Windows asks for permission once. The tray menu's Cameras switches it off, and a row on top stops it while it is in use. A camera you stop stays off until you ask for it again. On Windows 10 it is a DirectShow camera, which programs that use only Media Foundation, the Windows Camera app among them, do not list.
- **The laptop's camera on the phone**: the Camera tile on Controls opens it when the laptop allows it. Allow it under Cameras in the tray menu; it is off until you do.
- A phone on a stand lasts a meeting: a live camera keeps its link off screen and finds its way back after a short drop.
- **A dial is easier to catch**: a finger just beside one takes hold of it, on the pad and over other apps. It looks the same, and buttons keep their own area.
- **Use this phone's camera on the laptop**, a switch in the phone's settings, on by default. Off turns every laptop down without a question and stops a camera that is running.
- **A laptop can ask for the phone's camera or screen** (protocol 7): the camera is allowed per laptop, asked on the phone the first time, with a notification that has Stop; the screen takes Android's own question every time.
- **See the laptop's screen on the phone** (Windows and Mac) over Wi-Fi or USB, on the new Mirror tile. Tap to click, tap twice to double-click, hold to right-click, hold then move (or tap, then touch and move) to drag, two fingers to scroll. A bar on the laptop says who is watching and has Stop.
- **The same from a Linux laptop on X11**, with the owner's own `ffmpeg` and a hardware H.264 encoder (VA-API or NVENC). Built, not run on a Linux laptop.
- **A locked laptop is never shown on the phone and takes nothing from it** while you view its screen; a release of a held key or button still arrives. A Windows permission prompt blocks the view too, and the phone says to answer it on the laptop.
- **The "is viewing this screen" card can be hidden** with its cross. It shrinks to a small round mark with an eye, which names the phone and brings the card back. No picture is sent while neither can be shown.
- **Two phones, two gamepads** (Windows and Linux): with **Second phone joins as player 2** on in the laptop's Connections menu, a second trusted phone becomes a second gamepad and nothing else, instead of taking over from the first. Off by default. A phone you trust while another is connected is trusted as player 2 only, and the question says so: it never becomes the main phone, connected or not, until you choose **Give full control** in Security, or pair it again by a QR code that says it will get full control. A phone you trusted before this update keeps full control: forget it, or make it player 2 only in Security. Known limit: the laptop tells phones apart by address, so player 2's other address (its Bluetooth pairing, when it joined over Wi-Fi) is another phone to it, asked about on its own, and that question says what it will be able to do.
- **See the phone's screen on the Windows laptop**: start it with Show phone screen in the tray menu, or on the phone. Turn on Control from the laptop in Edgepad's Settings on the phone and you can use it from that window: click, drag, scroll and type, right-click for Back, middle-click for Home, Ctrl+V to paste up to 16 KB. Shift and the wheel scrolls sideways. It ends when the phone locks.
- **Show file transfer notifications**, a switch in the laptop's menu on Windows, Mac and Linux. On by default. Off hides the card for a transfer in progress or finished; a transfer that fails still shows why.

### Changed

- **While Edgepad is open and connected over Wi-Fi it asks Android to keep Wi-Fi awake between messages**, which uses a little more battery.
- **Phone: Overlays has its own row in Settings**, under Look and feel, and in both layout editors a double tap, no longer a hold, opens the options.
- **Phone: coming back to Controls, the tile you came from acts out its tool once**, in half a second, and rests as before. Nothing plays with animations off.
- **One macro grid on the phone**: scenes, folders and single macros share it, up to 15 to a page. A folder opens in place, a scene runs with a tap, and the search button is beside the gear.
- **One page shows no page dot**, in every grid.
- **New icons on the phone and the laptop.** In the Android app: two colours in Settings with no tile behind them, ink and blue on Controls, and a few that move once. New icons too in the Windows tray menu and cards, and on the Mac and Linux drop circle and Linux transfer card.
- **New media button icons**, with press animations on the touchpad screen. With animations removed, a held button's icon fades instead.
- **The phone's controls show what they do.** A switch slides and its knob widens while held, a slider's handle grows, and buttons, rows and tiles give way a little when pressed. With animations off, everything changes at once.
- **Moving between screens is faster**, and a screen opened from Controls grows out of its button and goes back into it.
- **A theme you choose on the phone opens as a circle** from the button you pressed. Changing the theme from Settings while annotating keeps your drawing.
- **Send replaces Send a file and Send a folder** on the phone and in the Windows tray menu: it asks for Files or Folder. A saved Controls layout keeps the tile where the first of the two stood.
- **The AI screen on the phone is now called Developer.**
- **Phone: dragging is now double-tap and drag.** Tap, then press again and move. Hold to drag is gone: a finger resting on the trackpad no longer presses the mouse button, and holding does nothing. It works on the Capture screen and the Bluetooth keyboard and mouse screen too.
- **Phone: drawing a shape needs a full second of holding still**, with one finger or two. **One-finger hold** in Settings is now Nothing (the default) or Draw a shape.
- **Phone: the pointer follows slow, careful moves.** After a quarter of a second it no longer waits for the finger to travel before moving, unless a one-finger shape hold could still arm.
- **One Settings on Android, with a search.** It holds every setting, grouped. The gear on the trackpad and in Controls opens it, and the gear on the keyboard, macros, Capture, Annotate or Presenter opens that screen's own page of it; Back returns to the screen you were on. Search finds a setting by its name, page or group, and it can be changed in the result.
- **The wire protocol is version 7.** The phone and the laptop must both be 6.0.0 or later; an older half is refused and told which side to update. The sentence now stays on the phone's Devices list, and in the Mac's menu, instead of being wiped a moment later.
- **File transfers on Wi-Fi and USB no longer wait on a fixed pace**, cost less processor time, and send a batch of files over one connection.
- **Files from the laptop to the phone on Wi-Fi and USB now use the second connection**, so they arrive much faster.
- **The transfer card is only as tall as what it says**, with no empty rows, and the same space above and below (Windows, Mac and Linux).
- **The transfer card names the file, then says what became of it**, and the name and buttons stay in one place while it runs (Windows, Mac and Linux).
- **A finished send no longer offers "Open folder"**, which only opened the folder the file came from. A received file still does, directly under its name.
- **A sharper Mirror and laptop camera** (Windows): the screen comes in up to 1080p and sharpens as soon as it stands still, and the camera comes in up to 1080p.
- **New icons in the connection notification, for Mirror's phone button and for its speaker.**

### Fixed

- **Phone: Back from the keyboard or gamepad opens Controls at the upright screen's width**, not running off its edge.
- **Phone: the connection notification shows Pause while something plays**, not always Play.
- **A copy made while the phone's link was down** now reaches the same laptop when it comes back.
- **The message for a paused pairing** names the right reasons, and that reopening Edgepad on the laptop clears it.
- **Phone: when Windows blocks your touches** behind an administrator window, a card with a small picture now says why and what to do, instead of a line of text drawn across the trackpad.
- **Windows: the phone now says that Windows blocks your touches while an elevated window such as Task Manager is in front.** It did not: Windows reports such input as taken. A key or button let go of meanwhile is released once an ordinary window is in front.
- **Windows: the tray menu's submenus open on the same screen as the menu**, instead of running on to the screen beside it.
- **Windows 10:** the clipboard panel and the notification cards have an edge again where Windows rounds no corners.
- **Clearer icons** for several settings, tools and battery rows on the phone, and in the Windows tray menu and control bar.
- **Phone: Skype no longer shows the Sky logo** on its media card.
- **Phone: an AI session's row too narrow for a title no longer shows the previous session's.**
- **Phone: a touch the system takes away no longer marks a trackpad hint as learned** on the next tap.
- A second phone playing as player 2 gets the whole app when the first one leaves, or 30 seconds after the first is lost.
- **The Shooter gamepad layout works in browser shooters**: Fire and Aim are the left and right mouse buttons, a new Look stick turns the view, and sliding a finger held on Fire or Aim turns it too. An edited Shooter layout stays as you left it.
- **A touch near the top of a gamepad trigger now counts in games**: it starts at a quarter pull and is full from the middle down.
- **The virtual controller on Windows rests at centre as soon as it is plugged in**, instead of reading slightly pushed until first touched.
- **The keyboard no longer covers what you type in on Android.** A field under it scrolls into view, the search results in the app list stay on screen sideways, and in Type text, Add by address and a gamepad layout’s name the keyboard’s own key sends, connects or saves.
- **Edgepad's pop-ups on Windows no longer take the keyboard** from another Edgepad window when they appear: the transfer card, phone notifications, the volume and brightness readout, the auto-lock countdown, the drop circle, annotations and the viewing bar. A finished transfer card closes by itself.
- **The lost-link page on Android** names the laptop, not an internal id, counts no attempts while the phone has no network, and shows the connection really in use: a laptop saved as USB and reached over Wi-Fi now reconnects after an outage.
- **The phone gets a laptop back by itself after a longer Wi-Fi outage.** Tries are no longer used up while there is no network, and a network coming back tries at once.
- **A file that arrived is no longer reported as failed** on the laptop or the phone when the connection drops just as it finishes: the sender asks again once the connection is back, within a minute, and then says it was sent. This needs 6.0.0 on both ends, and does not yet cover a file of a folder sent from the phone.
- **Try again after a lost connection no longer saves a second copy** of a file that had already arrived.
- **A dropped connection is no longer shown as a file that could not be read** when a send was writing at that moment.
- **A speed that is no longer true is taken off the card.** With nothing moving
  for 3 seconds the card drops the speed, and shows it again when bytes move.
- **Try again with no phone connected now answers** on the Windows card: it says
  no phone is connected and keeps the button.
- **A shared file whose app lists no size can be sent**, where the phone can
  read the size from the file itself.
- **The phone's card shows the name a numbered copy was saved under.**
- **No Resume button that does nothing.** A transfer the other device paused can only be resumed there, so the button is no longer offered on the side that did not pause it.
- **Phone: a group or folder received ends by saying how many files arrived**, not the last file's name, and a file saved under a numbered name is no longer counted twice with a blank "0 B of 0 B" in between.
- **A transfer you stop yourself no longer pops up as if it had failed**, on the laptop or on the phone, whichever side you stopped it from. Both need 6.0.0. A real failure still shows, and the phone still offers Try again.
- **A folder sent with some files left out says so even with transfer notifications off.**
- **Windows: the card for a finished transfer now closes by itself** even when the mouse is resting where it appears.
- **Windows: the transfer card no longer cuts file names and reasons short with "…".**
- **Windows: the transfer card no longer draws a focus ring on Close when you have not moved to it.**
- **Windows: "Open folder" is written whole, not "O...".**
- **Android: the transfer card's title takes a second line instead of cutting off what happened.** A very long file name is shortened in its middle.
- **Android: the transfer card says "Saved" as soon as the files are in**, not some seconds later.
- **Android: the transfer notification updates a few times a second, not dozens**, so it keeps up.
- **Android: a file from the laptop is copied into its folder at normal priority** instead of the lowest.
- **Android: text in the Type text box is kept** when you tap outside it or press Back.
- **Android: Add by address remembers what you typed last.**
- **Android: sharing to Edgepad accepts only content addresses** from other apps.
- **Android, Arabic: laptop, device and app names sit on the same side as the rest of their row**, and the graphics card figures are labelled GPU and VRAM.
- **Linux: screen readers now read a name for each box in the macro editor.**
- **Mac: Cmd+X, C, V, A and Z now work in text fields.**
- **Mac: Cancel is the default in the QR pairing question.**
- **The update check fetches the signed list and its signature at the same time.**
- **Phone: a colour you chose for the controls or an overlay that cannot be seen against its background is no longer used for drawing**: the automatic colour is, your choice stays, and a line beside the picker says so. A colour picker with nothing chosen now shows the colour in use.
- **Phone: dials floating over other apps have a filled band behind them**, so they can be read over a light or a busy app.
- **Faint text and marks are easier to see, most of all in the light theme**: dimmed text, the dial dots, the mode caption, the stat cards, the gamepad's ticks and the home-screen media widgets.
- **Page dots, PIN dots, bars and the chosen segment can be told apart in the light theme**: the current page's dot is longer, an empty PIN dot is a ring, and a bar has an outline round its whole length.
- **Phone: on a background of your own**, black or white text is picked by which reads better, the low-battery red suits the background, and a kept navigation bar takes the background's colour, black in blackout.
- **Home-screen widgets follow the phone's light or dark theme**, not the app's, so their text and their card always match.
- **Phone, light theme**: presses show on the laptop screen views, which are always dark, the splash screen takes the app's ground colour, and the system bar icons stay dark on the share and remote panels' light surfaces.
- **Phone: the pictures on the Corners page show where each dial really lies**, in the shape of the phone's own screen.
- **Phone: the sound device's name sits close to the volume number** instead of leaving a wide gap.

### Security

- **Share to Edgepad only takes what the sharing app handed over.** Another app could make the phone offer a file the app had no access to, such as one Edgepad itself had saved. Edgepad now accepts only a single item the sender granted it for that share, and never one of its own files.
- **A connected phone can no longer change the laptop's clipboard while a pairing, trust or PIN question is open on the laptop.**

## [5.6.0] - 2026-12-24

### Changed

- **Stay connected in the background is on by default for new installs.** Existing choices are kept.
- **Macro search is now a button beside the folder chips.** The search bar grows out of it, and the macros get the row back.
- **Holding a scene's chip offers Show macros** in place of Edit.

### Added

- **A note in Settings when Stay connected is off:** file transfers may fail when you leave the app.
- **Mac: a media card for Instagram reels and Facebook reels and Watch** in the browser in front, with play and pause.
- **Scene icons.** Hold a scene's chip and choose **Change icon** to tell your scenes apart.

### Fixed

- **The scene menu on the phone is no longer as narrow as the chip you held.**
- **Windows and Linux: apps with a space in their program name, such as Premiere Pro, now get app profiles.**
- **A laptop with every integration on no longer cuts the end off the feature list it sends the phone.**
- **Windows: the macro editor no longer says up to 15 macros**; it says 1000.
- **Android's notification question waits** until you answer the first-connection one.
- **Windows: the transfer card no longer disappears after a transfer ends**, taking **Open folder** and **Try again** with it.
- **Clipboard sharing no longer turns itself on for a new install** that was closed between the guide and its first connection.
- **Long text typed over Bluetooth keyboard mode is no longer scrambled.**
- **Bluetooth keyboard mode keeps your text when the computer has dropped**, and says so.
- **A big file is no longer reported failed while the other side is still saving it.**
- **Sending more than 100 items, or a folder over 20,000 files, now says so** instead of "empty or missing".
- **Windows: Macros… and Security… bring the open window to the front** instead of opening a second one or doing nothing.
- **Try again works after a lost connection**, once the same laptop is back over the same kind of link (network or Bluetooth), and is not offered when it cannot work.
- **A failed transfer says why** and stays on screen until you close it; a receive is worded as a receive.
- **Losing one laptop no longer marks a transfer to another as cancelled**, and a lost connection is no longer shown as a cancel.
- **Files, the clipboard and notifications work again when the link comes back** while Android has closed the app's screen.
- **Stop now works on a send stuck because the laptop went to sleep.**
- **A long pause no longer drops the transfer's second connection**, and resending a very large file after the laptop app was closed no longer drops the link.
- **Empty files in a folder are counted once**, a short gap between received files no longer splits the batch, and two laptops sending the same file no longer mix it up.
- **Dictated words are kept in the Type text box** when the screen was rebuilt while you spoke.
- **The phone says it is reading a large folder**, and why files of a folder were left out.
- **The first-connection sharing question is no longer put off** when you connect from Settings.
- **Windows: after Restart as administrator, Send to says why it cannot send** instead of asking you to start Edgepad. Send files from the tray menu, or restart Edgepad normally. The drop circle is off then, because Windows does not allow the drop.
- **Windows: files arriving while the transfer card is busy are told in one notice**, failures included.
- **Auto-lock no longer locks the laptop because the phone lay idle with its screen off.** When the phone only goes quiet, the laptop locks 2 minutes after it was last heard; a broken connection locks after 30 seconds, as before.
- **Auto-lock no longer leaves the laptop unlocked** when it sleeps during the wait or the countdown, when the phone comes back and drops again, or when a second phone connects during them. A connection lost just after a sleep or wake, also when the laptop's own network drops with it, now waits 60 seconds and then counts down, except on Linux under Wayland, where Edgepad cannot see your input. Unlocking or locking the laptop stops it.
- **Android: resuming a large half-received file** no longer times out and loses it.
- **Android: two laptops sending at once** no longer scramble the progress card or blame the wrong file.
- **A big received file no longer stalls the connection while it is saved.**
- **A file over about 6 GB no longer fails while the phone is still saving it.**
- **A received file that takes long to save on the laptop no longer shows as failed first** (Windows and Linux).
- **A file the laptop is already saving is kept when the phone gives up waiting**, and the next file waits for the save instead of failing.
- **The result of saving a received file is no longer lost when a file is sent to the phone meanwhile** (Windows and Linux).
- **Android: a file saved from a second laptop is now counted in a notification** while the first one's transfer is on screen.
- **Closing or updating the laptop app while it saves a file to another drive no longer leaves a cut-off file under the file's name.**
- **Voice typing adds a full stop only after Latin letters.**
- **Notification switches say when Android is blocking them**, with a tap to the setting that fixes it.
- **Windows: the notification switches apply to a connected phone at once**, and say why the laptop one goes away when Windows refuses access.
- **Windows: a reply you are typing is kept when another phone notification arrives.**
- **Macro editors: Enter in search only searches**, the list stays where you dragged it, and Mac and Linux ask before discarding changes.
- **The paged macro list no longer offers dragging it cannot do**, offers **Add from laptop** when empty, stops flashing "Loading" and tells a screen reader what a search found.
- **Phone notifications marked for the phone only stay off the laptop.**
- **Lock laptop when the phone drops is now under Settings › Connection**, and says why when it cannot be used.
- **Keyboard and screen reader focus is easier to see and is kept** on macro folder chips; scene chips click, and the sun scene icon is named correctly.
- **The wake button says a signal was sent**, and what to try when there is no answer.
- **Transfer sizes are written in your phone's language.**
- **The Bluetooth touchpad has a border, and grey text in light mode is a little darker.**
- **Windows: Narrator reads a finished transfer card's links, and Transfers in the tray reaches the card** so the keyboard works on it.
- **Windows: a new switch takes "Send to phone with Edgepad" out of the right-click menu.** Switch it off before deleting Edgepad.
- **A Text macro box stops at the 1,000 characters that are kept** (Windows and Linux).
- **If you never chose clipboard sharing, check it:** an earlier version could turn it on during setup. You can switch it off in Settings.
- **Hide dials and Hide media stay on** after the phone is turned or the theme changes.
- **Corners and Gestures no longer show an app's profile as the default** when the app in front changes while they are open.
- **Windows: the clipboard panel keeps your selection in its column** when both columns hold the same text.
- **Phone notifications no longer stop reaching the laptop** after the phone's clock is set back.
- **Changing tool in the middle of a laser stroke no longer leaves its glow behind.**
- **Gamepad: with two fingers on one button, lifting one no longer releases it,** and a held D-pad, stick or trigger ignores a second finger.
- **Saving an empty macro now says what is missing** for its kind.
- **The whole Test speed chip takes taps**, down to its bottom edge.

## [5.5.1] - 2026-12-22

### Fixed

- **Windows: open Claude Code sessions no longer show hook errors after Edgepad updates itself.** The replaced program is now removed after the next Windows restart, not at once.
- **Windows: the drop circle now appears.** It waited for a signal File Explorer never sends.
- **Floating dials take touches only where their ticks are drawn**, as the edge dials already did.

### Added

- **Open folder when a transfer finishes.** The finished card or notification has an **Open folder** action. A laptop opens the folder it received into, with a single file picked out, and after a send it opens the folder sent, or shows where a sent file came from; a phone opens the received folder in the Files app.

### Changed

- **Voice typing asks the phone's speech service to add punctuation, on Android 13 and later.**
- **Windows: "Send to phone with Edgepad" is in the right-click menu** of files and folders, in place of the entry under Send to, which is removed. Several selected items go as one transfer. On Windows 11 it is under **Show more options**.
- **One progress for a folder or several files.** Instead of a fresh 0 to 100% for each file, the card and the phone's notification show the folder's name (or "N files"), the file moving now with its place in the batch, and one bar over all the bytes. The receiving side does this for folders; loose files arriving still show per file, since no total is sent for them.

## [5.5.0] - 2026-12-22

The wire protocol stays at version 6 and every new id is additive: a 5.4 half works with a 5.5 half, without the new features.

### Added

- **Files of any size over Wi-Fi and USB.** A cut-off transfer resumes without checking the whole file again. Bluetooth keeps 2 GB. While a big file is hashed, the sender sends a keep-alive so the link stays open.
- **Send whole folders between phone and laptop**, sub-folders kept; the transfer card counts files. On Windows, Send to works on a folder.
- **A drop circle on the laptop** that appears at the left edge while you drag a file and sends it to the phone when you drop it on it. Windows, Mac, and Linux in an X11 session; Wayland does not let an app see another app's drag.
- **Voice typing.** A mic button in Type text and on the keyboard bar, using the phone's own speech recogniser.
- **Notifications both ways.** Phone notifications show on the laptop, with a reply where the phone offers one (Windows, Mac and Linux), and laptop notifications show on the phone (Windows and Linux; the Mac only receives). One switch on each side, off by default, nothing stored or logged.
- **The laptop locks itself after a 30 second countdown** when the connection is lost without the phone saying goodbye, over Bluetooth, Wi-Fi and USB. Off by default; the switch is **Lock laptop when the phone drops**. Disconnect and closing the app never lock.
- **Wake the laptop from sleep** from the phone over Wi-Fi, from the lost-link page. The laptop has to allow it first.
- **Bluetooth keyboard and mouse mode.** The phone acts as a standard Bluetooth keyboard, mouse and media remote for a PC, Mac or TV that does not run Edgepad. It needs the Nearby devices permission to be found.
- **Up to 1000 macros, with search**, up from 15. The phone loads them a page at a time and filters by folder and text.
- **A store build** of the phone app with no updater and without the install permissions, for F-Droid and IzzyOnDroid.
- **A planned-features page** on getedgepad.com, with a link to vote on Discord.

### Changed

- **Windows release build:** the exe is signed through SignPath when the project has it set up; without it the exe goes out unsigned, as before.
- **The phone app's version code comes from its version** (5.5.0 is 50500) instead of a build counter, so a store that builds from source gets the same code.
- **Node 26.15.1** for CI and the site.
- **Android Gradle tasks** are now `testDirectDebugUnitTest` and `assembleDirectDebug`, because the app has a `direct` and a `store` flavor.

### Fixed

- **Windows: a microphone or speakers plugged in after the phone connects are now followed.** With none present at connect, the level dial never picked one up until the phone reconnected.
- **Phone: the laptop is found on Wi-Fi again after USB tethering.** The phone remembered only the last address it connected to, so once the cable was out it kept trying the tether. It now keeps the laptop's earlier addresses too and tries them all.
- **Phone: one saved address that cannot be used no longer hides the laptop's others.** A link-local address whose network is gone dropped every saved address with it. ([#129](https://github.com/akshit-bansal11/edgepad/issues/129))
- **Try again keeps a file in its own folder.** A file sent again after a failure goes back into the folder it came from, even when another folder was sent after it, and two folders with the same name in one send now arrive as `Name` and `Name (1)`.
- **A file sent again no longer counts twice against a folder's file limit**, so a folder of exactly 20,000 files with one retried file is accepted whole.
- **A network error while finding the wake address no longer stops Wi-Fi connections.** With wake on, the phone could fail to connect every time; now the laptop just skips the wake address.
- **Mac: a long reply to a phone notification is cut on a whole character** to what fits in one message, instead of in the middle of one.
- **Mac: Browse in the macro editor** writes only into the macro it was opened for, and drops the result if that macro is gone.
- **Linux: dragging a file from a file manager that writes `file://localhost/…` shows the drop circle**, as one that writes `file:///…` already did.
- **Windows: a folder whose announcement could not be sent is announced again on Try again**, instead of its files landing in the wrong folder.
- **Linux: the wake address reaches a phone that is already connected** when you turn the wake switch on, without reconnecting.
- **Linux, Windows and Mac: switching Wi-Fi off from the desktop, or the laptop's own network going down, even with a cable still connected, no longer starts the auto-lock countdown**, as the tray's own Wi-Fi switch already did not.
- **Phone: Android closing the app by itself while Stay connected is off counts as a lost link**, so an auto-lock laptop locks, as the guide says; leaving the app yourself still says goodbye.
- **A file that arrives while a folder's name is still waiting for its first file no longer breaks that folder.**
- **Windows and Mac: turning the wake switch on while the phone is connected** gives the phone the wake address at once, as Linux does.
- **A macro name with a line break or other control character no longer breaks the phone's macro list**, and the phone stops asking for a page it cannot read.
- **Linux: a laptop running without a display locks at once when the phone is lost**, instead of the app stopping while it tries to show the countdown.
- **Phone: the Bluetooth keyboard page is offered again** after Bluetooth was switched off while it was being checked, without restarting the app.
- **A macro list that shrinks leaves no old open-app marks on the phone**, so they cannot come back when the list grows again.
- **Phone: a dial takes touches only on its ticks**, so the trackpad works right beside it, instead of the dial claiming the whole strip along its edge.

### Documentation

- What Edgepad uses and the user guide cover the new features.
- The docs page now states measured round trips, read from the app's own readout on one Android 13 phone and one Windows laptop: about 8 ms over USB, 15 ms over Wi-Fi and 36 ms over Bluetooth. No app change.

## [5.4.4] - 2026-12-17

No wire-protocol change: the protocol stays at version 6, and a 5.4.4 half works with a 5.4.3 half.

### Changed

- **Phone: Android 10 and 11 are supported.** The minimum is now Android 10 (API 29), down from Android 12 (API 31); the target stays 37. Every newer API call has a fallback, and on Android 10 and 11 Bluetooth uses the old install-time permission instead of the runtime one, with no location permission: Edgepad only lists paired devices and opens a socket to them. The home-screen widgets need Android 12 and are not offered on Android 10 and 11.

### Fixed

- **Phone: TalkBack reaches the keyboard's keys, the gamepad's buttons and the pieces of the layout editors.** They were drawn controls that TalkBack treated as hidden, so it skipped them. Each is now reported visible only while it is on screen.
- **Phone: Back in a shape's "What it runs" steps back one level**, as the arrow at the top does. It went straight to Shapes and threw the drawn shape away.
- **Phone: upright, the overlays no longer overlap by default.** Stats with its rings and legend ran into Network on a tall phone; the four default places are spread out.
- **Phone: overlay colours follow the trackpad's background, not the app's theme.** With the Light theme over a dark background they were drawn in the light-background colours, dim on near-black.
- **Phone: upright, the battery strip keeps the laptop and phone icons.** With both charging there was not room for everything, and the icons went first, leaving two percentages with nothing to tell them apart. The charge bolts now go first; the coloured fill still shows charging.
- **Phone: a saved laptop with a malformed address can no longer crash the app.** An address such as 256.1.1.1 was taken for a name to look up, and one with a colon or non-ASCII digits could crash it too; only a plain IPv4 or IPv6 address is kept. ([#129](https://github.com/akshit-bansal11/edgepad/issues/129))
- **Phone: Type text opens with the keyboard up in landscape.** It opened with the keyboard down, and the box had to be tapped first.
- **Phone: a refused shape's message no longer sits on the centre line.** The line now stops short of the text.
- **Phone: the layout editors lay out once when they open.** The canvas was placed below the top bar in a second pass.
- **Laptop: the volume dial follows a switch to headphones.** After the sound moved to another device, the dial kept showing the old one's level until the phone reconnected.
- **Laptop: a crash now logs what was thrown first**, on Windows and Linux, naming the cause inside a wrapper exception. The rare Windows crash of 4 December left nothing in the log; the next one will name its cause.
- **Website: a security update to a build tool** (semver 7.8.6).
- **Laptop (Windows):** Send to with only refused files (a folder, an empty file, one over 2 GB) while Edgepad is running now says why nothing was sent.
- **Phone:** clipboard images from the laptop keep arriving on a long Stay-connected link, instead of stopping after about 64.
- **Phone:** a laptop whose discovery lookup failed once shows up again without restarting the scan; scanning a QR code no longer stalls the screen; the air mouse releases its sensors when the gyroscope is missing; an interrupted camera request is no longer reported as denied; a failed Forget says so.
- **Windows:** "Send to Edgepad" with Edgepad closed, "Send file" with no phone, pairing with no network address, and a network switch that could not be saved now say why instead of doing nothing; a taken hotkey is announced to screen readers.
- **Windows:** the restart and shutdown countdown scales with the display and lays out right to left.
- **Windows:** a PIN file left empty by a power cut is treated as damaged instead of turning the PIN off; out-of-range key codes from the phone are dropped instead of reporting a false "Restart as administrator".
- **Linux:** a notification no longer renders markup from a phone's Bluetooth name; text typed by pasting is cleared from the clipboard when the old content could not be restored; an error while reading the active window no longer ends the app; the send-to-phone entry now lists in Open With.
- **Mac:** a second copy that cannot take over from the running one now says so and quits instead of starting beside it; VoiceOver reads the menu bar icon and a waiting question in the app's language.

## [5.4.3] - 2026-12-14

No wire-protocol change: the protocol stays at version 6, and a 5.4.3 half works with a 5.4.2 half.

### Fixed

- **Phone: leaving the trackpad mid-hold no longer risks a stuck mouse button on the laptop.** A press-and-hold or a region select still timing when the trackpad left the screen could fire after the drag had been released.
- **Phone: the opening animation follows Settings' Remove animations**, not only Android's own animation scale.
- **Phone: a screen that received a capture is no longer kept in memory after it closes.** The capture inbox held on to the first screen that set it up for as long as the app ran.
- **Phone: the QR scanner reuses one buffer for camera frames** instead of allocating a new one for every frame.
- **Linux: a second click on Install during a major update no longer starts a second install** into the same temporary files.
- **Windows, Mac and Linux: after the laptop app updates, Claude Code's copy of the Edgepad plugin updates too.** Claude Code runs the plugin from its own cached copy, which kept pointing at the old app after an update, so its hooks failed ("Stop hook failed") and phone approvals stopped working until the plugin was reinstalled by hand. When that update cannot run, for example with Claude Code missing or offline, Developers says so and the next start tries again.
- **Mac: adding a macro while the macro editor saves can no longer lose one of the two writes.**
- **Linux: two phones connecting at the same moment can no longer leave a power button (sleep, hibernate, restart, shut down) missing from one of them.**
- **Linux: when the system keyring restarts while Edgepad runs, the next read opens a fresh keyring session** instead of retrying the one the keyring now refuses.
- **Site: the protocol history** said 4.0.0 moved the protocol to version 6; it moved it to 5, and 5.0.0 moved it to 6.
- **Site: a failed copy says what to do on a phone.** "Copy failed. Select the text instead." sat in a hover tooltip, so a touch screen showed only a red icon; it now shows beside the button for the 4 seconds the error is up.
- **Phone and Mac: names you type stay as typed.** The keyboard no longer suggests or corrects a gamepad layout's name on the phone, and the Mac's macro editor no longer applies automatic spelling correction, text replacement or smart quotes to a macro's name, target, arguments or folder name. A curled quote broke a command, and a corrected name was changed without a word.
- **Phone: the gamepad no longer shows a controller as ready after reconnecting to a laptop that cannot offer one.** The last laptop's answer was kept across a reconnect; it is now cleared with the rest of the link's state, and every laptop that knows the gamepad sends it again after the handshake. ([#129](https://github.com/akshit-bansal11/edgepad/issues/129))
- **Phone: the layout list in the gamepad's options sheet no longer traps a drag.** With the phone sideways the sheet scrolls, and a drag that reached the end of the list stopped there; it now carries on and scrolls the sheet.

### Security

- **CI: the secret scan reads merge commits and every added line.** The history scan skipped merge commits, so a key added while resolving a merge conflict was never checked, and it skipped any added line starting with "++". ([#129](https://github.com/akshit-bansal11/edgepad/issues/129))

## [5.4.2] - 2026-12-14

No wire-protocol change: the protocol stays at version 6, and a 5.4.2 half works with a 5.4.1 half.

### Added

- **Phone: new overlay styles.** Clock, Stats, Network, AI usage, Now playing and Media buttons each have new styles. Every overlay can change its font, size, layout (one line or stacked), colours per part, and 12 or 24 hours where it shows a time.
- **Phone: overlays as home-screen widgets.** Clock, Stats, Network, AI usage, Now playing and Media buttons can each be placed on the home screen, with their own settings, apart from the trackpad's. Stats, Network and AI usage redraw at most every 5 seconds and never while the screen is off; the clock is Android's own.
- **Laptops: "Pair with a QR code" setting, off by default.** While it is off there is no **Pair a phone** item and the laptop refuses any QR pairing; turning it on shows the risks first. Phones already paired stay paired. Windows, Mac and Linux.
- **Laptops: the system's crash record goes into Edgepad's log.** On start, Windows copies its event-log entries for an Edgepad crash since the last start, the Mac its crash reports and Linux its `coredumpctl` record, so a log sent with a bug report shows the crash.

- **Phone: Copy crash log.** If Edgepad crashes, the last crash is kept on the phone and About Edgepad offers Copy crash log, so a bug report can carry what went wrong. Only the last crash is kept, at most 16,000 characters, in the app's private storage that backups skip; it is never sent anywhere, and the copy is marked sensitive so the clipboard sync to the laptop skips it.

### Changed

- **Phone: the old Now playing home-screen widget becomes the Now playing overlay widget.** Copies already placed switch to the new look on update; its media keys moved to the new Media buttons widget.
- **Phone: on a fresh install, the overlays start in new places** so the new, larger Stats and AI usage styles do not overlap. Overlays already placed stay where they are.

### Fixed

- **Phone: Edgepad no longer crashes every time it opens after Android rebuilds its screen** (a rotation, a theme change). The page-change animation kept the old screen and tried to finish its animations once it was gone. ([#187](https://github.com/akshit-bansal11/edgepad/issues/187))
- **Phone: the AI usage overlay shows one row for a laptop that reports only a weekly limit**, not the week twice with a dash.
- **Phone: Settings › Laptops opens the Devices page with a way back.**
- **Phone: the Dial feel preview shows the laptop's real volume**, not 50, and its frame reaches its corners.
- **Phone: each Widgets switch and Presenter's Size row has its own icon.**
- **Phone: with the screen off, Edgepad no longer connects and drops again every few minutes**, which showed the laptop's connected popup each time. A lost laptop is won back when the screen turns on.
- **Phone: turning Stay connected on restarts a reconnect that had given up**, and a file that cannot be written leaves no empty entry in the gallery.
- **Windows: VLC's play/pause icon follows a press on the phone at once**, instead of a second or two later.

- **Laptops: a pairing that cannot be trusted no longer leaves its key behind.** When the trusted-phones file could not be written at the end of a network pairing, the pairing key stayed saved, so the phone kept resuming with a pairing the laptop never trusted. The key is now removed again. Windows, Linux and Mac.
- **Received files can no longer be named after the rest of Windows' device names.** `COM¹` to `COM³`, `LPT¹` to `LPT³`, `CONIN$` and `CONOUT$` are refused like `CON` and `COM1` already were, on the phone and on every laptop.
- **Windows and Linux: the file-transfer socket carries only transfers, as the protocol says.** A device id sent on it was taken as the pairing's device id; it now closes that socket like any other frame that does not belong there. The Mac already did this.
- **Laptops: a pairing confirmation that is cut short counts as a failed pairing.** It used to end the pairing without counting, so a phone could keep trying past the five-failure lock. Windows, Linux and Mac.
- **Windows and Linux: the cap on unanswered connections counts a phone the way the pairing lock does.** An IPv6 link-local phone seen on two adapters was two hosts to the cap and one to the lock; it is now one to both.
- **Docs:** the user guide says the optional ViGEmBus gamepad driver is end-of-life: its author retired it in 2023.
- **Docs:** the protocol's pairing lockout says what the laptops do: five failures lock the host that made them, and twenty from all hosts together lock everyone. It used to say five from anyone locked everyone.
- **Site:** tab panels show the focus ring again for keyboard users; brand names and inline code are marked not to be machine-translated; page titles use a colon instead of a dash.
- **Site:** no em dashes in the page copy; the demo video, poster and captions have versioned names and are cached for a year, and the old addresses redirect to them.
- **CI:** the Claude TL;DR comment works again on pull requests from this repository. GitHub now blocks its old `pull_request_target` trigger on public repositories by default, and every run since 2026-12-03 failed at startup.

### Security

- **Mac: a link icon is fetched from the address that passed the public-address check.** The fetch used to look the site's name up again, so a name that changed its answer could point it at a private address; it now dials the checked address and verifies the certificate for the name.
- **Phone: a forged QR code can no longer replace a paired laptop's key** by listing its own address ahead of the real one.
- **Windows: the crash-record reader runs `wevtutil.exe` from the Windows system folder**, never a copy beside `Edgepad.exe`.
- **Laptops: a wrong QR proof no longer uses up the pairing code.** Any device on the network could send a bad proof while **Pair a phone** was open and close the window before the owner's phone scanned it. Now only a right proof spends the code; wrong ones are refused and still count toward the pairing lock. Windows, Linux and Mac.
- **CI:** every Claude workflow runs Haiku; write permissions are granted per job instead of per workflow; the release `publish` and `ci-ok` jobs have timeouts; the site deploy runs in the Production environment; the site gate fails on high or critical npm advisories.
- **CI:** the secret scan also reads every line ever committed, so a secret deleted later still fails the gate; a release checks its own build attestation before publishing.

## [5.4.1] - 2026-12-06

No wire-protocol change: the protocol stays at version 6, and a 5.4.1 half works with a 5.4.0 half.

### Added

- **Email support:** support@getedgepad.com, under Settings › Guide & help on the phone, in the Settings menu of the Windows tray, the Mac menu bar and the Linux tray, in the site footer and in the README.
- **Site: `/.well-known/security.txt`** names the support address and the GitHub advisory form for reporting a security hole.

### Changed

- **Phone: the AI usage overlay shows the week and when each limit resets.** Every style draws the shortest window and the week side by side or one over the other, each with "Resets in …" under it, counting down with the minute.
- **Phone: Stats is one page.** The Network page is gone. A **Test speed** button sits beside the download and upload speeds, and the result appears under them. The phone no longer watches its own Wi-Fi link for that page.
- **Phone: one permission fewer.** Edgepad no longer asks Android for Wi-Fi state (`ACCESS_WIFI_STATE`); only the old Network page read it, and the Data uses page no longer lists it.

### Fixed

- **Windows: network speeds read 0 KB/s** on the overlay and in Stats, and the connection read Not connected. The adapter list never loaded because its "never read" time overflowed.

## [5.4.0] - 2026-12-05

No wire-protocol change: the protocol stays at version 6, so a 5.4.0 half still connects to a 5.3.x half. The new features below need both halves on 5.4.0.

### Added

- **Macros that press a shortcut, type text or run a command.** Beside opening an app, file, folder or link, a macro can now press a key combination you record, type a text you write, or run a command line such as `pwsh` as the Windows Run box would. The phone only runs the macro; the keys, the text and the command stay on the laptop. The protocol id is TEXT 44 (MACRO_INFO) with the feature token `macrofolders`.
- **Macro folders and scenes.** Group macros into up to 12 folders in the laptop's macro editor; the phone's Macros page shows a chip per folder. A folder can be a scene: one tap opens or brings forward every app in it, 1.5 s apart, and can close the other scenes' apps first. The protocol ids are TEXT 45 (MACRO_FOLDERS) and TEXT 46 (SCENE_RUN). The cap stays 15 macros.
- **Laptop: web macros show the site's own icon,** fetched once and kept beside the macro list.
- **Phone: swipe between players.** With more than one player open on the laptop, swipe the media card to show the next or previous one, with its album art: each player is a card of its own that slides in beside the last, with no swipe past the first or the last, and arrows at its left and right sides, shown in the Overlays layout too, point each way there is another. A player that starts playing slides in the same way. Covers are kept on the phone, so switching back shows one at once, and a cover is drawn on its own with rounded corners, the grey tile only behind logos. Your choice holds until another player starts playing. The protocol ids are TEXT 47 (MEDIA_PLAYERS) and TEXT 48 (MEDIA_SWITCH) with the feature token `mediaswitch`. Windows shows VLC's album art.
- **Phone: a home-screen media widget,** 4 × 1: what plays on the laptop and its media keys.
- **Annotate: eraser and laser pen.** The eraser removes every stroke it touches, and Undo brings them back. The laser pen draws a glowing red line that fades about a second after you lift your finger. The laser has five sizes and a white core with a red glow. The protocol ids are ACTION 39 (TOOL_ERASER) and ACTION 14 (TOOL_LASER_PEN) with the feature token `annotate2`.
- **Annotate: the laptop's screen behind your drawing.** The phone can show a still picture of the laptop's screen under the canvas, your ink included. The protocol ids are ACTION 15 and BLOB kind 8 (SCREEN_PEEK) with the feature token `screenpeek`; a Mac needs the Screen Recording permission.
- **Pair by QR code.** The laptop's **Pair a phone** shows a QR code for two minutes; on the phone, **Devices › Scan QR** reads it and pairs without typing a code. The code can be used once. Typing the six digits still works. The feature token is `qrpair`; see [Pairing by QR code](docs/PROTOCOL.md#pairing-by-qr-code).
- **Windows and Linux: a recordable clipboard history shortcut,** Win+Alt+V by default, and a redesigned clipboard panel.

### Changed

- **Phone: the Annotate toolbar** has the eraser, the laser pen and a size slider, and its settings moved into **More**.
- **Phone: the progress line has a dot,** and only the dot seeks: drag it to move through the track, so a swipe across the card never seeks by mistake.
- **Phone: overlays go anywhere,** over the dials and the top buttons too, and down to the bottom edge of the screen. On the surface an overlay sits behind the dials, the top buttons and the battery, which keep their touches.
- **Windows: the macro editor's Kind and Folder pickers** match the other fields, and a web macro shows its site's icon in the list.

### Fixed

- **Laptop: the last AI usage report of a burst is no longer dropped,** so the AI page shows the latest numbers.

## [5.3.1] - 2026-12-04

No wire-protocol change: the protocol stays at version 6, so a 5.3.1 half still connects to a 5.3.0 or 5.2.x half.

### Added

- **Phone: Overlays.** The widgets and the media pieces are now one group, Overlays, with a switch each and one layout editor. Hold an overlay and let go for its side panel: size from 50% to 150%, a style slider with a live preview (64 styles: Clock 12, Stats 12, Network 10, Now playing 10, Media buttons 10, AI 10), and a switch for each part you can hide. Now playing and the media buttons can be switched off.
- **Phone: seek back and seek forward buttons.** With Seek buttons on in the Overlays layout, the media row is seek back, previous, play/pause, next and seek forward; each seek button shows its seconds. Previous and next always change track again.
- **Phone: a sound for a hold.** With Sounds on, a hold that becomes a drag or a shape plays its own short sound beside the buzz.
- **Phone: the Overlays layout shows the whole surface,** full screen with the back and options buttons in the corners: the battery, the four top buttons and every overlay where the surface puts them, so overlaps show.

### Changed

- **Phone: the Trackpad page** has pointer speed, scroll speed and natural scrolling in one full-width card, then 3-finger and 4-finger tabs. Each gesture shows a small drawing, and its actions open in a list you can search. The row that opens it is named Trackpad, not Pointer speed.
- **Phone: pages slide in and out as on a Samsung phone** (AndroidX Transition, 400 ms). Reduce motion is now **Remove animations**, which turns every animation off.
- **Phone: the hidden-dials pill says Show dials** and sits under the top buttons, clear of the widgets and the media.
- **Phone: the layout options sheet is bigger,** and the seconds sliders move in steps of 5.
- **Phone: Display settings has one Overlays row** instead of Widgets and Media layout.
- **Phone: the Network overlay's upload is amber** in every style; download stays teal.
- **Phone: the layout editor places overlays where the surface does.** Both keep an overlay clear of the gesture bar by the same rule, so an overlay at the bottom no longer shows lower in the editor than on the surface. A media piece saved below that line now sits on it.
- **Phone: editor options use the settings gear.**

### Fixed

- **Windows: pausing VLC from the phone no longer crashes VLC.** Edgepad sent VLC 3.0.24 a media command it dies on; it now sends VLC's own Space, N and P keys.
- **Laptop: a paused player keeps the media card.** Pausing VLC from the phone, or opening it, could empty the card or hand it to another paused player whose window was on top; the card now stays on the player it showed, so Play reaches it.

## [5.3.0] - 2026-12-03

No wire-protocol change: the protocol stays at version 6, so a 5.3.0 half still connects to a 5.2.x half. The new features below need both halves on 5.3.0.

### Added

- **Back and Forward from the phone.** A gesture can now run Back and Forward on the laptop, where they work as the mouse's side buttons. Windows, Mac and Linux laptops on 5.3.0 support it. The protocol ids are ACTION 12 and 13 (NAV_BACK, NAV_FORWARD) with the feature token `navkeys`.
- **Skip by seconds.** The skip back and skip forward buttons on the home screen can jump by seconds in what the laptop is playing (Windows, Linux, and Music or Spotify on a Mac). It is off until you switch it on in Media layout, where it is 10 and 30 seconds by default and 5 to 120 when you change it. The protocol id is TEXT 42 (MEDIA_SEEK) with the feature token `seek`.
- **Phone: Settings is a hierarchy, and every row has its own coloured icon.** It opens on what is connected, how (Wi-Fi, USB or Bluetooth) and the round trip the app itself measured, then groups the rest as Devices and Connection; Screens, Appearance and Feedback & input; and Guide & help (with a Discord row), Advanced and About. Updates, What's new, Data uses, Licences and a Source code row are under About. Screens lists Trackpad, Controls, Keyboard, Gamepad, Macros, Capture and Presenter, each page named as its row, and the Trackpad page puts the dials and the display on pages of their own. No setting was removed.
- **Phone: a Reduce motion switch** under Feedback & input. With it on, every page change is a short fade.
- **Phone: tap the hidden pill to bring the dials back.** The Presenter volume keys can be turned off.
- **Phone: Settings › Trackpad › One-finger hold** chooses what a one-finger hold does, Drag or Draw a shape. A one-finger hold still drags by default.

### Changed

- **Phone: tap, then press and hold always drags,** whether or not a plain hold draws shapes.
- **Mac: the phone's Notifications control opens Notification Center** (fn+N). It did nothing before.
- **Phone: Devices is clearer.** A failed laptop says why, Connect is the main button, and the empty list tells you what to do.
- **Phone: every settings page has the same large title and spacing,** the Guide's page changes are calmer, and the hub, Controls popup, keyboard, macro, gamepad, Presenter, Annotate, Clipboard and Stats screens are tidier: clearer labels, bigger page dots, a Done button in editors, and a confirm before Restart, Shut down and deleting a layout.
- **Phone: one wording per idea, in all 14 languages** (Portrait and Landscape, Try again, Reconnect automatically, plain apostrophes), and clearer names: "Default" background, "Pointer speed", "Black out after 10 seconds idle".
- **Phone: the colour picker shows each colour once and no longer cuts off its last swatch,** and the layout editors no longer sit under their header.
- **Phone: the AI page, widget names, token counts and duplicate session names are clearer,** and the Air mouse switch has a one-line hint.
- **Windows: the tray menu is tidier.** Restart as administrator appears only after input was refused, every row has its own icon and access key, and the header says the state once.
- **Windows: the Security window fits small screens** and scrolls the phone list; Bluetooth phones no longer show as an address.
- **Mac: Restart and Shut down ask for the Automation permission** the first time the phone uses them, and the countdown message is translated. If Automation is refused, the phone says Restart and Shut down need permission.
- **Mac and Linux accept phones from local networks only,** as Windows already did, and one busy device on the network can no longer keep your phone from connecting. A VPN or tunnel adapter that is up counts as a local network, and on Windows and Linux so does all of Tailscale, so phones can still connect through it. A Mac cannot tell Tailscale's adapter from a carrier's, so there only the adapter's own range counts. An adapter that is switched off no longer counts, and a laptop that cannot read its network adapters refuses Wi-Fi and USB connections until it can.
- **Laptop: pairing keys are encrypted, except on Linux with no keyring or a locked one.** On Windows they are sealed for your account, on a Mac they are in the Keychain, and on Linux they are encrypted with a key kept in the desktop's keyring (GNOME Keyring or KWallet); with no keyring, or while it is locked, they are stored unencrypted, in a file only your account can open, and sealed once the keyring works. A phone that is reinstalled or paired again replaces its old pairing, and a pairing made by an older phone app is removed after 30 days unused. While a Linux keyring is locked, its phones are asked to try again later, not to pair again. The Mac may ask for the login password once after an update. Going back to 5.2.9 forgets the Wi-Fi and USB pairings: the phones pair again.
- **Laptop: when it cannot open a phone's stored pairing key, it says so once:** "<phone> has to pair again. Pair it from the phone."
- **Phone: each laptop gets a different device id,** so one laptop cannot track the phone at another or use the id there. The protocol id is TEXT 43 (DEVICE_ID).
- **Mac and Linux: the now-playing card follows the Windows rule.** Whatever is playing wins; a lone open player stays on the card, even paused and even on Wayland, where no window is known to be in front; with several open and none playing, the one in front shows, otherwise nothing.

### Fixed

- **Linux: forgetting a Wi-Fi or USB phone now really forgets it,** and each phone is listed once.
- **Linux: a long phone name with an emoji no longer breaks the tray tooltip.**
- **Windows: Edgepad logs startup facts** and, if it cannot start, shows one message with the log path.
- **Windows: Clipboard history and the Wi-Fi rows update as soon as their switch flips.**
- **Windows: Edgepad looks for VLC every 5 seconds, not every second, while VLC is closed,** and looks at the front window only while a media player is open.
- **Mac: Sleep no longer reports success when it could not start.**
- **Mac: a phone connecting over Wi-Fi or USB is no longer turned away after pairing.** The Mac lost the phone's first message when it came a moment after the pairing finished, and closed the link 10 seconds later.
- **Mac: on first start, Wi-Fi and USB phones can connect before the Bluetooth question is answered.** The Mac used to wait for that answer before it listened for them.

### Security

- **Mac and Linux accept local networks only, and pairing keys are encrypted** on Windows and in the Keychain on a Mac (both described under Changed). The website deploy workflow keeps its secrets to the one step that uses them.

## [5.2.9] - 2026-12-02

### Changed

- **Website dependencies.** React and React DOM 19.3.1 (with @types/react 19.3.3), Tailwind CSS and its PostCSS plugin 4.3.5, tailwind-merge 3.7.1, Biome 2.6.9 and @types/node 26.6.11, in one update. minimatch moves to 11.0.10, which closes two security alerts in the lint tooling (a slow-pattern regression and an `escape()` flaw); neither is shipped to users. The site's script hashes in `vercel.json` are regenerated for the new build. No change to the apps.

## [5.2.8] - 2026-12-02

### Changed

- **Dependencies.** The .NET SDK moves to 11.0.100 and Avalonia to 12.2.1 (Avalonia.Desktop and Avalonia.Themes.Fluent with it); Avalonia 12.2.1 still ships SkiaSharp 3.119.4, so Svg.Skia stays at 5.1.1. The lock files are regenerated for both.

### Fixed

- **Laptop (Windows): the two custom controls in the For developers window share one focus redraw** instead of two identical copies of it.
- **Phone: the Rows setting's doc comments say what the code does** (a crowded row takes more rows, not fewer).

## [5.2.7] - 2026-12-02

### Changed

- **Dependencies.** xunit.v3 4.0.3, NAudio.Wasapi 3.3.0, System.Management 11.0.0, the .NET SDK 11.0.100, Gradle 9.9.3, the Android Gradle plugin 9.5.3, and the website's lucide-react, motion, @radix-ui/react-tabs, postcss and cross-spawn. The GitHub Actions in the workflows move to their latest releases.

### Added

- **Phone: rows on the Controls page.** A Rows slider beside Controls per page holds a page to 1 to 6 rows (Auto lets the page choose, as before): 9 tiles on 3 rows make a 3 by 3 grid, on 1 row they sit side by side. A row too crowded to tap takes another row (issue #104).

### Fixed

- **Website: the release script hashes in `vercel.json` are refreshed.**
- **Laptop (Linux): a slow read no longer undoes a Connect or Disconnect** in the For developers window; the row keeps the state the switch just set.

### Removed

- **Laptop: two unused `Close` methods on the Developers window (Linux and macOS), and a redundant check on Windows.**

## [5.2.6] - 2026-11-30

### Added

- **Phone: What's new.** After an update, the first time the surface opens, a small sheet lists what the new version brings. A fresh install does not show it.
- **Website and README: Featured on the WINchester Channel.** A link to the video "I turned my phone into a full-function mouse!" joins the Featured on lines.
- **Phone: dial direction.** Dial feel has a Simple direction switch (right or up raises, on every edge) and a Reverse switch for each dial in a corner. Off, dials turn clockwise as before.
- **Phone: Shapes can start from a one-finger hold.** A switch under Shapes, off by default, makes one finger held still arm a stroke instead of gripping the button. Capture's region select is not affected.

### Fixed

- **Laptop: unnamed phone and Linux messages in your language.** A phone with no name shows as "a phone" in your language, and the Linux app's start-up and permission messages are translated too.
- **Phone: Controls tiles stay centred.** A page with fewer tiles than the others groups them in the middle, up and down as well as across.
- **Phone: settings opened from the surface start at the top,** and the Corners summary may wrap to two lines instead of being cut short.
- **Code: Page.kt and the Windows tray are split into smaller files,** with no change in behaviour.
- **The Discord invite link is the new one** in the README, the website, the phone app and the laptop tray menu.
- **Tests: the shared and Windows tests no longer depend on the desktop's language.** They run in the invariant culture, as the Linux tests already did, so a French desktop sees no failures (issue #126).
- **Phone: Hide dials and Hide media are two switches.** The now-playing pill can go without the dials, and the crossed-out eye that marks a hidden surface sits in the middle of the screen instead of under the lock button.
- **Laptop (Windows): the now-playing card no longer flips between two idle players.** Whatever is playing wins; a lone open player stays on the card; with several open and none playing, the one in front shows, otherwise nothing. VLC's playing reading now needs two agreeing looks.
- **Phone: a dial with no number shows a larger, bolder label.** Scroll, Tabs, Apps and the others that show only a name were hard to read at the size made for a name over a number; Volume, Zoom and the rest are unchanged.
- **Website: it follows every release by itself.** A published release now rebuilds the site, refreshes the script hashes in `vercel.json` and deploys it, and opens a PR that commits the refreshed hashes. Until now the download links named the previous version until someone rebuilt the site by hand.
- **Website: images, the demo video and the scripts are cached by the browser** instead of being fetched again on every visit.
- **Phone: TalkBack reads rows, chips and buttons as buttons.**
- **Phone: transfer notifications show on Android 12 and older,** where the notification permission does not exist and was treated as refused. One check now serves all four notifiers.
- **Phone and laptop: a file going out and a file coming in no longer share an id,** so a cancel or a pause cannot land on the wrong one. A begin with the id of a file already going the other way is answered BUSY.
- **Phone: resuming a part held no longer freezes the link.** The held bytes are read again off the link's reading thread, and the sender is told READY when that is done.
- **Phone: a Wi-Fi blip keeps the part of a file that was arriving,** instead of deleting it; the next send of the same file resumes from it.
- **Phone: Annotate keeps up with long drawings.** Strokes are cached up to a size, not a count of 200, so a long session no longer rebuilds every stroke on every frame.
- **Phone: Capture names lose invisible direction marks,** and the name of a laptop added by address is cut to 64 characters.
- **Laptop (Windows): Send to works for a second signed-in user,** and a Send to pipe that cannot be made no longer spins the processor. The Retry button on a failed transfer can be reached and pressed from the keyboard, and the result of a pairing is announced to a screen reader.
- **CI: the release checks the changelog before it asks for approval,** not after both approvals. The `@claude` workflow has a time limit and runs one at a time per issue, and an outsider's issue can no longer change build or release files.
- **Laptop: a stranger on the network can no longer lock you out of pairing.** Five failed pairings from one address lock that address, on the same 5-minute ladder as before; twenty failures from any addresses together still lock pairing for everyone, so guessing the code stays bounded however many addresses are used.
- **Phone: files go out in larger records.** Chunks sent on the second socket are gathered and written together instead of one record and one system call each, which is lighter on the phone's battery and processor. Nothing waits unsent: every pause and every wait pushes them out first.
- **Laptop: a received file named like a folder in the destination is saved under another name** instead of failing.
- **Mac: the update failure messages are translated** in all 14 languages.
- **Phone: Clear in the clipboard history asks first.** It removes every saved copy at once and could not be undone.
- **Phone: the two-tap reset says what the second tap does** to a screen reader, and the meters on Hub and System read their percentage in the phone's language.
- **Code: one shared RGB mask** instead of seven copies, and three functions only tests used are gone (the single-file send and its code table, and the carry check).
- **Laptop (Windows): an older Edgepad started by mistake no longer quits a newer one** and takes its place. The failed-send card also stays while the keyboard's focus is in it.
- **Phone: a frame that makes a handler throw ends that socket, not the process,** on the second socket and when a received capture is saved; and right-to-left languages get their padding on the correct side on five more screens, and the device menu says which device is chosen and closes with its page.
- **Code: shared pieces instead of copies.** One receiver for the laptop's labelled blobs (four sinks), one pacing rule for both senders, one size list for both layout editors, one foreground-window call on Windows, one culture pin for the tests, and one plugin test step for CI and the release.
- **Docs: SECURITY.md says the laptop apps download an update themselves** when you choose Update, and the bug template names the Mac and Linux logs.
- **Phone, light theme: the Hub's stat widgets are stronger.** Their coloured numbers read at about 2:1 against the light ground; they are drawn at near-full strength now. The dark theme is unchanged.
- **Phone: Back from the Laptops list returns to System settings** when you opened it from there. It left the app.
- **GitHub: the @claude workflow runs only for the owner, members and collaborators.** A comment from anyone else no longer starts a job that holds the Claude token.
- **Docs: CONTRIBUTING lists where releases deliberately differ from the team specs** (hand-written changelog, no staging step, one maintainer).
- **Laptop: the now-playing title drops a file extension.** A video playing in VLC showed "…mkv" at the end of its title; ".mkv", ".mp4", ".mp3" and the other common media extensions are cut, on Windows, Linux and macOS alike.
- **Phone: the floating-dials note sits under the Floating dials switch.** It stood under Hide dials and media, which it does not describe.
- **Website: HTTPS is pinned.** The site now sends a Strict-Transport-Security header (two years, subdomains included), so browsers stop trying plain HTTP after the first visit.
- **Phone: the Language list has a Cancel button.** It could only be left by picking a language or going back.
- **Phone: typed text no longer reaches the system log.** A frame the codec refused was logged whole, which printed what you typed. It now logs the frame's type only, and text and key frames hide their content.

## [5.2.5] - 2026-11-30

No wire-protocol change: the protocol stays at version 6, and a 5.2.5 half works with a 5.2.4 half.

### Removed

- **The Git screen is removed.** The phone no longer lists repositories, issues and pull requests from GitHub, GitLab, Gitea/Forgejo/Codeberg, Bitbucket and Gitee, and the laptop apps no longer sign in to any of them. The For developers window lists only the AI tools, and the Developer tile on the phone opens the AI screen.
- **The weather widget is removed.** The trackpad no longer draws weather, and the laptop apps no longer contact open-meteo.com. The city setting is gone from the Integrations window.
- **Old sign-ins are deleted, once.** On first start, each laptop app deletes the Git sign-ins and tokens an earlier version stored, and the saved weather city and Git settings. A locked Linux keyring may keep an old item; it is never read again.
- **No wire-protocol change.** The protocol stays at version 6, and older and newer halves keep working together. The removed ids stay reserved and are never reused: TEXT 35 and 38, BLOB kind 7, the weather and Git FEATURE tokens, and DASH_WATCH bits 2 and 4. A half that receives one ignores it.
- **The phone's saved widgets and Controls order carry over.** A saved weather widget is ignored.

### Fixed

- **Laptop (Windows): the now-playing card follows VLC when it plays and another player (Spotify) is open but paused.**
- **Laptop (Windows): the media card shows the player's own icon** instead of a stale browser picture. VLC's icon was filed under another name than the card looks it up by.
- **Phone: no progress line on a card without a timeline** (VLC, a stream); it had a thumb that did nothing.
- **Phone: the media card shows the icon of the app playing, whatever name the laptop filed it under**, and drops it when another app takes over. Arc, Zen, Chromium, LibreWolf, Waterfox, Thorium and Yandex count as browsers (a browser shows the media artwork or the site's logo, never its own icon).
- **Phone: the battery row and the button row stay below a camera notch** upright, on phones whose window does not report it.
- **Phone: the Discord icon shows on the opening screen** on Android 13 and older.
- **Phone: sideways, "Tap anywhere to continue" no longer sits on the Discord button** on the opening screen.
- **Linux: the tests pass on a desktop in another language** (they ran in the desktop's language and looked for English words). Reported by a French user, #126.
- **Laptop: a Check for updates now row** in the tray menu under Settings, beside the daily switch. It always answers: the update, "up to date", or that the check could not be made. It also offers an update you skipped or put off.
- **Laptop: the tray menu header shows the Edgepad logo** where a generic phone shape stood.
- **Phone: sideways, the Corners page draws a sideways phone**, so the lit edge shows the corner the dial is on.

## [5.2.4] - 2026-11-29

No wire-protocol change: the protocol stays at version 6, and a 5.2.4 half works with a 5.2.3 half.

### Added

- **Discord links.** The README, the website (header, footer and home page), the phone's opening screen and the laptop's tray menu under Settings now link to the Edgepad Discord server. What Edgepad uses lists discord.gg, which your browser opens only when you tap a link.

### Fixed

- **Phone: page titles stay clear of the camera notch on Android 14 and older**, upright. 5.2.3's fix only reached Android 15 and newer.
- **Phone: with eight split dials, the bottom labels no longer sit on the play buttons.** They move out toward the corners, as the top ones do.

## [5.2.3] - 2026-11-29

No wire-protocol change: the protocol stays at version 6, and a 5.2.3 half works with a 5.2.2 half.

### Fixed

- **Phone: Haptic feedback buzzes again, even with the phone's own touch vibration off.** Edgepad's switch now decides, and it covers every buzz: trackpad holds, dials, keys, the gamepad, the deck and the PIN. Phones with a plain vibration motor get a pulse long enough to feel.
- **Phone: Sounds play at the Media volume.** They used to follow the System volume, which many phones keep at 0. Taps, buttons and dial steps now share one small tick. Silent and vibrate modes still mute them.
- **Phone: trackpad taps and the surface buttons click** with Sounds on.
- **Phone: switching a laptop between Bluetooth and Wi-Fi works without disconnecting first.** The old link closes before the new one opens, and if the new one fails the phone goes back to the old one.
- **Phone: page titles stay clear of the camera notch** when the phone is upright.
- **Laptop: quitting no longer crashes** on Windows.
- **Laptop: updates show "Checking…" until the download starts**, then a real percentage, or megabytes when the size is unknown, instead of sitting at 0%.
- **Laptop: quitting during an update download asks first.** Quit anyway cancels the download and removes the half-downloaded file.

## [5.2.2] - 2026-11-29

No wire-protocol break: the protocol stays at version 6. The one new id pair (the open-apps list for app profiles) is additive, so a 5.2.2 half works with a 5.2.1 half; the phone then keeps "Add the app in front".

### Added

- **Phone: Accessibility page** in Settings, with Sounds, Haptic feedback, Air mouse and Show gesture hints in one place. Your earlier choices carry over.
- **Phone: Sounds**, off by default. Taps play Android's own click and each dial step plays a small tick, never faster than a steady rate. Silent mode always wins, and nothing loads while Sounds is off.
- **Phone: a buzz and a ring when a hold kicks in**: one ring when one finger starts a drag, two when two fingers start a shape. Under reduced motion the ring does not animate.
- **App profiles: pick from the apps open on the laptop** and your macro apps. On Linux this needs X11, as app profiles always have.
- **Mac: the right logo for streaming in Chrome, Safari, Edge, Brave and Arc.** macOS asks once per browser whether Edgepad may read the front tab. Only the service's name reaches the phone, never the page's title or address, and Music or Spotify always comes first. If you say no, no media card is shown.

### Changed

- **Controls popup never scrolls.** Tiles grow or shrink to fit the controls per page, and the icon size is a slider from 30% to 80% of the tile (Small, Medium and Large carry over as 40%, 50% and 65%). The 13 icons are redrawn on one grid: white outlines with one blue detail.
- **Settings no longer lists the screens.** Each screen's settings open from its own gear; Capture gained one.
- **Surface settings: the inner "Surface" section is now "Display"** (#110, contributed by @ZiadtahaM in #123).
- **Corners: each row shows a small phone with the dial's spot in blue**, for 4 dials and all 8 split positions.
- **App profiles need 4 dials.** With 8 dials they are off and a small notice says so. The 4-dial and 8-dial layouts are kept apart; the first switch to 8 fills the new dials with the first unused ones.
- **Dial feel: per-dial speeds sit behind an "Each dial" switch**, on if any dial already had its own speed.
- **Shapes: "What it runs" is grouped** into Mouse, Media, System, Screens and Macros. Save and Redraw stay at the bottom right.
- **Look: one card per section**, the pattern switch spans the width, and the preview sits beside the settings when sideways and above them when upright.
- **What Edgepad uses: sections fold**, all closed at first, and TalkBack says whether each is open.
- **Fewer grey explanation lines** (#106). The explanations moved to the website docs, whose search now forgives typos and suggests as you type (#113). Notes on permissions and on what leaves your phone stay in the app. "Show all paired devices" is now "Show all".

### Fixed

- **Wrong media logo for a site in a browser**: Netflix's logo while Prime Video played, or Chrome's icon on Instagram. The laptop now reads the window that is playing, knows Instagram, Facebook, LinkedIn, X and Sky, maps desktop apps such as Prime Video for Windows, and a site with no logo shows a plain music symbol instead of the browser's icon. Windows and Linux; Mac as above.
- **The opening animation is no longer cut short** on the first open after an update (#108).
- **Capture's title no longer sits under the camera hole** when upright (#104).
- **Settings keep their scroll position** when you go into a page and back (#104).
- **Switching a laptop between Bluetooth and Wi-Fi** no longer shows Reconnecting.

## [5.2.1] - 2026-11-28

No wire-protocol change: the protocol stays at version 6, and only the laptop apps change. A 5.2.0 phone works with a 5.2.1 laptop.

### Fixed

- **Laptop: updating from the tray works again.** Clicking Install could do nothing at all: the download showed no progress, had no time limit, and an unexpected error was dropped without a word. The update row now reads "Downloading … n%" while it works, gives up after 20 minutes, and says so when an update could not be installed. Windows, Linux and Mac.
- **Laptop: one update menu.** Install, Later and Skip this version sit in one submenu under the update row instead of three separate rows.
- **Windows: no error at every shutdown.** Closing Edgepad no longer logs a disposed-token error, which also ran during an update's hand-over.

## [5.2.0] - 2026-11-27

No wire-protocol break: the protocol stays at version 6, and the new ids are additive, so a 5.2.0 half works with a 5.1.x half. A 5.1 phone loses nothing but the removed Sleep when this ends row.

### Added

- **Phone: Power.** A Power page in the Controls popup acts on the laptop: **Lock**, **Sleep**, **Hibernate**, **Restart** and **Shut down**. Restart and Shut down start a 60 second countdown that you can cancel on the phone or the laptop. Each laptop shows only what it can do: Windows offers Hibernate only when hibernation is on, the Mac has no Hibernate, and Linux offers only what logind allows without a password.
- **Automatic profiles.** The dials follow the kind of app in front: media, timeline or browser. The laptop sends only the kind, never a window title. Your own app profiles win over Automatic. On Linux only under X11; on the Mac, media is detected only for Music and Spotify.
- **Phone: Controls settings.** A gear in the Controls popup opens a settings page for icon size (Small, Medium or Large), labels on or off, and controls per page (2 to 12), with paging when the tiles do not fit on one page. The popup is larger.
- **Phone: Presenter and Capture settings pages**, with Laser size and Show trail on one, and To phone, pen colour, width and opacity on the other.

### Changed

- **Settings is regrouped.** Global Settings holds only app-wide settings: Connection, Screens, Appearance, Help & about, and Advanced. Each screen's settings live on that screen's page. Surface settings are grouped into Dials, Trackpad and Surface, and Air mouse moved to Trackpad. Nothing was removed.
- **App profiles are on by default.** A setting you turned off stays off.
- **Mac Automation text** now covers sleep, restart and shut down from the phone.

### Removed

- **Phone: Sleep when this ends.** Replaced by Power, which acts when you tap it instead of when the media ends.

### Fixed

- **App profiles: "Add the app in front" stayed disabled** when no profile existed yet.
- **App profiles: the Profiles screen did not refresh** after a change.

## [5.1.0] - 2026-11-24

No wire-protocol change: the protocol stays at version 6, so a 5.1.0 half works with a 5.0.x half.

### Added

- **Phone: drag with the air mouse, with one thumb** (issue #75). With Air mouse on, the trackpad screen shows only the pad, a small "Air mouse · Off" pill at the top, and two drag buttons, **Left** and **Right**. Hold a button and tilt to drag a window, file or icon; lift your thumb to drop. Upright, the two buttons sit side by side along the bottom edge. Sideways, they are a strip down the right edge. A finger resting elsewhere on the pad still only aims, and taps still click. The button is also let go when the app loses focus, the screen changes, the touch is cancelled or the pad is locked.
- **Phone: Air mouse hides the rest of the surface.** The corner dials, the top row, the media block and the widgets step aside while it is on. Tap the pill to turn Air mouse off and bring them back.
- **Phone: an opening screen** on first launch and once after each update. A near-black ground with the trackpad's thin grid, the logo popping in, the name, the version and a GitHub button. Tap anywhere, or Back, to continue. Every other launch goes straight in.
- **Phone: the logo animates on the launch splash.**
- **Windows, Mac and Linux: the logo pops in at the top of the pairing window.**
- **Logo animation files** in `assets/brand/edgepad/motion/`: a short pop and a longer dial turn, each as an animated SVG, MP4 and GIF, light and dark. `scripts/logo-motion.ps1` writes them from the same geometry as the logo.

## [5.0.1] - 2026-11-24

No wire-protocol change: the protocol stays at version 6, so a 5.0.1 half works with a 5.0.0 half.

### Changed

- **A rebuilt logo on every app.** The mark is drawn from computed geometry: it spans exactly 90 degrees, its five ticks sit 22.5 degrees apart and are all the same width, the centre tick is 20% longer than the four around it, and the arc is a true quarter circle. It is on the phone's launcher icon (themed icons included) and its own screens, the Windows exe and tray icons, the Mac app and menu-bar icons, and the Linux app and tray icons. One script, `scripts/logo.ps1`, writes every copy.
- **Website and README:** the README opens with the new wordmark, the website header shows the logo beside the name, and the favicon, touch icon and link previews use the new logo. The README, the user guide and the website now describe 5.0.

### Fixed

- **Mac: the menu-bar icon's arc bulged the wrong way,** about the wrong centre. It now curves round the dial's pivot, as in the app icon.

## [5.0.0] - 2026-11-23

Wire protocol 6. A 5.0 phone and a 4.x laptop (or the reverse) refuse each other at the handshake and say which side needs updating, so install the phone and the laptop from the same release. Windows needs nothing new installed or allowed. It has been tested on the owner's phone and Windows laptop through drafts 83 to 87. The Mac and Linux apps have passed CI only and have not been tried on a device.

### Added

- **Phone and laptops: send a file.** A file moves either way, up to 2 GB: from the phone with Controls › Send a file or Share, from Windows with the tray row and Send to, from the Mac with the menu row, Open With or a drop on the icon, from Linux with the tray row, `edgepad --send` and a Send to phone desktop entry. Names are made safe, the SHA-256 is checked, an interrupted transfer resumes, and one file moves at a time per direction. Over Wi-Fi or USB the bytes use a second socket that can only attach to a phone that is already connected.
- **Phone and Windows: send many files at once.** Phone: Send a file picks several, and the Android share sheet takes several. Windows: the tray's Send a file picks several, and Explorer's Send to takes several files. Linux: the picker takes several. Files go one after another. The phone shows a card with the file name, "2 of 5", a bar with percent and speed, and Cancel; at the end it says "Sent N files", or which files failed and why, with Try again, which re-sends only the failed ones. Windows shows the same as a toast near the tray. A failed file does not stop the rest; Cancel or a lost link does.
- **Phone and laptops: update in place.** The phone offers Later and Skip this version and posts a notice. Windows, Mac and Linux verify a signed list of file hashes before replacing themselves. The signing key is embedded; a build without one would open the release page instead. See `docs/UPDATES.md`.
- **Phone: Sleep when this ends.** Sleep or shut down the laptop when the current video or track ends, with a cancellable 60 second countdown on the laptop. Windows and Linux; the Mac gains it with its new now-playing support.
- **Phone: Quick Settings tile** and play/pause and volume buttons in the stay-connected notification.
- **Phone: clipboard history.** The last copies from the laptop and from this phone, each with where it came from (phone or laptop) and how long ago. Tap one to send it again. An empty list says Nothing copied yet.
- **Windows: clipboard panel.** Win+Alt+V opens Edgepad's clipboard panel: recent copies from the phone and the laptop, newest first. Click or Enter pastes into the app you were in; Ctrl+Enter sends the item to the phone; Esc closes. Also in the tray menu as Clipboard history. Text only, 25 items, kept in memory only, and only while Share clipboard is on. If another app owns Win+Alt+V, the tray row still opens the panel.
- **Phone: Presenter** with Next and Previous slide, and the volume keys stepping slides while the screen is open. The laser pad is always shown: Previous and Next are tall columns at the sides in landscape and a row below in portrait, and the laser switch is gone. Presenter settings hold a Laser size slider and Show trail. The **Laser pointer** draws a dot on the laptop and leaves nothing behind (Windows, Mac, Linux).
- **Phone and laptops: the laser.** A bright red dot with a glow. The size has three steps, 0.5, 0.75 and 1% of the screen height. With Show trail on, a smooth tail tapers over 250 ms. A watchdog on the laptop clears the dot if the link drops, so a dropped link never leaves a dot on screen. Both lasers take their size from PEN_WIDTH.
- **Phone: app profiles.** Dials and gestures switch with the app in front on the laptop. Off by default; the laptop sends the app only while it is on. Windows, Mac and Linux on X11.
- **Phone: Air mouse.** Tilt to move the pointer while a finger rests on the trackpad. It turns left and right in any grip (flat, held like a remote, upright) and stops the moment the finger lifts. A line under the switch says how to use it.
- **Phone: Floating dials** over other apps, with Android's draw-over-apps permission and Stay connected.
- **Phone: Show laptop notifications,** off by default on both sides. Linux only: Windows waits for a check of its notification listener, and macOS has no public API. Content is never logged.
- **Phone: the laptop's own details.** The real icon of what is playing (a browser shows its media artwork), the full title when the laptop cleaned it, the laptop's macro limit, whether it is recording, and why a feature is missing.
- **Windows: Restart as administrator** from the tray, so input reaches elevated windows.
- **Mac: now playing and position** for Music and Spotify, hold-off while the Mac is locked or switched to another user, and a copied screenshot is sent when Capture saves to the phone.
- **Mac and Linux: every language the phone has.** The menus and dialogs follow the system language in 14 languages; Arabic is right to left on Linux.
- **Linux: refresh-rate dial** (xrandr on X11, Mutter on Wayland GNOME), **arm64 archive** `Edgepad-<version>-linux-arm64.tar.gz`, and the same cleaned titles, media icons and capture fallback as Windows.
- **Site: docs search.**
- **Phone: Stats.** Controls › Stats has two pages, System and Network, and each has a device dropdown listing your laptops and this phone. System shows device info, processor, graphics card, memory and graphics memory, every disk with used and free space, and the battery with health and temperature (health on Windows only; Linux and Mac send both when the system reports them). Network shows current download and upload, ping and a speed test against Cloudflare, capped at 25 MB down and 10 MB up. The speed test runs only when you tap it. Turn on System stats in the laptop's Integrations window. Readings run only while the page or a widget is on show. A reading a laptop cannot give shows a dash. No page shows a Wi-Fi name.
- **Phone: trackpad widgets.** Clock, weather, system and network (and AI usage, once connected) can sit on the trackpad as a background that never takes a touch. Surface settings › Widgets. Weather uses Open-Meteo with a city you type on the laptop and nothing else.
- **Phone: a bigger Controls popup.** The heading "Controls" sits beside the edit pencil, and the icons are smaller. The top row is Controls, Type, Lock, Settings, in that order. The tiles fill the popup, as on the macro deck, and the switches under them (Hide dials and media, Black out when idle, Air mouse, Floating dials, Sleep when this ends) are one row of chips. Keyboard, Annotate, Clipboard and Presenter have clearer icons, and Send a file has its own paper plane instead of the Capture icon.
- **Phone: edit Controls.** The Edit chip under the tiles shows every tile; tap one to hide or show it, and drag to move it. Hidden tiles stay hidden until shown again.
- **Laptops: Integrations window** (tray › Integrations…, or the menu-bar item on the Mac), every switch off by default, with numbered steps for Claude Code, Codex and GitHub. Connect installs the Edgepad plugin that ships inside each release; it runs Edgepad itself, so nothing else needs installing. Codex asks you once to trust it in /hooks, and again after an update that changes its hooks, which Edgepad says in a notification.
- **Optional, for developers: AI and Git screens.** Off until connected in the Integrations window, and their tiles appear in Controls only after that. The AI page shows two blocks. Usage lists the limits the tools report: for Claude Code the 5 hour and weekly limits, a weekly limit for a model such as Fable, and credits; for Codex the 5 hour and weekly limits. Spend shows today, the last 7 days and the last 30 days, in tokens and estimated dollars ("at least" when a model has no published price). Each open session shows its context use. Claude Code, Codex, Gemini CLI and OpenCode sessions are supported. Their approval requests can be answered from a sheet over any screen, with the full command and Deny and Allow; no answer in 30 seconds, a cut-off request or any failure leaves the question in the terminal, and hidden or direction-changing characters are shown as <U+XXXX>. The Git page is read-only and lists repositories, issues and pull requests from GitHub (a read-only GitHub App with tokens that expire and renew), GitLab (a gitlab.com sign-in that renews itself, or a token for a self-hosted server), Gitea, Forgejo and Codeberg, Bitbucket and Gitee. A private repository shows only where the GitHub App is installed, and the page links to how to install it. The sign-in is stored encrypted on the laptop and never sent to the phone. Edgepad calls no write endpoint of any host.
- **Phone and laptops: What Edgepad uses.** A page that lists every permission the apps ask for and every network destination, with what each is for. The phone links it on first open and from Settings › About; the same content is in `docs/DATA-AND-PERMISSIONS.md`.
- **Phone: a language picker.** Settings › Language offers the app's 15 languages on Android 13 and later. Older phones follow the system language.
- **Phone: pen colour, width and opacity** in Settings › Capture & Annotate, as well as on the toolbar.
- **Phone: official logos** for GitLab and OpenCode; the other AI tools and Git hosts keep a letter tile until their marks are added.
- **Mac and Linux: the transfer card** has pause, stop and close, and shows sessions before the app opens.
- **Laptops: tray menu submenus,** and a decluttered For developers window.

### Changed

- **The website moved to https://getedgepad.com.** The Documentation links in every app, the Linux installer and the README point there, and the old address redirects to it.
- **Protocol 6.** New frames BULK_HELLO and XFER_BEGIN, XFER_CHUNK, XFER_END, XFER_STATUS (statuses 8 PAUSED and 9 RESUME let either end hold a transfer); ACTION 37, ACTION 38 (TOOL_LASER_TRAIL) and 60 to 62, CONTROL 10 to 14 (12 DASH_WATCH, 13 DEVELOPER, 14 SPEED_TEST), TEXT 21 to 38 (36 NET_INFO, 37 SPEED_RESULT, 38 GIT_OPEN) and BLOB kinds 4 to 7 (kind 7 is GIT, once GITHUB). TEXT 19 battery entries are now `kind:level:charging:health:temp:name`, with `-` for what a laptop cannot say. See `docs/PROTOCOL.md`.
- **Phone: motion that carries.** Presses answer within 160 ms, popovers and windows open from where they were opened within 300 ms, and a screen change takes at most 400 ms and carries across instead of cutting. The same tiers apply on Windows, Linux and the website.
- **Phone: the battery strip is an underline** instead of pills (design B). Usage rings are green, turn yellow from 50%, orange from 75% and red from 90%.
- **Phone: Capture's region is a plain drag (#75).** Point at one corner, tap Region, then drag on the trackpad to the opposite corner; no hold. Until that drag, taps send nothing on Windows and Mac, where a click ended the selection as a few pixels. On Windows, Record starts the same way. On the main trackpad a ring now fills while a finger holds still, and turns the accent colour when the drag starts. During the drag the pointer's reach scales with the laptop's screen, so two thirds of the pad crosses a large monitor.
- **Phone, laptops: media titles are cleaned** of brackets, "feat." and the artist's name, from one shared test list.
- **Phone: gesture hints are off by default.**
- **Phone: the Presenter laser pad no longer draws a trail of the finger.** Only the dot shows, or the red tail when Show trail is on.
- **Windows: the pairing code is typed into one box per digit;** paste fills them all.
- **Site: download links read the newest published release,** not the changelog, so they no longer 404 before the tag publishes.
- **Phone: Settings is in sections,** in this order: Surface, Keyboard, Gamepad, Macros, Presenter, Capture & Annotate, Clipboard & files, Developer, Devices & connection, App appearance, Language, Help, Updates & About.
- **Phone: the status and navigation bars are hidden,** and the app draws under the camera cutout instead of leaving a black strip in landscape.
- **Phone: the editor wraps long text.**
- **Phone: the About note says what the phone sends:** only the update check and an update you choose. It points to What Edgepad uses.

### Fixed

- **Mac: media changes reach the phone** even where the end-of-media action is not offered.
- **Windows: a screen that refuses brightness changes logs it once,** not on every dial step, and quitting no longer throws from the brightness control.
- **Release: a hand-run draft without the signing key ships unsigned** instead of failing.
- **Phone: floating dials' permission note hides once the permission is granted.**
- **Phone: the air mouse no longer drags while a finger is held;** taps still click.
- **Windows: the gamepad finds ViGEmBus** installed while the phone is connected the next time the gamepad screen opens, without a reconnect.

### Security

- **Releases are signed.** `SHA256SUMS.txt` carries a signature made with a key that only the release job can read. It protects against a replaced release file after a GitHub account takeover; it does not protect against a stolen signing key. See `docs/UPDATES.md`.
- **The transfer socket cannot admit a phone.** It asks no question and starts no session, and a second socket is closed on any frame but transfer frames.
- **Notifications and the app in front are consent-gated:** each is off until both the phone and the laptop turn it on, sent only while connected, and never logged.

## [4.2.1] - 2026-11-16

No wire-protocol change: the protocol stays at version 5.

### Fixed

- **Phone: shapes can be drawn again.** Hold two fingers still on the trackpad until the line turns solid, then lift one and draw with the other. Drawing with both fingers still works.
- **Phone: double-tap then drag is back,** next to hold-still drag. The press waits until the pointer has left the laptop's double-click box, so the laptop no longer reads it as a double-click. The Capture screen keeps hold-still only.
- **Phone: a two-, three- or four-finger tap is no longer lost** when the fingers lift one after another.
- **Phone: switching a laptop between Wi-Fi or USB and Bluetooth** selects the new link and ends the old one, instead of leaving the phone on Reconnecting. A laptop saved over two transports no longer auto-connects twice.
- **Phone: reconnecting gives up when retrying cannot help.** A refusal, a version mismatch or a PIN lock-out is no longer retried ten times, nor again at every return to the app. Bluetooth being off no longer marks a laptop "not paired". New code after Pair again pairs afresh and keeps a USB laptop on USB. A laptop that stops answering mid-handshake is reported as lost, not as refused.
- **Phone and laptops: a vanished link is noticed.** The phone closes a Wi-Fi or USB link after 15 s with nothing from the laptop and reconnects; a laptop ends a session after 30 s with nothing from the phone, which releases every key and button the phone held. Before, either side could take many minutes.
- **Phone: a gamepad control bound to a key is released** when the gamepad screen closes while it is held.
- **Phone: a cold start with an image background** can no longer crash before the first layout.
- **Laptops: pairing prompts can no longer be raised in a loop.** A device whose prompt was cancelled or left unanswered is refused for a minute, doubling up to an hour, and at most 10 such prompts are shown per hour. Unanswered prompts no longer count as failed attempts, so they cannot lock out real pairing; a wrong code still does.
- **Mac: a flood of connections from the network no longer stalls the pointer.** At most two unproved connections per device, and refusals are logged once a minute per device, off the main thread.
- **Mac: the first message over Bluetooth is no longer dropped** while the phone is authenticated.
- **Linux: Type text on a non-US layout no longer freezes the pointer,** and the clipboard holds what it held before the text was typed. Keys sent right after the text arrive after it.
- **Phone: Capture remembers a running recording** when you come back to it, and announces its status for TalkBack.
- **Phone: both layout editors work with TalkBack,** each control with its spoken name.
- **Phone: the top bar's title is no longer squeezed** by a long Back label.
- **Phone: a setting with a segmented control drops under its label** at large text sizes.
- **Phone: Annotate redraws less work** while you draw, because finished strokes are kept.
- **Phone: an expired pairing code says Expired.** An unsent Type text draft survives a rotation.
- **Phone: the PIN screen's red line appears only after this laptop has answered.**
- **Phone: a pointer other than the one that pressed is no longer able to release the pill.**
- **Phone: an update download is not started twice** after a rotation, a failure clears once no newer release is left (for example after installing by hand), and the install confirmation is also posted as a notification.
- **Phone: Reconnecting survives a rotation,** a refused start of the notification service no longer crashes, a missing settings screen falls back to the app's own, and tapping an unpaired Bluetooth row with Bluetooth off says so.
- **Phone: Stay connected links survive** Android destroying the screen on its own.
- **Phone: an image shared over Bluetooth is not cut off** when you leave the app.
- **Phone: a long session keeps accepting captures,** and the link's writer survives a sealing error.
- **Windows: a Bluetooth phone's name is cleaned,** and an update removes every earlier Edgepad firewall rule.
- **Windows: UI-thread errors are logged,** not shown in a Continue/Quit box.
- **Windows: the phone is told when Windows refuses input,** for example with an elevated window in front, and again when input is taken.
- **Windows: the status line keeps the connected phone** when a second device is refused or Bluetooth turns off.
- **Windows: a controller that stops taking reports is unplugged,** so the next attach does not add a second one.
- **Windows: one sender for the clipboard and app icons,** and quitting waits for every session.
- **Windows: the refresh-rate dial follows a resolution change.**
- **Windows: the update check waits for the first-run dialog,** and the pairing balloon opens the prompt.
- **Windows: browser titles are read only when the app or track changes,** and the output device is watched instead of polled.
- **Linux: the pairing and idle status lines reset** when a prompt closes or a paired link is refused; the pairing text shows in the desktop's language.
- **Linux: the dark tray icon is bundled,** and an icon that fails to load keeps the last one.
- **Linux: Bluetooth being off at launch is not shown as Waiting.**
- **Linux: the Security window closes safely** while a PIN is saved, and a failure to reach the notification service or the desktop bus no longer ends the app.
- **Linux: Type text no longer echoes to the phone,** the clipboard is polled less often and only once shared, and the audio and session watches back off.
- **Linux: the keyboard device is made only after the phone is admitted,** and a slow media player no longer also presses the media key.
- **Mac: the Security window is not ended by the trust question's timer,** and turning Bluetooth back on keeps Wi-Fi phones connected.
- **Mac: one copy listens after an update,** and a failed Forget stays refused until the phone pairs again.
- **Mac: connecting over Bluetooth no longer waits on the main thread,** with a limit on the wait. Not tried on a Mac.
- **Mac: screenshots copied on a non-English Mac reach the phone,** read off the main thread.
- **Laptops: a failed Forget no longer blocks pairing again,** an unreadable trust file refuses a pairing, and a phone that hangs up under the pairing prompt has the prompt withdrawn at once. A wrong PIN that reaches the lock-out says so.
- **Laptops: cancelling a screenshot wait no longer ends a recording,** and macro lists arrive in order.

### Changed

- **Phone: the off track of switches and sliders is darker** so it is easier to see. The PIN keypad reads 1 2 3 from left to right in Arabic too.
- **Windows: your PIN, trusted phones, resume keys and macros moved from Roaming to Local AppData** (`%LOCALAPPDATA%\Edgepad`). The first start moves each file across once and never overwrites. Going back to an older release means it looks in Roaming, finds nothing and asks to pair and trust again, and has no PIN.
- **Shorter labels:** the Polish colour setting and the Russian transport label, and the Italian macro reorder hint on Windows.

## [4.2.0] - 2026-11-14

No wire-protocol change: the protocol stays at version 5, so a 4.2 phone and a 4.1 laptop still connect, though installing both halves from the same release is still the advice. **Mac and Linux are still in testing. Please use them at your own risk.** This release adds 14 languages to the phone and the Windows app, applies one set of UX and motion rules to the phone, the Windows tray and the website, puts Type text on the control surface, and fixes the bugs a state-machine review found worst, among them a stuck key on the on-screen keyboard that every release since 4.0.0 had.

### Added

- **Phone: Black out when idle,** a switch in the Controls popup, off by default. Ten seconds after the last touch the control surface turns pure black and dims the screen, so the rulers and labels do not burn into an OLED panel. The next touch brings everything back and still counts, so a dial or gesture works without looking. The gamepad screen is unchanged. ([#56](https://github.com/akshit-bansal11/edgepad/issues/56))
- **Phone and Windows: 14 more languages.** Simplified Chinese, Spanish, Hindi, German, French, Portuguese (Brazil), Japanese, Arabic, Russian, Korean, Italian, Dutch, Turkish and Polish, alongside English. The phone follows the system language, and on Android 13 and later Edgepad can have its own under Settings › Apps › Edgepad › Language. The Windows app follows the Windows display language. A missing string falls back to English. Durations ("5 minutes ago") use the system's own wording. Chinese, Japanese, Korean, Hindi, Arabic, Russian and Turkish use the system font, because Lato has no letters for them. In Arabic the settings, guide and laptop windows read right to left, while the control surface keeps its physical sides. Logs, error codes and the wire protocol stay English. How to change or add a string: `docs/i18n/README.md`. Requested by [@HaujetZhao](https://github.com/HaujetZhao). ([#63](https://github.com/akshit-bansal11/edgepad/issues/63))

- **Phone: Type text from the control surface.** A fourth button on the surface's top row, next to settings, opens the same Type text box as the keyboard screen, so a line of text (typed, dictated or pasted) goes to the laptop without turning the phone sideways. The box opens with the phone's keyboard already up. Requested by [@HaujetZhao](https://github.com/HaujetZhao). ([#65](https://github.com/akshit-bansal11/edgepad/issues/65))
- **README and website: a user's review,** quoted in full with their permission and linked to where they wrote it.
- **Phone: feedback at the moments that matter.** The first connection to a laptop confirms with a short vibration and "Connected to NAME". A wrong PIN or a refused link buzzes and shakes the PIN dots (no shake with animations off). After an update, Settings › Updates says "Updated to VERSION". "Yes, paired" and closing a running app show that they are working.
- **Windows: clearer results.** A pairing result shows a check or a red cross, and a failure gives the row one small shake. A wrong or short PIN gets a red note under the field instead of a pop-up. "Phone connected" and "Phone disconnected" no longer look alike. The macro name box says "Shortened to fit" when a paste was cut.

### Changed

- **Every button reacts to a press.** On the phone (play, previous, next, the top buttons, the battery strip), in every Windows window, and on the website, a control shows that it is pressed the moment it is touched. On the control surface that is a plain fill with no animation, so nothing slows a dial or a tap.
- **Animations are short and follow the system.** No transition runs longer than 300 ms (the guide's page slide was 450 ms, the refresh spin 600 ms, the website's reveal 400 ms plus a delay). Durations come from one small set per app, and turning animations off in Android, Windows or the browser turns them off in Edgepad. The website's scroll reveals are one per section with no blur, at most one looping animation runs at a time and only while on screen, and anchor links jump instantly.
- **Easier to hit.** A touch between two keyboard keys goes to the nearer key, and at small media sizes play, previous and next keep a full-size target without overlapping. The website's download file links meet the minimum target size.
- **Pasting is forgiving.** The pairing code and PIN accept a paste with spaces, dashes, full-width or Arabic-Indic digits; a colour accepts `#RGB`; an address paste is cleaned up.
- **Windows tray menu.** Switch rows (Share clipboard and the rest) keep the menu open, so the change is visible. Start with Windows, Check for updates and Open log moved into a Settings submenu. Edgepad's own windows put the main button before Cancel, as Windows does. In Arabic, window title bars mirror.
- **Text fits in every language.** Labels drawn into a fixed space (media pieces, dial names, guide art, the gamepad pill, battery chips) shrink to fit and then shorten, so a longer translation never spills out.
- **Website.** Six core features up front and the rest under "More features"; one theme button that cycles system, light and dark; a solid header; content is visible before scripts load; the narrow-screen menu closes on Escape, an outside tap or a followed link; a failed copy says so.
- **Windows and Linux: the connection status is a value, not text.** Both decide what the status means from its kind rather than by reading its English wording, so the wording can be translated. The Windows app no longer runs with invariant globalization.

- **Phone: dragging is hold still, then move.** Rest one finger on the trackpad until it ticks and the left button is held: move to drag, lift to let go. It was tap, then press and move, which the laptop received as a double-click, so a window's title bar maximised it and a Snipping Tool region could not be drawn. A tap still clicks the instant the finger lifts. Drawn shapes move to two fingers held still, since one finger now drags. Reported by [@HaujetZhao](https://github.com/HaujetZhao). ([#68](https://github.com/akshit-bansal11/edgepad/issues/68))
- **Phone: smoother Simplified Chinese,** with 39 longer explanations reworded for natural word order by [@HaujetZhao](https://github.com/HaujetZhao), a daily user. ([#63](https://github.com/akshit-bansal11/edgepad/issues/63))

### Fixed

- **Windows: typing into Qt apps under a Chinese IME no longer loses characters.** In Weixin or Telegram, `测试，你好` arrived as `测试，，好`: the IME swallowed the key-up after full-width punctuation. Text typed into a Qt window now goes to it directly, around the IME. Other apps, Windows Terminal among them, are typed into as before. Diagnosed by [@HaujetZhao](https://github.com/HaujetZhao). ([#65](https://github.com/akshit-bansal11/edgepad/issues/65))
- **Windows: messages name the real buttons.** The pairing step says to tap "Yes, paired" (the phone's actual button, not "Yes"), and the two reset errors name "Reset PIN and forget phones" instead of a "Reset" that does not exist. In every language.
- **Windows: a pasted pairing code no longer loses a digit.** The box cut a paste to its length before removing spaces, so " 482 913" arrived short.
- **Windows: the tray stops saying "Bluetooth is off" as soon as Bluetooth is back.** It had kept the message for up to ten minutes. Refusals and version mismatches still stay up that long.
- **Every platform: a link that vanishes over Wi-Fi or USB is noticed in about 25 seconds.** The laptop (Windows, Mac and Linux) lets go of held keys, the pad and the ink, and the phone stops showing the laptop as connected. Before, the laptop kept the session for hours after the Wi-Fi dropped or the cable was pulled, and the phone showed it connected for about 15 minutes. Both ends use the same timing. No change to the wire protocol.
- **Phone: holding a key on the on-screen keyboard until it repeats no longer leaves it stuck.** The laptop saw the key held down for good and the key stopped working until Edgepad restarted. In every release since 4.0.0.
- **Mac: the phone is told when input is blocked because event posting is denied,** not only when Accessibility is, and taking a permission away later is noticed.
- **Linux: a refused phone's reason stays in the tray** (untrusted, wrong PIN, locked out, version mismatch) instead of being replaced by "Waiting" at once.
- **Linux: if the tray cannot start, Edgepad says so and exits** instead of running with no way to quit.

## [4.1.0] - 2026-11-10

No wire-protocol change: the protocol stays at version 5. **Mac and Linux are still in testing. Please use them at your own risk.** The phone is now told when a Mac lacks Accessibility or a Linux laptop cannot open `/dev/uinput` through a new TEXT kind (18), and about batteries and the sound output through TEXT kinds 19 and 20; an older phone drops all three. Not done: telling the phone about an elevated Windows window.

### Added

- **Phone: connecting.** The guide gains a **Connect** page and a **Skip** button. A **Pair again** chip appears on a laptop that forgot the phone, so it can be paired with a new code. Devices gains **Disconnect all**, named buttons ("Disconnect NAME", "Make active: NAME"), a **More ways to connect** section and an **Update available** card. The colour picker takes a typed hex colour.
- **Phone: reconnecting.** A **Stop trying** button and a **Go to Devices** button on the Reconnecting screen. With Stay connected on, the phone keeps retrying (still up to ten times) while Edgepad is minimized, with a "Reconnecting to NAME…" notification.
- **Phone: one question about sharing.** One short screen after the first successful connection asks about **Share clipboard** and **Stay connected**.
- **Phone: a dial says why it is empty.** A level the laptop has not reported shows a dash, and touching it says "Not reported by this laptop". Dials ignore slides until the laptop reports a value. Gesture hints are on by default and fade per gesture once it has been used.
- **Phone: keyboard, gamepad and controls.** A **Type text** field on the keyboard sends whole text to the laptop (Windows, Mac and Linux all handle it). Without a controller driver the gamepad uses the "Xbox keys" layout and says what to install (ViGEmBus on Windows; the Mac has no controller mode). Layout Reset takes two taps, and Annotate Clear and switching to Sign ask first when there is ink. A Controls tile the laptop does not offer is dimmed with the reason. Back from a control screen reopens the Controls popup, and a dropped link returns to the screen you were on.
- **Phone: reading screens turn with the phone.** Devices, the guide, Reconnecting, the PIN keypad and pairing follow the sensor; the Orientation setting still holds the control surface, settings and editors.
- **Windows tray: new rows.** **Update available: VERSION**, **Open Bluetooth settings** (while no phone is trusted), a Wi-Fi or USB problem row and **Share clipboard**. **Allow through Windows Firewall…** shows only while Wi-Fi and USB connections are on and Windows refused. A refusal stays in the status line, and the trust window shows a countdown. The macro editor keeps a macro the phone added while it was open, and asks before discarding edits.
- **Mac: a welcome alert** on the first launch that says what macOS is about to ask for, a permission badge and steps in the menu while input is not granted, and an **Update available: VERSION** row.
- **Linux: Start at login,** an **Update available: VERSION** row, a **Macros…** editor, desktop notifications for a phone that wants to connect or pair, for blocked input and for an update, and a window with the tray's switches when the desktop has no tray (GNOME without the AppIndicator extension). A first-run window asks "Let phones find this laptop?" and, separately, whether to share the clipboard. `install.sh` ends by printing the next step.
- **Phone: Share > Edgepad.** Share one text or one image from any app to the laptop you are controlling. Nothing is sent until you tap Send on a confirm screen that names the laptop.
- **Phone: a banner when the laptop cannot take input.** Devices and the control surface say so when a Mac has no Accessibility permission or a Linux laptop cannot open `/dev/uinput`. The Guide explains the clipboard limit and Share > Edgepad.
- **Phone: close a running app from its held tile.** Hold the tile and let go in place to get a Close bar. The cross on the grid is gone, and a tap only launches. Gamepad controls are separate TalkBack nodes, and the gamepad editor's title names the layout being edited.
- **Phone: Hide dials and media is a switch in the Controls popup,** with a mark on the surface.
- **All laptops: Check for updates daily,** a switch in the menu, on by default. Off stops the start-up check and the daily timer.
- **First run offers Start with Windows (Start at login on Mac and Linux),** unticked, with a note if it cannot be saved.
- **The Security window shows when each trusted phone last connected,** on Windows, Mac and Linux.
- **Pairing windows name where the request came from** (an address and Wi-Fi, or USB) and no longer take focus, so stray typing cannot land in the code box.
- **Linux: clicking the update notification opens the release page.**
- **The Security window lists every trusted phone,** each with its own **Forget**, next to **Forget all…**, on Windows, Mac and Linux. Forgetting one phone also clears its PIN-verified state and its Wi-Fi or USB pairing, and refuses that phone for 30 seconds without touching a phone that stays connected.
- **Phone: batteries.** A strip above Settings, Lock and Controls shows the laptop in use, this phone and a **+N** chip for everything else, red when low and blue while charging. Tapping it opens **Batteries**, every level grouped by where the device is connected. Windows, Mac and Linux report their own battery and their Bluetooth devices' levels; a device that reports none is left out, and Bluetooth LE devices are not found on Windows yet.
- **Phone: the volume dial names the output,** such as `AirPods` or `Speakers`, under the level.

### Changed

- **Owner decision: reconnecting.** The cap of ten tries stays (the 2026-09-11 decision is amended). The Reconnecting screen gains Stop trying, and a minimized phone with Stay connected on keeps trying.
- **Owner decision: Share clipboard and Stay connected start off and are asked about.** The phone asks on one screen after the first connection; each laptop asks about the clipboard in its first-run window, with "Let phones find this laptop?" as a separate choice. An install that already ran keeps the value it had.
- **Owner decision: a second launch of the same version shows a notice and exits.** "Edgepad is already running. Find it in the taskbar corner." (menu bar on a Mac, tray on Linux). A different version still takes over. This is the same on Windows, Mac and Linux.
- **One set of words everywhere.** "Waiting for your phone" and "Connected to NAME · Bluetooth" (or Wi-Fi, USB) on every laptop. "Trust NAME?" with Trust and Don't trust. "Share clipboard" with "Copy on one, paste on the other: text and images." The pairing code for Wi-Fi and USB, the PIN for security, and the security level shown by name (Trust only, PIN once per phone, PIN on every connection). "Wi-Fi and USB connections" (on a Mac "Wi-Fi connections", since USB is not supported there). "Start with Windows" and "Start at login". "Quit Edgepad" no longer shows the version. The dial that switches laptop is called Switch laptop.
- **One menu order on every laptop:** status, Update available, a problem row, then Wi-Fi and USB connections, Share clipboard, Start at login, Check for updates daily, then Macros… and Security…, then Documentation and Open log, then Quit Edgepad. Documentation opens the online docs from the laptops and the phone.
- **A version mismatch names the older half.** The laptop and the phone each say which one to update; both halves must still come from the same release.
- **Phone: failure messages are split by transport** (Bluetooth or network), start with a capital and no longer show a raw frame. The empty states name the switch to turn on at the laptop. The reason for Nearby devices is shown behind each permission prompt, and now says it also finds laptops on Wi-Fi and USB.
- **Phone: updates.** Updating asks first, and says that the phone restarts and drops its laptops and that a major release needs the laptop updated too. A failed update stays on the Updates row with the step that fits. System settings has an **About and updates** section, a licences note and what Edgepad sends to the internet.
- **Phone: Forget on a laptop** says what it does: the laptop is removed from the list and its pairing code deleted; Android's Bluetooth pairing stays.
- **Phone: Add by address** keeps its dialog while it looks, Wi-Fi is searched once per visit to Devices, and the Nearby notice can be dismissed.
- **Phone: names.** "Haptic tick per notch" is now "Haptic feedback". **Background & pattern** is now **Look**; the control colour is its own row; Dial feel lists only the dials in a corner; guide headings are in sentence case.
- **Phone: dialogs and rows.** Dialogs use the app's palette and font, and Forget buttons are red. Disconnect and Forget on a laptop row sit behind a **More** chip. A spent pairing code offers **Get a new code**.
- **Phone: gamepad and macros.** On the gamepad, the keyboard-mode pill opens the layout list and "waiting" becomes a "did not answer" message after a few seconds; **Delete control** asks first. A macro tap ticks and shows "Opening" briefly, Macros shows "Loading macros…" until the list arrives, and apps already added are marked in Add from laptop.
- **Phone: Controls and Back.** The Controls popup says a tile can be moved by press and hold, for the first few openings. Back on the surface asks twice before leaving.
- **Phone: TalkBack.** The keyboard reads and presses each key (one element per key on Android 13 and later), and the surface offers volume, brightness and mute actions.
- **Windows: access keys** (underlined letters) in the tray menu, the Security window and the macro editor.
- **Phone: lock only locks.** The lock button locks the trackpad; the double tap that hid the dials is gone.
- **Phone: Add from laptop** dims its add rows once the laptop holds 15 macros, and says why.
- **Phone: the media layout editor** keeps pieces off the top buttons and the dial rulers.
- **Windows: annotate and sign** open on the monitor under the cursor.
- **Site: the docs are split** into the user guide and `/docs/developers`. The Android build moves to Android Gradle Plugin 9.5.0.
- **Windows: contrast and text.** A high-contrast palette, darker borders and off tracks, and the level overlay opens on the monitor the pointer is on.
- The guide text and the website now describe 4.0: Bluetooth by default with Wi-Fi and USB optional, three buttons on the surface, the shared clipboard, several laptops, macro pages, and the demo film.

### Fixed

- **Linux and Mac:** the Bluetooth profile is registered again after the laptop wakes from sleep or the adapter is powered on, and **Waiting for your phone** shows only while it is registered.
- **Windows, Linux:** a phone tethered over USB is named as USB, not Wi-Fi, in the pairing window.
- **Windows:** the trust question waits briefly for the device name Windows is looking up. The undefined gamepad button bit no longer reaches the driver.
- **Mac:** pointer moves no longer lose deltas; the app list scan runs off the main thread.
- **Phone:** the background picture is decoded off the UI thread; controls are recoloured once when the picture proves darker or lighter than stored; the notification prompt and update check wait for the guide to end; the Devices dial selects after touch dispatch, and long names are cut on a whole character.
- **Site:** table and code scroll regions can be reached by keyboard.
- **Windows:** the driver for the virtual controller is probed once per connection instead of on every request.
- **Shared core and Linux:** forgetting one phone fails closed when its record cannot be written, for trust and for Wi-Fi and USB pairings, and the message says the phone stays refused until restart.
- **Mac:** forgetting one phone no longer affects other connected phones, and the list refreshes in place.
- **Phone:** a laptop that forgot the phone can be paired again, and one laptop reached over Bluetooth and Wi-Fi shows as one row.

### Security

- **A release fails unless the APK is signed by the pinned certificate.**

### Removed

- **The top-level Forget trusted phones menu row** on every laptop. Forget and Forget all… are in the Security window.
- **Phone: the laptop list and filter in System settings.** Devices is the one place for them.

## [4.0.0] - 2026-10-31

The wire protocol moves to version 5, so both halves must be installed from this release.

**Mac and Linux are still in testing. Please use them at your own risk.** The Mac app has been compiled and unit-tested in CI, and the Linux app has not been seen working on a Linux laptop yet. Expect rough edges, and report what you find.

### Added

- **A shared clipboard.** Text and images copied on the laptop arrive on the phone at once. Android lets Edgepad read the clipboard only while it is on screen, so to send a copy from the phone, go back to Edgepad after copying and it goes then. Tapping Edgepad's notification does the same. Copying on the phone and pasting on the laptop without returning to Edgepad cannot work. A large photo is sent smaller, and a password manager's copy is never sent. Only the laptop you are controlling shares, and the phone and laptop each have a switch.
- **Several laptops at once.** The phone stays connected to every laptop you connect and you choose which one you control, from System settings, Devices or the new Devices dial.
- **Stay connected while minimized.** A notification shows the connection, with a Disconnect button. Stay connected can be turned off in System settings.
- **Add a macro from the phone.** Macro settings can list the laptop's apps to pick from, on Windows, Linux and the Mac.
- **Stroke width, opacity and any colour in Annotate and Sign.** The pen screen has a width slider, an opacity slider and, after the eight colours, a swatch that opens the colour picker. The laptop draws each stroke, and the saved signature, at the width, opacity and colour it was drawn with. The choices are kept on the phone. The protocol gains PEN_WIDTH, PEN_OPACITY and PEN_RGB, new ids that need no new version.
- **Wi-Fi and USB connections on Windows.** The tray menu has a **Wi-Fi and USB connections** switch, off until you turn it on. With it on, the laptop listens on port 47321 (or a free port when that one is taken, which the menu shows) and announces itself on the local network. A phone pairs once: the phone shows a six-digit code and you type it into the window the laptop opens; after that it reconnects without asking. **Allow through Windows Firewall…** adds the inbound rule if you missed Windows' own prompt. **Forget trusted phones** forgets these pairings too. The phone's half, the firewall prompt, finding the laptop from a phone and USB tethering have not been tried on real devices yet.
- **Wi-Fi and USB connections on Linux.** The tray menu has a **Wi-Fi and USB connections** switch, off until you turn it on (`~/.config/edgepad/network.txt`). With it on, the laptop listens on port 47321 (or a free port when that one is taken, which the menu shows) and announces itself on the local network. A phone pairs once: the phone shows a six-digit code and you type it into the window the laptop opens; after that it reconnects without asking. A firewall may block it: `ufw allow 47321/tcp` and `ufw allow 5353/udp`. **Forget trusted phones** forgets these pairings too. The phone's half, finding the laptop from a phone, Avahi next to our mDNS socket, the firewall and USB tethering have not been tried on real devices yet.
- **Wi-Fi and USB connections on the Mac.** The menu has a **Wi-Fi and USB connections** switch, off until you turn it on. With it on, the Mac listens on port 47321 (or a free port when that one is taken, which the menu shows) and announces itself over Bonjour. A phone pairs once: the phone shows a six-digit code and you type it into the window the Mac opens; after that it reconnects without asking. **Forget trusted phones** forgets these pairings too. USB tethering needs a driver macOS does not include, so it is not supported on a Mac. The phone's half, finding the Mac from a phone, the Local Network prompt and the firewall have not been tried on real devices yet.
- **Save a capture on the phone.** The Capture screen has **Save to: Laptop | Phone**. With Phone, the laptop finds the screenshot or recording its own tool just saved (Windows: `Pictures\Screenshots`, `Videos\Screen Recordings` or the clipboard; Mac: the screenshot folder or the Desktop; Linux: the Pictures and Videos folders), sends it over the link and deletes its copy only once the phone has saved it in Pictures/Edgepad or Movies/Edgepad with a matching SHA-256. A recording goes once it stops. Images over 50 MB and videos over 200 MB stay on the laptop, and so does anything the laptop cannot pick out for certain. The phone takes a file only right after you tapped Region, Full screen or Record with Phone chosen. Unverified on real laptops.
- **A Linux app.** A tray app for Linux laptops, 64-bit, as `Edgepad-<version>-linux-x64.tar.gz`: extract it and run `sudo ./install.sh` (`--uninstall` removes it), then log out and back in once for access to `/dev/uinput`. It serves the same Bluetooth service through BlueZ and injects keys, pointer, scroll, pinch and typing through uinput, so it works on Wayland and X11. The volume and microphone dials, brightness, media (MPRIS), lock, capture, a virtual Xbox 360 controller for the gamepad and macros, with their icons, are in; the tray, the trust question and the Security window are drawn with Avalonia. It needs BlueZ, `wpctl` or `pactl`, systemd-logind and `xdg-open`, and optionally `wl-copy` or `xclip`; GNOME needs the AppIndicator extension for the tray icon. Macros are a text file, `~/.config/edgepad/macros.txt`, with no editor yet. The phone shows a macro's icon, from a picture file, a `.desktop` entry's `Icon=`, or the program's icon in the `hicolor` theme or `pixmaps` (SVG included); a web address, folder or document keeps its name. The shortcuts for task view, show desktop, search, notifications and switching desktops are chosen per desktop (GNOME and KDE) and were written from memory, so they are unverified. [docs/LINUX.md](docs/LINUX.md) lists what has not been seen working.
- **Protocol version 5.** The wire protocol moves from 4 to 5 and adds the PIN_REQUEST and PIN_ANSWER frames that the security levels use, and a PEN frame for annotating. A PIN's digits never reach a log or a debug print on any platform. Both halves must come from 4.0.0: a version 4 peer is refused at the handshake.
- **The phone asks for the laptop's PIN when the laptop wants one.** A laptop set to ask for a PIN gets it from a keypad on the phone during the handshake, with the attempts left shown after a wrong answer and the wait shown on Devices after too many. The keypad is the app's own, so no keyboard app sees the digits; the PIN is never saved on the phone, and the screen cannot be captured in a screenshot or a recording. A laptop that asks for no PIN connects exactly as before.
- **Security levels and a PIN.** Level 1 is as before: you say yes to a phone once. Level 2 also asks each phone for a six-digit PIN the first time, and level 3 asks on every connection. Choose the level and set the PIN from **Security…** in the tray menu on Windows and Linux or the menu bar on the Mac; changing either makes phones that entered the PIN once enter it again. A forgotten PIN can only be reset on the laptop, with **Reset PIN and forget phones…**, which also forgets every trusted phone. A six-digit PIN is only a million values, so what stops guessing is the lock-out: 30 seconds after five wrong answers, doubling with each further five, up to an hour. It is not protection against someone who can copy the laptop's settings file.
- **Each corner dial can be split in two.** Settings › Corners has a **Split corners** switch that gives every corner a dial on each of the two edges it joins, eight in all. With it on, the dial a corner already held stays on its side edge and the other four places start empty; any place can take any dial. Turning it off brings back the four single dials exactly as they were.
- **The protocol can carry screen capture from the phone.** Three new actions ask the laptop to use its own tool: a region screenshot (Win+Shift+S on Windows, Cmd+Shift+4 on a Mac), the whole screen (PrtScn, Cmd+Shift+3) and a screen recording (Win+Shift+R, Cmd+Shift+5). Windows' screen recording needs a recent Snipping Tool and is unverified. The laptop also tells the phone which optional features it has, once after the handshake, and a phone shows nothing for a feature that is not named. On Linux, region and whole-screen both press Print, which opens the desktop's own screenshot tool, and recording presses the GNOME or KDE shortcut (unverified). The phone's Capture page, below, uses these.
- **The macro deck can be rearranged.** Press and hold a button and drag it into the order you want (or move each one earlier or later with a screen reader's actions). The order is kept on the phone; a button still runs the same macro wherever it is placed.
- **A Controls screen, and a Capture page.** The keyboard and gamepad buttons at the top of the surface are now one **Controls** button, which opens a grid of Keyboard, Gamepad and, on a laptop that says it can capture, Capture; the grid can be rearranged like the macro deck. Capture has buttons for a region, the whole screen and a recording, and a trackpad under them to drag out the region. Back from the keyboard, the gamepad and Capture returns to Controls.
- **Annotate and Sign.** **Controls › Annotate** turns the phone into an absolute pen for the laptop screen: a touch lands at the same place on the laptop, with a pen, a highlighter, a line, an arrow, a rectangle and an ellipse in eight colours, plus Undo and Clear. The **Sign** switch changes the same pad into a signature: nothing shows on the laptop, only the pen is offered, and **Save signature** copies a transparent PNG to the clipboard and saves it in Pictures/Edgepad. It works on Windows, on the Mac and on Linux (primary display only); on Linux it is best effort, runs under XWayland on a Wayland session, and is offered only when it can work. A signature is saved in an `Edgepad` folder in Pictures, never over an earlier one. A laptop that does not offer it shows no Annotate tile.
- **Macros on the Mac.** The Mac app now has a macro list, edited under **Macros…** in the menu bar (add, edit, remove, reorder, browse for an app or file, optional icon) and shown on the phone as soon as it is saved. Files, folders and web addresses are opened; for an `.app`, the arguments are split on spaces with no quoting, so an argument cannot contain a space. The phone still sends only a slot number.
- **Macro pages.** The macro screen shows 2 to 10 macros at a time, set with **Macros on screen** in the macro settings (10 by default). The laptop's other macros, up to its 15, continue on further pages that you reach by sliding a finger sideways; every page has the same grid, dots under it show which page you are on, and a tile can be dragged to a new place within its own page but not onto another one. This replaces the macro screen's column choice.

### Changed

- **Three buttons on the surface: Settings, Lock and Controls.** Macros moved into Controls, next to Keyboard, Gamepad, Annotate and Capture, and back from them returns to Controls.
- **Each screen has its own settings.** A feature's settings live only behind its own gear: the surface's gear opens Surface settings (Corners and Split corners, Gestures, Shapes, Dial feel, Media layout, Background), and the keyboard, the gamepad and the macro screen each have theirs. **System settings**, from the Devices screen's gear or the last row of Surface settings, keeps only what applies everywhere: the laptop, theme, orientation, the guide and updates.
- **Macros are rearranged the way a home screen is.** Press and hold a macro to lift it, drag it, and the others slide out of its way as it moves; let go and it settles into place. A tap still runs it, there is no separate edit mode, and TalkBack offers Move earlier and Move later on each. Icons from Windows are now taken at 256 px and sent at 128, and the phone never stretches one past a quarter over its size, so they stay sharp on large buttons.
- **Macro icons are ready when the grid opens.** The phone asks for them as soon as it connects and whenever the laptop's macro list changes, keeps them while the app runs, and drops a deleted macro's icon.
- **Annotate gives the pen the whole screen.** The tools, colours, undo, clear, Sign and Exit are icons in a menu that opens upward from one button, which shows the current tool in the current colour.
- **The phone app has its own icons,** drawn for Edgepad on a 24-unit grid with a 1.5 stroke and small corner radii, and tinted from the theme everywhere, so none is dark on dark or light on light. The desktop apps still use Lucide.
- **Capture switches at once.** Tapping Full screen or Record while a region capture is waiting closes it first, and leaving the Capture screen closes a capture still waiting for its area. A recording already running is never stopped by either.
- **The mark is redrawn in the 2.0 colours, with a blue indicator.** The same corner dial now sits on a white tile (a dark one in dark mode) with the diagonal tick and the arc in the accent blue, on the Android launcher icon, the Windows icon, the README and the app. The Mac app gets an app icon (it had none) and the website gets a favicon and a touch icon (it had none). The icons follow the light or dark theme where the system allows: the Android launcher (a launcher may cache the old one until it refreshes), the Windows tray by the taskbar's theme, the Linux tray by the desktop's, the Mac menu bar (a one-colour dial macOS tints itself), the Mac app icon in the Dock and Finder on macOS 26 or later, and the website's favicon. The Windows exe and the Linux menu icon stay the light tile, as those places have no dark variant.
- **The macro deck drops the card behind each button, and centres a short last row.** Buttons now sit straight on the background, with the press and focus feedback kept; a last row with fewer buttons than the rest sits exactly under the middle of them instead of leaning to one side.
- **The Orientation setting now applies to every screen but the keyboard and the gamepad.** Settings, Guide, Devices and every editor follow it, where before only the control surface and the media-layout editor did. The keyboard, the gamepad and the gamepad layout editor stay sideways whatever the setting says.

### Fixed

- **A slow macro launch no longer holds up the link.** The laptop starts a macro on a separate thread instead of the one that reads the phone's input, and logs how long the start took, and macro pictures are sent without pausing input.
- **The guide's Next button stays at the bottom.** On a short screen or a large font the buttons scrolled away with the page; only the guide's text scrolls now.
- **Annotate has a back button.** It had only an Exit in its menu; a round back button now sits in the top-left corner like the gamepad's, and the keyboard's back link is no longer hidden under a display cutout.
- **Split dials' labels sat on top of each other.** With Split corners on, each dial's label and value sit at the far end of its own ruler, beside a side ruler and above or below a top or bottom one, so the eight never pile up. Four-dial mode is unchanged.
- **A trust question could stay open, or open, after the session behind it ended.** A hang-up, or the Security window holding connections off, now withdraws the question at once and records no refusal, where the question used to stay up for 60 seconds and the laptop refused every phone after the hold ended. The Windows, Linux and Mac apps all do this.
- **A frame arriving as the handshake gave up could be accepted.** The handshake timeout, the PIN wait and the read now settle the same decision, so a late frame is refused. The macro list and the trusted-phones file are written beside the file and moved over it, so a failed write no longer leaves them truncated. A connection racing a hold on the laptop is refused instead of being asked about over the owner's dialog.
- **A saved signature on Windows is never overwritten.**
- **A macro list that cannot be saved on Windows now says so.** If the macros file could not be written, the editor used to close as if it had saved and the list was lost at the next start. It now stays open with the reason and the file's path, and the buttons on the phone change only once the save has worked.
- **The Windows exe and the Linux archive carry the licence notices of everything they bundle.** Each package they ship and the .NET runtime are listed with their licence text: inside the exe, and in the archive's `licenses/` folder, which `install.sh` copies to `share/doc/edgepad`.

## [3.5.0] - 2026-10-21

The wire protocol stays at version 4, so any 3.x half still speaks to any other. This release lets a laptop trust more than one phone, makes the phone say why a connection failed, makes the Windows app start Bluetooth again by itself, and carries a contributor's fix for the Mac on macOS 27; as always, install both halves from the same release.

### Added

- **Several phones can be trusted.** Any phone paired with the laptop is asked about once, with the same **Trust this phone?** question, **Don't trust** as the default and no answer within 60 seconds counting as no. Each yes is remembered in the same `trusted-phone.txt`, one address per line, and a file from an older release holding one address still works. A phone declined or left unanswered is not asked again for 30 seconds, as before.
- **One phone drives the laptop at a time, and a trusted phone can take over.** A trusted phone that connects replaces the connected one, but only after its handshake and trust check succeed, so an untrusted phone that connects cannot drop the connected one. The phone it replaced is refused for 30 seconds, which outlasts its automatic retries, so the two phones do not take the laptop back and forth; after that it can reconnect with Retry.

### Changed

- **Forget trusted phone is now Forget trusted phones and forgets every trusted phone,** with the same handling as before when the trust file cannot be deleted or emptied: it says so and refuses every phone. Every phone you trust has full keyboard-level control, so trust only your own. A trust file that lists two phones is read by an older Edgepad as one unknown address, so going back to an older release after trusting a second phone refuses every phone until you choose Forget.
- **The phone says why a connection failed** instead of the platform's `read failed, socket might closed or timeout, read ret: -1`. "The laptop did not take the connection" means Edgepad is not running, the laptop's Bluetooth is off, or the pairing is stale (remove it on both sides and pair again). "The laptop hung up before the handshake" means answer Trust on the laptop, update the laptop's Edgepad, or another phone has just taken over (wait 30 seconds). A first connect from the picker that does not reach the laptop is retried once automatically, and reconnecting to a laptop that is no longer paired says so.
- **The Mac checks input permission differently.** Input needs both the Accessibility trust and permission to post events (Device Control and Data Access on macOS 27), and the setup steps now say so. If input still does nothing after the permission is granted, quit Edgepad from the menu bar and open it again. The Mac also logs how long authenticating a connection took.
- **The website moved to https://edgepad.akshitbansal.dev.** The Documentation link in all three apps, the README and the winget manifest point there.

### Fixed

- **An encrypted phone connection could be refused on macOS 27.** `getEncryptionMode()` reported zero even when the Bluetooth stack confirmed AES-CCM encryption, so Edgepad hung up and Android reported `RET:-1`. The Mac now explicitly authenticates the paired device before starting a session instead of relying on that snapshot. The trusted-phone check remains in place.
- **A second paired phone could never connect.** Both laptops trusted exactly one phone and refused every other paired one before asking.
- **Windows could stop listening and never recover.** If Bluetooth was not ready at sign-in, Edgepad now tries again every 30 seconds until it works instead of needing a restart. It also restarts its Bluetooth service after the PC wakes from sleep and when Bluetooth is turned back on.
- **A Forget clicked while a trust question was open could be undone by a yes.** The Forget now wins and the yes saves nothing.

## [3.4.0] - 2026-10-12

The wire protocol stays at version 4, so any 3.x half still speaks to any other. This release adds a laptop app for the Mac and closes what a security review of all three apps found; as always, install both halves from the same release.

### Added

- **A Mac app.** A menu-bar app for macOS 13 or later, one download for Apple Silicon and Intel: `Edgepad-<version>-mac.zip` holds `Edgepad.app`. It is Swift with no third-party dependencies, built by Swift Package Manager (`macos/`), and uses IOBluetooth, CGEvent and Core Audio. Pointer, click, drag, scroll, typing, the on-screen keyboard, the dials for volume, microphone, brightness and refresh rate, the media keys and lock work as on Windows; the keyboard maps Win, Ctrl and Alt to Command, Control and Option, and the actions use macOS's default shortcuts. It needs the Bluetooth and Accessibility permissions, and Accessibility has to be granted again after each update. It is ad hoc signed and not notarised, so macOS refuses it on first launch until you choose Open Anyway. It asks before trusting a phone, as the Windows app does, and checks itself that a connecting device is paired and on an encrypted link. It does not have macros, now playing, the on-screen level readout or the virtual game controller yet. It has been compiled and unit-tested in CI but not yet run on a real Mac.
- **A third codec held to the fixtures, and a `macos` CI job.** The Mac suite reads the same `protocol/frames.txt` and `protocol/actions.txt` as the other two. CI runs `pwsh scripts/check.ps1 -Only macos` on a Mac, and the release builds the zip and lists it in `SHA256SUMS.txt` and the provenance attestation.
- **A way to support the project.** The README has a Support section with the maintainer's Ko-fi page, PayPal link and UPI ID, and the repository shows a Sponsor button for all three.

### Changed

- **Forget trusted phone hangs up.** On Windows, forgetting used to leave a connected phone connected until its link next dropped. On both laptops it now hangs up on the connected phone and takes no connection while the confirmation is open, since a connected phone could otherwise answer it, and after a yes refuses every connection for 30 seconds. A phone you keep reconnects by itself if its retries have not run out.
- **A phone you said no to, or left unanswered, is not asked about again for 30 seconds,** so its automatic retries cannot put the question straight back on screen.
- The phone app opts out of Android backup outright and runs as a single task.

### Fixed

- **A second connection could leave the wrong trust question on screen.** On Windows, a connection arriving while the laptop asked about one phone closed that phone's link and left its question up, still able to trust it. A connection during the question is now refused without disturbing the phone being asked about.
- **A Forget that could not remove the trust file said nothing,** and the phone stayed trusted. The laptop now empties the file when it cannot delete it; when it can do neither it says so, names the file, and refuses every phone for as long as it stays running.
- **Forget trusted phone was greyed out when the trust file could not be read,** the one state in which every phone is refused and Forget is the way out.
- **A tapped modifier could stay held on the laptop.** Tapping Ctrl, Shift, Alt or Menu on the phone's keyboard, pressing a key and having the touch cancelled, by a system gesture or by leaving the app, left the modifier down.
- **Quitting the Windows app mid-gesture could leave Alt or a mouse button held.** It now waits a moment for the session to release what it held.
- A laptop that accepted the phone and dropped it at once made the phone retry every two seconds without end; short-lived links now count toward the retry limit.
- The Windows app no longer loads a native library from the folder it was run from, bounds the browser title it reads from another process, and ends one session rather than the app when a device API fails unexpectedly.
- The Mac app refuses a device that reports no address, bounds what an untrusted phone can send while the question is open, retries when Bluetooth was not ready at launch, and tells macOS it is latency-sensitive while a phone is connected.
- A failed update install on the phone can no longer end the app.
- The Mac build refuses a version string that is not a version, and `.gitignore` covers `.secrets/` and key files.

## [3.3.0] - 2026-10-01

The wire protocol stays at version 4, so any 3.x half still speaks to any other. 3.2.0 has no updater, so this release is the last one to fetch by hand.

### Added

- **The phone updates itself.** Settings › Help has an Updates row: it asks GitHub once a day as the app opens, or when tapped, and when there is something newer a tap downloads it and hands it to Android to install. Android installs it only if it is signed with the same key as the app already on the phone. "Check for updates daily" switches the daily question off. This is the app's first use of the internet: it adds the `INTERNET` permission, and `REQUEST_INSTALL_PACKAGES` and `UPDATE_PACKAGES_WITHOUT_USER_ACTION` to install what it fetched. The requests carry nothing about the phone. The laptop app must still be updated to the same release.
- **The laptop says when a newer release exists.** The tray app asks GitHub the same question when it starts and once a day after. When there is something newer it says so once in a notification, and the tray menu gains an "Update available" row that opens the release page. It does not replace itself, and it has no switch to turn the question off.
- **A winget manifest**, in `packaging/winget/`, for `winget install AkshitBansal.Edgepad`. It is not in the Windows Package Manager until it has been submitted and accepted there.

### Changed

- **Settings rows no longer wrap their name.** A long summary, such as the four dials beside Corners, is cut short with an ellipsis instead of squeezing the name onto two lines.
- **Slider thumbs are smaller**, 20dp from 28dp. The touch target is unchanged.
- **The first Settings section is "Gestures & dials"**, not "Surface", which was also the name on the back button above it.

## [3.2.0] - 2026-09-30

The wire protocol stays at version 4, so any 3.x half still speaks to any other; but the laptop's new trust question and the phone's longer wait for it are meant to be installed together.

### Added

- **The laptop asks before it trusts a phone.** The first time a phone connects while none is trusted, the tray asks "Trust this phone?" instead of trusting whichever paired phone connects first. No answer within a minute counts as Don't trust. The phone waits up to 90 seconds for the answer, and after 3 says "If the laptop asks, choose Trust there."
- **Theme can follow the phone again:** System sits next to Dark and Light.
- **Devices can show every paired device**, for a laptop that does not describe itself to Bluetooth as a computer.
- The website has a skip-to-content link, canonical links, robots.txt, a sitemap and a social preview card, and the documentation lists the gamepad's button masks and PAD_STATUS tokens, generated from the protocol fixtures.
- Blank issues are off; the issue chooser points security reports to a private advisory.

### Changed

- Release downloads are named for their version, such as `Edgepad-3.1.1.apk` and `Edgepad-3.1.1.exe`, rather than `Edgepad.apk` and `Edgepad.exe`, so several downloads on one phone or laptop can be told apart. The permanent `releases/latest/download/Edgepad.apk` link no longer resolves; the [latest release](https://github.com/akshit-bansal11/edgepad/releases/latest) page is where to get both halves.
- **The phone keeps its link for 30 seconds when you leave the app**: picking a background image, opening Bluetooth settings or the documentation, or letting the screen go off no longer drops it. Anything held down is still released at once.
- The round trip is measured every half second only on Devices and Settings; elsewhere the phone checks the link every 5 seconds.
- Forget trusted phone in the tray, forgetting the laptop on the phone and deleting a shape now ask first.
- When a phone from another release is refused, the tray status names both protocol versions.
- Release APKs are shrunk and optimised with R8.
- Appearance's background and pattern pickers use the same segmented control as Settings.

### Fixed

- **Start with Windows starts the version you last ran.** With each release now its own file, the setting kept launching the copy it was switched on from. Each start now points it at the running copy.
- **A large background photo could crash the phone app, again on every reconnect.** The image is now decoded once at screen size, drawn the right way up, and judged light or dark by what it shows; it is copied in off the main thread, pictures over 50 MB are refused with a message, and a failed import keeps the previous picture.
- **An unexpected error while handling one frame drops that frame** instead of closing the tray app; on the phone, one closes the link instead of the app. Seeking just as the player closed could drop the connection.
- A phone that stopped reading could stall the next phone's connection while the laptop cleaned up the old one. A connection that never sends HELLO is closed after 10 seconds.
- Text that ended in an emoji at the 255-byte limit arrived with a stray replacement character; both halves now cut before the emoji, identically, in one pass.
- The media state is no longer read every second while no phone is connected, and media reports can no longer arrive out of order.
- One failure drawing the volume and brightness readout no longer turns it off until the app restarts. Open log in the tray menu could close the app when Windows could not open the file.
- The macro editor no longer silently drops a macro with nothing to open on Save; it points at the macro instead.
- The macro grid updates in place as icons arrive and the Corners page as you pick, so TalkBack keeps its place, and the macro grid is sized from the screen's real system bars.
- Reconnecting could leave two ping loops running. A rotation no longer blanks the round-trip readout, and a link that closed during a rotation is no longer missed.
- Nearby devices is asked for once, with a way back after a refusal, including to the app's settings page; Open controls says why it is disabled.
- The Guide's page dots, the colour swatches, the top bar's icon buttons and the editors' round buttons are full-size touch targets; segmented controls and centred titles no longer clip or overlap at large font sizes.
- Screen readers read a slider's value as shown (×1.4, 100 dp), name colour swatches by colour, announce when the laptop drops and each reconnect attempt, and read out why a drawn shape was refused.
- Rotating the phone with a menu or dialog open no longer leaks it, the Guide stays on the page you were reading, and the Edgepad mark can no longer crash the app while it is laid out.
- The layout mirrors in right-to-left languages.
- The credits name Lato, the typeface both apps bundle, and Lucide's licence ships inside both apps; the player logos are credited as their owners' trademarks. The website lists the tray menu in its real order and no longer calls the gamepad "in development".

### Security

- **The laptop app's packages are locked.** Every NuGet package, transitive ones included, is pinned by version and content hash in `packages.lock.json`, and CI and the release restore in locked mode, so a package that changed under the same version fails the build rather than shipping.
- **Releases are signed in a job of their own that waits for the maintainer's approval**; the APK is built unsigned, and the signing key never shares a machine with the build. Each release carries `SHA256SUMS.txt` and a build provenance attestation that `gh attestation verify` checks.
- The website sends a Content-Security-Policy, `nosniff`, a referrer policy and a Permissions-Policy.
- The imported background photo is excluded from cloud backup and device transfer.
- The signing-key script keeps the key's password encrypted with DPAPI instead of in a plain text file.

## [3.1.1] - 2026-09-27

Two fixes to 3.1.0's new look. The wire protocol stays at version 4, so any 3.x half speaks to any other.

### Fixed
- **The corner dials sat in from the phone's real corners.** 3.1.0 kept tall dials from crossing by rounding
  the dials' corners wider than the screen's, which left a gap. They follow the display's own rounding
  again, and a tall dial's marks shorten smoothly into the corner instead, so they still never cross.
- **The laptop's volume and brightness pop-up had more room at its sides than above and below.** The
  padding is now the same on all four sides.

## [3.1.0] - 2026-09-27

A new look on both halves and the website. Nothing about the wire protocol moves: it stays at version 4,
so a 3.1.0 half still speaks to a 3.0.x one, though each half only looks new once it is updated.

### Changed
- **A new design everywhere.** Grouped rounded cards on a soft ground, in the manner of iOS; Lato in three
  weights instead of JetBrains Mono; sentence case instead of small spaced capitals; and one accent, a blue
  (#0068D6 in light, #4DA3FF in dark) kept for what is selected, on, live or the main action. The dark theme
  is a soft near-black with off-white text rather than pure black and white. Every text colour pair was
  computed at 4.5:1 or better.
- **The corner dials are redrawn** as dots and rounded pills with a glowing accent pointer. On a level dial,
  the notches for the amount you have light up, so it reads as a bent progress bar. The ends fade out.
- **Keyboard text size and macro labels moved onto the Settings page.** They were each a page with one
  control; macro labels is now a switch, "Show macro labels".
- **The laptop's tray menu** opens on a left click as well as a right one. It is restyled with a status
  header and a Start with Windows switch, and follows Windows' light or dark mode. The macros window is
  rebuilt as a dialog with a reorderable list, and the level overlay is a dark rounded pill.
- **The website** is rebuilt in the same design and has moved to
  [edgepad.vercel.app](https://edgepad.vercel.app). The old address redirects there. It now carries the full
  7:28 demo, with chapters and captions.

### Fixed
- **Corner dial lines crossed each other while you dragged a tall dial.** Every tick points at the centre
  of the corner's curve, so once a tick was longer than the curve's radius it passed that centre and crossed
  its neighbours. The dial height setting, and the growth while dragging, made that happen even at the
  default height. The dial's curve now widens as its ticks grow, and a unit test proves no two can cross at
  any height.
- **With reduced motion on, the website's section headings never appeared.**
- **`/docs` on the website returned "not found".**

## [3.0.1] - 2026-09-24

Five things found in the first look at 3.0.0, and one change the last of them dragged in. Nothing about
the wire protocol moves: it stays at version 4, so a 3.0.0 half and a 3.0.1 half still speak to each
other -- though an icon only grows if both halves come from this release.

### Fixed
- **A locked pad looked exactly like a working one.** The only sign was the lock button's icon going
  from grey to black, which is no sign at all on a surface that has just stopped answering. The pad now
  says which mode it is in and that the lock button is the way out. It sits above the gesture hints
  rather than under the buttons, because a corner dial draws its label about seventy dp in from the top
  and a locked pad still draws its dials.
- **A shape bound to lock the pad locked it silently.** Two places set the mode and only one of them
  knew about the new caption. There is one now.
- **The macro appearance toggle did not move when tapped.** It changed the setting and nothing on
  screen, which read as the setting not taking. The fault was older and wider than that one row:
  the segmented control and the list of choices both painted their selection once when they were built
  and left it, on the assumption that whatever owned the screen would rebuild it. Theme and Orientation
  hid it for a year because both rebuild the whole activity. They paint themselves now, and the fill
  slides to the option tapped rather than appearing there.
- **Picking what a shape runs threw you back to the top of the list.** Choosing a target rebuilt the
  page, and a rebuilt page brings a fresh scrolling view that starts at the top -- on a list longer than
  the screen, which that one is, every pick lost your place.
- **An icon-only macro button kept the room its missing name would have used,** and drew an outline
  round the picture. Both are gone: the button is the height of what is in it.

### Changed
- **The top buttons sit closer together upright,** at forty-eight dp rather than fifty-six; sideways
  they are unchanged, where the room was never the problem. Forty-eight is as close as they go, because
  a button's touch target is that wide and a tighter step would have two of them claiming the same
  pixels. The corner dials get sixteen dp of the top edge back either side.
- **Macro buttons fill the screen.** The grid picks the number of columns that makes the biggest button
  rather than the most that fit, so three macros are drawn large and fifteen small, and it still gives
  every button one height so a row holding a picture and a name cannot stand at two.
- **The laptop sends a bigger picture for each macro,** 128 pixels square rather than 48. Forty-eight
  was ample while a button drew its picture at a fixed size and visibly soft once a short grid drew it
  four times larger. The cost lands on the link -- an icon is several times the bytes it was -- and is
  paid when the macro grid opens, which is a screen with no trackpad on it, and never while a finger is
  moving the pointer. A phone from 3.0.0 refuses the larger icon and keeps the name instead, which is
  what it has always done with an icon it cannot take.

## [3.0.0] - 2026-09-24

The gamepad stops pretending. It drives a real Xbox controller on the laptop, its sticks and triggers
are analog, and which controls exist and what each one drives are the user's to choose and bind, with a
named layout kept per game. Carrying a whole controller needs a frame version 3 had no room for, so
**the wire protocol moves to version 4** -- its first move since 0.6.0, and the rule has always been
that this number moves only in a major release. **Install both halves from this release.** A 3.0.0 half
and a 2.x half refuse each other at the handshake and say so. One thing is lost on update, once: a
gamepad layout saved by 2.x is refused rather than migrated, which is under Changed.

### Added
- **The gamepad drives a real controller.** Every control on it used to send a key, and the stick threw
  its analog value away: the smooth travel under the thumb was quantised to eight compass sectors and
  pressed WASD, so a half push and a full push were the same key, and a game that reads controllers
  rather than keys saw nothing at all. The laptop now plugs a virtual Xbox pad into Windows, and the
  phone sends the whole controller in one frame -- the buttons, both analog triggers and four analog
  axes -- laid out byte for byte like Windows' own `XINPUT_GAMEPAD`, so the laptop copies each field
  onto the pad's report rather than translating it. Games that only ever accepted a controller can be
  played from the phone.

  A stick scales its magnitude rather than each axis on its own, which keeps a diagonal pointing where
  the thumb does instead of squaring the circle the thumb moves in. The dead zone comes out of the
  travel and what is left is stretched back over the range, so the first step past it is a nudge and
  the rim is exactly full deflection. That arithmetic is the part most likely to be wrong, so it lives
  in a file with no Android type in it and is tested on the JVM -- until now nothing covered touch to
  output at all, because it sat inside a view's touch handler where no test could reach it.
- **A keyboard fallback that says why it is a keyboard.** The virtual pad comes from **ViGEmBus**, a
  separate third-party driver the laptop may simply not have. Without it nothing goes quietly dead: the
  gamepad falls back to pressing keys and writes across the middle of the pad which of three states it
  is in -- waiting for the laptop to answer, no controller driver on the laptop, or the laptop could not
  plug the controller in. Which state it is in is the laptop's answer and not a setting: the phone asks
  for a controller when the gamepad opens and hands it back when it closes, and the laptop replies with
  a status token. A laptop too old to know the question never answers, which reads as waiting.

  Five layouts ship with the app rather than four. The new **Xbox** is every control bound to a real
  controller input, and does nothing at all in keyboard mode; **Xbox keys**, **Platformer**, **Racing**
  and **Shooter** are 2.x's keyboard layouts unchanged, they are the only kind that works on a laptop
  with no driver, and they stay one tap away in the same popup. Worth knowing before installing the
  driver: ViGEmBus was archived by its author in November 2023 and has had no release since, though
  that last release is signed and works. Edgepad neither bundles nor installs it.
- **The gamepad editor chooses the controls, binds them, and keeps one layout per game.** The editor
  could move a control and resize it and nothing else; which controls existed and what each one pressed
  were fixed in the presets. Long-press a control for its menu -- binding, size, label, delete -- and
  add one from the options popup. A binding is offered from exactly the set that fits that kind of
  control, built from one function the picker and the store share, so the list can never offer a
  pairing the store would refuse. The last option is always a keyboard key, because keyboard mode is
  where a laptop without the driver ends up and a control with no key does nothing there.

  Layouts are a library rather than a single saved arrangement, which is what per-game needs: save,
  save as, rename, delete, switch. The built-in presets are never stored -- a saved layout of the same
  name shadows one instead -- so Edgepad's own Xbox layout can always be got back and can never be
  renamed away. A name that collides costs a number and never a layout: a second **Elden Ring** becomes
  **Elden Ring 2**, because overwriting would throw away an arrangement that cannot be got back.
  Deleting the layout being played falls back to the built-in underneath it, or to the first there is;
  the set is never empty, because the presets are always in it.
- **Shapes drawn on the trackpad run an action or a macro.** Press one finger, hold it still until it
  ticks, then draw without lifting. On release the stroke is matched against the shapes drawn under
  Settings › Shapes, and the one it matches runs: a laptop action, a macro slot, or the pad's own
  focus or lock. A stroke that matches nothing does nothing, which is the right answer -- the
  alternative is the nearest binding firing on a scrawl. A second finger clears it, so scroll, pinch
  and the three- and four-finger swipes are untouched, and a drag refuses to arm it, since a drag's
  second press is also a hold. A phone with no shapes drawn behaves exactly as it did.

  Matching is a $1-style unistroke -- resample, centre, scale, compare point by point -- with two
  deliberate departures: the scale is uniform, because $1's per-axis box fit makes a tall I and a round
  O the same blob, and there is no rotation normalisation, because a C turned around is not a C. How
  close is close enough, and by how much the best match must beat the runner-up, are two constants at
  the top of one file. Both are guesses; no real stroke has been scored against them yet.
- **A lock button on the control surface.** A fifth button joins the row at the top, on the centre:
  settings, keyboard, lock, gamepad, macros. One tap hides the dials and the media and leaves the
  trackpad; a second tap inside the double-tap window locks the trackpad instead and puts the dials and
  media back, so the phone can sit in a pocket or under a palm and answer only its rulers. Any later
  tap returns the whole surface. A locked pad refuses the first touch, not only the ones after it, and
  every mode change cancels the touch in flight, so going to a locked pad mid-drag cannot leave the
  left button held with no release to come. The mode lives in the surface and is neither stored nor
  offered as a setting: a phone that came back up silently locked would read as broken.

### Changed
- **A gamepad layout saved by 2.x is refused rather than migrated, and the first preset takes its
  place.** This is the breaking change in the release, and it costs the positions of any controls
  dragged in 2.x, once. Migrating would have been a lie: a 2.x layout records where each control sits
  and nothing about what it drives, because in 2.x every control drove a key chosen by the preset, so
  there are no controller bindings in it to carry forward. Inventing them is the only other option, and
  a pad whose stick silently became something else is worse than a pad that starts from a preset.
- **Settings are grouped by the thing they configure.** The hub grouped by the kind of editor a row
  opened, which is why the keyboard's text size and the macro buttons' appearance both sat on a page
  titled "Background & pattern" -- a title that described neither. **CONTROLS** now holds the keyboard,
  the gamepad, the macro buttons and the media layout, each on its own page, and **Appearance** is left
  holding only the background and the pattern its title names. Natural scrolling moves to the Trackpad
  page beside the scroll speed, where it is a scrolling setting rather than the hub's one lone switch
  among links.
- **Orientation holds the control surface and the media-layout editor, and nothing else.** It was a
  single flag that forced every screen upright or sideways. The media-layout editor is pinned with the
  surface on purpose: a media layout has been stored per orientation since 2.3.0, so a phone turned
  mid-edit would quietly begin changing the other one. The keyboard and the gamepad stay sideways as
  before, and every other screen follows the phone.
- **The macro grid sizes its buttons and wraps to fit.** It was three across upright and five across
  sideways whatever the names were, under a heading that said "Macros" on a screen reached by tapping a
  macro button, above a line that counted the slots. The heading and the count are gone -- most of a row
  and a half handed back to the buttons -- and the back chevron stays. Every cell is as wide as the
  widest label in the grid, so no button is a different size from its neighbour, and a row takes as
  many as the screen has room for rather than a fixed number. Fifteen slots is unchanged, and is not a
  layout decision: fifteen names at sixteen bytes with fourteen separators is 254 of the 255 bytes one
  `TEXT` frame carries.

### Removed
- **The decorative rulers down the edges of the guide and the device list.** Tick marks that drew
  nothing and said nothing. The device list's wrapper went with them, since it existed only to stack
  the ruler over the page.

### Fixed
- **A key the phone was holding stayed pressed on the laptop when the link dropped.** The laptop
  remembers what it holds so a dead connection cannot leave anything down, and lifts the lot when the
  session ends -- but the call behind every key the on-screen keyboard and the gamepad send pressed the
  code straight through and recorded nothing. A thumb on the gamepad's stick is the case that makes it
  obvious: the stick holds its key down for as long as the thumb stays forward, so the window in which
  a drop stranded a key was the whole time the user was walking.

### Documentation
- **A landing page at the root, and the documentation at `/docs`.** The site was one long documentation
  page with a hero on top, which is the right page for someone who has already decided and the wrong
  one for someone who has not. The documentation moves to `/docs` whole -- its sidebar, its four
  sections and the tables generated from the protocol fixtures -- and the root becomes a page that
  explains what Edgepad is to somebody who has never heard of it. No figure for speed appears on either
  page, because none has been measured, and no testimonial, rating, download count or logo wall
  appears, because there are none. The limits are a section rather than a footnote: Bluetooth reaches
  one room and not the internet, both ends need it, the exe is unsigned so SmartScreen warns, and the
  secure desktop cannot be reached at all. A deep link into an old anchor is forwarded on the client,
  allowlisted against the documentation's own table of contents, because a static export cannot
  redirect.
- **The protocol page describes version 4's new rows**: the controller frame, the two actions that ask
  for and hand back the pad, and the status the laptop answers with. The page builds its tables from
  `protocol/frames.txt` and `protocol/actions.txt`, so the rows appeared the moment the fixtures moved,
  marked as not yet described until the prose caught up.

## [2.3.0] - 2026-09-22

Macro icons, a keyboard text size, separate media layouts for each orientation, and a round of
fixes from reviewing the last two pull requests. The wire protocol does not move: it stays at
version 3, so a 2.3.0 half and a 2.2.0 half still speak to each other.

### Added
- **Macro buttons show the program's icon.** Add a macro in the laptop's tray menu and the phone
  draws whatever that macro opens: a program's own icon, a document's file-type icon, or a picture
  you point the new optional **Icon** field at. Nothing to configure for the common case -- the
  icon comes from the target. A slot whose icon cannot be read keeps its name, which is also what
  a URL or a folder gets, and what the whole grid falls back to against an older laptop.
  Appearance gains **ICON + LABEL** or **ICON ONLY** for how the grid draws them.

  The wire protocol does **not** move: it stays at version 3. An icon does not fit the 255 bytes a
  TEXT payload holds, so it travels as new TEXT kinds -- 6 carries one piece of one icon, 7 is the
  phone asking for them -- and an unknown kind is dropped and counted on both sides, where an
  unknown frame type would have closed the connection and cost a major release. Icons are answered
  rather than pushed, so they cross the link when the macro grid opens and never while a finger is
  on the trackpad.
- **Plex is recognised in browser titles.** A Plex tab now shows as Plex on the phone rather
  than as the browser's name. It is safe to add only because of the word-boundary fix in 2.2.0:
  a bare substring test would have read it out of "complexity".
- **Keyboard text size.** Appearance gains a slider for how large the on-screen keyboard draws its
  key labels. A label always stays inside its key: when one would not fit, every label is drawn
  smaller together, so the keyboard never mixes sizes.

### Fixed
- **Portrait and landscape shared one media layout.** Moving or resizing the media pieces in one
  orientation moved them in the other too. Each orientation now keeps its own layout. Nothing
  moves on update: landscape starts as a copy of the layout you already had, and from then on
  editing one leaves the other alone.
- **Four paths could end the tray app.** Writing the log while it was open in an editor past its
  rotation size, a WMI brightness error other than the one caught, and the tray menu's Forget and
  Start with Windows could each throw where nothing catches it.
- **A bonded but untrusted device could drop the connected phone** just by connecting: the new
  session replaced the old one before it checked trust. It is now refused first, and so is any
  device while the trust file cannot be read.
- **A trusted phone that could not be saved left the laptop open.** If writing the trust file
  failed, the phone was admitted but not remembered, so every bonded device after it was treated
  as the first. It is now remembered until the app quits. An unreadable folder is also no longer
  mistaken for a missing file.
- **Opening the tray menu rewrote the Start with Windows entry** every time, and deleted it if the
  registry read failed. It now writes only when you click it.
- **A macro saved while icons were loading could put an old icon on the wrong button.** The laptop
  now stops sending the old list's icons the moment the list changes.
- **An icon claiming an enormous size could crash the phone** while decoding. Anything larger
  than 256px is ignored.
- **Starting Edgepad normally while a copy ran as administrator crashed it.** It now says an
  administrator copy is running and how to quit it.

### Security
- **Every GitHub Action is pinned to a commit SHA,** including the four in the release job that
  decrypts the signing key, and checkouts no longer keep their credentials.

## [2.2.0] - 2026-09-19

Three fixes and the first outside contribution. Nothing about the wire protocol moves:
it stays at version 3, so a 2.2.0 half and a 2.1.0 half still speak to each other.
Update both anyway -- the browser-title fix is on the laptop and what it corrects shows
up on the phone.

### Fixed
- **A service name matched inside an ordinary word named the wrong thing.** The laptop reads
  the service out of the browser's window title, and it matched with a plain substring test.
  It also searches *every* visible browser window, not just the one playing, and returns on
  the first title that matches anything — so a tab titled "Twitches (2005)" made the phone say
  **Twitch** while the tab actually playing said YouTube right there in its own title. Each
  name now has to stand as its own word. The trailing lookahead is deliberately not a second
  word boundary: "Paramount+" and "Disney+" end in a non-word character, which has no boundary
  after it, so the obvious spelling would have matched neither. All nineteen names and the
  false positives are covered by tests.

### Changed
- **The trackpad stopped allocating on the touch path.** `ControlSurface` built a fresh pair of
  `FloatArray`s for every touch sample handed to the gesture recogniser, and for every
  historical sample inside each event. The surface asks for unbuffered dispatch, so samples
  arrive as fast as the digitiser makes them: one finger dragging produced a steady stream of
  short-lived garbage on the one path in the app written to be fast — the same defect fixed in
  the gamepad in 1.0.0, which Android lint cannot see because `DrawAllocation` only inspects a
  method literally named `onDraw`. It now fills one pair of buffers sized once at
  `MAX_POINTERS` and passes an explicit finger count. No gesture, threshold or feel constant
  moves, and the recogniser's tests are unchanged — `count` defaults to the array's own size,
  so every existing caller reads as it did.

### Tests
- **The shared protocol fixture now carries non-ASCII titles.** Every `TEXT` line in
  `protocol/frames.txt` was pure ASCII, so nothing proved the two codecs agreed on a
  single multi-byte character -- and `TEXT` is the frame that carries track titles and
  artist names, which routinely are not. Three lines added, two, four and three bytes of
  UTF-8, each with a UTF-8 byte count that differs from its UTF-16 length: if either side
  ever counted UTF-16 units, the length header would not match and both suites would fail
  on the same line. Contributed by [@wized2](https://github.com/wized2) in
  [#7](https://github.com/akshit-bansal11/edgepad/pull/7) -- the first outside change to
  Edgepad. Their three lines landed under `TEXT` kinds 4, 5 and 6, which are already
  `REFRESH_RATES` and `MACROS` and, for 6, nothing at all; the codecs do not validate the
  kind byte, so both suites passed and the documentation site would have published the
  contradiction. Corrected to kind 0, `NOW_PLAYING`, keeping the characters exactly.

## [2.1.0] - 2026-09-19

Both apps now carry a link to the documentation, and the documentation now exists. Nothing
about the wire protocol moves: it stays at version 3, so a 2.1.0 half and a 2.0.0 half
still speak to each other. Update both anyway, so both ends know where the manual is.

### Added
- **A link to the documentation in both apps.** The phone gets a **Documentation** row under
  Settings › Help, beneath the Guide; the laptop gets a **Documentation** item in its tray
  menu. Both open <https://edgepad-docs.vercel.app>. One page, linked from both halves,
  rather than each half explaining itself. Neither touches the wire protocol.

### Documentation
- **The README's tray-menu listing was stale.** It had never mentioned **Macros…**, added in
  2.0.0, and now also names **Documentation**.
- **A documentation site, in `site/`.** One page: what Edgepad is, how to install and use
  it, the architecture of both halves, the wire protocol, the trust model, and the
  developer guide. Its frame, action and control tables are generated from
  `protocol/frames.txt` and `protocol/actions.txt` at build time — the same two fixtures
  both test suites read — so the page cannot drift from the apps the way a hand-typed
  copy would. A fixture it cannot parse fails the build rather than rendering an empty
  table. Next.js, checked by its own gate (Biome, ESLint, tsc) in its own workflow, which
  runs only when `site/**` or `protocol/**` changes.
- **`SECURITY.md` claimed the phone cannot send a key code.** It can, and always could:
  `KEY` carries a raw Windows virtual-key code and `TEXT` kind 3 carries arbitrary text,
  because that is what the phone's keyboard screen is. 2.0.0 corrected this claim in
  three places and missed this one, which is the file a reader checks first. The action
  and control table keeps the two halves independently versionable; it is not a
  containment boundary. The trust boundary is the Bluetooth pairing plus
  trust-on-first-use.

## [2.0.0] - 2026-09-17

Macro buttons: the phone can now launch things on the laptop. That is the headline, and it is why this is a
major release rather than a minor one — **the wire protocol is unchanged at version 3**. The refresh-rate
dial and the macro buttons are new ids in tables that already existed, and an unknown id is dropped and
counted rather than treated as an error, so a 2.0.0 half and a 1.0.0 half still speak to each other. Update
both anyway: only the pair knows about the new controls.

### Added
- **Macro buttons.** The laptop's tray menu gains a Macros editor: name an app, a document, a folder or a
  URL, and it appears as a button on the phone — a 5x3 grid, fifteen of them. Fifteen is what one frame can
  name, so a full grid always arrives labelled rather than trailing off into blank buttons. The phone sends
  a slot number, never what the slot opens: a button cannot be repointed from the phone, and the laptop's
  own list is the only thing that decides what runs.
- **A refresh-rate dial.** Steps the laptop's display through the rates it actually offers, filtered to the
  resolution and colour depth already in use so a rate can never drag the desktop to another size. The
  switch is for this session only; a dial should not decide what the desktop boots at.
- **An on-screen readout on the laptop.** Sliding volume, microphone or brightness from the phone now shows
  a small panel on the laptop. Windows draws one for its own volume keys but not for a level set through
  Core Audio or WMI, so until now brightness changed with no feedback at all.
- **Pointer speed and scroll speed** are settings rather than constants, on the renamed Trackpad screen.
- **A sensitivity of its own for each dial kind.** Volume runs 0-100 under a thumb and wants a slow ruler
  where the app switcher wants a fast one. A dial left on SHARED still follows the one slider.

### Changed
- **Two-finger gestures are fixed and no longer assignable.** Drag to scroll, pinch to zoom, tap to
  right-click. They are what a hand already expects from a trackpad, and a phone that answers them
  differently reads as broken rather than as configured. Three and four fingers stay assignable.
- A dial still goes in one of the four corners and nowhere else. Seven kinds now compete for those four
  places, which is the corners screen's job to settle.
- **What the app says about its own security is now true.** Three places — including a label in the Macros
  window — claimed the phone "can never name a program of its own". It never could not: the phone's
  keyboard sends a raw key code and arbitrary text straight to the laptop, because that is what a keyboard
  screen is, and Win+R with a typed line is already arbitrary execution. The macro index is still worth
  having, but it contains nothing the keyboard does not already allow. A paired phone is a trusted input
  device, and the trust boundary is the Bluetooth pairing, not the macro list.

### Fixed
- **Two-finger scroll no longer starts late.** Every sample advanced the last-seen position, including the
  ones spent below the slop deciding scroll from pinch, so the travel spent deciding was dropped and every
  stroke began 8 dp behind the finger. Pinch never had the bug, because it only advances its reference once
  a mode is settled.
- **A macro added while the phone is connected appears at once.** The names went out once at the handshake
  and never again, so a new button needed the app closed and opened.
- **Reconnecting during a refresh-rate change could kill the tray app.** The mode list was read twice while
  a reconnect was emptying and refilling it; between the two reads it could be empty, and an unhandled
  error on a background thread ends the process rather than the dial.
- **A phone flipping between two refresh rates could blank the screen for ever.** A switch to the rate
  already in force is now free.
- **OK in the Macros window could freeze the laptop app.** It wrote to the Bluetooth socket on the thread
  drawing the interface, so a phone that had stopped reading took the tray, the editor and the menu with it.
- **A fast dial drag could bog the laptop down.** The on-screen readout queued a repaint per frame from a
  higher-priority thread; it now keeps one in flight and draws the newest value.
- The laptop's log stopped recording display failures after the first one, which was usually written at
  startup — so the errors it exists for were the ones it silenced.

### Documentation
- PROTOCOL.md records why new ids did not move the version, and what would.

## [1.0.0] - 2026-09-16

The first stable release. How the app behaves is unchanged from 0.10.0; what changes is the promise around
it. The wire protocol is settled at version 3 and now only moves in a major release, and the repository is
arranged for someone other than its author to work in.

### Changed
- Both layout editors draw on one shared canvas: the dot grid, the border, the centre lines and the
  snapping existed twice, in two files that had drifted apart in small ways.
- The gamepad's shape rules — a shoulder button's proportions, the d-pad's grid and which of its cells are
  arms — are in one place instead of being declared separately by the editor and the live gamepad.
- The control surface's gear, keyboard and gamepad buttons are one list, rather than three of every field
  and a branch each in six methods.
- A slider over a range of settings carries its own step arithmetic; each screen used to write the same
  three formulas by hand, and one screen wrote one of them out three times.
- `Perimeter` is the single place that says a screen has four corners. Three files each had their own copy.
- On the laptop, one table decides whether a key is an extended key. There were two, which could disagree.

### Fixed
- The gamepad no longer allocates while drawing (a rectangle per d-pad cell, every frame) or while being
  touched (a direction-bit array on every change). Android lint's `DrawAllocation` only inspects a method
  literally named `onDraw`, so neither was ever reported.
- The changelog had two different `0.9.5` sections. The release workflow reads the first match, so the
  second could never have been published.

### Documentation
- The README says what Edgepad is, who it is for and what it replaces, before any badge.
- CONTRIBUTING covers building each half, running the two against each other, what cannot be checked
  without a phone and a laptop to hand, and where to start without them.
- ARCHITECTURE explains the golden protocol fixtures: `protocol/frames.txt` and `protocol/actions.txt` are
  read by both test suites, so changing one side's codec without the other fails a test rather than
  shipping two apps that no longer understand each other.

## [0.10.0] - 2026-09-15

The phone app is redesigned after the owner's 2026-09-15 design. The protocol and the laptop app are unchanged; install both from the same release as always.

### Added
- A guide in five pages (why Edgepad, its anatomy, the surface, the keyboard, the gamepad), shown one page at a time with a drawing or all on one scrolling page. It opens on the first run, ending at FIND MY LAPTOP, and again from Settings › Help › Guide.
- The Devices screen shows the connected laptop's live round trip beside it, a ring round the dot while a connection is being made, and a Bluetooth settings button in its title row.
- Settings pages of their own for Corners, Dial feel and Background & pattern, each summarised on the Settings screen, and the app and protocol versions at its foot.
- The layout editors and the gamepad have an options button whose popup holds the media size, the presets, RESET and DONE. The gamepad's popup also opens the layout editor.

### Changed
- JetBrains Mono (OFL) for every piece of text, bundled with the app; pure black on white or white on black, with the design's greys.
- A 52 dp title row on every page, square segmented controls, 48 dp buttons, and two columns on every settings page when the phone is sideways.
- Corners and gestures are picked from a list on the page, with a dot on the current choice, instead of a dialog.
- The layout editors fill the screen with the system bars hidden, as the surface does, so what is laid out has the surface's proportions. Pieces at rest are dashed; the one being dragged lifts on a shadow. RESET in the media editor also resets the size.
- The now-playing logo is 40 dp and the play button 52 dp.

### Removed
- The old onboarding screen, replaced by the guide.

## [0.9.5] - 2026-09-12

### Fixed
- The Windows exe and tray icon are the supplied `assets/edgepad-light.svg`, rendered from the file itself. 0.9.3 had redrawn the mark by hand: the arc came out the wrong radius, the mark sat off centre, and the tile was the wrong grey.
- The Android launcher icon takes the brand's colours (#CDCDCD on #1A1A1A). Its drawing is unchanged: the launcher masks its outer edge, so the mark stays inside the safe zone rather than filling the tile as the app icon does.

## [0.9.4] - 2026-09-12

### Added
- The Edgepad mark on the onboarding, finder and Settings screens, from the owner's two SVGs: a dark tile on the light theme, a light tile on the dark one. The README shows whichever matches the reader's theme.

## [0.9.3] - 2026-09-12

### Added
- The Windows exe and its tray entry carry the Edgepad mark, the same corner dial as the Android launcher icon. The mark is in the repository as `assets/edgepad.svg`.

## [0.9.2] - 2026-09-12

### Fixed
- Prime Video, Apple TV, Apple TV+ and Peacock showed their light logo on the dark theme and their dark logo on the light theme; the files are named for the theme they belong to, and are now picked that way.

## [0.9.1] - 2026-09-12

### Changed
- Every icon in the app is now a [Lucide](https://lucide.dev) icon (ISC): the refresh arrow and gear on the finder, chevrons, the gear, keyboard and gamepad buttons on the surface, skip, play and pause. A player without a logo of its own shows a music note instead of its initial. The player logos are unchanged.
- The dial preview in Settings scales down when the ruler is longer than its box, so a length past 150 dp is seen growing instead of running off the edge.
- Slider steps sit a little further below the track, and every slider has room under it.
- The corner dials grab a shallower band of the trackpad at the bottom corners, and at every corner when the phone is sideways; upright, the top corners keep the deep band.

## [0.9.0] - 2026-09-12

### Added
- The finder has a refresh button that re-reads the paired list, and a gear into Settings, in its title row.
- A Landscape toggle under Appearance: the app is held upright or sideways, never rotating freely. The keyboard, the gamepad and the gamepad layout editor are always sideways.
- Laptop: a browser playing Netflix, YouTube, Prime Video and other services is named after the service, read from the browser window's title, so the phone draws the service's logo instead of the browser's initial.

### Changed
- Corner rulers are trimmed at their far ends so two never overlap and none runs under the buttons at the top; the gear, keyboard and gamepad buttons are spaced 64 dp apart.
- The now-playing block and transport are hidden while the laptop has no player open; that room is trackpad.
- Keyboard modifiers: Shift, Ctrl, Alt and Menu are down while held, and a tap alone presses them at once and arms them for the next key. Win is an ordinary key, so a tap opens Start immediately instead of after the next key.
- Settings: slider steps are dots under the track; the theme, control colour, background and pattern choices are lower pills; colours are picked from a strip of swatches instead of hue, saturation and value sliders.

### Removed
- The SETTINGS link at the bottom of the finder, and the hue, saturation and value sliders.

## [0.8.1] - 2026-09-12

### Fixed
- The control surface crashed on a portrait phone since 0.7.1: the now-playing box's smallest width was larger than the room between the corner dials, and the clamp threw. The box now keeps its minimum and overlaps the dials' reach instead. The crash hit on every launch that auto-connected, and on Back from Settings.

## [0.8.0] - 2026-09-12

### Added
- A full on-screen keyboard: six rows with function keys, numbers, modifiers that stay held until the next key, arrows, and a back button to the controls. Several keys can be held at once.
- A gamepad screen: buttons, shoulders, a d-pad and a stick, each mapped to keyboard keys on the laptop, with multi-touch so a thumb on the stick and a button press work together. Four presets (Xbox, Platformer, Racing, Shooter).
- A gamepad layout editor with the same snap grid and centre lines as the media layout: drag any control, long-press to resize, pick a preset, reset. Reached from the gamepad's Edit button or from Settings.
- Protocol: a KEY frame (0x22) presses or releases one key by Windows virtual-key code; the laptop sends scan codes too, so games see the keys.

### Changed
- The keyboard button at the top of the surface opens the keyboard screen instead of the phone's own keyboard; a gamepad button sits beside it.

## [0.7.2] - 2026-09-12

### Added
- Every finger on the trackpad is drawn; one finger leaves a fading, tapering tail, and two fingers show the line between them and a ring on their span while pinching.

### Fixed
- Two-finger taps and other multi-finger gestures: a second finger landing moved the gesture's centroid and counted as a slide, so no multi-finger tap ever fired.

## [0.7.1] - 2026-09-12

### Added
- A size slider on the Media layout page scales every media piece.
- The now-playing box fits its title, centred on its position, and cuts long titles with an ellipsis before reaching the corner dials.

### Changed
- Dial length and height default to their smallest values (100 dp, x0.6), and the sliders reach further down (60 dp, x0.4).
- Every slider in Settings is a plain line with a tick at each step and a round thumb.
- Theme, control colour, background and pattern choices are rounded pills.
- The square grid at 35 dp and 15% is the default pattern.
- The play/pause button is smaller.
- The media layout grid snaps every 12 dp.
- The laptop's name and round trip no longer sit on the surface; Settings shows them.

### Fixed
- Logos with transparent gradient stops (Netflix) did not render; logos are drawn to bitmaps.
- The Forget button lost its side padding to its border.

## [0.7.0] - 2026-09-12

### Added
- Player logos from the bundled SVGs, in their own colours; dark and light variants follow the theme.
- Backgrounds for the control surface: a colour, a gradient with an angle, or an imported image, with an optional grid, dot or checker pattern with its own size, colour and opacity.
- One control colour for every dial, button and label, or automatic contrast against the background.
- A live preview of a corner dial under the dial length and height sliders.
- The media layout grid snaps pieces to 24 dp points and to the centre lines, which light up when a piece sits on them; a Reset button.

### Changed
- The keyboard types on the laptop as each character is entered, rather than when a suggestion is chosen.
- The keyboard button sits at the top beside the Settings gear.
- The media controls default to the bottom: the player and the track, then previous, play and next under them. The progress line under the track appears only when no corner holds the Media dial, and can be slid to seek.

### Fixed
- The play/pause button showed a plain disc; the play and pause glyphs are drawn again.

## [0.6.2] - 2026-09-11

### Added
- Documentation: architecture, wire protocol, contributing, security and this changelog; issue and pull-request templates; Dependabot.

### Changed
- Release notes come from the changelog.
- Housekeeping from a review of both apps; no behaviour change intended.

## [0.6.1] - 2026-09-11

### Added
- Dial length and dial height in Settings.

### Changed
- The Settings gear is drawn as a cog.
- Settings pages hide the scroll bar; the Forget button has room round its label.

### Removed
- The keyboard-backlight row, which had nothing behind it.

## [0.6.0] - 2026-09-11

### Added
- A keyboard button: the phone's keyboard types on the laptop (protocol 3, TEXT kind 3).

### Changed
- The gear sits at the top-edge centre in both orientations.
- The plain screens use the system sans for labels, with larger sizes and taller rows.

## [0.5.0] - 2026-09-11

### Added
- Every two-, three- and four-finger gesture can be assigned an action in Settings, including continuous ones that step with the swipe (volume, brightness, zoom, app switcher). Actions 31 to 34 on the laptop.
- A Media layout screen: drag the now-playing block, the play button and the skip pair anywhere.
- Drawn marks for the popular players.

### Changed
- Dials live only in the four corners; Settings picks each corner's dial.
- The trackpad has no box or lines, hints are off by default, and the Apps ruler shows no number.

### Removed
- Edge dials and the drag-along-the-edge placement editor.

## [0.4.0] - 2026-09-11

### Added
- The device list shows only paired computers; tapping one connects.

### Changed
- Now playing, progress and transport sit together; the trackpad box is gone.
- In landscape, corner dials stay and edge dials turn onto the long edges.

### Fixed
- Quitting the laptop app threw inside Bluetooth's StopAdvertising, which left a stuck process holding the single-instance lock so no update could take over and the phone could not reconnect.
- The laptop's media reader failed while a player started or closed.

## [0.3.2] - 2026-09-11

Superseded by 0.4.0 before it was tagged; its fixes are listed there.

## [0.3.1] - 2026-09-11

### Fixed
- The controls crashed on opening: a placeholder edge path clamped its radius into an empty range.

## [0.3.0] - 2026-09-11

### Added
- The owner's design: edge rulers you slide along, bending round the display's own rounded corners; monochrome screens for onboarding, finding the laptop, settings and connection lost; a landscape layout; sensitivity, haptics, snapping, natural scrolling, hints and a dark/light switch.
- The laptop follows brightness changed on the laptop itself, and sends the media timeline (protocol 2).
- A newer laptop app asks the running one to quit and takes over; the tray menu shows the version.

### Fixed
- Values reset to 0 when the controls were reopened or the phone rotated; the laptop's last report is now kept by the activity.

## [0.2.0] - 2026-09-11

### Added
- The phone's controls: corner dials for volume, brightness, media and more, placeable along the edges; a trackpad with one- to four-finger gestures; a media bar; a picker that remembers the laptop; onboarding; a reconnecting screen; a dark/light toggle.
- Laptop state back to the phone: volume, mute, microphone and brightness, with audio changes watched live; media sessions with now playing, app name, position and seek; TEXT frames and the media-position control.
- The exe is a compressed single file.

## [0.1.0] - 2026-09-11

### Added
- The Bluetooth link: an RFCOMM service on the laptop, a phone that connects to it, and a live round-trip readout.
- The laptop's action layer: a dispatcher for every frame, input injection that releases held keys when a session ends, Core Audio volume and microphone, WMI brightness, trust on first use, start with Windows.
- CI for both apps and a tag-triggered release with a signed APK and a self-contained exe.

[Unreleased]: https://github.com/akshit-bansal11/edgepad/compare/v6.0.0...HEAD
[6.0.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.6.0...v6.0.0
[5.6.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.5.1...v5.6.0
[5.5.1]: https://github.com/akshit-bansal11/edgepad/compare/v5.5.0...v5.5.1
[5.5.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.4.4...v5.5.0
[5.4.4]: https://github.com/akshit-bansal11/edgepad/compare/v5.4.3...v5.4.4
[5.4.3]: https://github.com/akshit-bansal11/edgepad/compare/v5.4.2...v5.4.3
[5.4.2]: https://github.com/akshit-bansal11/edgepad/compare/v5.4.1...v5.4.2
[5.4.1]: https://github.com/akshit-bansal11/edgepad/compare/v5.4.0...v5.4.1
[5.4.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.3.1...v5.4.0
[5.3.1]: https://github.com/akshit-bansal11/edgepad/compare/v5.3.0...v5.3.1
[5.3.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.9...v5.3.0
[5.2.9]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.8...v5.2.9
[5.2.8]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.7...v5.2.8
[5.2.7]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.6...v5.2.7
[5.2.6]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.5...v5.2.6
[5.2.5]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.4...v5.2.5
[5.2.4]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.3...v5.2.4
[5.2.3]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.2...v5.2.3
[5.2.2]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.1...v5.2.2
[5.2.1]: https://github.com/akshit-bansal11/edgepad/compare/v5.2.0...v5.2.1
[5.2.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.1.0...v5.2.0
[5.1.0]: https://github.com/akshit-bansal11/edgepad/compare/v5.0.1...v5.1.0
[5.0.1]: https://github.com/akshit-bansal11/edgepad/compare/v5.0.0...v5.0.1
[5.0.0]: https://github.com/akshit-bansal11/edgepad/compare/v4.2.1...v5.0.0
[4.2.1]: https://github.com/akshit-bansal11/edgepad/compare/v4.2.0...v4.2.1
[4.2.0]: https://github.com/akshit-bansal11/edgepad/compare/v4.1.0...v4.2.0
[4.1.0]: https://github.com/akshit-bansal11/edgepad/compare/v4.0.0...v4.1.0
[4.0.0]: https://github.com/akshit-bansal11/edgepad/compare/v3.5.0...v4.0.0
[3.5.0]: https://github.com/akshit-bansal11/edgepad/compare/v3.4.0...v3.5.0
[3.4.0]: https://github.com/akshit-bansal11/edgepad/compare/v3.3.0...v3.4.0
[3.3.0]: https://github.com/akshit-bansal11/edgepad/compare/v3.2.0...v3.3.0
[3.2.0]: https://github.com/akshit-bansal11/edgepad/compare/v3.1.1...v3.2.0
[3.1.1]: https://github.com/akshit-bansal11/edgepad/compare/v3.1.0...v3.1.1
[3.1.0]: https://github.com/akshit-bansal11/edgepad/compare/v3.0.1...v3.1.0
[3.0.1]: https://github.com/akshit-bansal11/edgepad/compare/v3.0.0...v3.0.1
[3.0.0]: https://github.com/akshit-bansal11/edgepad/compare/v2.3.0...v3.0.0
[2.3.0]: https://github.com/akshit-bansal11/edgepad/compare/v2.2.0...v2.3.0
[2.2.0]: https://github.com/akshit-bansal11/edgepad/compare/v2.1.0...v2.2.0
[2.1.0]: https://github.com/akshit-bansal11/edgepad/compare/v2.0.0...v2.1.0
[2.0.0]: https://github.com/akshit-bansal11/edgepad/compare/v1.0.0...v2.0.0
[1.0.0]: https://github.com/akshit-bansal11/edgepad/releases/tag/v1.0.0

<!-- 0.1.0 through 0.10.0 have no links on purpose. They were built before this repository had tags of
its own, and no v0.x tag exists on it, so a compare link would lead to a 404; nothing records which commit
each was cut from, so no commit range is offered in its place. v1.0.0 is the first tag. -->
