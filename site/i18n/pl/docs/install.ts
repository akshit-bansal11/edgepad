import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Zacznij tutaj",
  "docs.install.title": "Pobieranie i instalacja",
  "docs.install.lede":
    "Obie części pochodzą z tego samego wydania: {version}. Linki poniżej prowadzą prosto do poszczególnych plików, a [wszystkie pliki do pobrania](allDownloads) znajdziesz na stronie wydania na GitHubie. Zawsze instaluj obie części z tego samego wydania — jeśli ich wersje się różnią, odrzucą się podczas uzgodnienia połączenia i każda z nich wskaże, która jest starsza.",
  "docs.install.testingNoteLabel": "W fazie testów",
  "docs.install.testingNoteP1":
    "**Wersje na Maca i Linuksa są nadal testowane. Używaj ich na własne ryzyko.**",
  "docs.install.testingNoteP2":
    "Aplikacja na Windows jest jedyną, którą uruchomiono na prawdziwym laptopie. Aplikacja na Maca została skompilowana i przetestowana jednostkowo w CI, a aplikacja na Linuksa nie była jeszcze widziana w działaniu na laptopie z Linuksem. Spodziewaj się niedociągnięć i zgłaszaj napotkane problemy.",
  "docs.install.tabPhone": "Telefon",
  "docs.install.windowsVersionBadge": "Windows 10 w wersji 2004 lub nowszej",
  "docs.install.windowsArchBadge": "64-bitowy",
  "docs.install.windowsStep1":
    "Pobierz plik {file}. To pojedynczy, samodzielny plik — nie trzeba instalować nic więcej ani posiadać .NET na laptopie.",
  "docs.install.windowsStep1Setup":
    "Pobierz {file} i uruchom: zainstaluje Edgepad na Twoim koncie, bez uprawnień administratora i bez .NET. Aby używać bez instalacji, pobierz {portable}: ta sama aplikacja w jednym przenośnym pliku.",
  "docs.install.windowsStep2":
    "Uruchom go. Plik nie jest podpisany cyfrowo, więc SmartScreen najpierw wyświetli ostrzeżenie: wybierz **Więcej informacji**, a potem **Uruchom mimo to**.",
  "docs.install.windowsStep3":
    "Aplikacja działa w obszarze powiadomień. Pozycje w menu od góry do dołu: informacja, czy telefon jest połączony, **Dostępna aktualizacja** (gdy jest dostępna), wiersz dla spraw wymagających uwagi (np. **Zezwól przez Zaporę Windows…**), a następnie **Połączenia Wi-Fi i USB**, **Udostępnij schowek**, **Uruchamiaj z systemem Windows**, **Makra…**, **Zabezpieczenia…**, **Dokumentacja**, **Otwórz dziennik** i **Zakończ Edgepad**. Menu zawiera też **Wyślij plik**, **Historia schowka**, **Integracje…** oraz **Uruchom ponownie jako administrator**, które pozwala przesyłać zdarzenia wejścia do okien uruchomionych z podwyższonymi uprawnieniami.",
  "docs.install.windowsUpdateP":
    "Aplikacja aktualizuje się na miejscu: sprawdza podpisaną listę skrótów plików wydania, a następnie zastępuje samą siebie. Ręczne uruchomienie nowszego pliku {file} prosi działającą kopię o zakończenie i przejmuje jej miejsce. Dwukrotne uruchomienie tej samej wersji wyświetla komunikat „Edgepad już działa”, a druga kopia kończy działanie.",
  "docs.install.vigemNoteLabel": "Opcjonalnie: ViGEmBus dla gamepada",
  "docs.install.vigemNoteP1":
    "Gamepad działa także bez tego sterownika. Każdy element można przypisać do klawisza klawiatury i właśnie to wysyła gamepad, gdy laptop nie ma sterownika kontrolera — co dotyczy większości laptopów.",
  "docs.install.vigemNoteP2":
    "Zainstaluj {vigemBus}, aby Edgepad podłączał do Windows prawdziwy wirtualny kontroler Xbox. Dzięki temu możesz grać z telefonu w gry obsługujące wyłącznie kontroler, a gałka działa jak gałka, nie jak cztery klawisze: gałki i spusty przenoszą pełny zakres analogowy. Jest to podpisany sterownik jądra firmy trzeciej, który instalujesz samodzielnie, a nie Edgepad.",
  "docs.install.vigemNoteP3":
    "Nie musisz zgadywać, w którym trybie pracujesz. Laptop odpowiada na każde żądanie kontrolera tokenem `PAD_STATUS`, a ekran gamepada wyświetla *tryb klawiatury* i wskazuje jedną z trzech przyczyn zamiast milczeć. Sterownik ViGEmBus zainstalowany podczas działania Edgepada zostanie wykryty przy następnym ponownym połączeniu.",
  "docs.install.macVersionBadge": "macOS 13 lub nowszy",
  "docs.install.macArchBadge": "Apple Silicon i Intel",
  "docs.install.macStep1":
    "Pobierz plik {file}, który zawiera `Edgepad.app`. Przenieś go do folderu Aplikacje i otwórz.",
  "docs.install.macStep2":
    "Aplikacja nie jest poświadczona przez Apple (notarized), więc macOS początkowo ją blokuje: wybierz **Otwórz mimo to** w Ustawienia systemowe > Prywatność i ochrona.",
  "docs.install.macStep3":
    "Aplikacja działa w pasku menu. Zezwól na dostęp do Bluetooth po wyświetleniu pytania, a następnie wybierz **Zezwól Edgepadowi na sterowanie tym Makiem…** w jej menu, aby otworzyć panel uprawnień wejścia (Dostępność, a od macOS 27 Sterowanie urządzeniami i dostęp do danych (Device Control and Data Access)). Bez tego uprawnienia macOS po cichu odrzuca każdy ruch wskaźnika i każde naciśnięcie klawisza wysyłane przez aplikację.",
  "docs.install.macStep4":
    "Opcja **Uruchamiaj przy logowaniu** w tym samym menu sprawia, że aplikacja pozostaje uruchomiona. Jeśli sterowanie nadal nie działa po nadaniu uprawnienia, zakończ Edgepad z paska menu i otwórz go ponownie.",
  "docs.install.macAfterUpdateLabel": "Po aktualizacji",
  "docs.install.macAfterUpdateNote":
    "Podpis jest tymczasowy (ad hoc), więc macOS traktuje każdą nową wersję jako inną aplikację i po aktualizacji trzeba ponownie nadać uprawnienie do sterowania wejściem.",
  "docs.install.macTestingNote":
    "Aplikacja na Maca została skompilowana i przetestowana jednostkowo w CI, ale nie była jeszcze uruchamiana na prawdziwym Macu i nie ma wirtualnego kontrolera. Pokazuje teraz odtwarzane multimedia i pozycję dla aplikacji Music oraz Spotify. Oferuje połączenia Wi-Fi; USB nie jest na Macu obsługiwane. Plik README wymienia pozostałe różnice.",
  "docs.install.linuxBadge": "64-bitowy Linux z BlueZ",
  "docs.install.linuxStep1":
    "Pobierz plik {file} i sprawdź jego sumę kontrolną względem {sums}.",
  "docs.install.linuxStep1WithArm":
    "Pobierz plik {file} (lub na komputerze ARM plik {armFile}) i sprawdź jego sumę kontrolną względem {sums}.",
  "docs.install.linuxStep2":
    "Rozpakuj archiwum i uruchom instalator z uprawnieniami roota (polecenia poniżej).",
  "docs.install.linuxStep3":
    "Wyloguj się i zaloguj ponownie, aby Twoja sesja uzyskała dostęp do `/dev/uinput`, a następnie uruchom Edgepad z menu aplikacji lub poleceniem `edgepad`.",
  "docs.install.linuxCodeTitle": "Instalacja na Linuksie",
  "docs.install.linuxCodeCaption":
    "Następnie wyloguj się i zaloguj ponownie. sudo ./install.sh /opt/edgepad instaluje aplikację w innej ścieżce, a sudo ./install.sh --uninstall ją usuwa.",
  "docs.install.linuxInstallerLabel": "Co robi instalator",
  "docs.install.linuxInstallerP1":
    "`install.sh` jedynie kopiuje pliki i ładuje moduł — niczego nie pobiera. Umieszcza `edgepad` w `/usr/local/bin`, plik aktywatora i ikonę w `/usr/local/share`, regułę udev w `/etc/udev/rules.d` oraz `uinput` w `/etc/modules-load.d`, a następnie uruchamia `modprobe uinput`. Opcja `--uninstall` usuwa to wszystko i pozostawia Twoje ustawienia w `~/.config/edgepad`.",
  "docs.install.linuxInstallerP2":
    "Aplikacja jest samodzielnym, pojedynczym plikiem, więc nie trzeba instalować środowiska .NET. Wymaga BlueZ do obsługi Bluetooth, `wpctl` (PipeWire) lub `pactl` do suwaka głośności, systemd-logind do blokady ekranu i jasności oraz `xdg-open` do makr otwierających plik, folder lub adres internetowy, a także do poleceń „Otwórz dziennik” i „Dokumentacja”. Narzędzie `wl-copy` (Wayland) lub `xclip` (X11) jest opcjonalne i służy do wpisywania znaków spoza podstawowego ASCII. GNOME wymaga rozszerzenia AppIndicator, aby wyświetlać ikonę w obszarze powiadomień.",
  "docs.install.linuxTestingNote":
    "W sesji Wayland adnotacje działają przez XWayland, a kompozytor może ignorować żądanie wyświetlania okna zawsze na wierzchu, więc funkcja działa na zasadzie „w miarę możliwości”: telefon pokazuje kafelek Adnotacje tylko wtedy, gdy może ona zadziałać. Skróty do widoku zadań, pokazywania pulpitu, wyszukiwania, powiadomień i przełączania pulpitów różnią się między środowiskami graficznymi; tablice dla GNOME i KDE zostały spisane z pamięci i nie są zweryfikowane, a w pozostałych środowiskach te akcje nic nie robią. Plik `docs/LINUX.md` w repozytorium wymienia wszystko, czego nie sprawdzono w działaniu.",
  "docs.install.phoneVersionBadge": "Android 10 lub nowszy",
  "docs.install.phoneStep1":
    "Pobierz plik {file} na telefon i otwórz go. Jeśli przeglądarka ostrzeże, że ten typ pliku może być szkodliwy dla urządzenia, stuknij **Pobierz mimo to**.",
  "docs.install.phoneStep2":
    "Jeśli Android poinformuje, że przeglądarka (lub aplikacja Pliki) nie może instalować aplikacji, stuknij **Ustawienia**, zezwól na instalowanie nieznanych aplikacji i wróć. Jeśli zapyta Play Protect, wybierz **Zainstaluj mimo to**. Dokładne komunikaty zależą od wersji Androida i producenta.",
  "docs.install.phoneStep3":
    "Przy pierwszym uruchomieniu zezwól na uprawnienie **Urządzenia w pobliżu**. Edgepad używa go do wyświetlania laptopów sparowanych już przez Bluetooth oraz — jeśli włączysz Połączenia Wi-Fi i USB — do wyszukiwania laptopów w Twojej sieci.",
  "docs.install.phoneStep4":
    "Kolejne wydania instalują się na tej wersji i zachowują Twoje ustawienia. Telefon wyświetla powiadomienie z opcjami **Później** oraz **Pomiń tę wersję**; informują o tym również **Ustawienia > O aplikacji i aktualizacje** oraz pozycja **Dostępna aktualizacja** na laptopie. Aktualizuj obie części jednocześnie.",
  "docs.install.pairingHeading": "Parowanie i pierwsze połączenie",
  "docs.install.pairingStep1":
    "W przypadku Bluetooth sparuj telefon z laptopem jednorazowo w ustawieniach systemowych laptopa: na Windows w **Ustawienia > Bluetooth i urządzenia**, na macOS w **Ustawienia systemowe > Bluetooth**, a na Linuksie w ustawieniach Bluetooth Twojego środowiska. Potwierdź kod po obu stronach, gdy system go wyświetli. Edgepad nic nie dodaje do tego kroku. Połączenia Wi-Fi i USB używają zamiast tego własnego jednorazowego kodu parowania (patrz niżej).",
  "docs.install.pairingStep2":
    "Edgepad musi działać w obszarze powiadomień laptopa lub na Macu w pasku menu. Musi być uruchomiony, zanim telefon spróbuje się połączyć — po stronie laptopa nie ma wykrywania ani ponawiania prób.",
  "docs.install.pairingStep3":
    "Otwórz Edgepad na telefonie i stuknij laptop. Za pierwszym razem laptop zapyta **Zaufaj: NAME?** (gdzie NAME to nazwa telefonu); wybierz tam **Zaufaj**. O każdy sparowany telefon system pyta raz, a każdy zaufany telefon zostaje zapamiętany. Aby zapomnieć telefony, otwórz **Zabezpieczenia…** w obszarze powiadomień lub w menu paska menu: znajdziesz tam zaufane telefony, każdy z przyciskiem **Zapomnij**, oraz opcję **Zapomnij wszystkie…**. Laptopem steruje w danym momencie jeden telefon: inny zaufany telefon, który się połączy, przejmuje sterowanie, a zastąpiony telefon jest odrzucany przez 30 sekund, zanim będzie mógł połączyć się ponownie przyciskiem „Spróbuj ponownie”.",
  "docs.install.pairingStep4":
    "Telefon zapamiętuje laptop i łączy się ponownie po otwarciu aplikacji. Jeśli połączenie zerwie się po zakończonym uzgodnieniu połączenia, telefon ponawia próbę do dziesięciu razy co dwie sekundy i informuje o tym; przycisk **Przestań próbować** kończy próby wcześniej. Celowe rozłączenie nie uruchamia ponawiania. Telefon pozostaje połączony z każdym połączonym laptopem, a Ty wybierasz, którym sterujesz; gdy opcja „Utrzymuj połączenie w tle” jest włączona, powiadomienie utrzymuje połączenie i ponawia je z komunikatem „Ponowne łączenie z: NAME…”, gdy Edgepad jest zminimalizowany. Udostępnianie schowka jest domyślnie wyłączone, a utrzymywanie połączenia w tle jest domyślnie włączone; obie opcje pojawiają się przy pierwszym uruchomieniu.",
  "docs.install.wifiHeading": "Połączenia Wi-Fi i USB",
  "docs.install.wifiIntro":
    "Opcjonalne, domyślnie wyłączone. Wi-Fi i USB sprawdzono z jednym telefonem z Androidem i jednym laptopem z Windows, nie z komputerem Mac ani laptopem z Linuksem, więc tam spodziewaj się niedociągnięć.",
  "docs.install.wifiStep1":
    "Na laptopie włącz **Połączenia Wi-Fi i USB** w menu w obszarze powiadomień (na Macu **Połączenia Wi-Fi**; USB nie jest tam obsługiwane). Przy pierwszym uruchomieniu laptop zapyta **Pozwolić telefonom znajdować ten laptop?**: wybierz **Zezwól**.",
  "docs.install.wifiStep2":
    "Na Windows zatwierdź monit zapory lub raz wybierz **Zezwól przez Zaporę Windows…** w menu. Edgepad nasłuchuje na porcie 47321.",
  "docs.install.wifiStep3":
    "W przypadku Wi-Fi połącz oba urządzenia z tą samą siecią. W przypadku USB podłącz kabel i włącz **Tethering USB** na telefonie. Następnie otwórz Edgepad na telefonie, wybierz laptop na ekranie Urządzenia i zezwól na **Urządzenia w pobliżu**, jeśli pojawi się pytanie. Jeśli laptopa nie ma na liście, użyj **Dodaj według adresu** i wpisz jego adres (`192.168.1.20` lub z portem, jeśli jest inny niż 47321).",
  "docs.install.wifiStep4":
    "Telefon pokaże sześciocyfrowy kod parowania. Wpisz go w oknie parowania na laptopie („Wpisz kod parowania pokazany na telefonie:”), zanim wygaśnie. Na Windows okno ma osobne pole na każdą cyfrę, a wklejenie wypełnia wszystkie naraz. Następnie stuknij **Tak, sparowano** na telefonie, jeśli laptop potwierdził zgodność kodu. Od tej pory laptop jest zapamiętany.",
  "docs.install.wifiStep5":
    "Możesz też pominąć kod: wybierz **Sparuj telefon** na laptopie, aby przez dwie minuty wyświetlić kod QR, i zeskanuj go w aplikacji na telefonie przez **Urządzenia › Skanuj QR**. Każdy kod QR paruje urządzenie raz.",
} satisfies Record<keyof typeof en, string>;

export default install;
