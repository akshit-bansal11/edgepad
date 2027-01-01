# What Edgepad uses

Everything Edgepad takes or needs, however big or small, so you know what access you are giving. Nothing here is used until a feature needs it. Wi-Fi network names, your location, contacts and photos are never asked for. Android calls the permission for playback sound the microphone permission; Edgepad does not record the microphone. The same text is on the phone: Settings, About, What Edgepad uses (and a link on the first screen of the first run). A test fails when the phone's manifest declares a permission this list lacks.

## Permissions on this phone

| Permission | What it is for | Asked? |
|---|---|---|
| `BLUETOOTH` | Android 9 to 11 only: connect to a laptop you already paired. Android 12 replaced it with `BLUETOOTH_CONNECT`. Never scans for or reads other Bluetooth devices. | Granted with the app; Android never asks |
| `BLUETOOTH_CONNECT` | Android 12 and later: connect to a laptop you already paired in Android's Bluetooth settings. Never scans for or reads other Bluetooth devices. | Yes, the first time you open Devices |
| `BLUETOOTH_ADVERTISE` | Android 12 and later: let the phone be found for two minutes when you tap Make discoverable, so a computer or TV can pair with it as a keyboard and mouse. Nothing leaves the phone except what you type or move on it. | Yes, the first time you open that page |
| `ACCESS_LOCAL_NETWORK` | Find laptops on your own Wi-Fi and talk to them. | Yes, before the first Wi-Fi search |
| `ACCESS_NETWORK_STATE` | Tell Wi-Fi, USB tethering and mobile data apart, to find laptops. | No |
| `CHANGE_WIFI_MULTICAST_STATE` | Needed to find laptops on the Wi-Fi; Android also accepts it as a reason to let the connection service run in the background. | No |
| `INTERNET` | Carries the link to your laptop over Wi-Fi or USB. Edgepad itself uses the internet only to ask github.com for the newest version, to download an update you chose. | No |
| `REQUEST_INSTALL_PACKAGES` | Install an Edgepad update you chose to download. The store build (`Edgepad-<version>-store.apk`, for F-Droid and IzzyOnDroid) does not have it. | Yes, the first time: allow installs from Edgepad |
| `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | Android 12 and later: install that update without a second question. Edgepad only. The store build does not have it. | No |
| `FOREGROUND_SERVICE` | Keep the link alive while Edgepad is minimized, with a notification (Stay connected in Settings, on by default). | No |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Marks that service as one that keeps a connection to a device, your laptop. | No |
| `POST_NOTIFICATIONS` | The connection notice, file transfers, AI permission requests and, if you turn it on, your laptop's notifications. | Yes, once, Android 13 and later, after the introduction |
| `SYSTEM_ALERT_WINDOW` | Only for the floating dials you switch on yourself. | Android sends you to its settings page; Edgepad never asks otherwise |
| `WRITE_SETTINGS` | Set this phone's screen brightness from your laptop, only while Control from the laptop is on. Automatic brightness is switched off while the laptop changes it and put back when the screen stops being shown. | Android sends you to its settings page, from a notification the first time the laptop asks |
| `VIBRATE` | Only for Haptic feedback, which you can turn off on the Accessibility page. | Granted with the app; Android never asks |
| `WRITE_EXTERNAL_STORAGE` | Android 9 only: save what the laptop sends, captures and camera photos and recordings into Downloads, Pictures and Movies. Android 10 and later need no permission for that, and this one is not given to them. | Yes, at the first save |
| `RECORD_AUDIO` | Android lists this as the microphone. Edgepad uses it only to send the sound other apps play, while it shows its screen on a laptop and you turned sound on at the laptop. The microphone is never used. Refusing leaves the picture working. On Android 14 and later the phone's sound is sent only when Control from the laptop is switched on, because only then does Android share the whole screen for certain; Android 13 and earlier always share the whole screen. | Once, when you agree to show this phone's screen |
| `CAMERA` | For Scan QR on the Devices page, to read the code a laptop shows when pairing, and for a laptop you allowed, to send it the picture while it uses the camera. Nothing is recorded or saved. | Android asks the first time either needs it |
| `FOREGROUND_SERVICE_CAMERA` | Marks the service that keeps the camera running, with its notification, while a laptop uses it. | No |
| `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Marks the service that shows this phone's screen on your laptop, only after you allow Android's prompt, with a notification that has Stop. | Android asks before every screen share |
| `WAKE_LOCK` | Keep the phone's processor running while a laptop uses its camera with the display off, and keep Wi-Fi awake while Edgepad is in front and connected over Wi-Fi. | No |

