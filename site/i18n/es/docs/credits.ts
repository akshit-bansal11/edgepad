import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Referencia",
  "docs.credits.title": "Licencia y créditos",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Los iconos de la app del teléfono son propios de Edgepad, dibujados para ella. Los iconos de las apps de escritorio son {lucide}, con licencia ISC; los pocos que vienen de Feather son MIT. Las apps de escritorio dibujan las rutas propias de Lucide, y el texto de la licencia viaja dentro del exe junto a los iconos. El APK también lo lleva como `assets/licenses/Lucide-LICENSE.txt`, porque la nota musical del logotipo de la app sigue siendo de Lucide.",
  "docs.credits.typeface":
    "La tipografía es {lato}, de Łukasz Dziedzic, SIL Open Font License 1.1. Las dos apps la incluyen, y su licencia viaja dentro del APK como `assets/licenses/Lato-OFL.txt` y dentro del exe junto a las fuentes. Este sitio también compone el código con {jetbrainsMono}, bajo la misma licencia.",
  "docs.credits.logos":
    "Los logotipos de los reproductores multimedia (Spotify, Netflix, YouTube y el resto) son marcas registradas de sus dueños. El teléfono muestra uno solo para indicar qué app se está reproduciendo en la laptop; eso no implica ningún respaldo ni afiliación por parte de ninguna de ellas. Los archivos SVG los proporcionó el mantenedor y se dibujan tal como se entregaron.",
  "docs.credits.deps":
    "La app para Mac no tiene dependencias de terceros. La app de laptop para Windows depende de NAudio (para el volumen, MIT), `System.Management` (para el brillo por WMI) y {vigemClient} (el cliente del controlador virtual, MIT), y de nada más. La app del teléfono depende de {androidSvg} (para dibujar la marca y los logotipos, Apache 2.0) y de JUnit solo para sus pruebas.",
  "docs.credits.linux":
    "La app para Linux depende de {avalonia}, Avalonia.Desktop y Avalonia.Themes.Fluent (todos 12.2.1, para el área de notificaciones y las ventanas, MIT) y de Tmds.DBus.Protocol (0.95.2, para D-Bus, que habla BlueZ, MIT). Avalonia, a su vez, trae SkiaSharp (3.119.4) y HarfBuzzSharp (8.3.1.3) con sus bibliotecas nativas para Linux, todas MIT, que se incluyen dentro de la app; el archivo THIRD-PARTY-NOTICES.txt de esos paquetes enumera el código compilado dentro de las bibliotecas nativas (Skia, HarfBuzz, FreeType, libpng, zlib y otros) bajo sus propias licencias. Cada licencia se leyó del nuspec de cada paquete.",
  "docs.credits.vigemBus":
    "El controlador virtual en sí es {vigemBus}, con licencia BSD 3-Clause, de Benjamin Höglinger-Stelzer. Se instala aparte y no se distribuye con Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
