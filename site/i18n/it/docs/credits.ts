import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Riferimento",
  "docs.credits.title": "Licenza e crediti",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Molte icone dell’app per telefono sono disegnate sul modello di {lucide}, licenza ISC, con parti da Feather sotto MIT; le altre sono di Edgepad. Le icone delle app desktop sono in parte i percorsi di Lucide stesso e in parte disegnate da Edgepad, e il testo della licenza è incluso nell’exe accanto alle icone. L’APK la contiene anche come `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "Il carattere è {lato}, di Łukasz Dziedzic, SIL Open Font License 1.1. Entrambe le app lo includono, e la sua licenza è inclusa nell’APK come `assets/licenses/Lato-OFL.txt` e nell’exe accanto ai font. Questo sito compone anche il codice con {jetbrainsMono}, con la stessa licenza.",
  "docs.credits.logos":
    "I loghi dei lettori multimediali (Spotify, Netflix, YouTube e gli altri) sono marchi dei rispettivi proprietari. Il telefono ne mostra uno solo per indicare quale app sta riproducendo sul portatile; ciò non implica alcuna approvazione da parte loro né alcun legame con loro. I file SVG sono stati forniti dal manutentore e sono disegnati come forniti.",
  "docs.credits.deps":
    "L’app per Mac non ha dipendenze di terze parti. L’app per Windows dipende da NAudio (volume, MIT), `System.Management` (luminosità WMI), QRCoder (codice QR di accoppiamento, MIT) e {vigemClient} (client del controller virtuale, MIT). L’app per telefono dipende da {androidSvg} (per il marchio e i loghi), AndroidX Transition e CameraX, e ZXing (lettura dei QR), tutti Apache 2.0, e da JUnit solo per i test.",
  "docs.credits.linux":
    "L’app per Linux dipende da {avalonia}, Avalonia.Desktop e Avalonia.Themes.Fluent (tutti 12.2.1, per l’area di notifica e le finestre, MIT) e da Tmds.DBus.Protocol (0.95.2, per D-Bus, che è il protocollo parlato da BlueZ, MIT). Avalonia a sua volta porta SkiaSharp (3.119.4) e HarfBuzzSharp (8.3.1.3) con le loro librerie native per Linux, tutte MIT, che sono incluse nell’app; il file THIRD-PARTY-NOTICES.txt di quei pacchetti elenca il codice compilato nelle librerie native (Skia, HarfBuzz, FreeType, libpng, zlib e altri) con le rispettive licenze. Ogni licenza è stata letta dal nuspec del pacchetto stesso.",
  "docs.credits.vigemBus":
    "Il controller virtuale vero e proprio è {vigemBus}, licenza BSD 3-Clause, di Benjamin Höglinger-Stelzer. È un’installazione separata e non viene distribuito con Edgepad.",
  "docs.signing.title": "Politica di firma del codice",
  "docs.signing.status":
    "Le versioni dell'app per Windows non sono ancora firmate, quindi Windows mostra un avviso al primo avvio. Ogni versione include `SHA256SUMS.txt`, con il checksum di ogni download, e `SHA256SUMS.txt.sig`, una firma di quell'elenco fatta con la chiave di aggiornamento di Edgepad.",
  "docs.signing.applying":
    "Edgepad sta chiedendo a SignPath Foundation un certificato gratuito. Dopo l'approvazione: firma del codice gratuita fornita da [SignPath.io](signpathIo), certificato di [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "Cosa verrà firmato: i file per Windows compilati da GitHub Actions dal [repository pubblico](repo) di Edgepad. I file di terze parti non vengono firmati con questo certificato.",
  "docs.signing.roles":
    "Autori e revisori del codice, e chi approva: [akshit-bansal11](maintainer). Ogni firma viene approvata a mano.",
  "docs.signing.privacy":
    "Privacy: [cosa usa Edgepad](data). Di sua iniziativa Edgepad va su internet solo per chiedere a github.com la versione più recente, cosa che puoi disattivare, e per scaricare l'icona di un sito per una macro che apre un indirizzo web e non ha un'icona propria.",
  "docs.signing.report":
    "Per segnalare un problema con un file firmato, apri un [avviso di sicurezza](advisory) su GitHub. Se non puoi usare GitHub, scrivi a {email}.",
} satisfies Record<keyof typeof en, string>;

export default credits;
