import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Referencia",
  "docs.credits.title": "Licencia y créditos",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Muchos iconos de la app del teléfono están dibujados a partir de {lucide}, con licencia ISC, con partes de Feather bajo MIT; el resto son propios de Edgepad. Los iconos de las apps de escritorio son en parte rutas propias de Lucide y en parte dibujados por Edgepad, y el texto de la licencia viaja dentro del exe junto a los iconos. El APK también lo lleva como `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "La tipografía es {lato}, de Łukasz Dziedzic, SIL Open Font License 1.1. Las dos apps la incluyen, y su licencia viaja dentro del APK como `assets/licenses/Lato-OFL.txt` y dentro del exe junto a las fuentes. Este sitio también compone el código con {jetbrainsMono}, bajo la misma licencia.",
  "docs.credits.logos":
    "Los logotipos de los reproductores multimedia (Spotify, Netflix, YouTube y el resto) son marcas registradas de sus dueños. El teléfono muestra uno solo para indicar qué app se está reproduciendo en la laptop; eso no implica ningún respaldo ni afiliación por parte de ninguna de ellas. Los archivos SVG los proporcionó el mantenedor y se dibujan tal como se entregaron.",
  "docs.credits.deps":
    "La app de Mac no tiene dependencias de terceros. La app de Windows depende de NAudio (volumen, MIT), `System.Management` (brillo por WMI), QRCoder (código QR de emparejamiento, MIT) y {vigemClient} (cliente del mando virtual, MIT). La app del teléfono depende de {androidSvg} (para la marca y los logotipos), AndroidX Transition y CameraX, y ZXing (para leer códigos QR), todos Apache 2.0, y de JUnit solo para sus pruebas.",
  "docs.credits.linux":
    "La app para Linux depende de {avalonia}, Avalonia.Desktop y Avalonia.Themes.Fluent (todos 12.2.1, para el área de notificaciones y las ventanas, MIT) y de Tmds.DBus.Protocol (0.95.2, para D-Bus, que habla BlueZ, MIT). Avalonia, a su vez, trae SkiaSharp (3.119.4) y HarfBuzzSharp (8.3.1.3) con sus bibliotecas nativas para Linux, todas MIT, que se incluyen dentro de la app; el archivo THIRD-PARTY-NOTICES.txt de esos paquetes enumera el código compilado dentro de las bibliotecas nativas (Skia, HarfBuzz, FreeType, libpng, zlib y otros) bajo sus propias licencias. Cada licencia se leyó del nuspec de cada paquete.",
  "docs.credits.vigemBus":
    "El controlador virtual en sí es {vigemBus}, con licencia BSD 3-Clause, de Benjamin Höglinger-Stelzer. Se instala aparte y no se distribuye con Edgepad.",
  "docs.signing.title": "Política de firma de código",
  "docs.signing.status":
    "Las versiones de la app para Windows aún no están firmadas, por eso Windows avisa en el primer inicio. Cada versión incluye `SHA256SUMS.txt` con la suma de comprobación de cada descarga y `SHA256SUMS.txt.sig`, una firma de esa lista hecha con la clave de actualización propia de Edgepad.",
  "docs.signing.applying":
    "Edgepad está solicitando a SignPath Foundation un certificado gratuito. Una vez aprobado: firma de código gratuita proporcionada por [SignPath.io](signpathIo), certificado de [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "Qué se firmará: los archivos de Windows que GitHub Actions compila desde el [repositorio público](repo) de Edgepad. Los archivos de terceros no se firman con este certificado.",
  "docs.signing.roles":
    "Autores y revisores del código, y quien aprueba: [akshit-bansal11](maintainer). Cada firma se aprueba a mano.",
  "docs.signing.privacy":
    "Privacidad: [qué usa Edgepad](data). Por sí solo, Edgepad se conecta a internet únicamente para preguntar a github.com por la versión más reciente, algo que puedes desactivar, y para obtener el icono de un sitio para una macro que abre una dirección web y no tiene icono propio.",
  "docs.signing.report":
    "Para informar de un problema con un archivo firmado, abre un [aviso de seguridad](advisory) en GitHub. Si no puedes usar GitHub, escribe a {email}.",
} satisfies Record<keyof typeof en, string>;

export default credits;
