import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Zacznij tutaj",
  "docs.settings.title": "Ustawienia",
  "docs.settings.lede":
    "Wszystko jest zapisane w jednym pliku SharedPreferences. Pozycje suwaków i mapa gestów są przechowywane pod nazwą wartości wyliczeniowej (enum), więc zmiana numeracji akcji nigdy nie spowoduje po cichu przemapowania rogu.",
  "docs.settings.intro":
    "Telefon ma jeden ekran Ustawień z wyszukiwarką i mieści wszystkie ustawienia. Koło zębate na touchpadzie i w Sterowaniu otwiera ten ekran; na innym ekranie otwiera jego własną stronę, jeśli taka jest. Jego grupy to Połączenie, Touchpad i suwaki, Ekrany i narzędzia, Wygląd i działanie oraz Pomoc. Nakładki mają własny wiersz, pierwszy w Wygląd i działanie.",
  "docs.settings.cardSurfaceTitle": "Touchpad i suwaki",
  "docs.settings.cardSurfaceBody":
    "Gesty (co robi nieruchomy palec, mapa trzech i czterech palców, Kształty, szybkość wskaźnika i przewijania, naturalne przewijanie), Suwaki (Rogi i Dzielone rogi, Czucie suwaków, Ukryj suwaki, Pływające suwaki) i Profile aplikacji.",
  "docs.settings.cardControlsTitle": "Ekrany i narzędzia",
  "docs.settings.cardControlsBody":
    "Sterowanie (rozmiar ikon, etykiety, kafelki na stronę), Klawiatura, edytor układów gamepada, Makra (ile na stronie, ikony i etykiety, dodawanie z aplikacji laptopa), Przechwytywanie i adnotacje oraz Prezenter.",
  "docs.settings.cardSystemTitle": "Połączenie, Wygląd i działanie, Pomoc",
  "docs.settings.cardSystemBody":
    "Połączenie zawiera twoje laptopy i Udostępnianie (schowek, powiadomienia, aparat, sterowanie z laptopa, liczba klatek). Wygląd i działanie zawiera Nakładki, wygląd (motyw, orientacja, język, tło) i ułatwienia dostępu. Pomoc zawiera przewodnik, Tryb programisty i Informacje o Edgepad z aktualizacjami.",
  "docs.settings.themeP":
    "Od Androida 12 motyw jest stosowany przez systemowy tryb nocny dla aplikacji, ustawiany przez `UiModeManager.setApplicationNightMode`; Edgepad pamięta też, czy wybrano Systemowy, Ciemny czy Jasny. Pozycje elementów multimediów zapisywane są jako ułamki szerokości i wysokości powierzchni, więc układ z pionu zachowuje kształt w poziomie.",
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
