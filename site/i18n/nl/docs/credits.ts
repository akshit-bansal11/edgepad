import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Referentie",
  "docs.credits.title": "Licentie en verantwoording",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Veel pictogrammen van de telefoonapp zijn getekend naar {lucide}, ISC-licentie, met delen uit Feather onder MIT; de rest is van Edgepad zelf. De pictogrammen van de desktopapps zijn deels de eigen paden van Lucide en deels door Edgepad getekend, en de licentietekst wordt meegeleverd in de exe naast de pictogrammen. De APK bevat hem ook als `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "Het lettertype is {lato}, van Łukasz Dziedzic, SIL Open Font License 1.1. Beide apps bundelen het, en de licentie wordt meegeleverd in de APK als `assets/licenses/Lato-OFL.txt` en in de exe naast de lettertypen. Deze site zet code ook in {jetbrainsMono}, onder dezelfde licentie.",
  "docs.credits.logos":
    "De logo’s van de mediaspelers (Spotify, Netflix, YouTube en de rest) zijn handelsmerken van hun eigenaren. De telefoon toont er een alleen om te zeggen welke app op de laptop afspeelt; dat houdt geen goedkeuring door of verbondenheid met een van hen in. De SVG-bestanden zijn aangeleverd door de beheerder en worden getekend zoals ze zijn aangeleverd.",
  "docs.credits.deps":
    "De Mac-app heeft geen afhankelijkheden van derden. De Windows-app gebruikt NAudio (volume, MIT), `System.Management` (WMI-helderheid), QRCoder (QR-code voor koppelen, MIT) en {vigemClient} (client voor de virtuele controller, MIT). De telefoonapp gebruikt {androidSvg} (voor het merk en de logo’s), AndroidX Transition en CameraX, en ZXing (QR-codes lezen), alle Apache 2.0, en JUnit alleen voor tests.",
  "docs.credits.linux":
    "De Linux-app is afhankelijk van {avalonia}, Avalonia.Desktop en Avalonia.Themes.Fluent (allemaal 12.2.1, voor het meldingsgebied en de vensters, MIT) en Tmds.DBus.Protocol (0.95.2, voor D-Bus, dat BlueZ spreekt, MIT). Avalonia brengt op zijn beurt SkiaSharp (3.119.4) en HarfBuzzSharp (8.3.1.3) mee, met hun bijbehorende Linux-systeembibliotheken, allemaal MIT, die in de app worden gebundeld; de eigen THIRD-PARTY-NOTICES.txt van die pakketten somt de code op die in de systeembibliotheken is gecompileerd (Skia, HarfBuzz, FreeType, libpng, zlib en andere), onder hun eigen licenties. Elke licentie is gelezen uit de eigen nuspec van het pakket.",
  "docs.credits.vigemBus":
    "De virtuele controller zelf is {vigemBus}, BSD 3-Clause-licentie, van Benjamin Höglinger-Stelzer. Het is een aparte installatie en wordt niet met Edgepad meegeleverd.",
} satisfies Record<keyof typeof en, string>;

export default credits;
