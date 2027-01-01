import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "Twój laptop z drugiego końca pokoju.",
  "hero.download": "Pobierz",

  "demo.title": "Przegląd wcześniejszej wersji w niecałe trzy minuty.",
  "demo.captions": "Angielski (taki sam jak napisy na ekranie)",
  "demo.fallback": "Pobierz film demo",
  "demo.chaptersNav": "Rozdziały demo",
  "demo.chapters": "Rozdziały",
  "demo.download": "Pobierz demo (MP4, 13 MB)",
  "demo.chapter.what": "Co to jest",
  "demo.chapter.surface": "Powierzchnia sterowania",
  "demo.chapter.type": "Pisanie i gry",
  "demo.chapter.present": "Prezentacje i zrzuty",
  "demo.chapter.move": "Przesyłanie",
  "demo.chapter.developers": "Dla programistów",
  "demo.chapter.small": "Drobiazgi",
  "demo.chapter.straight": "Bez ogródek",
  "demo.chapter.get": "Pobierz",

  "setup.title": "Biurko, przy którym powstaje Edgepad.",
  "setup.lede":
    "Telefon stoi w szczelinie klawiatury i na jednym ekranie pokazuje głośność, odtwarzany utwór, obciążenie laptopa, prędkość sieci i limity użycia AI.",
  "setup.deskAlt":
    "Ciemne biurko z monitorem, laptopem, klawiaturą i myszą. W szczelinie nad klawiaturą stoi telefon z uruchomionym Edgepad.",
  "setup.phoneAlt":
    "Zbliżenie telefonu pokazującego suwaki Edgepad w rogach, zegar, pierścienie użycia, prędkość sieci, pierścienie CPU i pamięci oraz przyciski multimediów.",
  "setup.screenAlt":
    "Zrzut tego samego ekranu Edgepad: głośność 35, suwaki powiększenia, aplikacji i kart w rogach oraz utwór odtwarzany na środku.",

  "features.title": "Cały ekran telefonu to powierzchnia sterowania.",
  "features.lede":
    "Dotyk jest rozpoznawany w miejscu rozpoczęcia: w strefie rogu należy do danego suwaka aż do oderwania palca, na elemencie multimediów lub górnym przycisku działa jak przycisk, a wszędzie indziej obsługuje touchpad.",
  "features.more": "Więcej funkcji",
  "feature.dials.title": "Suwaki w rogach",
  "feature.dials.body":
    "Przesuwaj palcem po suwaku w dowolnym rogu, aby zmieniać głośność, jasność, powiększenie i inne ustawienia. Ruch w kierunku zgodnym z ruchem wskazówek zegara zwiększa wartość.",
  "feature.trackpad.title": "Touchpad",
  "feature.trackpad.body":
    "Cała przestrzeń między rogami przesuwa wskaźnik. Jeden palec klika, dwa przewijają i klikają prawym przyciskiem, a trzy i cztery wykonują przypisane przez Ciebie akcje.",
  "feature.media.title": "Multimedia",
  "feature.media.body":
    "Zobacz, co jest odtwarzane i w której aplikacji. Przyciski poprzedni, odtwarzaj/wstrzymaj i następny są tam, gdzie je umieścisz. Gdy działa więcej niż jeden odtwarzacz, przesuń kartę, aby je przełączyć.",
  "feature.keyboard.title": "Klawiatura",
  "feature.keyboard.body":
    "Pełna klawiatura ekranowa. Przytrzymaj lub stuknij klawisze modyfikujące. Otwiera się poziomo.",
  "feature.files.title": "Wysyłanie plików",
  "feature.files.body":
    "Przenoś plik lub folder w obie strony, dowolnej wielkości przez Wi-Fi i USB i do 2 GB przez Bluetooth: z Sterowanie › Wyślij, z menu udostępniania albo z zasobnika i „Wyślij do” na laptopie. Wiele plików idzie po kolei, a przerwany transfer się wznawia.",
  "feature.presenter.title": "Prezenter i wskaźnik laserowy",
  "feature.presenter.body":
    "Następny i poprzedni slajd z telefonu, także przyciskami głośności. Panel lasera wyświetla czerwoną kropkę na ekranie laptopa i nie zostawia żadnych śladów.",
  "feature.stats.title": "Statystyki",
  "feature.stats.body":
    "Sterowanie › Statystyki pokazuje procesor, pamięć, dyski i baterię laptopa lub tego telefonu, a także prędkość sieci i test prędkości uruchamiany ręcznie. Włącz Statystyki systemu w oknie Integracje na laptopie.",
  "feature.history.title": "Historia schowka",
  "feature.history.body":
    "Ostatnie skopiowane elementy z laptopa i telefonu. Stuknij jeden, aby wysłać go ponownie. W systemie Windows skrót Win+Alt+V otwiera również panel schowka.",
  "feature.overlays.title": "Nakładki",
  "feature.overlays.body":
    "Zegar, statystyki, sieć i teraz odtwarzane leżą za touchpadem i nigdy nie przechwytują dotyku, każde w co najmniej 10 stylach. Ustawienia › Wygląd i działanie › Nakładki.",
  "feature.profiles.title": "Profile aplikacji",
  "feature.profiles.body":
    "Suwaki i gesty zmieniają się wraz z aplikacją na pierwszym planie laptopa. Profile automatyczne są domyślnie włączone. Windows, macOS i Linux z X11.",
  "feature.airMouse.title": "Mysz powietrzna",
  "feature.airMouse.body":
    "Przechylaj telefon, aby przesuwać wskaźnik, gdy palec spoczywa na touchpadzie. Zatrzymuje się po oderwaniu palca.",
  "feature.floating.title": "Pływające pokrętła",
  "feature.floating.body":
    "Wyświetlaj suwaki nad innymi aplikacjami w telefonie. Wymaga uprawnienia Androida do wyświetlania nad innymi aplikacjami oraz opcji Utrzymuj połączenie w tle.",
  "feature.power.title": "Zasilanie",
  "feature.power.body":
    "Zablokuj, uśpij, hibernuj, uruchom ponownie lub wyłącz laptop z okna Sterowanie. Ponowne uruchomienie i wyłączenie czekają 60 sekund i można je anulować na telefonie lub laptopie. Każdy laptop pokazuje tylko te opcje, które obsługuje.",
  "feature.tile.title": "Kafelek w Szybkich ustawieniach",
  "feature.tile.body":
    "Kafelek w Szybkich ustawieniach Androida oraz przyciski odtwarzaj/wstrzymaj i głośności w powiadomieniu Utrzymuj połączenie w tle.",
  "feature.update.title": "Aktualizacje na miejscu",
  "feature.update.body":
    "Telefon oferuje opcje Później i Pomiń tę wersję. Wersje na Windows, Mac i Linux sprawdzają podpisaną listę sum kontrolnych plików przed zastąpieniem samej aplikacji.",
  "feature.notifications.title": "Powiadomienia z laptopa",
  "feature.notifications.body":
    "Pokazuj na telefonie powiadomienia laptopa z Windows lub Linuksem, a na laptopie powiadomienia telefonu. Oba są wyłączone, dopóki ich nie włączysz.",
  "feature.ai.title": "Dla programistów: ekran dewelopera",
  "feature.ai.body":
    "Opcjonalny, wyłączony do czasu połączenia w oknie Integracje na laptopie. Sprawdzaj limity i wydatki dla sesji Claude Code, Codex, Gemini CLI i OpenCode oraz zatwierdzaj ich prośby z telefonu.",
  "feature.uses.title": "Z czego korzysta Edgepad",
  "feature.uses.body":
    "Strona z listą każdego uprawnienia, o które proszą aplikacje, każdego adresu sieciowego oraz informacją, do czego służą. Ustawienia › O aplikacji i aktualizacjach.",
  "feature.gamepad.title": "Gamepad",
  "feature.gamepad.body":
    "Graj z drugiego końca pokoju. Ze sterownikiem ViGEmBus w systemie Windows działa jak prawdziwy kontroler Xbox; bez niego wysyła naciśnięcia klawiszy i informuje o tym.",
  "feature.bindings.title": "Twój pad, Twoje przypisania",
  "feature.bindings.body":
    "Ustawiaj położenie, rozmiar, etykietę i przypisanie każdego elementu. Układy są zapisywane osobno dla każdej gry.",
  "feature.shapes.title": "Kształty",
  "feature.shapes.body":
    "Przytrzymaj i narysuj kształt, aby uruchomić akcję lub makro. Ruch, który do niczego nie pasuje, nie robi nic.",
  "feature.macros.title": "Makra",
  "feature.macros.body":
    "Przyciski otwierające aplikację, dokument, folder lub adres internetowy, naciskające skrót, wpisujące tekst lub uruchamiające polecenie. Grupuj je w foldery albo zamień folder w scenę, która otwiera wszystkie swoje aplikacje jednym stuknięciem. Konfigurujesz je na laptopie; telefon tylko je naciska.",
  "feature.annotate.title": "Adnotacje i podpis",
  "feature.annotate.body":
    "Rysuj po ekranie laptopa telefonem jak piórem, wymazuj lub wskazuj znikającym piórem laserowym na podglądzie ekranu. Możesz też złożyć podpis i zapisać przezroczysty plik PNG.",
  "feature.capture.title": "Przechwytywanie",
  "feature.capture.body":
    "Zrób zrzut ekranu lub rozpocznij nagrywanie własnym skrótem laptopa i zaznacz obszar z telefonu.",
  "feature.clipboard.title": "Udostępnij schowek",
  "feature.clipboard.body":
    "Skopiuj na jednym, wklej na drugim: tekst i obrazy. Wyłączone, dopóki nie wybierzesz tej opcji przy pierwszym uruchomieniu.",
  "feature.laptops.title": "Kilka laptopów",
  "feature.laptops.body":
    "Pozostań w połączeniu z kilkoma laptopami i przełączaj się suwakiem Zmiana laptopa.",
  "feature.connected.title": "Utrzymuj połączenie w tle",
  "feature.connected.body":
    "Powiadomienie podtrzymuje połączenie, gdy Edgepad jest zminimalizowany. Domyślnie włączone; wyłączysz je w Ustawieniach.",
  "feature.security.title": "Poziomy zabezpieczeń i PIN",
  "feature.security.body":
    "Zaufaj telefonowi raz albo wymagaj też kodu PIN: raz na telefon lub przy każdym połączeniu.",
  "feature.live.title": "Stan na żywo",
  "feature.live.body":
    "Suwaki pokazują rzeczywistą głośność, wyciszenie i jasność laptopa oraz reagują na zmiany wprowadzone na laptopie.",

  "how.title": "Dwa programy, jedno połączenie, nic pośrodku.",
  "how.lede":
    "Zwykłe alternatywy to aplikacja-pilot, która wysyła tylko klawisze multimedialne, albo zdalny pulpit, który chce konta i serwera, żeby zmienić głośność. Edgepad to przede wszystkim powierzchnia sterowania: podgląd ekranu i kamery to dodatki między twoimi dwoma urządzeniami.",
  "how.pair.title": "Sparuj raz, jak słuchawki",
  "how.pair.body":
    "Sparuj telefon w ustawieniach Bluetooth laptopa i potwierdź kod po obu stronach. Nie ma żadnego konta. Wi-Fi i USB są opcjonalne, wyłączone do czasu włączenia w menu laptopa i korzystają z jednorazowego kodu parowania. Laptop pyta raz „Zaufać: NAZWA?”; telefon możesz później zapomnieć w oknie Zabezpieczenia….",
  "how.send.title": "Telefon wysyła dotyk, laptop działa",
  "how.send.body":
    "Telefon zamienia dotyk w krótki komunikat, taki jak ruch, kliknięcie czy przewinięcie. Laptop decyduje, co robi każdy komunikat, więc telefon może poprosić o akcję, ale nigdy jej nie wymyśli. Sparowany telefon to zaufane urządzenie wejściowe: ufaj tylko własnym.",
  "how.report.title": "Laptop odsyła stan",
  "how.report.body":
    "Głośność, jasność i informacja o tym, co jest odtwarzane, wracają do telefonu, dzięki czemu suwaki są zsynchronizowane z laptopem. Szczegóły protokołu znajdziesz w dokumentacji.",
  "how.transport.title": "Transport",
  "how.transport.body":
    "Domyślnie Bluetooth Classic RFCOMM: uporządkowany, szyfrowany strumień bajtów między dwoma wcześniej sparowanymi urządzeniami, bez serwera i bez rozgłaszania. Opcjonalne połączenia Wi-Fi i USB nasłuchują na porcie 47321 i parują się raz sześciocyfrowym kodem. Ramki mają od 2 do 258 bajtów i wychodzą w jednym zapisie na partię; zaległe ruchy wskaźnika łączą się w jeden przed wysłaniem, więc wolne łącze nadrabia zaległości zamiast się opóźniać.",
  "how.protocol": "Protokół transmisji, bajt po bajcie",

  "beam.phone": "Telefon",
  "beam.phoneDetail": "Rozpoznaje dotyk",
  "beam.link": "Połączenie",
  "beam.linkDetail": "Bluetooth albo Wi-Fi i USB, gdy są włączone",
  "beam.laptop": "Laptop",
  "beam.laptopDetail": "Wykonuje akcję",
  "beam.caption":
    "Ramki trafiają do laptopa. Głośność, wyciszenie, jasność i odtwarzane multimedia wracają z powrotem.",

  "figure.label":
    "Powierzchnia sterowania na telefonie: suwak w każdym z czterech rogów, cztery przyciski u góry, elementy multimediów pośrodku i touchpad na całej reszcie.",
  "figure.title": "Powierzchnia sterowania telefonu",
  "figure.volume": "GŁOŚ",
  "figure.brightness": "JASN",
  "figure.scrub": "UTWÓR",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Touchpad",

  "limits.title": "Czego nie zrobi.",
  "limits.lede":
    "Ograniczenia samego domyślnego połączenia Bluetooth to cena za brak serwera pośrodku. Nic nie jest tu ukrywane tylko dlatego, że bywa niewygodne.",
  "limits.link":
    "Domyślnym połączeniem jest Bluetooth, więc oba urządzenia muszą go mieć, a zasięg nie obejmuje innego pokoju ani internetu. Połączenia Wi-Fi i USB są opcjonalne, sprawdzone z jednym telefonem z Androidem i jednym laptopem z Windows, nie z komputerem Mac ani laptopem z Linuksem.",
  "limits.testing":
    "Mac i Linux są wciąż testowane. Używasz na własne ryzyko. Aplikacje na telefon z Androidem i laptop z Windows były używane na prawdziwych urządzeniach; aplikacje na Maca i Linuksa sprawdzają głównie testy automatyczne w CI, a wersja Linux arm64 nigdy nie działała na urządzeniu.",
  "limits.release":
    "Telefon i laptop muszą pochodzić z tego samego wydania. Połowa 6.x używa protokołu 7, odrzuca starszą i mówi, którą stronę zaktualizować.",
  "limits.system":
    "Niektóre funkcje zależą od systemu: telefon pokazuje powiadomienia laptopa tylko z Windows i Linuksa, na Androidzie 9 telefon nie może przesyłać dźwięku na laptop, profile aplikacji działają w Windows, macOS i Linuksie z X11, a panel schowka Win+Alt+V jest w Windows. W Windows 10 kamera internetowa jest widoczna dla Zoom, Teams i przeglądarek, ale nie dla aplikacji Aparat systemu Windows.",
  "limits.requirements":
    "Aplikacja na laptop wymaga systemu Windows 10 w wersji 2004 lub nowszej (64-bitowego), macOS 13 lub nowszego albo 64-bitowego Linuxa z BlueZ. Aplikacja na telefon wymaga Androida 9 lub nowszego.",
  "limits.unsigned":
    "Plik Edgepad.exe nie jest podpisany certyfikatem kodu, więc przy pierwszym uruchomieniu SmartScreen wyświetli ostrzeżenie.",
  "limits.gamepad":
    "Wirtualny kontroler gamepada wymaga ViGEmBus – podpisanego sterownika jądra firmy trzeciej, który instalujesz samodzielnie. Został zarchiwizowany przez autora w listopadzie 2023 roku i nie otrzymuje aktualizacji, ale nadal jest podpisany i działa. Bez niego gamepad wysyła naciśnięcia klawiszy, a laptop informuje telefon, w którym z tych dwóch trybów działa.",
  "limits.elevated":
    "Menedżer zadań i wszystko uruchomione jako administrator ignoruje telefon, chyba że Edgepad również działa jako administrator. Ekran blokady, monity UAC i Ctrl+Alt+Del są całkowicie niedostępne.",
  "limits.all": "Wszystkie znane ograniczenia",

  "proof.title": "Słowa dwóch użytkowników i film.",
  "proof.video": "Film na YouTube",
  "proof.videoLanguage": "Po portugalsku",
  "proof.numbers": "Zmierzone wartości",
  "proof.response": "Czas odpowiedzi w obie strony (mediana i zakres)",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "Bluetooth",
  "review.source": "Źródło",

  "get.title": "Obie aplikacje z wydania {version}.",
  "get.lede":
    "Zawsze instaluj obie z tego samego wydania: gdy wersje protokołu się różnią, aplikacje odrzucają się nawzajem podczas uzgodnienia połączenia i wyświetlają komunikat. To wydanie używa protokołu w wersji {protocol}.",
  "get.laptop": "Laptop",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1":
    "Pobierz plik. Jeden samodzielny plik 64-bitowy; laptop nie potrzebuje .NET.",
  "get.laptopStep2":
    "Uruchom go. SmartScreen najpierw zapyta: Więcej informacji, potem Uruchom mimo to.",
  "get.laptopStep3":
    "Działa w obszarze powiadomień. Włącz tam Połączenia Wi-Fi i USB, jeśli ich potrzebujesz: instrukcję dla Wi-Fi i USB znajdziesz w przewodniku instalacji.",
  "get.laptopStep4":
    "Opcjonalnie: zainstaluj ViGEmBus, jeśli chcesz, aby gamepad działał jak prawdziwy kontroler. Wszystko inne działa bez niego.",
  "get.phone": "Telefon",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "Pobierz i otwórz. Jeśli przeglądarka lub Android wyświetli ostrzeżenie, zezwól: Pobierz mimo to, następnie Ustawienia, aby zezwolić na instalację, a jeśli zapyta Play Protect – Zainstaluj mimo to.",
  "get.phoneStep2":
    "Przy pierwszym uruchomieniu zezwól na urządzenia w pobliżu. Pokaże laptopy już sparowane przez Bluetooth, a po włączeniu Wi-Fi i USB wyszuka laptopy w Twojej sieci.",
  "get.phoneStep3":
    "Otwórz aplikację, stuknij laptop i powierzchnia sterowania jest gotowa.",
  "get.testingTitle":
    "Wersje na Mac i Linux są nadal w fazie testów. Korzystasz z nich na własne ryzyko.",
  "get.testingBody":
    "Aplikacja na Windows była uruchamiana na prawdziwym laptopie. Wersja na Mac została skompilowana i przeszła testy jednostkowe w CI, a aplikacja na Linux nie była jeszcze uruchamiana na laptopie z Linuxem. Mogą występować niedoróbki; zgłaszaj wszystko, co zauważysz. Na Macu aplikacja na laptop to {mac}; macOS początkowo ją blokuje, więc wybierz Otwórz mimo wszystko w menu Ustawienia systemowe > Prywatność i ochrona. Na Linuxie jest to {linux}{arm}, instalowane poleceniem sudo ./install.sh.",
  "get.testingArm": "(lub {file} na komputerze ARM)",
  "get.testingSteps": "Instrukcja instalacji dla Mac i Linux",
  "get.windows": "Pobierz dla Windows",
  "get.android": "Pobierz na Androida",
  "get.all": "Wszystkie pliki do pobrania",
  "get.guide": "Pełny przewodnik instalacji",
  "get.free":
    "Darmowy i na licencji MIT. Bez zakładania konta, bez łączenia z serwerem i bez odsyłania jakichkolwiek danych: obie części znajdują się w repozytorium, a wydanie jest z niego budowane przez GitHub Actions.",
  "hero.sub":
    "Edgepad zamienia telefon z Androidem w touchpad, pilota multimediów i panel sterowania dla laptopa z Windows, macOS lub Linuksem.",
  "hero.demo": "Zobacz demo",
  "stage.hint": "Spróbuj: przeciągnij po telefonie.",
  "figure.volumeRange": "Głośność",
  "how.facts":
    "Oba urządzenia paruje się raz, potem łączą się bezpośrednio. Wi-Fi i USB są opcjonalne i potrzebne tylko do ekranów i kamer; bez konta, serwera i telemetrii, na licencji MIT.",
  "review.rating": "{rating} na 5",
  "feature.screen.title": "Ekran laptopa na telefonie",
  "feature.screen.body":
    "Oglądaj i dotykaj go przez Wi-Fi lub USB, z laptopa z Windows lub Macem albo z Linuksem na X11. Zablokowany laptop nigdy nie jest pokazywany.",
  "feature.phoneScreen.title": "Ekran telefonu na laptopie",
  "feature.phoneScreen.body":
    "Przez Wi-Fi lub USB, na laptopie z Windows. Android pyta za każdym razem, a sterowanie z laptopa jest wyłączone, dopóki go nie włączysz.",
  "feature.webcam.title": "Telefon jako kamera internetowa",
  "feature.webcam.body":
    "Przez Wi-Fi lub USB, w Windows 10 i 11: wybierz Edgepad Camera w Zoom, Meet, Teams lub OBS. Aplikacja Aparat w Windows pokazuje ją tylko w Windows 11.",
  "feature.laptopCamera.title": "Kamera laptopa na telefonie",
  "feature.laptopCamera.body":
    "Zobacz kamerę laptopa z Windows przez Wi-Fi lub USB. Wyłączona, dopóki nie zezwolisz na laptopie.",
  "proof.conditions":
    "Android 13 i Windows 11. Inne urządzenia i sieci dają inne wyniki.",
  "proof.reconnect": "Ponowne łączenie po dotknięciu",
  "proof.wifi5": "Wi-Fi 5 GHz",
  "proof.wifi24": "około 11 ms w paśmie 2,4 GHz ({range})",
  "proof.screenValue":
    "60 obrazów na sekundę przy ustawieniu 60 (58–60); około 100 przy ustawieniu 120 na telefonie 120 Hz (94–107)",
  "proof.webcamValue": "około 30 obrazów na sekundę, na żywo w ciągu 2 s",
  "proof.files": "Pliki przez Wi-Fi 5 GHz",
  "proof.filesValue": "14–17 MB/s na telefon, 15–16 MB/s na laptop",
  "proof.reconnectValue":
    "poniżej 0,5 s przez USB i Wi-Fi 2,4 GHz, około 0,5 s przez Bluetooth (0,31–0,56)",
  "proof.phoneApp": "Aplikacja na telefonie",
  "proof.phoneAppValue":
    "otwiera się w około 0,22 s i po połączeniu zajmuje 51–65 MB pamięci",
} satisfies Record<keyof typeof en, string>;

export default home;
