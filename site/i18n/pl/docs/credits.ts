import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Informacje",
  "docs.credits.title": "Licencje i podziękowania",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Ikony aplikacji na telefon są własne, narysowane na jej potrzeby. Ikony aplikacji na komputer to {lucide}, licencja ISC; te nieliczne, które przyszły z Feather, są na MIT. Aplikacje na komputer rysują własne ścieżki Lucide, a tekst licencji jest dołączony do pliku exe obok ikon. APK także go zawiera jako `assets/licenses/Lucide-LICENSE.txt`, bo nuta w logo aplikacji nadal jest Lucide.",
  "docs.credits.typeface":
    "Krój pisma to {lato} Łukasza Dziedzica, licencja SIL Open Font License 1.1. Obie aplikacje go dołączają, a jego licencja jest w APK jako `assets/licenses/Lato-OFL.txt` i w pliku exe obok fontów. Ta strona składa też kod w {jetbrainsMono}, na tej samej licencji.",
  "docs.credits.logos":
    "Logo odtwarzaczy multimedialnych (Spotify, Netflix, YouTube i inne) to znaki towarowe ich właścicieli. Telefon pokazuje jedno tylko po to, by powiedzieć, która aplikacja odtwarza na laptopie; nie oznacza to aprobaty ani powiązania z którymkolwiek z nich. Pliki SVG dostarczył opiekun projektu i są rysowane tak, jak je dostarczono.",
  "docs.credits.deps":
    "Aplikacja na Maca nie ma zależności zewnętrznych. Aplikacja na laptopa z Windowsem korzysta z NAudio (do głośności, MIT), `System.Management` (jasność przez WMI) i {vigemClient} (klient wirtualnego kontrolera, MIT) i z niczego więcej. Aplikacja na telefon korzysta z {androidSvg} (do rysowania znaku i logo, Apache 2.0) oraz z JUnit tylko w testach.",
  "docs.credits.linux":
    "Aplikacja na Linuksa korzysta z {avalonia}, Avalonia.Desktop i Avalonia.Themes.Fluent (wszystkie 12.2.1, do zasobnika i okien, MIT) oraz z Tmds.DBus.Protocol (0.95.2, do D-Busa, którym mówi BlueZ, MIT). Avalonia z kolei wnosi SkiaSharp (3.119.4) i HarfBuzzSharp (8.3.1.3) wraz z ich natywnymi bibliotekami na Linuksa, wszystkie na MIT, które są dołączone do aplikacji; plik THIRD-PARTY-NOTICES.txt tych pakietów wymienia kod skompilowany w natywnych bibliotekach (Skia, HarfBuzz, FreeType, libpng, zlib i inne) na ich własnych licencjach. Każdą licencję odczytano z pliku nuspec danego pakietu.",
  "docs.credits.vigemBus":
    "Sam wirtualny kontroler to {vigemBus}, licencja BSD 3-Clause, autorstwa Benjamina Höglingera-Stelzera. To osobna instalacja i nie jest rozpowszechniany razem z aplikacją Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
