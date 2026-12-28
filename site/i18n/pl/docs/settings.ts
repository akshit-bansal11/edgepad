import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Zacznij tutaj",
  "docs.settings.title": "Ustawienia",
  "docs.settings.lede":
    "Wszystko jest zapisane w jednym pliku SharedPreferences. Pozycje suwaków i mapa gestów są przechowywane pod nazwą wartości wyliczeniowej (enum), więc zmiana numeracji akcji nigdy nie spowoduje po cichu przemapowania rogu.",
  "docs.settings.intro":
    "Każdy ekran ma własne ustawienia pod swoją ikoną koła zębatego, a opcje danej funkcji znajdują się tylko tam. Od wersji 4.0.0 dawny pojedynczy ekran ustawień jest w ten sposób podzielony. Ekran Ustawienia na telefonie ma sekcje w tej kolejności: Powierzchnia, Klawiatura, Gamepad, Makra, Prezenter, Przechwytywanie i adnotacje, Schowek i pliki, Programista, Urządzenia i połączenie, Wygląd aplikacji, Język, Pomoc oraz O aplikacji i aktualizacje. Sekcja Przechwytywanie i adnotacje zawiera też kolor, grubość i krycie pisaka.",
  "docs.settings.cardSurfaceTitle": "Ustawienia powierzchni",
  "docs.settings.cardSurfaceBody":
    "Z ikony koła zębatego na powierzchni sterowania: Touchpad (prędkość wskaźnika i przewijania, przewijanie naturalne, przypisanie gestów trzema i czterema palcami oraz podpowiedzi na ekranie — domyślnie wyłączone), Kształty (rysowanie, przypisywanie, usuwanie), Przytrzymanie jednym palcem, Suwaki (Rogi i Podziel rogi, Profile aplikacji, Działanie suwaków — czułość przesuwania, wspólna lub osobna dla rodzaju, długość i wysokość suwaka, drgnięcia haptyczne, przyciąganie do okrągłych wartości z podglądem na żywo — Ukryj suwaki oraz Pływające pokrętła) i Wyświetlanie (Nakładki oraz Tło: kolor elementów sterujących, kolor, gradient lub obraz za powierzchnią oraz siatka, kropki lub szachownica na niej).",
  "docs.settings.cardControlsTitle": "Klawiatura, gamepad i makra",
  "docs.settings.cardControlsBody":
    "Każdy ekran ma własną ikonę koła zębatego i przechowuje wyłącznie ustawienia swojego elementu: rozmiar tekstu na klawiaturze, układ i bibliotekę układów gamepada, liczbę makr wyświetlanych na stronie, to, czy przycisk makra pokazuje samą ikonę czy ikonę z etykietą, oraz dodawanie makr z listy aplikacji laptopa.",
  "docs.settings.cardSystemTitle": "Ustawienia systemowe",
  "docs.settings.cardSystemBody":
    "Z ikony koła zębatego na ekranie Urządzenia lub z ostatniego wiersza Ustawień powierzchni — wyłącznie to, co dotyczy całej aplikacji: laptop, motyw, orientacja pionowa lub pozioma, Utrzymuj połączenie w tle, Język (15 języków na Androidzie 13 i nowszym), przewodnik oraz aktualizacje. Przewodnik otwiera się przy pierwszym uruchomieniu i można go ponownie otworzyć tutaj.",
  "docs.settings.themeP":
    "Motyw wykorzystuje systemowy tryb nocny dla pojedynczej aplikacji ustawiany przez `UiModeManager.setApplicationNightMode`, więc Edgepad nie zapisuje własnego ustawienia motywu. Pozycje elementów multimediów są przechowywane jako ułamki szerokości i wysokości powierzchni sterowania, więc układ stworzony w pionie zachowuje swój kształt w poziomie.",
  "docs.settings.orientationP":
    "Orientacja jest przełącznikiem (pionowa lub pozioma), a nie swobodnym obrotem. Od wersji 4.0.0 dotyczy każdego ekranu z wyjątkiem klawiatury, gamepada i edytora gamepada, które zawsze pozostają poziome. Od wersji 3.0.0 do 4.0.0 dotyczyła tylko powierzchni sterowania oraz dwóch obszarów ją zastępujących: edytora układu multimediów i płótna kształtów; każdy inny ekran podążał za telefonem.",
  "docs.settings.devicesHeading": "Urządzenia i połączenie",
  "docs.settings.devicesP1":
    "Zapamiętane laptopy łączą się po otwarciu Edgepada. Rozłączenie wstrzymuje to do czasu ponownego stuknięcia laptopa; gdy nic nie jest zapamiętane, stuknij laptop, aby się połączyć. Możesz połączyć się z kilkoma laptopami naraz. Aktywny laptop to ten, którym aktualnie sterujesz; stuknij **Ustaw jako aktywny**, aby przełączyć. Aby otworzyć powierzchnię sterowania, najpierw połącz się z laptopem.",
  "docs.settings.devicesP2":
    "**Łącz automatycznie** łączy zapamiętane laptopy przy otwarciu Edgepada i ponawia próbę po zerwaniu połączenia. **Utrzymuj połączenie w tle** utrzymuje połączenie z laptopami, gdy Edgepad jest zminimalizowany, wyświetlając powiadomienie z przyciskiem rozłączenia; laptopy pozostają połączone po opuszczeniu aplikacji, a rozłączyć możesz się z tego powiadomienia. Opcja jest domyślnie włączona. Gdy jest wyłączona, laptopy rozłączają się wkrótce po wyjściu z aplikacji, a przesyłanie plików może się nie powieść.",
  "docs.settings.devicesP3":
    "Gdy laptop przestanie odpowiadać, telefon informuje, że jest poza zasięgiem, wszystkie elementy sterowania są wstrzymane, a naciśnięcia nie są kolejkowane. Wyświetlany jest numer próby ponownego połączenia. Gdy aplikacja się podda, sprawdź, czy laptop nie jest uśpiony i czy Edgepad działa, albo przejdź do ekranu Urządzenia.",
  "docs.settings.devicesP4":
    "Gdy na telefonie pojawi się kod parowania Wi-Fi lub USB, wpisz go w Edgepadzie na tym laptopie; otworzy się tam okno, a jeśli nie, otwórz menu Edgepada na laptopie. Jeśli laptop poinformował, że kod jest błędny, stuknij **Nie pasują**: w jego miejsce może odpowiadać inne urządzenie.",
  "docs.settings.devicesP5":
    "Aktualizacja aplikacji na telefonie z poziomu Ustawień pobiera aktualizację i uruchamia Edgepad ponownie, co rozłącza Twoje laptopy; Android może poprosić o potwierdzenie. Przy dużym wydaniu zaktualizuj także Edgepad na laptopie do tej samej wersji. Jeśli Android blokuje aktualizację, zezwól Edgepadowi na instalowanie aktualizacji w ustawieniach Androida i spróbuj ponownie.",
  "docs.settings.filesHeading": "Gdzie laptop przechowuje dane",
  "docs.settings.filesTitle": "Pliki na laptopie",
  "docs.settings.filesCaption":
    "Dziennik jest też dostępny w menu w obszarze powiadomień pod pozycją „Otwórz dziennik”.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   adresy Bluetooth zaufanych telefonów, po jednym w wierszu
%LOCALAPPDATA%\\Edgepad\\edgepad.log         połączenia, odmowy, odrzucone ramki
                                           oraz pakiety zdarzeń wejścia odrzucone przez Windows
~/Library/Application Support/Edgepad/trusted-phone.txt   to samo na Macu
~/Library/Logs/Edgepad/edgepad.log                        dziennik na Macu
~/.config/edgepad/trusted-phone.txt                       to samo na Linuksie
~/.local/share/edgepad/edgepad.log                        dziennik na Linuksie`,
} satisfies Record<keyof typeof en, string>;

export default settings;