**Accessibility** is not a permission in this table either. It is a switch in Android's own settings (the service is bound with `BIND_ACCESSIBILITY_SERVICE`), used for Control from the laptop. It is off until you turn it on, both there and in Edgepad, and Edgepad taps, scrolls and types only while the laptop shows this screen. **Android 9 to 12:** it can retrieve window content, of which Edgepad reads only the focused text field, to edit it; password fields are left alone, so typing in them does not work. **Edgepad's keyboard (Android 9 to 12):** optional, off until you turn it on in Android's keyboard list (`BIND_INPUT_METHOD`). While it is chosen and the laptop controls this phone, what the laptop types goes through it, Tab, Enter and passwords included. It reads only the kind of field it is in, stores nothing, and switches back to your keyboard when control ends. **Android 13 and later:** it reads no window content and types through its own input method. Nothing typed, clicked or read is logged, saved or sent anywhere.

**Notification access** is not a permission in this table. It is a special access that Android keeps in its own settings page, and Edgepad uses it only while you have turned on Send phone notifications to laptop. Android 13 and later can block it for an app installed from a file; tap the three dots on Edgepad's App info page and choose Allow restricted settings.

**The store build** has no updater: no Updates row, no update check, and neither of the two install permissions above. F-Droid or IzzyOnDroid updates it.

**Voice typing** uses your phone's own speech recogniser, which may send the audio to its provider, such as Google. Edgepad does not record the microphone for it and never receives the audio, only the text.

Bluetooth needs no location permission on any version, Android 9 to 11 included: Edgepad only lists the devices you already paired and opens a socket to them, and never scans for nearby devices. Pairing is done in Android's own Bluetooth settings.

## What goes between phone and laptop

From this phone to the laptop:

- **Your input.** Touches, keys, text you type, gamepad and pen strokes, and buttons such as volume and brightness. Only while a laptop is connected. On Android 9 to 12 you can turn on Edgepad's own keyboard, which types what the laptop sends while it controls this phone: it reads only what kind of field it is in, and stores nothing.
- **Clipboard.** Text or an image you copy: by itself only if you turn on Share clipboard, and only when Edgepad is on screen, as Android allows; or when you tap Send copied on the connection notification, which reads the clipboard once, with Share clipboard off on the phone too. The laptop's own switch must be on, and a copy marked private is never sent.
- **Files and shares.** A file, text or image you send on purpose, or share to Edgepad, and text you select and hand over with Send to laptop. Sent after you tap Send.
- **Which pages are open.** Which dashboard pages the phone shows, so the laptop reads CPU or AI data only while one is on screen.
- **Your answers.** The PIN you type, and Approve or Deny for an AI tool's permission request.
- **Phone notifications.** The app, title and short text of a notification on the phone, and a reply you type, only if you turn on Send phone notifications to laptop and the laptop has its own switch on. Shown live, never stored or logged. Off by default.
- **Folders and big files.** The same files and names as before, nothing more. Folders keep their sub-folder names.
- **Auto-lock.** One on or off value. Nothing else is sent.
- **This phone's screen and camera.** Video of the screen, only during a share you allowed, or of the camera, only for a laptop you allowed. Over Wi-Fi or USB, never Bluetooth. Not recorded or stored.
- **This phone's sound.** What apps on the phone are playing, only during a screen share and only while you have turned sound on in the window on a Windows laptop. Apps that do not allow capture are not heard. Never the microphone. On Android 14 and later the phone's sound is sent only when Control from the laptop is switched on, because only then does Android share the whole screen for certain; Android 13 and earlier always share the whole screen. Over Wi-Fi or USB, never Bluetooth. Not recorded or stored.
- **Touches on the laptop's screen.** While you view it, taps, drags, scrolls and typing go to the laptop.
- **Your switches.** Notifications, Developer mode, where captures are saved, pen size and colour, and whether to report the app in front.

From the laptop to this phone:

