import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Referenz",
  "docs.decisions.title": "Entwurfsentscheidungen",
  "docs.decisions.lede":
    "Jede davon hatte eine echte Alternative, die geprüft und verworfen wurde. Der Grund bleibt bei der Regel, denn eine Regel ohne ihre Begründung wird von der nächsten Person, die sie liest, erneut verhandelt.",
  "docs.decisions.rejected": "Verworfen",
  "docs.decisions.transportQ": "Warum Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Er liefert auf beiden Seiten einen geordneten, verschlüsselten Bytestrom zwischen zwei bereits gekoppelten Geräten, ohne Server und ohne Suche. Bluetooth war außerdem die Anforderung. WLAN- und USB-Verbindungen sind seit 4.0.0 eine optionale Zusatzfunktion.",
  "docs.decisions.transportR":
    "BLE GATT: Windows als GATT-Server ist über Adapter hinweg unzuverlässig, und GATT ist auf Datagramme ausgelegt, wo ein geordneter Strom gewünscht ist. WLAN oder LAN: braucht ein gemeinsames Netz und einen Suchschritt, ist also eine optionale Zusatzfunktion statt der Standard.",
  "docs.decisions.csharpQ": "Warum C# auf .NET für die Laptop-Hälfte?",
  "docs.decisions.csharpA":
    "Die Windows-APIs für Bluetooth (WinRT), SendInput, Core Audio und WMI sind von .NET aus alle erstklassig, und eine eigenständige .exe aus einer einzigen Datei braucht nichts Installiertes auf dem Laptop. Die Linux-App ist ebenfalls in C#, teilt also den Code für Protokoll, Vertrauen und Weitergabe mit der Windows-App.",
  "docs.decisions.csharpR": "Python, das als Option offenblieb.",
  "docs.decisions.trayQ": "Warum eine App im Infobereich statt eines Windows-Dienstes?",
  "docs.decisions.trayA":
    "Dienste laufen in Sitzung 0 und können weder Eingabe in den Desktop einspeisen noch die Audiositzung des Benutzers erreichen. Edgepad ist eine App pro Benutzer im Infobereich, die bei der Anmeldung über den Run-Schlüssel unter HKCU startet.",
  "docs.decisions.binaryQ": "Warum binäre Frames fester Größe statt JSON-Zeilen?",
  "docs.decisions.binaryA":
    "Die Latenz wurde zur Priorität, also besteht jeder Frame aus einem Typ von 1 Byte plus einer Nutzlast, deren Länge dieser Typ festlegt. Ein unbekannter Typ schließt die Verbindung.",
  "docs.decisions.semanticQ":
    "Warum sendet das Handy semantische Frames statt Tastendrücke?",
  "docs.decisions.semanticA":
    "Das Handy erkennt Gesten; der Laptop führt die Tabelle, was jede Aktions-ID tut. So bleiben die beiden Hälften unabhängig versionierbar, und eine unbekannte ID lässt sich verwerfen statt falsch ausführen.",
  "docs.decisions.fixturesQ": "Warum sind die Protokolltabellen reine Textdateien?",
  "docs.decisions.fixturesA":
    "Beide Testreihen lesen protocol/frames.txt und protocol/actions.txt zur Laufzeit, also steuert eine einzige Datei die Prüfungen in zwei Codebasen, und eine einseitige Änderung am Codec lässt einen Test fehlschlagen. Reiner Text statt JSON, weil org.json ein Stub ist, der in JVM-Unit-Tests eine Ausnahme wirft.",
  "docs.decisions.viewsQ": "Warum Plattform-Views unter Android statt Compose?",
  "docs.decisions.viewsA":
    "AGP 9 kompiliert Kotlin selbst, und seine Migrationsanleitung sagt nichts über das Compose-Compiler-Plugin darunter. Die Steuerfläche muss ohnehin eine eigene View sein, für rohe MotionEvents und ungepufferte Weitergabe. Das Ergebnis ist, dass JUnit die einzige Abhängigkeit der App ist.",
  "docs.decisions.trustQ":
    "Warum Vertrauen beim ersten Mal statt eines Kopplungscodes?",
  "docs.decisions.trustA":
    "Die Bluetooth-Kopplung ist bereits in den Bluetooth-Einstellungen des Laptops selbst geschehen, und bei jeder Verbindung erneut nach einem Code zu fragen wäre eine zweite, schwächere Version eines Schritts, den das Betriebssystem richtig gemacht hat. Jedes Handy wird einmal gefragt und nach Adresse gemerkt, wenn der Besitzer Ja sagt; das Fenster Sicherheit… listet sie auf, jedes mit Vergessen, und hat Alle vergessen…. Seit 4.0.0 kann der Besitzer Stufe 2 oder 3 wählen, um zusätzlich eine sechsstellige PIN zu verlangen. Es sind nur eine Million Werte, deshalb stoppt die Sperre das Raten, und die Kopplung bleibt die Hürde.",
  "docs.decisions.dropQ": "Warum werden unbekannte IDs verworfen statt abgelehnt?",
  "docs.decisions.dropA":
    "Ein fehlerhafter Frame (falscher Typ, Länge, Magic- oder Flag-Byte) schließt die Verbindung. Ein wohlgeformter Frame, der etwas benennt, das diese Seite nicht kennt, wird verworfen und gezählt. So kann ein neueres Handy mit einem älteren Laptop reden, und deshalb erzwingen neue IDs keine Erhöhung der Protokollversion.",
  "docs.decisions.brightnessQ": "Warum läuft die Helligkeit in einem eigenen Thread?",
  "docs.decisions.brightnessA":
    "Ein WMI-Aufruf ist weit langsamer als ein Frame. Würden Helligkeitsschreibvorgänge in eine Warteschlange gestellt, hinkte ein gezogener Regler dem Finger umso weiter hinterher, je länger er bewegt wird, deshalb behält der Arbeitsthread nur den neuesten Wert.",
  "docs.decisions.releaseQ":
    "Warum gibt der Eingabe-Injector beim Ende einer Sitzung alles frei?",
  "docs.decisions.releaseA":
    "Alt wird während eines App-Wechsels tatsächlich über Frames hinweg gehalten. Eine mitten in einer Geste abgebrochene Verbindung ließe sonst Alt (oder eine Maustaste) auf dem Laptop gedrückt zurück.",
  "docs.decisions.lockQ":
    "Warum ruft Sperren LockWorkStation auf, statt Win+L zu senden?",
  "docs.decisions.lockA": "Windows ignoriert ein injiziertes Win+L.",
  "docs.decisions.placementQ": "Warum sitzen die Regler fest in den Ecken?",
  "docs.decisions.placementA":
    "Mehrere Releases lang ließen sich Regler frei an der Kante platzieren. Sie sind zurück in den vier Ecken, weil elf Arten, die um vier benannte Plätze streiten, eine Wahl sind, die ein Einstellungsbildschirm anbieten kann, während eine beliebige Position an einer Kante ein Gefummel ist. Der Bogen der Ecke folgt der Rundung des Bildschirms.",
  "docs.decisions.twofingerQ":
    "Warum lassen sich Gesten mit zwei Fingern nicht mehr belegen?",
  "docs.decisions.twofingerA":
    "Ziehen zum Scrollen, Zusammenziehen zum Zoomen und Tippen für einen Rechtsklick: Das erwartet eine Hand von einem Touchpad ohnehin. Ein Handy, das anders reagiert, wirkt kaputt und nicht konfiguriert. Drei und vier Finger bleiben belegbar.",
  "docs.decisions.vigemQ":
    "Warum braucht das Gamepad einen Treiber, den du selbst installierst?",
  "docs.decisions.vigemA":
    "Windows bietet einem Programm im Benutzermodus keine Möglichkeit, einen Controller darzustellen. Ein Spiel, das XInput liest, liest ein Gerät am Bus, also bedeutet einen zu erzeugen einen Kernel-Treiber, und ViGEmBus ist der signierte, den es bereits gibt. Edgepad verweist auf seine Client-Bibliothek, redet mit dem Treiber, wenn er da ist, und fällt auf das Senden von Tastaturtasten zurück, wenn nicht, was der Zustand ist, in dem die meisten Laptops sind, und der Laptop sagt, in welchem Zustand er ist, statt das Pad still scheitern zu lassen.",
  "docs.decisions.vigemR":
    "Den Treiber mit Edgepad auszuliefern oder aus Edgepad heraus zu installieren: Eine eigenständige .exe, die still einen Kernel-Treiber installiert, ist nichts, was man jemandes Laptop antut, und die .exe ist nicht codesigniert. Einen eigenen schreiben: Ein nicht signierter Treiber braucht den Testsignierungsmodus, aus demselben Grund wurde auch ein virtuelles Precision Touchpad abgelehnt. Bei Tasten bleiben: Ein Stick, der auf acht Himmelsrichtungen quantisiert ist, kann nicht analog sein, und ein Spiel, das nur Controller liest, sieht gar nichts.",
  "docs.decisions.unistrokeQ": "Warum tut eine Form, die zu nichts passt, nichts?",
  "docs.decisions.unistrokeA":
    "Der Matcher bewertet einen Strich gegen jede Form, die du gezeichnet hast, und braucht sowohl einen ausreichend guten Wert als auch einen ausreichend großen Abstand zum Zweitplatzierten, bevor er auslöst. Unter einem der beiden läuft nichts. Die Alternative ist, dass die nächste Belegung bei einem Gekritzel auslöst, was schlimmer ist als keine Antwort: Ein falsches Makro hat schon etwas geöffnet.",
  "docs.decisions.unistrokeR":
    "Immer den nächsten Treffer auszuführen. Außerdem die achsenweise Box-Anpassung von $1, die ein hohes I und ein rundes O zum selben Klecks macht, und die Rotationsnormalisierung von $1, weil ein gedrehtes C kein C ist.",
  "docs.decisions.layoutnamesQ":
    "Warum kostet ein kollidierender Gamepad-Layoutname eine Zahl?",
  "docs.decisions.layoutnamesA":
    "Ein zweites Layout als Elden Ring zu speichern ergibt Elden Ring 2. Überschreiben würde eine Anordnung wegwerfen, die sich nicht zurückholen lässt, und Ablehnen bräuchte einen Ort für eine Fehlermeldung, den ein Popup über einer Vollbild-Zeichenfläche nicht hat. Unter einem eingebauten Namen zu speichern verdeckt dieses Layout, statt eine zweite Zeile mit demselben Namen anzufügen, deshalb lässt sich das eingebaute Xbox von Edgepad jederzeit zurückholen und kann nie durch Umbenennen verschwinden.",
  "docs.decisions.monogramQ":
    "Warum ist die gerade abspielende App ein Monogramm und nicht ihr Symbol?",
  "docs.decisions.monogramA":
    "Der Laptop sendet den Namen der App als TEXT-Art 1, und das Handy zeichnet ihren ersten Buchstaben in einen Ring. Die Bitmap des Symbols zu senden ergäbe viel größere Frames über RFCOMM, und Win32- und paketierte Apps legen ihre Symbole an verschiedenen Orten ab. Logos der Player, die als SVG geliefert werden, werden genau so gezeichnet, wie sie geliefert werden.",
  "docs.decisions.themeQ": "Warum nutzt das Design den Nachtmodus des Systems pro App?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode merkt sich das System, deshalb speichert Edgepad dafür keine eigene Einstellung. Die Steuerfläche ist schwarz auf weiß oder weiß auf schwarz; eine Akzentfarbe gibt es im Produkt nicht.",
  "docs.decisions.singleinstanceQ":
    "Warum bittet eine neue Laptop-Kopie die alte, sich zu beenden?",
  "docs.decisions.singleinstanceA":
    "Ein benannter Mutex plus ein Beenden-Ereignis: Die neue Kopie setzt das Ereignis und wartet bis zu zehn Sekunden auf die Sperre und erklärt sich, wenn sie sie nicht bekommt. Den anderen Prozess zu beenden wurde als zu grob abgelehnt und würde außerdem eine Kopie beenden, die du behalten wolltest.",
  "docs.decisions.versionednamesQ":
    "Warum heißen die Release-Dateien nach ihrer Version?",
  "docs.decisions.versionednamesA":
    "Damit sich mehrere Downloads auf einem Handy oder Laptop auseinanderhalten lassen: Edgepad-4.0.0.apk statt eines vierten Edgepad (3).apk. Bis September 2026 hatten sie gleichbleibende Namen, sodass releases/latest/download/Edgepad.apk immer auf den neuesten Build auflöste, aber niemand nutzte diesen Link. CI-Artefakte wurden als Vertriebsweg abgelehnt, weil sie ablaufen und eine GitHub-Anmeldung brauchen.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
