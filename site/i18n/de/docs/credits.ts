import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Referenz",
  "docs.credits.title": "Lizenz und Danksagungen",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Die Symbole der Handy-App sind Edgepads eigene, eigens dafür gezeichnet. Die Symbole der Desktop-Apps sind {lucide}, ISC-Lizenz; die wenigen, die von Feather kamen, stehen unter MIT. Die Desktop-Apps zeichnen Lucides eigene Pfade, und der Lizenztext liegt in der exe neben den Symbolen. Die APK trägt ihn ebenfalls als `assets/licenses/Lucide-LICENSE.txt` mit, weil die Note im App-Logo immer noch von Lucide ist.",
  "docs.credits.typeface":
    "Die Schrift ist {lato} von Łukasz Dziedzic, SIL Open Font License 1.1. Beide Apps liefern sie mit, und ihre Lizenz liegt in der APK als `assets/licenses/Lato-OFL.txt` und in der exe neben den Schriften. Diese Website setzt außerdem Code in {jetbrainsMono}, unter derselben Lizenz.",
  "docs.credits.logos":
    "Die Logos der Medienplayer (Spotify, Netflix, YouTube und die übrigen) sind Marken ihrer Inhaber. Das Handy zeigt eines nur, um zu sagen, welche App auf dem Laptop gerade spielt; daraus folgt keine Billigung durch einen von ihnen und keine Verbindung zu ihnen. Die SVG-Dateien hat der Projektverantwortliche geliefert, und sie werden unverändert gezeichnet.",
  "docs.credits.deps":
    "Die Mac-App hat keine Abhängigkeiten von Dritten. Die Windows-App auf dem Laptop hängt an NAudio (für die Lautstärke, MIT), `System.Management` (für die Helligkeit über WMI) und {vigemClient} (der Client für den virtuellen Controller, MIT), und an nichts sonst. Die Handy-App hängt an {androidSvg} (um die Bildmarke und die Logos zu zeichnen, Apache 2.0) und an JUnit nur für ihre Tests.",
  "docs.credits.linux":
    "Die Linux-App hängt an {avalonia}, Avalonia.Desktop und Avalonia.Themes.Fluent (alle 12.2.1, für den Infobereich und die Fenster, MIT) und an Tmds.DBus.Protocol (0.95.2, für D-Bus, das BlueZ spricht, MIT). Avalonia wiederum bringt SkiaSharp (3.119.4) und HarfBuzzSharp (8.3.1.3) mit ihren nativen Linux-Bibliotheken mit, alle MIT, und diese werden in die App eingebunden; die THIRD-PARTY-NOTICES.txt dieser Pakete selbst listet den in die nativen Bibliotheken kompilierten Code (Skia, HarfBuzz, FreeType, libpng, zlib und andere) unter seinen eigenen Lizenzen auf. Jede Lizenz wurde aus der nuspec des jeweiligen Pakets gelesen.",
  "docs.credits.vigemBus":
    "Der virtuelle Controller selbst ist {vigemBus}, BSD-3-Clause-Lizenz, von Benjamin Höglinger-Stelzer. Er wird separat installiert und nicht mit Edgepad ausgeliefert.",
} satisfies Record<keyof typeof en, string>;

export default credits;
