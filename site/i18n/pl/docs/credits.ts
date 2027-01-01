import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Informacje",
  "docs.credits.title": "Licencje i podziękowania",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Wiele ikon aplikacji na telefon narysowano na wzór {lucide}, licencja ISC, z częściami z Feather na MIT; pozostałe są własne Edgepad. Ikony aplikacji na komputer to po części własne ścieżki Lucide, a po części rysunki Edgepad, a tekst licencji jest dołączony do pliku exe obok ikon. APK także go zawiera jako `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "Krój pisma to {lato} Łukasza Dziedzica, licencja SIL Open Font License 1.1. Obie aplikacje go dołączają, a jego licencja jest w APK jako `assets/licenses/Lato-OFL.txt` i w pliku exe obok fontów. Ta strona składa też kod w {jetbrainsMono}, na tej samej licencji.",
  "docs.credits.logos":
    "Logo odtwarzaczy multimedialnych (Spotify, Netflix, YouTube i inne) to znaki towarowe ich właścicieli. Telefon pokazuje jedno tylko po to, by powiedzieć, która aplikacja odtwarza na laptopie; nie oznacza to aprobaty ani powiązania z którymkolwiek z nich. Pliki SVG dostarczył opiekun projektu i są rysowane tak, jak je dostarczono.",
  "docs.credits.deps":
    "Aplikacja na Maca nie ma zależności zewnętrznych. Aplikacja na Windows korzysta z NAudio (głośność, MIT), `System.Management` (jasność przez WMI), QRCoder (kod QR parowania, MIT) i {vigemClient} (klient wirtualnego kontrolera, MIT). Aplikacja na telefon korzysta z {androidSvg} (znak i logo), AndroidX Transition i CameraX oraz ZXing (odczyt kodów QR), wszystkie na Apache 2.0, a JUnit tylko w testach.",
  "docs.credits.linux":
    "Aplikacja na Linuksa korzysta z {avalonia}, Avalonia.Desktop i Avalonia.Themes.Fluent (wszystkie 12.2.1, do zasobnika i okien, MIT) oraz z Tmds.DBus.Protocol (0.95.2, do D-Busa, którym mówi BlueZ, MIT). Avalonia z kolei wnosi SkiaSharp (3.119.4) i HarfBuzzSharp (8.3.1.3) wraz z ich natywnymi bibliotekami na Linuksa, wszystkie na MIT, które są dołączone do aplikacji; plik THIRD-PARTY-NOTICES.txt tych pakietów wymienia kod skompilowany w natywnych bibliotekach (Skia, HarfBuzz, FreeType, libpng, zlib i inne) na ich własnych licencjach. Każdą licencję odczytano z pliku nuspec danego pakietu.",
  "docs.credits.vigemBus":
    "Sam wirtualny kontroler to {vigemBus}, licencja BSD 3-Clause, autorstwa Benjamina Höglingera-Stelzera. To osobna instalacja i nie jest rozpowszechniany razem z aplikacją Edgepad.",
  "docs.signing.title": "Zasady podpisywania kodu",
  "docs.signing.status":
    "Wydania aplikacji dla Windows nie są jeszcze podpisane, dlatego Windows ostrzega przy pierwszym uruchomieniu. Każde wydanie zawiera `SHA256SUMS.txt` z sumą kontrolną każdego pliku do pobrania oraz `SHA256SUMS.txt.sig`, podpis tej listy złożony własnym kluczem aktualizacji Edgepad.",
  "docs.signing.applying":
    "Edgepad składa do SignPath Foundation wniosek o darmowy certyfikat. Po przyjęciu: darmowe podpisywanie kodu zapewnia [SignPath.io](signpathIo), certyfikat wystawia [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "Co będzie podpisywane: pliki dla Windows budowane przez GitHub Actions z [publicznego repozytorium](repo) Edgepad. Pliki innych autorów nie są podpisywane tym certyfikatem.",
  "docs.signing.roles":
    "Autorzy i recenzenci kodu oraz osoba zatwierdzająca: [akshit-bansal11](maintainer). Każde podpisanie jest zatwierdzane ręcznie.",
  "docs.signing.privacy":
    "Prywatność: [czego używa Edgepad](data). Sam z siebie Edgepad łączy się z internetem tylko po to, by zapytać github.com o najnowszą wersję, co można wyłączyć, oraz by pobrać ikonę strony dla makra, które otwiera adres internetowy i nie ma własnej ikony.",
  "docs.signing.report":
    "Aby zgłosić problem z podpisanym plikiem, otwórz [zgłoszenie bezpieczeństwa](advisory) na GitHubie. Jeśli nie możesz korzystać z GitHuba, napisz na {email}.",
} satisfies Record<keyof typeof en, string>;

export default credits;
