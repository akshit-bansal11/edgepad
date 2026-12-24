import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Dokumentacja techniczna",
  "docs.decisions.title": "Decyzje projektowe",
  "docs.decisions.lede":
    "Każda z tych decyzji miała realną alternatywę, którą rozważono i odrzucono. Uzasadnienie jest zachowane razem z zasadą, ponieważ zasada pozbawiona powodu zaczyna być podważana przez kolejną czytającą ją osobę.",
  "docs.decisions.rejected": "Odrzucono",
  "docs.decisions.transportQ": "Dlaczego Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Zapewnia uporządkowany, zaszyfrowany strumień bajtów po obu stronach między dwoma już sparowanymi urządzeniami — bez serwera i bez wykrywania. Bluetooth był też wymaganiem projektu. Połączenia Wi-Fi i USB są opcjonalnym dodatkiem od wersji 4.0.0.",
  "docs.decisions.transportR":
    "BLE GATT: Windows jako serwer GATT jest zawodny na różnych adapterach, a GATT jest zorientowany na datagramy tam, gdzie potrzebny jest uporządkowany strumień. Wi-Fi lub LAN: wymaga wspólnej sieci i etapu wykrywania, więc jest opcjonalnym dodatkiem zamiast ustawienia domyślnego.",
  "docs.decisions.csharpQ": "Dlaczego C# na .NET dla części na laptopa?",
  "docs.decisions.csharpA":
    "Interfejsy API Windows dla Bluetooth (WinRT), SendInput, Core Audio i WMI są w .NET pierwszej klasy, a samodzielny plik exe nie wymaga instalowania niczego na laptopie. Aplikacja na Linuksa również jest napisana w C#, dzięki czemu dzieli kod protokołu, zaufania i wysyłania zdarzeń z wersją na Windows.",
  "docs.decisions.csharpR": "Python, który pozostał rozważaną opcją.",
  "docs.decisions.trayQ":
    "Dlaczego aplikacja w obszarze powiadomień zamiast usługi Windows?",
  "docs.decisions.trayA":
    "Usługi działają w sesji 0 i nie mogą ani wstrzykiwać zdarzeń wejścia na pulpit, ani uzyskiwać dostępu do sesji audio użytkownika. Edgepad jest aplikacją użytkownika w obszarze powiadomień uruchamianą przy logowaniu przez klucz rejestru HKCU Run.",
  "docs.decisions.binaryQ":
    "Dlaczego binarne ramki o stałym rozmiarze zamiast wierszy JSON?",
  "docs.decisions.binaryA":
    "Priorytetem stało się opóźnienie, więc każda ramka składa się z 1-bajtowego typu i ładunku o długości ustalonej dla tego typu. Nieznany typ zamyka połączenie.",
  "docs.decisions.semanticQ":
    "Dlaczego telefon wysyła ramki semantyczne zamiast naciśnięć klawiszy?",
  "docs.decisions.semanticA":
    "Telefon rozpoznaje gesty; laptop posiada tabelę opisującą, co robi każdy identyfikator akcji. Dzięki temu obie części można wersjonować niezależnie, a nieznany identyfikator jest po prostu odrzucany zamiast zostać błędnie wykonanym.",
  "docs.decisions.fixturesQ": "Dlaczego tabele protokołu są plikami tekstowymi?",
  "docs.decisions.fixturesA":
    "Oba zestawy testów wczytują protocol/frames.txt i protocol/actions.txt w czasie uruchamiania, dzięki czemu jeden plik steruje asercjami w dwóch bazach kodu i jednostronna zmiana kodowania kończy test błędem. Wybrano zwykły tekst zamiast JSON, ponieważ org.json to zaślepka (stub), która rzuca wyjątek w testach jednostkowych JVM.",
  "docs.decisions.viewsQ": "Dlaczego klasyczne widoki Androida zamiast Compose?",
  "docs.decisions.viewsA":
    "AGP 9 sam kompiluje Kotlina, a jego przewodnik migracji nie wspomina o wtyczce kompilatora Compose pod tą wersją. Powierzchnia sterowania i tak musi być niestandardowym widokiem View ze względu na surowe zdarzenia MotionEvent i niebuforowane przekazywanie dotyku. W rezultacie jedyną zależnością aplikacji jest JUnit.",
  "docs.decisions.trustQ":
    "Dlaczego zaufanie przy pierwszym użyciu zamiast kodu parowania?",
  "docs.decisions.trustA":
    "Parowanie Bluetooth odbyło się już w ustawieniach Bluetooth laptopa, więc ponowne pytanie o kod przy każdym połączeniu byłoby drugą, słabszą wersją kroku wykonanego już prawidłowo przez system. O każdy telefon aplikacja pyta raz i zapamiętuje go po adresie, gdy właściciel się zgodzi; okno Zabezpieczenia… wymienia zaufane telefony, każdy z przyciskiem Zapomnij, oraz oferuje Zapomnij wszystkie…. Od wersji 4.0.0 właściciel może wybrać poziom 2 lub 3, aby dodać sześciocyfrowy PIN. To tylko milion możliwości, więc przed zgadywaniem chroni blokada prób, a bramką pozostaje samo parowanie.",
  "docs.decisions.dropQ":
    "Dlaczego nieznane identyfikatory są odrzucane zamiast kończyć połączenie?",
  "docs.decisions.dropA":
    "Uszkodzona ramka (błędny typ, długość, bajt magiczny lub bajt flag) zamyka połączenie. Poprawna ramka wskazująca na coś, czego dana strona nie zna, jest odrzucana i zliczana. Pozwala to nowszemu telefonowi rozmawiać ze starszym laptopem i sprawia, że nowe identyfikatory nie wymuszają podbijania wersji protokołu.",
  "docs.decisions.brightnessQ": "Dlaczego jasność działa w osobnym wątku?",
  "docs.decisions.brightnessA":
    "Wywołanie WMI jest znacznie wolniejsze niż ramka. Kolejkowanie zapisów jasności sprawiałoby, że przesuwanie suwaka coraz bardziej opóźniałoby się względem palca, więc wątek roboczy zachowuje wyłącznie najnowszą wartość.",
  "docs.decisions.releaseQ":
    "Dlaczego moduł wstrzykujący zwalnia wszystko na koniec sesji?",
  "docs.decisions.releaseA":
    "Klawisz Alt jest rzeczywiście przytrzymywany między ramkami podczas przełączania aplikacji. Połączenie zerwane w środku gestu mogłoby inaczej zostawić wciśnięty Alt (lub przycisk myszy) na laptopie.",
  "docs.decisions.lockQ":
    "Dlaczego blokada wywołuje LockWorkStation zamiast wysyłać Win+L?",
  "docs.decisions.lockA": "Windows ignoruje wstrzyknięty skrót Win+L.",
  "docs.decisions.placementQ": "Dlaczego suwaki są przypisane na stałe do rogów?",
  "docs.decisions.placementA":
    "Przez kilka wydań suwaki można było dowolnie umieszczać wzdłuż krawędzi. Wróciły do czterech rogów, ponieważ jedenaście rodzajów konkurujących o cztery nazwane miejsca to wybór łatwy do przedstawienia w ustawieniach, podczas gdy dowolna pozycja wzdłuż krawędzi to zbędne dłubanie. Łuk w rogu podąża za zaokrągleniem samego wyświetlacza.",
  "docs.decisions.twofingerQ":
    "Dlaczego gestów dwoma palcami nie można już przypisywać?",
  "docs.decisions.twofingerA":
    "Przeciąganie przewija, szczypanie powiększa, stuknięcie klika prawym przyciskiem — tego właśnie dłoń oczekuje od touchpada. Telefon reagujący inaczej wygląda na zepsuty zamiast na skonfigurowany. Gesty trzema i czterema palcami pozostają konfigurowalne.",
  "docs.decisions.vigemQ":
    "Dlaczego gamepad wymaga sterownika instalowanego samodzielnie?",
  "docs.decisions.vigemA":
    "Windows nie daje programom w trybie użytkownika żadnego sposobu udostępniania kontrolera. Gra korzystająca z XInput odczytuje urządzenie na magistrali, więc jego utworzenie wymaga sterownika jądra, a ViGEmBus jest istniejącym podpisanym sterownikiem. Edgepad odwołuje się do jego biblioteki klienckiej, rozmawia ze sterownikiem, jeśli ten jest zainstalowany, a jeśli nie (co dotyczy większości laptopów), przełącza się na wysyłanie klawiszy klawiatury i informuje o aktywnym trybie zamiast po cichu przestać działać.",
  "docs.decisions.vigemR":
    "Dołączanie lub instalowanie sterownika przez Edgepad: samodzielny plik exe po cichu instalujący sterownik jądra nie jest czymś, co powinno się robić na czyimś laptopie, a plik exe nie jest podpisany cyfrowo. Pisanie własnego: niepodpisany sterownik wymaga trybu testowego podpisywania, z tego samego powodu odrzucono wirtualny Precision Touchpad. Pozostanie przy klawiszach: gałka skwantowana do ośmiu kierunków kompasu nie może być analogowa, a gra obsługująca wyłącznie kontrolery nic nie wykryje.",
  "docs.decisions.unistrokeQ": "Dlaczego kształt niepasujący do niczego nie robi nic?",
  "docs.decisions.unistrokeA":
    "Algorytm dopasowywania ocenia kreskę względem każdego narysowanego kształtu i wymaga zarówno wystarczająco dobrego wyniku, jak i odpowiedniej przewagi nad drugim miejscem, zanim uruchomi akcję. Poniżej któregokolwiek z progów nie dzieje się nic. Alternatywą byłoby uruchomienie najbliższego przypisania przez przypadkową bazgrołę, co jest gorsze niż brak reakcji: błędne makro już zdążyło coś otworzyć.",
  "docs.decisions.unistrokeR":
    "Zawsze uruchamianie najbliższego dopasowania. Odrzucono też dopasowanie do prostokąta osobno na każdej osi z algorytmu $1 (przez które wysokie I oraz okrągłe O wyglądają tak samo) i normalizację obrotu z $1, ponieważ odwrócone C nie jest C.",
  "docs.decisions.layoutnamesQ":
    "Dlaczego powtórzona nazwa układu gamepada dostaje numer?",
  "docs.decisions.layoutnamesA":
    "Zapisanie drugiego układu pod nazwą Elden Ring tworzy układ Elden Ring 2. Nadpisanie skasowałoby ułożenie, którego nie da się odzyskać, a odrzucenie wymagałoby miejsca na komunikat błędu, którego nie ma w okienku nad pełnoekranowym płótnem. Zapisanie pod wbudowaną nazwą przesłania ten układ zamiast dodawać drugi wiersz o tej samej nazwie, więc wbudowany układ Xbox w Edgepadzie można zawsze odzyskać i nigdy nie da się go przemianować.",
  "docs.decisions.monogramQ":
    "Dlaczego odtwarzająca aplikacja jest monogramem zamiast ikoną?",
  "docs.decisions.monogramA":
    "Laptop wysyła nazwę aplikacji jako TEXT rodzaju 1, a telefon rysuje jej pierwszą literę w okręgu. Wysyłanie bitmapy ikony oznaczałoby znacznie większe ramki przez RFCOMM, a aplikacje Win32 i pakietowe przechowują ikony w różnych miejscach. Logo odtwarzaczy dostarczone jako SVG są rysowane dokładnie tak, jak je podano.",
  "docs.decisions.themeQ":
    "Dlaczego motyw korzysta z systemowego trybu nocnego dla aplikacji?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode jest zapamiętywane przez system, więc Edgepad nie przechowuje dla motywu własnego ustawienia. Powierzchnia sterowania jest czarna na białym tle lub biała na czarnym; w aplikacji nie ma koloru akcentu.",
  "docs.decisions.singleinstanceQ":
    "Dlaczego nowa kopia na laptopie prosi starą o zakończenie?",
  "docs.decisions.singleinstanceA":
    "Nazwany muteks oraz zdarzenie zakończenia: nowa kopia ustawia zdarzenie i czeka do dziesięciu sekund na przejęcie blokady, a jeśli jej nie dostanie, wyjaśnia dlaczego. Zabicie drugiego procesu odrzucono jako zbyt drastyczne — mogłoby też zamknąć kopię, którą chcesz zachować.",
  "docs.decisions.versionednamesQ": "Dlaczego pliki wydań mają numer wersji w nazwie?",
  "docs.decisions.versionednamesA":
    "Aby można było odróżnić od siebie kilka pobranych plików na jednym telefonie lub laptopie: Edgepad-4.0.0.apk zamiast kolejnego Edgepad (3).apk. Do września 2026 r. pliki miały stałe nazwy, aby link releases/latest/download/Edgepad.apk zawsze wskazywał najnowsze wydanie, ale nic z niego nie korzystało. Artefakty CI odrzucono jako kanał dystrybucji, ponieważ wygasają i wymagają logowania na GitHubie.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
