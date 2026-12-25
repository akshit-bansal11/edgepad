import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Riferimento",
  "docs.credits.title": "Licenza e crediti",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Le icone dell’app per telefono sono di Edgepad, disegnate apposta. Le icone delle app desktop sono {lucide}, licenza ISC; le poche che arrivano da Feather sono MIT. Le app desktop disegnano i percorsi di Lucide stesso, e il testo della licenza è incluso nell’exe accanto alle icone. L’APK la contiene anche come `assets/licenses/Lucide-LICENSE.txt`, perché la nota musicale del logo dell’app è ancora di Lucide.",
  "docs.credits.typeface":
    "Il carattere è {lato}, di Łukasz Dziedzic, SIL Open Font License 1.1. Entrambe le app lo includono, e la sua licenza è inclusa nell’APK come `assets/licenses/Lato-OFL.txt` e nell’exe accanto ai font. Questo sito compone anche il codice con {jetbrainsMono}, con la stessa licenza.",
  "docs.credits.logos":
    "I loghi dei lettori multimediali (Spotify, Netflix, YouTube e gli altri) sono marchi dei rispettivi proprietari. Il telefono ne mostra uno solo per indicare quale app sta riproducendo sul portatile; ciò non implica alcuna approvazione da parte loro né alcun legame con loro. I file SVG sono stati forniti dal manutentore e sono disegnati come forniti.",
  "docs.credits.deps":
    "L’app per Mac non ha dipendenze di terze parti. L’app per portatile Windows dipende da NAudio (per il volume, MIT), da `System.Management` (per la luminosità tramite WMI) e da {vigemClient} (il client per il controller virtuale, MIT), e da nient’altro. L’app per telefono dipende da {androidSvg} (per disegnare il marchio e i loghi, Apache 2.0) e da JUnit solo per i suoi test.",
  "docs.credits.linux":
    "L’app per Linux dipende da {avalonia}, Avalonia.Desktop e Avalonia.Themes.Fluent (tutti 12.2.1, per l’area di notifica e le finestre, MIT) e da Tmds.DBus.Protocol (0.95.2, per D-Bus, che è il protocollo parlato da BlueZ, MIT). Avalonia a sua volta porta SkiaSharp (3.119.4) e HarfBuzzSharp (8.3.1.3) con le loro librerie native per Linux, tutte MIT, che sono incluse nell’app; il file THIRD-PARTY-NOTICES.txt di quei pacchetti elenca il codice compilato nelle librerie native (Skia, HarfBuzz, FreeType, libpng, zlib e altri) con le rispettive licenze. Ogni licenza è stata letta dal nuspec del pacchetto stesso.",
  "docs.credits.vigemBus":
    "Il controller virtuale vero e proprio è {vigemBus}, licenza BSD 3-Clause, di Benjamin Höglinger-Stelzer. È un’installazione separata e non viene distribuito con Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
