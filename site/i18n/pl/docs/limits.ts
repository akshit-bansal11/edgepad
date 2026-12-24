import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Dokumentacja techniczna",
  "docs.limits.title": "Znane ograniczenia",
  "docs.limits.lede":
    "Co nie zostało zbudowane, co nie zostało zweryfikowane i co jest świadomym kompromisem. Niczego tu nie ukrywamy z wygody.",
  "docs.limits.kindNotBuilt": "niezbudowane",
  "docs.limits.kindUnverified": "niezweryfikowane",
  "docs.limits.kindAccepted": "zaakceptowane",
  "docs.limits.rttTitle": "Czasy odpowiedzi zmierzono na jednej parze urządzeń",
  "docs.limits.rttBody":
    "17 grudnia 2026 r. własny odczyt aplikacji pokazywał około 8 ms przez USB, 15 ms przez Wi-Fi i 36 ms przez Bluetooth między jednym telefonem z Androidem 13 i jednym laptopem z Windows. To czas podróży wiadomości w obie strony, a nie czas od dotknięcia do ruchu wskaźnika; na innych urządzeniach wyniki będą inne.",
  "docs.limits.feelTitle": "Stałe wyczucia sterowania to pierwsze przybliżenia",
  "docs.limits.feelBody":
    "Wzmocnienie wskaźnika, jednostki przewijania na dp, wielkości kroków powiększenia i przełączania w TrackpadRecognizer; bazowe jednostki na dp, jednostki na krok i rozmiar podziałki haptycznej w Dial; rozmiary suwaków i strefy dotyku w ControlSurface; martwa strefa gałki w PadAxis. Wartości te dobrano na wyczucie zamiast pomiarów, więc dostosuj ustawienia czułości do swoich preferencji.",
  "docs.limits.shapesTitle":
    "Żaden prawdziwy rysunek nie był jeszcze sprawdzany względem progów kształtów",
  "docs.limits.shapesBody":
    "MIN_SCORE i MIN_MARGIN w klasie Shapes określają, jak bliskie dopasowanie wystarczy i o ile najlepszy wynik musi pokonać drugi przed uruchomieniem akcji. Obie wartości są niezmierzonymi przybliżeniami, tak jak wszystkie pozostałe stałe wyczucia, i to właśnie je warto dostroić, jeśli kształty uruchamiają się zbyt łatwo lub zbyt trudno.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus jest zarchiwizowany i nierozwijany",
  "docs.limits.vigemArchivedBody":
    "Wirtualny kontroler to podpisany sterownik jądra firmy trzeciej, który autor zarchiwizował w listopadzie 2023 r. — nie otrzymuje on już aktualizacji. Nadal jest podpisany, instaluje się i działa, a Edgepad nic w tej kwestii nie może zmienić. Edgepad ani go nie dołącza, ani nie instaluje, działa bez niego i informuje na ekranie gamepada, który z dwóch trybów jest aktywny. Wydanie Windows, które przestałoby akceptować ten sterownik, odebrałoby obsługę kontrolera i pozostawiłoby tryb klawiatury.",
  "docs.limits.vigemReconnectTitle":
    "ViGEmBus zainstalowany w trakcie sesji jest wykrywany dopiero po ponownym połączeniu",
  "docs.limits.vigemReconnectBody":
    "Sterownik jest wyszukiwany raz na połączenie, a odpowiedź jest zapamiętywana, ponieważ telefon wysyła PAD_ATTACH przy każdym otwarciu ekranu gamepada i ponawianie próby dla nieobecnego sterownika oznaczałoby sprawdzenie i wpis w dzienniku przy każdym otwarciu. Kosztem jest jedno ponowne połączenie po instalacji, na którą i tak patrzysz.",
  "docs.limits.layout2xTitle":
    "Układ gamepada z wersji 2.x jest odrzucany, nie migrowany",
  "docs.limits.layout2xBody":
    "Układ z wersji 2.x nie zawiera przypisań kontrolera do migracji, więc próba migracji byłaby oszustwem; jego miejsce zajmuje pierwszy wbudowany układ, który jest teraz prawdziwym kontrolerem. Ręcznie przesunięte pozycje przepadają raz. Stary klucz pojedynczego układu jest jeszcze jednorazowo odczytywany przy aktualizacji, więc ułożenie zapisane już w formacie 3.0 staje się pierwszym wpisem w bibliotece zamiast zniknąć.",
  "docs.limits.overlayTitle": "Tryb nakładki nie jest jeszcze zbudowany",
  "docs.limits.overlayBody":
    "Planowany jest tryb rysujący same suwaki nad dowolną aplikacją i utrzymywany przez usługę pierwszoplanową, ale jeszcze nie istnieje. W trybie nakładki niczego nie da się odebrać gestom systemowym Androida, więc przeciągania w rogach mogą być przejmowane przez gest asystenta lub panel powiadomień.",
  "docs.limits.backlightTitle": "Brak suwaka podświetlenia klawiatury",
  "docs.limits.backlightBody":
    "Pojawiła się taka prośba. Windows nie posiada ogólnego API do podświetlenia klawiatury laptopa: odbywa się to przez sterownik i narzędzie producenta. Systemowe oświetlenie dynamiczne Windows (Dynamic Lighting) obejmuje tylko zgodne urządzenia RGB i nie sprawdzono, czy jakakolwiek klawiatura laptopa spełnia ten warunek. Temat pozostawiono otwarty zamiast zgadywać.",
  "docs.limits.backGestureTitle": "Gest wstecz Androida przejmuje część krawędzi",
  "docs.limits.backGestureBody":
    "Wykluczenie gestu wstecz jest żądane dla każdego suwaka, ale Android respektuje maksymalnie 200 dp na pionową krawędź, a dolnej krawędzi nie można wykluczyć wcale. W niektórych układach część suwaka przegra z gestem wstecz przy nawigacji gestami. Tryb pełnoekranowy (immersive) może to łagodzić, ale nie zostało to sprawdzone.",
  "docs.limits.seekingTitle": "Przewijanie zależy od odtwarzacza",
  "docs.limits.seekingBody":
    "Pozycja multimediów jest odczytywana z systemowych mechanizmów sterowania multimediami Windows, a przewijanie korzysta z TryChangePlaybackPositionAsync, które jest pomijane, gdy odtwarzacz na nie nie pozwala. Przeglądarki różnią się w zależności od strony.",
  "docs.limits.backgroundTabTitle": "Karta w tle zachowuje nazwę przeglądarki",
  "docs.limits.backgroundTabBody":
    "Tylko aktywna karta nadaje tytuł oknu, więc transmisja odtwarzana w karcie w tle jest zgłaszana pod nazwą przeglądarki. Aplikacja pakietowa jest zamiast tego rozpoznawana po własnym identyfikatorze.",
  "docs.limits.elevatedTitle":
    "SendInput nie dociera do okien z podwyższonymi uprawnieniami",
  "docs.limits.elevatedBody":
    "Okno z podwyższonymi uprawnieniami, monit UAC lub bezpieczny pulpit po cichu odrzucają wstrzykiwane zdarzenia wejścia. W ten sposób chroni je Windows. Odrzucenia są zliczane i zapisywane w dzienniku raz na sesję.",
  "docs.limits.unsignedExeTitle": "Plik Edgepad.exe nie jest podpisany cyfrowo",
  "docs.limits.unsignedExeBody":
    "SmartScreen ostrzega przy każdym pobraniu. Akceptowalne dla małej grupy odbiorców; przy większym ruchu byłaby to największa przyczyna rezygnacji.",
  "docs.limits.macAdHocTitle":
    "Aplikacja na Maca ma podpis ad hoc i nie jest poświadczona przez Apple",
  "docs.limits.macAdHocBody":
    "Projekt nie posiada identyfikatora Apple Developer ID, więc macOS odrzuca aplikację przy pierwszym uruchomieniu, dopóki nie wybierzesz „Otwórz mimo to”, i traktuje każdą nową wersję jako osobną aplikację, przez co uprawnienie do sterowania wejściem trzeba nadawać ponownie po każdej aktualizacji. Sprawdź archiwum zip względem pliku SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle":
    "Aplikacja na Maca nie była jeszcze uruchamiana na prawdziwym Macu",
  "docs.limits.macHardwareBody":
    "Została skompilowana i przetestowana jednostkowo w CI. Nic, co dotyka Bluetooth, wstrzykiwania zdarzeń wejścia, dźwięku ani ekranu, nie było uruchamiane na prawdziwym sprzęcie, a aplikacja nie ma jeszcze funkcji teraz odtwarzane, odczytu poziomu ani wirtualnego kontrolera.",
  "docs.limits.linuxHardwareTitle":
    "Aplikacja na Linuksa nie była jeszcze widziana w działaniu na laptopie z Linuksem",
  "docs.limits.linuxHardwareBody":
    "Aplikacja jest budowana i testowana jednostkowo w CI. Żaden element dotykający BlueZ, uinput, serwera dźwięku, obszaru powiadomień ani nakładki adnotacji nie był jeszcze widziany w działaniu na laptopie z Linuksem. Skróty dla widoku zadań, pokazywania pulpitu, wyszukiwania, powiadomień i przełączania pulpitów wybrano osobno dla GNOME i KDE i spisano z pamięci; inne środowisko je odrzuca, a na Waylandzie adnotacje działają na zasadzie „w miarę możliwości”, ponieważ kompozytor może ignorować żądanie wyświetlania nakładki zawsze na wierzchu. Plik docs/LINUX.md wymienia każdy niezweryfikowany element.",
  "docs.limits.artifactSizesTitle": "Rozmiary plików wydania",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe zajmuje około 58,5 MB jako skompresowany pojedynczy plik (z około 143 MB bez kompresji). Edgepad.apk ma około 2,3 MB przy wyłączonym R8 — w większości to biblioteka standardowa Kotlina. To tematy do dalszej pracy, a nie błędy.",
  "docs.limits.notGoalsTitle": "Czego ten projekt nie zakłada",
  "docs.limits.notGoalsBody":
    "Bez konta, bez serwera, bez telemetrii i bez hostingu w sieci: Edgepad jest wydawany jako natywne aplikacje na GitHub Releases i nie ma tu czego hostować. Domyślne połączenie Bluetooth nie sięga drugiego pokoju ani internetu i nie ma takiego zadania; opcjonalne połączenie Wi-Fi pozostaje w sieci lokalnej.",
} satisfies Record<keyof typeof en, string>;

export default limits;
