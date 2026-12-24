import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Référence",
  "docs.credits.title": "Licence et crédits",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Les icônes de l'appli du téléphone sont celles d'Edgepad, dessinées pour elle. Les icônes des applis pour ordinateur sont {lucide}, licence ISC ; les quelques-unes venues de Feather sont MIT. Les applis pour ordinateur dessinent les propres tracés de Lucide, et le texte de la licence est livré dans l'exe à côté des icônes. L'APK le porte aussi sous `assets/licenses/Lucide-LICENSE.txt`, parce que la note de musique du logo de l'appli est toujours celle de Lucide.",
  "docs.credits.typeface":
    "La police est {lato}, de Łukasz Dziedzic, SIL Open Font License 1.1. Les deux applis l'embarquent, et sa licence est livrée dans l'APK sous `assets/licenses/Lato-OFL.txt` et dans l'exe à côté des polices. Ce site compose aussi le code en {jetbrainsMono}, sous la même licence.",
  "docs.credits.logos":
    "Les logos des lecteurs média (Spotify, Netflix, YouTube et les autres) sont des marques de leurs propriétaires. Le téléphone n'en affiche un que pour dire quelle appli joue sur l'ordinateur ; cela n'implique aucune approbation ni affiliation de leur part. Les fichiers SVG ont été fournis par le mainteneur et sont dessinés tels que fournis.",
  "docs.credits.deps":
    "L'appli Mac n'a aucune dépendance tierce. L'appli Windows pour ordinateur dépend de NAudio (pour le volume, MIT), de `System.Management` (pour la luminosité par WMI) et de {vigemClient} (le client de la manette virtuelle, MIT), et de rien d'autre. L'appli du téléphone dépend de {androidSvg} (pour dessiner la marque et les logos, Apache 2.0), et de JUnit pour ses tests uniquement.",
  "docs.credits.linux":
    "L'appli Linux dépend de {avalonia}, Avalonia.Desktop et Avalonia.Themes.Fluent (tous en 12.2.1, pour la zone de notification et les fenêtres, MIT) et de Tmds.DBus.Protocol (0.95.2, pour D-Bus, que parle BlueZ, MIT). Avalonia apporte à son tour SkiaSharp (3.119.4) et HarfBuzzSharp (8.3.1.3) avec leurs bibliothèques natives Linux, toutes sous MIT, qui sont embarquées dans l'appli ; le THIRD-PARTY-NOTICES.txt propre à ces paquets liste le code compilé dans les bibliothèques natives (Skia, HarfBuzz, FreeType, libpng, zlib et d'autres) sous ses propres licences. Chaque licence a été lue dans le nuspec propre au paquet.",
  "docs.credits.vigemBus":
    "La manette virtuelle elle-même est {vigemBus}, licence BSD 3-Clause, par Benjamin Höglinger-Stelzer. C'est une installation séparée, qui n'est pas distribuée avec Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
