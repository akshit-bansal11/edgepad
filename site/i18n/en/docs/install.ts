/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Start here",
  "docs.install.title": "Download and install",
  "docs.install.lede":
    "Both halves come from the same release, {version}. The links below go straight to each file; [all downloads](allDownloads) are on the GitHub release page. Always install both from the same release: the two refuse each other at the handshake when their versions differ, and each says which one is older.",

  "docs.install.testingNoteLabel": "In testing",
  "docs.install.testingNoteP1":
    "**Mac and Linux are still in testing. Please use them at your own risk.**",
  "docs.install.testingNoteP2":
    "The Windows app is the one that has been run on a real laptop. The Mac app has been compiled and unit-tested in CI, and the Linux app has not been seen working on a Linux laptop yet. Expect rough edges, and report what you find.",

  "docs.install.tabPhone": "Phone",

  "docs.install.windowsVersionBadge": "Windows 10 version 2004 or later",
  "docs.install.windowsArchBadge": "64-bit",
  "docs.install.windowsStep1":
    "Download {file}. It is a single self-contained file; nothing else needs installing, and the laptop does not need .NET.",
  "docs.install.windowsStep1Setup":
    "Download {file} and run it: it installs Edgepad for your account, with no administrator rights and no .NET needed. To run it without installing, download {portable} instead: the same app as one portable file.",
  "docs.install.windowsStep2":
    "Run it. It is not code-signed, so SmartScreen asks first: choose **More info**, then **Run anyway**.",
  "docs.install.windowsStep3":
    "It lives in the system tray. The menu, top to bottom: whether a phone is connected, **Update available** when there is one, a row for anything that needs your attention (such as **Allow through Windows Firewall…**), then **Wi-Fi and USB connections**, **Share clipboard**, **Start with Windows**, **Macros…**, **Security…**, **Documentation**, **Open log** and **Quit Edgepad**. It also has **Send a file**, **Clipboard history**, **Integrations…** and **Restart as administrator**, which lets input reach elevated windows.",
  "docs.install.windowsUpdateP":
    "The app updates itself in place: it checks the release's signed list of file hashes, then replaces itself. Running a newer {file} by hand asks the running copy to quit and takes its place. Starting the same version twice shows “Edgepad is already running” and the second copy exits.",
  "docs.install.vigemNoteLabel": "Optional: ViGEmBus, for the gamepad",
  "docs.install.vigemNoteP1":
    "The gamepad works without it. Every control can be bound to a keyboard key, and that is what the pad sends when the laptop has no controller driver, which is the state most laptops are in.",
  "docs.install.vigemNoteP2":
    "Install {vigemBus} and Edgepad plugs a real virtual Xbox controller into Windows instead. Games that only ever accepted a controller can then be played from the phone, and a stick is a stick rather than four keys: the sticks and triggers carry their full analog range. It is a signed kernel driver from a third party, installed by you and not by Edgepad.",
  "docs.install.vigemNoteP3":
    "You never have to guess which of the two you are in. The laptop answers every request for the controller with a `PAD_STATUS` token, and the gamepad screen says *keyboard mode* and which of the three reasons it was, rather than being quietly dead. A ViGEmBus installed while Edgepad is running is noticed on the next reconnect.",

  "docs.install.macVersionBadge": "macOS 13 or later",
  "docs.install.macArchBadge": "Apple Silicon and Intel",
  "docs.install.macStep1":
    "Download {file}, which holds `Edgepad.app`. Move it to Applications and open it.",
  "docs.install.macStep2":
    "It is not notarised, so macOS refuses it at first: choose **Open Anyway** under System Settings > Privacy & Security.",
  "docs.install.macStep3":
    "It lives in the menu bar. Allow Bluetooth when asked, then choose **Allow Edgepad to control this Mac…** in its menu to open the input-control pane (Accessibility, named Device Control and Data Access from macOS 27). Without it macOS silently discards every pointer move and key press the app sends.",
  "docs.install.macStep4":
    "**Start at login** in the same menu keeps it running. If input still does nothing after you grant it, quit Edgepad from the menu bar and open it again.",
  "docs.install.macAfterUpdateLabel": "After an update",
  "docs.install.macAfterUpdateNote":
    "The signature is ad hoc, so macOS treats each new version as a different app and the input permission has to be granted again after an update.",
  "docs.install.macTestingNote":
    "The Mac app has been compiled and unit-tested in CI but not yet run on a real Mac, and it has no virtual controller. It shows now playing and position for Music and Spotify. It offers Wi-Fi connections; USB is not supported there. The README lists what differs.",

  "docs.install.linuxBadge": "64-bit Linux with BlueZ",
  "docs.install.linuxStep1": "Download {file} and check it against {sums}.",
  "docs.install.linuxStep1WithArm":
    "Download {file} (or, on an ARM machine, {armFile}) and check it against {sums}.",
  "docs.install.linuxStep2":
    "Extract it and run the installer as root (commands below).",
  "docs.install.linuxStep3":
    "Log out and back in once so your session gets access to `/dev/uinput`, then start Edgepad from the launcher or run `edgepad`.",
  "docs.install.linuxCodeTitle": "Install on Linux",
  "docs.install.linuxCodeCaption":
    "Then log out and back in once. sudo ./install.sh /opt/edgepad installs under another prefix, and sudo ./install.sh --uninstall removes it.",
  "docs.install.linuxInstallerLabel": "What the installer does",
  "docs.install.linuxInstallerP1":
    "`install.sh` only copies files and loads a module; it downloads nothing. It puts `edgepad` in `/usr/local/bin`, the launcher entry and the icon under `/usr/local/share`, a udev rule in `/etc/udev/rules.d` and `uinput` in `/etc/modules-load.d`, then runs `modprobe uinput`. `--uninstall` removes it all and leaves your settings in `~/.config/edgepad`.",
  "docs.install.linuxInstallerP2":
    "The app is a self-contained single file, so .NET need not be installed. It needs BlueZ for Bluetooth, `wpctl` (PipeWire) or `pactl` for the volume dial, systemd-logind for Lock and brightness, and `xdg-open` for macros that open a file, folder or web address and for Open log and Documentation. `wl-copy` on Wayland or `xclip` on X11 is optional, for typing text that is not plain ASCII. GNOME needs the AppIndicator extension to show the tray icon.",
  "docs.install.linuxTestingNote":
    "On Wayland, annotate runs under XWayland and the compositor may ignore its always-on-top request, so it is best effort: the phone shows an Annotate tile only when it can work. The shortcuts for task view, show desktop, search, notifications and switching desktops differ per desktop; the GNOME and KDE tables were written from memory and are unverified, and on any other desktop those actions do nothing. `docs/LINUX.md` in the repository lists everything that has not been seen working.",

  "docs.install.phoneVersionBadge": "Android 10 or later",
  "docs.install.phoneStep1":
    "Download {file} on the phone and open it. If the browser warns that this kind of file can harm your device, tap **Download anyway**.",
  "docs.install.phoneStep2":
    "If Android says the browser (or Files) may not install apps, tap **Settings** and allow it to install unknown apps, then go back. If Play Protect asks, choose **Install anyway**. The exact prompts differ by Android version and maker.",
  "docs.install.phoneStep3":
    "On first run, allow the **Nearby devices** permission. Edgepad uses it to see the laptops already paired over Bluetooth and, if you turn Wi-Fi and USB connections on, to find laptops on your network.",
  "docs.install.phoneStep4":
    "Later releases install over this one and keep your settings. The phone posts a notice and offers **Later** and **Skip this version**; **Settings > About and updates** and the laptop's **Update available** row also tell you. Update both halves together.",

  "docs.install.pairingHeading": "Pairing and first connection",
  "docs.install.pairingStep1":
    "For Bluetooth, pair the phone with the laptop once in the laptop's own settings: Windows **Settings > Bluetooth & devices**, macOS **System Settings > Bluetooth**, or your Linux desktop's Bluetooth settings. Confirm the code on both sides when the OS shows it. Edgepad adds nothing to that step. Wi-Fi and USB use their own one-time pairing code instead (see below).",
  "docs.install.pairingStep2":
    "Keep Edgepad running in the laptop's tray, or on a Mac in the menu bar. It must already be running before the phone tries to connect: there is no discovery or retry on the laptop side.",
  "docs.install.pairingStep3":
    "Open Edgepad on the phone and tap the laptop. The first time, the laptop asks **Trust NAME?** (NAME is the phone); choose **Trust** there. Every paired phone is asked about once, and each one you trust is remembered. To forget phones, open **Security…** in the tray or menu-bar menu: it lists the trusted phones, each with **Forget**, and has **Forget all…**. One phone drives the laptop at a time: a trusted phone that connects takes over from the connected one, and the phone it replaced is refused for 30 seconds before it can reconnect with Retry.",
  "docs.install.pairingStep4":
    "The phone remembers the laptop and reconnects when the app opens. If the link drops after a completed handshake, the phone retries up to ten times, two seconds apart, and says so; a **Stop trying** button ends it sooner. Disconnecting on purpose does not retry. The phone stays connected to every laptop you connect and you choose which one you control; with Stay connected on, a notification holds the link, and keeps retrying with “Reconnecting to NAME…”, while Edgepad is minimized. Share clipboard starts off and Stay connected starts on; both are shown on first run.",

  "docs.install.wifiHeading": "Wi-Fi and USB connections",
  "docs.install.wifiIntro":
    "Optional, off until you turn them on. Wi-Fi and USB have been tried with one Android phone and one Windows laptop, not with a Mac or Linux laptop, so expect rough edges there.",
  "docs.install.wifiStep1":
    "On the laptop, turn on **Wi-Fi and USB connections** in the tray menu (on a Mac, **Wi-Fi connections**; USB is not supported there). On first run the laptop asks **Let phones find this laptop?**: choose **Allow**.",
  "docs.install.wifiStep2":
    "On Windows, allow the firewall prompt, or choose **Allow through Windows Firewall…** in the menu once. Edgepad listens on port 47321.",
  "docs.install.wifiStep3":
    "For Wi-Fi, put both on the same network. For USB, connect the cable and turn on **USB tethering** on the phone. Then open Edgepad on the phone, pick the laptop under Devices, and allow **Nearby devices** if asked. If the laptop is not listed, use **Add by address** and type its address (`192.168.1.20`, or with a port if it is not 47321).",
  "docs.install.wifiStep4":
    "The phone shows a six-digit pairing code. Type it into the laptop's pairing window (“Type the pairing code shown on the phone:”) before it expires. On Windows the window has one box per digit, and pasting fills them all. Then tap **Yes, paired** on the phone if the laptop said the code matched. After that the laptop is remembered.",
  "docs.install.wifiStep5":
    "Or skip the code: choose **Pair a phone** on the laptop, which shows a QR code for two minutes, and scan it from the phone's **Devices › Scan QR**. Each QR code pairs once.",
};

export default install;
