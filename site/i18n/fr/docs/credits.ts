import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Référence",
  "docs.credits.title": "Licence et crédits",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Beaucoup d'icônes de l'appli du téléphone sont dessinées d'après {lucide}, licence ISC, avec des parties venues de Feather sous licence MIT ; les autres sont celles d'Edgepad. Les icônes des applis pour ordinateur reprennent en partie les propres tracés de Lucide et sont en partie dessinées par Edgepad, et le texte de la licence est livré dans l'exe à côté des icônes. L'APK le porte aussi sous `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "La police est {lato}, de Łukasz Dziedzic, SIL Open Font License 1.1. Les deux applis l'embarquent, et sa licence est livrée dans l'APK sous `assets/licenses/Lato-OFL.txt` et dans l'exe à côté des polices. Ce site compose aussi le code en {jetbrainsMono}, sous la même licence.",
  "docs.credits.logos":
    "Les logos des lecteurs média (Spotify, Netflix, YouTube et les autres) sont des marques de leurs propriétaires. Le téléphone n'en affiche un que pour dire quelle appli joue sur l'ordinateur ; cela n'implique aucune approbation ni affiliation de leur part. Les fichiers SVG ont été fournis par le mainteneur et sont dessinés tels que fournis.",
  "docs.credits.deps":
    "L’application Mac n’a aucune dépendance tierce. L’application Windows dépend de NAudio (volume, MIT), `System.Management` (luminosité WMI), QRCoder (QR code d’appairage, MIT) et {vigemClient} (client de la manette virtuelle, MIT). L’application du téléphone dépend d’{androidSvg} (pour la marque et les logos), d’AndroidX Transition et CameraX, et de ZXing (lecture des QR codes), tous sous Apache 2.0, et de JUnit pour ses tests seulement.",
  "docs.credits.linux":
    "L'appli Linux dépend de {avalonia}, Avalonia.Desktop et Avalonia.Themes.Fluent (tous en 12.2.1, pour la zone de notification et les fenêtres, MIT) et de Tmds.DBus.Protocol (0.95.2, pour D-Bus, que parle BlueZ, MIT). Avalonia apporte à son tour SkiaSharp (3.119.4) et HarfBuzzSharp (8.3.1.3) avec leurs bibliothèques natives Linux, toutes sous MIT, qui sont embarquées dans l'appli ; le THIRD-PARTY-NOTICES.txt propre à ces paquets liste le code compilé dans les bibliothèques natives (Skia, HarfBuzz, FreeType, libpng, zlib et d'autres) sous ses propres licences. Chaque licence a été lue dans le nuspec propre au paquet.",
  "docs.credits.vigemBus":
    "La manette virtuelle elle-même est {vigemBus}, licence BSD 3-Clause, par Benjamin Höglinger-Stelzer. C'est une installation séparée, qui n'est pas distribuée avec Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
