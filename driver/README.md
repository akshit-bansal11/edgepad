# Edgepad Display

A small Windows driver (IddCx, UMDF, x64, Windows 10 2004 or later) that adds one virtual monitor and takes it away
while running. It is the first part of Act as display. Nothing in the app reaches it yet, and no installer or release carries it.

## Versions

It needs IddCx 1.4 at least and UMDF 2.25. Windows 10 2004 to 22H2 have
[IddCx 1.5](https://learn.microsoft.com/en-us/windows-hardware/drivers/display/iddcx-versions) and
[UMDF 2.31](https://learn.microsoft.com/en-us/windows-hardware/drivers/wdf/umdf-version-history). It calls nothing newer than
IddCx 1.0. CI installs and exercises it on Windows Server 2025 and 2022 (build 20348), not on Windows 10 itself.

## Control

Open the device interface `GUID_DEVINTERFACE_EDGEPAD_DISPLAY` with read and write access and send the codes in
[`include/edgepad_display_control.h`](include/edgepad_display_control.h): `GET_VERSION`, `ADD` (width 640 to 3840,
height 360 to 2400, both even, 30 to 120 Hz), `REMOVE`, `PING`. There is at most one monitor, and only the handle that
added it may remove or ping it. Only SYSTEM, administrators and the interactive user can open the device.

## What it sees

Nothing of the picture. Windows hands the driver each frame, and the driver releases it at once: no pixel is read,
copied, saved or logged. It has no hardware cursor, so Windows draws the pointer into the picture.

## How the monitor goes away

`REMOVE`; the handle closing, also when its process dies; or 3 seconds without a `PING` (a watchdog inside the driver).

To remove the driver, from an administrator prompt: `pnputil /enum-drivers`, find the `oemNN.inf` whose original name is
`edgepaddisplay.inf`, then `pnputil /delete-driver oemNN.inf /uninstall`, and delete "Edgepad Display" under Display
adapters in Device Manager.

## Unsigned

The build is unsigned until a signing service accepts it. Do not install it, and do not turn on Windows test mode or
trust a self-made certificate for it. `.github/workflows/driver.yml` signs a copy with a certificate that exists only
on the CI runner, to test it there. The one exception is the owner's own laptop: the `test-sign` input of that workflow,
run by hand, makes a package and two scripts (`owner/`) for it, never for anyone else.

## Licence

`EdgepadDisplay/` is derived from Microsoft's IndirectDisplay sample and is under the Microsoft Public License,
[`LICENSE-MS-PL.txt`](LICENSE-MS-PL.txt). The rest of this folder is under the repository's MIT licence.
