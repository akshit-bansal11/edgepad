import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Referenz",
  "docs.credits.title": "Lizenz und Danksagungen",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Viele Symbole der Handy-App sind nach {lucide} gezeichnet, ISC-Lizenz, mit Teilen von Feather unter MIT; die übrigen sind Edgepads eigene. Die Symbole der Desktop-Apps sind teils Lucides eigene Pfade und teils von Edgepad gezeichnet, und der Lizenztext liegt in der exe neben den Symbolen. Die APK trägt ihn ebenfalls als `assets/licenses/Lucide-LICENSE.txt` mit.",
  "docs.credits.typeface":
    "Die Schrift ist {lato} von Łukasz Dziedzic, SIL Open Font License 1.1. Beide Apps liefern sie mit, und ihre Lizenz liegt in der APK als `assets/licenses/Lato-OFL.txt` und in der exe neben den Schriften. Diese Website setzt außerdem Code in {jetbrainsMono}, unter derselben Lizenz.",
  "docs.credits.logos":
    "Die Logos der Medienplayer (Spotify, Netflix, YouTube und die übrigen) sind Marken ihrer Inhaber. Das Handy zeigt eines nur, um zu sagen, welche App auf dem Laptop gerade spielt; daraus folgt keine Billigung durch einen von ihnen und keine Verbindung zu ihnen. Die SVG-Dateien hat der Projektverantwortliche geliefert, und sie werden unverändert gezeichnet.",
  "docs.credits.deps":
    "Die Mac-App hat keine Abhängigkeiten von Dritten. Die Windows-App nutzt NAudio (Lautstärke, MIT), `System.Management` (WMI-Helligkeit), QRCoder (QR-Code zum Koppeln, MIT) und {vigemClient} (Client für den virtuellen Controller, MIT). Die Handy-App nutzt {androidSvg} (für Zeichen und Logos), AndroidX Transition und CameraX sowie ZXing (zum Lesen von QR-Codes), alle Apache 2.0, und JUnit nur für Tests.",
  "docs.credits.linux":
    "Die Linux-App hängt an {avalonia}, Avalonia.Desktop und Avalonia.Themes.Fluent (alle 12.2.1, für den Infobereich und die Fenster, MIT) und an Tmds.DBus.Protocol (0.95.2, für D-Bus, das BlueZ spricht, MIT). Avalonia wiederum bringt SkiaSharp (3.119.4) und HarfBuzzSharp (8.3.1.3) mit ihren nativen Linux-Bibliotheken mit, alle MIT, und diese werden in die App eingebunden; die THIRD-PARTY-NOTICES.txt dieser Pakete selbst listet den in die nativen Bibliotheken kompilierten Code (Skia, HarfBuzz, FreeType, libpng, zlib und andere) unter seinen eigenen Lizenzen auf. Jede Lizenz wurde aus der nuspec des jeweiligen Pakets gelesen.",
  "docs.credits.vigemBus":
    "Der virtuelle Controller selbst ist {vigemBus}, BSD-3-Clause-Lizenz, von Benjamin Höglinger-Stelzer. Er wird separat installiert und nicht mit Edgepad ausgeliefert.",
  "docs.signing.title": "Richtlinie zur Codesignierung",
  "docs.signing.status":
    "Die Versionen der Windows-App sind noch nicht codesigniert, deshalb warnt Windows beim ersten Start. Jede Version enthält `SHA256SUMS.txt` mit der Prüfsumme jedes Downloads und `SHA256SUMS.txt.sig`, eine Signatur dieser Liste mit Edgepads eigenem Update-Schlüssel.",
  "docs.signing.applying":
    "Edgepad bewirbt sich bei der SignPath Foundation um ein kostenloses Zertifikat. Nach der Zusage gilt: kostenlose Codesignierung durch [SignPath.io](signpathIo), Zertifikat von der [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "Was signiert wird: Windows-Dateien, die GitHub Actions aus Edgepads [öffentlichem Repository](repo) baut. Dateien von Dritten werden nicht mit diesem Zertifikat signiert.",
  "docs.signing.roles":
    "Committer, Reviewer und Freigabe: [akshit-bansal11](maintainer). Jede Signierung wird von Hand freigegeben.",
  "docs.signing.privacy":
    "Datenschutz: [Was Edgepad nutzt](data). Von sich aus geht Edgepad nur ins Internet, um github.com nach der neuesten Version zu fragen, was du abschalten kannst, und um das Symbol einer Website für ein Makro zu holen, das eine Webadresse öffnet und kein eigenes Symbol hat.",
  "docs.signing.report":
    "Um ein Problem mit einer signierten Datei zu melden, öffne einen [Sicherheitshinweis](advisory) auf GitHub. Wenn du GitHub nicht nutzen kannst, schreib an {email}.",
} satisfies Record<keyof typeof en, string>;

export default credits;
