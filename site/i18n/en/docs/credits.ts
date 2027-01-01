/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Reference",
  "docs.credits.title": "Licence and credits",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Many of the phone app's icons are drawn after {lucide}, ISC licence, with parts from Feather under MIT; the rest are Edgepad's own. The desktop apps' icons are partly Lucide's own paths and partly drawn by Edgepad, and the licence text ships inside the exe beside the icons. The APK also carries it as `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "The typeface is {lato}, by Łukasz Dziedzic, SIL Open Font License 1.1. Both apps bundle it, and its licence ships inside the APK as `assets/licenses/Lato-OFL.txt` and inside the exe beside the fonts. This site also sets code in {jetbrainsMono}, under the same licence.",
  "docs.credits.logos":
    "The media players' logos (Spotify, Netflix, YouTube and the rest) are trademarks of their owners. The phone shows one only to say which app is playing on the laptop; that implies no endorsement by, or affiliation with, any of them. The SVG files were supplied by the maintainer and are drawn as supplied.",
  "docs.credits.deps":
    "The Mac app has no third-party dependencies. The Windows laptop app depends on NAudio (for volume, MIT), `System.Management` (for WMI brightness), QRCoder (for the pairing QR code, MIT) and {vigemClient} (the client for the virtual controller, MIT). The phone app depends on {androidSvg} (to draw the mark and the logos), AndroidX Transition and CameraX, and ZXing (to read QR codes), all Apache 2.0, and on JUnit for its tests only.",
  "docs.credits.linux":
    "The Linux app depends on {avalonia}, Avalonia.Desktop and Avalonia.Themes.Fluent (all 12.2.1, for the tray and the windows, MIT) and Tmds.DBus.Protocol (0.95.2, for D-Bus, which BlueZ speaks, MIT). Avalonia in turn brings SkiaSharp (3.119.4) and HarfBuzzSharp (8.3.1.3) with their Linux native libraries, all MIT, which are bundled into the app; those packages' own THIRD-PARTY-NOTICES.txt lists the code compiled into the native libraries (Skia, HarfBuzz, FreeType, libpng, zlib and others) under its own licences. Each licence was read from the package's own nuspec.",
  "docs.credits.vigemBus":
    "The virtual controller itself is {vigemBus}, BSD 3-Clause licence, by Benjamin Höglinger-Stelzer. It is a separate install and is not distributed with Edgepad.",
  "docs.signing.title": "Code signing policy",
  "docs.signing.status":
    "Releases of the Windows app are not code signed yet, so Windows warns on first run. Each release carries `SHA256SUMS.txt` with the checksum of each download, and `SHA256SUMS.txt.sig`, a signature of that list made with Edgepad's own update key.",
  "docs.signing.applying":
    "Edgepad is applying to SignPath Foundation for a free certificate. Once approved: free code signing provided by [SignPath.io](signpathIo), certificate by [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "What will be signed: Windows files built by GitHub Actions from Edgepad's [public repository](repo). Third-party files are not signed with this certificate.",
  "docs.signing.roles":
    "Committers and reviewers, and approver: [akshit-bansal11](maintainer). Each signing is approved by hand.",
  "docs.signing.privacy":
    "Privacy: [what Edgepad uses](data). By itself, Edgepad goes to the internet only to ask github.com for the newest version, which you can turn off, and to fetch a site's icon for a macro that opens a web address and has no icon of its own.",
  "docs.signing.report":
    "To report a problem with a signed file, open a [security advisory](advisory) on GitHub. If you cannot use GitHub, email {email}.",
};

export default credits;
