/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Start here",
  "docs.troubleshooting.title": "Troubleshooting",
  "docs.troubleshooting.lede":
    "The phone says why a connection failed. Find its message below; the cause and the fix are on the same row.",

  "docs.troubleshooting.colSays": "The phone says",
  "docs.troubleshooting.colFix": "What it means, and what to do",

  "docs.troubleshooting.hungUpSays": "The laptop hung up before the handshake.",
  "docs.troubleshooting.hungUpFix":
    "Look at the laptop: answer Trust if it asks about this phone, and update Edgepad there if it is older than the phone’s app. If another phone just took over the laptop, try again in 30 seconds.",
  "docs.troubleshooting.refusedSays": "The laptop did not take the connection.",
  "docs.troubleshooting.refusedFix":
    "Check that Edgepad is running on the laptop and that its Bluetooth, or its Wi-Fi and USB connections, are on. If a Bluetooth laptop still fails, remove the pairing on both the phone and the laptop, then pair them again.",
  "docs.troubleshooting.noAnswerSays":
    "The laptop took the connection and never answered.",
  "docs.troubleshooting.noAnswerFix":
    "Check that Edgepad is running there, then try again.",
  "docs.troubleshooting.unrecognisedSays": "The laptop did not recognise this phone.",
  "docs.troubleshooting.unrecognisedFix":
    "Choose Pair again on the phone to pair with a new code.",
  "docs.troubleshooting.unprovenSays":
    "A device answered as this laptop but could not prove it.",
  "docs.troubleshooting.unprovenFix": "Check that the phone is on the right network.",
  "docs.troubleshooting.pairingFailedSays": "Pairing did not finish.",
  "docs.troubleshooting.pairingFailedFix":
    "The code was not typed on the laptop in time, or not correctly. Tap the laptop to try again with a new code.",
  "docs.troubleshooting.pairingPausedSays":
    "The laptop is pairing another phone, or has paused pairing.",
  "docs.troubleshooting.pairingPausedFix":
    "It pauses after wrong codes. Try again in a few minutes.",
  "docs.troubleshooting.tooManyPinsSays": "Too many wrong PINs.",
  "docs.troubleshooting.tooManyPinsFix":
    "Wait for the time shown; the lock-out starts at 30 seconds and grows. A forgotten PIN is reset on the laptop, in Security….",
  "docs.troubleshooting.unpairedSays":
    "That laptop is no longer paired with this phone.",
  "docs.troubleshooting.unpairedFix":
    "Pair it again in the phone’s Bluetooth settings.",
  "docs.troubleshooting.noLaptopsSays": "No laptops found.",
  "docs.troubleshooting.noLaptopsFix":
    "Open Edgepad on the laptop, on the same Wi-Fi, or connect by USB and turn on USB tethering. Or turn Bluetooth on and pair it.",

  "docs.troubleshooting.mismatchHeading": "Both halves from one release",
  "docs.troubleshooting.mismatchP":
    "If the laptop is older, the phone says “Edgepad on LAPTOP is older than this app. Update Edgepad on the laptop.” If the phone is older it says “This app is older than Edgepad on LAPTOP. Update this app in Settings > About and updates.” The laptop's menu names the older half the same way. Both halves must come from the same release.",

  "docs.troubleshooting.gamepadHeading": "The gamepad says keyboard mode",
  "docs.troubleshooting.gamepadP":
    "The laptop has no virtual controller, so the pad sends keyboard keys instead. On Windows, install ViGEmBus (see Windows above); the gamepad screen says which of three reasons it was. The Mac and Linux apps have no virtual controller.",

  "docs.troubleshooting.macInputHeading": "Input does nothing on a Mac",
  "docs.troubleshooting.macInputP":
    "Choose **Allow Edgepad to control this Mac…** in the menu-bar menu and enable Edgepad in the pane that opens. After every update macOS treats Edgepad as a new app, so grant it again, then quit and reopen Edgepad.",

  "docs.troubleshooting.removeHeading": "Remove Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows:** turn off **Start with Windows**, choose **Quit Edgepad**, then delete the .exe. Settings stay in `%LOCALAPPDATA%\\Edgepad` until you delete that folder.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, installed:** uninstall Edgepad in **Settings > Apps > Installed apps**. Your settings are kept.",
  "docs.troubleshooting.removeMac":
    "**Mac:** turn off **Start at login**, quit Edgepad from the menu bar and delete `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. Settings stay in `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone": "**Phone:** uninstall Edgepad like any app.",

  "docs.troubleshooting.forgetHeading": "Forget one laptop, or phones",
  "docs.troubleshooting.forgetP":
    "On the phone, **Forget** on a laptop removes it from the list and deletes its pairing code; Android's own Bluetooth pairing stays, so remove that in Bluetooth settings too. On the laptop, **Security…** lists the trusted phones, each with **Forget**, and has **Forget all…**.",
};

export default troubleshooting;
