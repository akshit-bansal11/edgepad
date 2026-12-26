import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Zacznij tutaj",
  "docs.troubleshooting.title": "Rozwiązywanie problemów",
  "docs.troubleshooting.lede":
    "Telefon informuje, dlaczego połączenie się nie powiodło. Znajdź poniżej wyświetlony komunikat; w tym samym wierszu znajdziesz przyczynę i rozwiązanie.",
  "docs.troubleshooting.colSays": "Komunikat na telefonie",
  "docs.troubleshooting.colFix": "Co to oznacza i co zrobić",
  "docs.troubleshooting.hungUpSays":
    "Laptop rozłączył się przed uzgodnieniem połączenia.",
  "docs.troubleshooting.hungUpFix":
    "Spójrz na laptop: odpowiedz „Zaufaj”, jeśli pyta o „Ten telefon”, i zaktualizuj Edgepad na laptopie, jeśli jest starszy niż aplikacja na telefonie. Jeśli inny telefon właśnie przejął laptop, spróbuj ponownie za 30 sekund.",
  "docs.troubleshooting.refusedSays": "Laptop nie przyjął połączenia.",
  "docs.troubleshooting.refusedFix":
    "Sprawdź, czy Edgepad działa na laptopie i czy włączony jest Bluetooth albo Połączenia Wi-Fi i USB. Jeśli laptop Bluetooth nadal odrzuca połączenie, usuń parowanie zarówno na telefonie, jak i na laptopie, a następnie sparuj je ponownie.",
  "docs.troubleshooting.noAnswerSays":
    "Laptop przyjął połączenie, ale nigdy nie odpowiedział.",
  "docs.troubleshooting.noAnswerFix":
    "Sprawdź, czy Edgepad działa na tym laptopie, i spróbuj ponownie.",
  "docs.troubleshooting.unrecognisedSays": "Laptop nie rozpoznał tego telefonu.",
  "docs.troubleshooting.unrecognisedFix":
    "Wybierz Sparuj ponownie na telefonie, aby sparować urządzenia przy użyciu nowego kodu.",
  "docs.troubleshooting.unprovenSays":
    "Urządzenie odpowiedziało jako ten laptop, ale nie mogło tego potwierdzić.",
  "docs.troubleshooting.unprovenFix":
    "Sprawdź, czy telefon jest połączony z właściwą siecią.",
  "docs.troubleshooting.pairingFailedSays": "Parowanie nie zostało zakończone.",
  "docs.troubleshooting.pairingFailedFix":
    "Kod nie został wpisany na laptopie na czas albo był błędny. Stuknij laptop, aby spróbować ponownie z nowym kodem.",
  "docs.troubleshooting.pairingPausedSays":
    "Laptop paruje inny telefon lub wstrzymał parowanie.",
  "docs.troubleshooting.pairingPausedFix":
    "Parowanie wstrzymuje się po błędnych kodach. Spróbuj ponownie za kilka minut.",
  "docs.troubleshooting.tooManyPinsSays": "Zbyt wiele błędnych kodów PIN.",
  "docs.troubleshooting.tooManyPinsFix":
    "Poczekaj przez wskazany czas; blokada zaczyna się od 30 sekund i rośnie. Zapomniany PIN resetuje się na laptopie w oknie Zabezpieczenia….",
  "docs.troubleshooting.unpairedSays":
    "Ten laptop nie jest już sparowany z tym telefonem.",
  "docs.troubleshooting.unpairedFix":
    "Sparuj go ponownie w ustawieniach Bluetooth telefonu.",
  "docs.troubleshooting.noLaptopsSays": "Nie znaleziono laptopów.",
  "docs.troubleshooting.noLaptopsFix":
    "Otwórz Edgepad na laptopie w tej samej sieci Wi-Fi albo podłącz go przez USB i włącz Tethering USB. Możesz też włączyć Bluetooth i sparować urządzenia.",
  "docs.troubleshooting.mismatchHeading": "Obie części z jednego wydania",
  "docs.troubleshooting.mismatchP":
    "Jeśli laptop jest starszy, telefon wyświetla „Edgepad na LAPTOP jest starszy niż ta aplikacja. Zaktualizuj Edgepad na laptopie.” Jeśli telefon jest starszy, wyświetla „Ta aplikacja jest starsza niż Edgepad na LAPTOP. Zaktualizuj tę aplikację w Ustawienia > O aplikacji i aktualizacje.” Menu laptopa w ten sam sposób wskazuje starszą część. Obie części muszą pochodzić z tego samego wydania.",
  "docs.troubleshooting.gamepadHeading": "Gamepad wyświetla tryb klawiatury",
  "docs.troubleshooting.gamepadP":
    "Laptop nie ma wirtualnego kontrolera, więc gamepad wysyła zamiast tego klawisze klawiatury. Na Windows zainstaluj ViGEmBus (patrz sekcja Windows wyżej); ekran gamepada wskazuje jedną z trzech przyczyn. Aplikacje na Maca i Linuksa nie mają wirtualnego kontrolera.",
  "docs.troubleshooting.macInputHeading": "Sterowanie nie działa na Macu",
  "docs.troubleshooting.macInputP":
    "Wybierz **Zezwól Edgepadowi na sterowanie tym Makiem…** w menu paska menu i włącz Edgepad w panelu, który się otworzy. Po każdej aktualizacji macOS traktuje Edgepad jako nową aplikację, więc nadaj uprawnienie ponownie, a potem zakończ Edgepad i otwórz go jeszcze raz.",
  "docs.troubleshooting.removeHeading": "Usuwanie Edgepada",
  "docs.troubleshooting.removeWindows":
    "**Windows:** wyłącz **Uruchamiaj z systemem Windows**, wybierz **Zakończ Edgepad**, a potem usuń plik .exe. Ustawienia pozostają w `%LOCALAPPDATA%\\Edgepad`, dopóki nie usuniesz tego folderu.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, wersja zainstalowana:** odinstaluj Edgepad w **Ustawienia > Aplikacje > Zainstalowane aplikacje**. Ustawienia zostają.",
  "docs.troubleshooting.removeMac":
    "**Mac:** wyłącz **Uruchamiaj przy logowaniu**, zakończ Edgepad z paska menu i usuń `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. Ustawienia pozostają w `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Telefon:** odinstaluj Edgepad jak każdą inną aplikację.",
  "docs.troubleshooting.forgetHeading": "Zapomnienie jednego laptopa lub telefonów",
  "docs.troubleshooting.forgetP":
    "Na telefonie przycisk **Zapomnij** przy laptopie usuwa go z listy i kasuje jego kod parowania; systemowe parowanie Bluetooth w Androidzie pozostaje, więc usuń je także w ustawieniach Bluetooth. Na laptopie okno **Zabezpieczenia…** wymienia zaufane telefony, każdy z przyciskiem **Zapomnij**, oraz oferuje opcję **Zapomnij wszystkie…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