- **What the laptop is doing.** What is playing and in which app, volume, brightness, display size and refresh rates, the laptop's name and system, the battery of the laptop and of its connected devices, and the name of the audio output. While a phone is connected, a Windows laptop asks a device for its battery at most every 10 minutes, and looks only once at a device that cannot tell one.
- **Control of this phone.** Clicks, drags, scrolling, typing and pasted text from the window that shows this phone's screen on a Windows laptop, only during a screen share you allowed and while Control from the laptop is on. Never logged or stored.
- **The laptop's screen and camera.** Video, only while you view it on the phone; the camera only while its owner's switch is on. Over Wi-Fi or USB, never Bluetooth. Not recorded or stored.
- **The laptop's sound.** Everything a Windows laptop's default output is playing, other programs included, only while you view its screen and have turned sound on at the phone, never while the laptop is locked. The laptop's speakers are muted meanwhile. Never its microphone. Over Wi-Fi or USB, never Bluetooth. Not recorded or stored.
- **That a text box has the focus.** Only after a click you sent, and only while Open the keyboard on text boxes is on (it is by default): the laptop says that a text box has the focus and nothing else. Never the text in it, the app, the window's title or whether it is a password box. The laptop looks once and logs nothing but a count of failed checks. A guest phone is never told.
- **Macros and apps.** Macro names and icons, and a list of apps you can add as a macro. Never the paths or commands behind them.
- **Captures and files.** A screenshot or recording only if you chose Save to Phone, and files you send from the laptop. A shot that is only on the laptop's clipboard is sent only while Share clipboard is on.
- **Clipboard and notifications.** Copied text or an image if clipboard sharing is on, and the laptop's notifications (app, title, short text) if both notification switches are on. Never logged.
- **The laptop's hardware address.** Only while the laptop's wake option is on, and only over Wi-Fi or USB, never Bluetooth. The phone keeps it beside the saved laptop to send the wake signal, and Forget deletes it. On Windows, turning the option on changes the network adapters' wake setting once, behind Windows' administrator prompt, and turning it off puts the setting back.
- **Dashboards.** While a dashboard page is open: computer load and disk use, AI session names and states, and AI usage and limits.
- **Speed test.** The download and upload speeds and delay from a speed test the laptop runs only when you tap Test speed.

Bluetooth keyboard mode is separate: the phone presents itself as a keyboard, mouse and media remote to a device you pair, and what you type or move goes to that device. No Edgepad laptop is involved and nothing goes anywhere else.

Stays on this phone: the battery, memory, storage and connection figures on the System page are read on the phone, only while that page is open, and are never sent anywhere.

The wire format is in [PROTOCOL.md](PROTOCOL.md).

## What reaches the internet

A search of the phone, Windows, Mac and Linux source for web addresses found these hosts and no others (links in comments and documentation excepted).

| Host | From | When | What |
|---|---|---|---|
| `github.com` | phone and laptop apps | The update check (once a day unless you turn it off) and an update you choose to download | One request for the newest version; nothing about your device |
| The site of a macro that opens a web address | laptop | To show the macro's icon, when the macro has none of its own | A request for the page and its icon |
| `speed.cloudflare.com` | laptop | Only when you tap Test speed | Test data; nothing about you |
| `getedgepad.com`, `discord.gg` (the Edgepad Discord invite), and the ViGEmBus page on `github.com` | your browser | Only when you tap a link | Nothing from Edgepad |

There is no account, no analytics, no crash reporting and no advertising.

## On your laptop

**Windows**

- *Restart as administrator*: an optional tray row, behind Windows' own prompt, so Edgepad can type into windows that run as administrator.
- *Firewall rule*: one inbound allow rule for `Edgepad.exe`, so phones can connect over Wi-Fi or USB, added behind Windows' prompt. A no is not asked again at the next start.
- *Start at sign-in*: a per-user entry, only when you turn it on in the tray menu. No administrator rights.
- *Send to*: a shortcut in your own Send to folder.
- *Notification access*: only if you forward notifications; Windows asks.
- *Virtual controller*: the gamepad needs the ViGEmBus driver, which you install yourself. Edgepad only opens its download page.

**Mac**

- *Accessibility*: to type, click and press keys for the phone. macOS asks.
- *Bluetooth*: to listen for the phone you paired.
- *Local Network*: so the phone can find the Mac over Wi-Fi, when you turn on Wi-Fi connections.
- *Automation*: to ask Music or Spotify what is playing and to move it, to read the front tab’s title and address in Chrome, Safari and similar browsers so the phone can show the service’s logo (only the service’s name is sent to the phone, never the title or address), and to sleep, restart or shut down the Mac from the phone's Power page.
- *Files and folders*: Desktop, Documents and Downloads, to find a screenshot or recording you asked to receive on the phone.
- *Notifications and login item*: alerts for a phone asking to pair and for a new version; Start at login is a normal login item.
- Not requested: Input Monitoring and Screen Recording. Captures use macOS's own shortcuts.

**Linux**

- *Typing device*: `/dev/uinput`, opened for the person at the keyboard through a udev rule and a module setting that the installer adds once, as administrator.
- *Bluetooth*: BlueZ, on the system bus, to listen for the phone you paired.
- *Desktop services* on the session bus: notifications, media players (MPRIS), power (UPower), sleep and lock (login1), NetworkManager for the Network page, the desktop's dark-mode setting, display refresh rates and the tray.
- *Start at login*: an autostart entry in your own config folder, when you turn it on.

**AI tools, on any laptop.** Only with Developer mode on. Edgepad reads the local session and usage files of Claude Code, Codex, Gemini CLI and OpenCode, and connecting one adds a small hook or plug-in to that tool's own settings. Earlier versions could also sign in to Git hosts; from 5.2.5 the apps no longer do, and delete any such sign-in or token, and the saved weather city, once on first start. A locked Linux keyring may keep an old item, which is never read again.
