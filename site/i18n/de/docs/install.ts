import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Hier starten",
  "docs.install.title": "Herunterladen und installieren",
  "docs.install.lede":
    "Beide Hälften stammen aus derselben Version, {version}. Die Links unten führen direkt zu den einzelnen Dateien; [alle Downloads](allDownloads) stehen auf der Release-Seite auf GitHub. Installiere immer beide aus derselben Version: Bei unterschiedlichen Versionen lehnen sie sich beim Handshake gegenseitig ab, und jede sagt, welche die ältere ist.",
  "docs.install.testingNoteLabel": "In der Testphase",
  "docs.install.testingNoteP1":
    "**Mac und Linux werden noch getestet. Bitte nutze sie auf eigenes Risiko.**",
  "docs.install.testingNoteP2":
    "Die Windows-App ist diejenige, die auf einem echten Laptop gelaufen ist. Die Mac-App wurde kompiliert und in der CI mit Unit-Tests geprüft, und die Linux-App wurde noch nicht auf einem Linux-Laptop funktionierend gesehen. Rechne mit Ecken und Kanten und melde, was du findest.",
  "docs.install.tabPhone": "Handy",
  "docs.install.windowsVersionBadge": "Windows 10 Version 2004 oder neuer",
  "docs.install.windowsArchBadge": "64-Bit",
  "docs.install.windowsStep1":
    "Lade {file} herunter. Sie ist eine einzelne eigenständige Datei; sonst muss nichts installiert werden, und der Laptop braucht kein .NET.",
  "docs.install.windowsStep1Setup":
    "Lade {file} herunter und führe sie aus: Sie installiert Edgepad für dein Konto, ohne Administratorrechte und ohne .NET. Ohne Installation: Lade stattdessen {portable} herunter, dieselbe App als eine portable Datei.",
  "docs.install.windowsStep2":
    "Führe sie aus. Sie ist nicht codesigniert, deshalb fragt SmartScreen zuerst: Wähle **Weitere Informationen** und dann **Trotzdem ausführen**.",
  "docs.install.windowsStep3":
    "Sie sitzt im Infobereich der Taskleiste. Das Menü von oben nach unten: ob ein Handy verbunden ist, **Update verfügbar**, wenn es eines gibt, eine Zeile für alles, was deine Aufmerksamkeit braucht (etwa **In der Windows-Firewall zulassen…**), dann **WLAN- und USB-Verbindungen**, **Zwischenablage teilen**, **Mit Windows starten**, **Makros…**, **Sicherheit…**, **Dokumentation**, **Logdatei öffnen** und **Edgepad beenden**. Es hat außerdem **Datei senden**, **Zwischenablageverlauf**, **Integrationen…** und **Als Administrator neu starten**, womit die Eingabe auch erhöhte Fenster erreicht.",
  "docs.install.windowsUpdateP":
    "Die App aktualisiert sich selbst an Ort und Stelle: Sie prüft die signierte Liste der Datei-Hashes der Version und ersetzt sich dann selbst. Eine neuere {file} von Hand auszuführen bittet die laufende Kopie zu beenden und nimmt ihren Platz ein. Wird dieselbe Version zweimal gestartet, erscheint „Edgepad läuft bereits“, und die zweite Kopie beendet sich.",
  "docs.install.vigemNoteLabel": "Optional: ViGEmBus für das Gamepad",
  "docs.install.vigemNoteP1":
    "Das Gamepad funktioniert auch ohne. Jede Steuerung lässt sich mit einer Taste der Tastatur belegen, und das sendet das Gamepad, wenn der Laptop keinen Controllertreiber hat, was bei den meisten Laptops der Fall ist.",
  "docs.install.vigemNoteP2":
    "Installiere {vigemBus}, und Edgepad steckt stattdessen einen echten virtuellen Xbox-Controller in Windows. Spiele, die immer nur einen Controller akzeptiert haben, lassen sich dann vom Handy aus spielen, und ein Stick ist ein Stick und nicht vier Tasten: Die Sticks und Trigger haben ihren vollen analogen Bereich. Es ist ein signierter Kernel-Treiber von einem Drittanbieter, den du installierst und nicht Edgepad.",
  "docs.install.vigemNoteP3":
    "Du musst nie raten, in welchem der beiden du dich befindest. Der Laptop beantwortet jede Anfrage nach dem Controller mit einem `PAD_STATUS`-Token, und der Gamepad-Bildschirm zeigt *Tastaturmodus* und welcher der drei Gründe es war, statt still tot zu sein. Ein ViGEmBus, das installiert wird, während Edgepad läuft, wird beim nächsten erneuten Verbinden bemerkt.",
  "docs.install.macVersionBadge": "macOS 13 oder neuer",
  "docs.install.macArchBadge": "Apple Silicon und Intel",
  "docs.install.macStep1":
    "Lade {file} herunter, die `Edgepad.app` enthält. Verschiebe sie in den Ordner Programme und öffne sie.",
  "docs.install.macStep2":
    "Sie ist nicht notarisiert, deshalb lehnt macOS sie zunächst ab: Wähle **Trotzdem öffnen** unter Systemeinstellungen > Datenschutz & Sicherheit.",
  "docs.install.macStep3":
    "Sie sitzt in der Menüleiste. Erlaube Bluetooth, wenn du gefragt wirst, und wähle dann in ihrem Menü **Edgepad erlauben, diesen Mac zu steuern …**, um den Bereich für die Eingabesteuerung zu öffnen (Bedienungshilfen, ab macOS 27 Device Control und Data Access). Ohne ihn verwirft macOS stillschweigend jede Mauszeigerbewegung und jeden Tastendruck, den die App sendet.",
  "docs.install.macStep4":
    "**Bei der Anmeldung starten** im selben Menü hält sie am Laufen. Wenn die Eingabe nach dem Erteilen trotzdem nichts bewirkt, beende Edgepad über die Menüleiste und öffne es erneut.",
  "docs.install.macAfterUpdateLabel": "Nach einem Update",
  "docs.install.macAfterUpdateNote":
    "Die Signatur ist ad hoc, deshalb behandelt macOS jede neue Version als eine andere App, und die Eingabeberechtigung muss nach einem Update erneut erteilt werden.",
  "docs.install.macTestingNote":
    "Die Mac-App wurde kompiliert und in der CI mit Unit-Tests geprüft, lief aber noch nicht auf einem echten Mac, und sie hat keinen virtuellen Controller. Sie zeigt die aktuelle Wiedergabe und die Position für Music und Spotify. Sie bietet WLAN-Verbindungen an; USB wird dort nicht unterstützt. Die README listet die Unterschiede auf.",
  "docs.install.linuxBadge": "64-Bit-Linux mit BlueZ",
  "docs.install.linuxStep1": "Lade {file} herunter und gleiche sie mit {sums} ab.",
  "docs.install.linuxStep1WithArm":
    "Lade {file} herunter (oder auf einem ARM-Rechner {armFile}) und gleiche sie mit {sums} ab.",
  "docs.install.linuxStep2":
    "Entpacke sie und führe das Installationsskript als root aus (Befehle unten).",
  "docs.install.linuxStep3":
    "Melde dich einmal ab und wieder an, damit deine Sitzung Zugriff auf `/dev/uinput` bekommt, und starte Edgepad dann aus dem Anwendungsmenü oder führe `edgepad` aus.",
  "docs.install.linuxCodeTitle": "Installation unter Linux",
  "docs.install.linuxCodeCaption":
    "Danach meldest du dich einmal ab und wieder an. sudo ./install.sh /opt/edgepad installiert unter einem anderen Präfix, und sudo ./install.sh --uninstall entfernt es wieder.",
  "docs.install.linuxInstallerLabel": "Was das Installationsskript macht",
  "docs.install.linuxInstallerP1":
    "`install.sh` kopiert nur Dateien und lädt ein Modul; es lädt nichts herunter. Es legt `edgepad` in `/usr/local/bin` ab, den Eintrag im Anwendungsmenü und das Symbol unter `/usr/local/share`, eine udev-Regel in `/etc/udev/rules.d` und `uinput` in `/etc/modules-load.d`, und führt dann `modprobe uinput` aus. `--uninstall` entfernt alles wieder und lässt deine Einstellungen in `~/.config/edgepad` stehen.",
  "docs.install.linuxInstallerP2":
    "Die App ist eine eigenständige einzelne Datei, .NET muss also nicht installiert sein. Sie braucht BlueZ für Bluetooth, `wpctl` (PipeWire) oder `pactl` für den Lautstärkeregler, systemd-logind für Sperren und Helligkeit sowie `xdg-open` für Makros, die eine Datei, einen Ordner oder eine Webadresse öffnen, und für Logdatei öffnen und Dokumentation. `wl-copy` unter Wayland oder `xclip` unter X11 ist optional, für die Eingabe von Text, der nicht reines ASCII ist. GNOME braucht die AppIndicator-Erweiterung, um das Symbol im Infobereich anzuzeigen.",
  "docs.install.linuxTestingNote":
    "Unter Wayland läuft Zeichnen über XWayland, und der Compositor ignoriert womöglich die Anforderung, immer im Vordergrund zu bleiben; es ist also nur ein Versuch: Das Handy zeigt die Kachel Zeichnen nur, wenn es funktionieren kann. Die Tastenkürzel für Aufgabenansicht, Desktop anzeigen, Suche, Benachrichtigungen und das Wechseln der Desktops unterscheiden sich je nach Desktop; die Tabellen für GNOME und KDE sind aus dem Gedächtnis geschrieben und ungeprüft, und auf jedem anderen Desktop bewirken diese Aktionen nichts. `docs/LINUX.md` im Repository listet alles auf, was noch nicht funktionierend gesehen wurde.",
  "docs.install.phoneVersionBadge": "Android 10 oder neuer",
  "docs.install.phoneStep1":
    "Lade {file} auf dem Handy herunter und öffne sie. Wenn der Browser warnt, dass diese Art von Datei deinem Gerät schaden kann, tippe auf **Trotzdem herunterladen**.",
  "docs.install.phoneStep2":
    "Wenn Android meldet, dass der Browser (oder Dateien) keine Apps installieren darf, tippe auf **Einstellungen** und erlaube ihm, unbekannte Apps zu installieren, und geh dann zurück. Wenn Play Protect nachfragt, wähle **Trotzdem installieren**. Die genauen Hinweise unterscheiden sich je nach Android-Version und Hersteller.",
  "docs.install.phoneStep3":
    "Erlaube beim ersten Start die Berechtigung **Geräte in der Nähe**. Edgepad nutzt sie, um die bereits über Bluetooth gekoppelten Laptops zu sehen und, wenn du WLAN- und USB-Verbindungen einschaltest, um Laptops in deinem Netzwerk zu finden.",
  "docs.install.phoneStep4":
    "Spätere Versionen installieren sich über diese und behalten deine Einstellungen. Das Handy zeigt einen Hinweis und bietet **Später** und **Diese Version überspringen** an; **Einstellungen > Info und Updates** und die Zeile **Update verfügbar** auf dem Laptop sagen es dir ebenfalls. Aktualisiere beide Hälften zusammen.",
  "docs.install.pairingHeading": "Kopplung und erste Verbindung",
  "docs.install.pairingStep1":
    "Für Bluetooth koppelst du das Handy einmal in den Einstellungen des Laptops: Windows **Einstellungen > Bluetooth und Geräte**, macOS **Systemeinstellungen > Bluetooth** oder die Bluetooth-Einstellungen deines Linux-Desktops. Bestätige den Code auf beiden Seiten, wenn das Betriebssystem ihn anzeigt. Edgepad fügt diesem Schritt nichts hinzu. WLAN und USB nutzen stattdessen ihren eigenen einmaligen Kopplungscode (siehe unten).",
  "docs.install.pairingStep2":
    "Lass Edgepad im Infobereich der Taskleiste des Laptops laufen, auf einem Mac in der Menüleiste. Es muss bereits laufen, bevor das Handy eine Verbindung versucht: Auf der Seite des Laptops gibt es weder Suche noch erneuten Versuch.",
  "docs.install.pairingStep3":
    "Öffne Edgepad auf dem Handy und tippe auf den Laptop. Beim ersten Mal fragt der Laptop **NAME vertrauen?** (NAME ist das Handy); wähle dort **Vertrauen**. Jedes gekoppelte Handy wird einmal gefragt, und jedes, dem du vertraust, wird gemerkt. Um Handys zu vergessen, öffne **Sicherheit…** im Menü im Infobereich oder in der Menüleiste: Es listet die vertrauten Handys auf, jedes mit **Vergessen**, und hat **Alle vergessen…**. Es steuert immer nur ein Handy den Laptop: Ein vertrautes Handy, das sich verbindet, übernimmt vom verbundenen, und das ersetzte Handy wird 30 Sekunden lang abgelehnt, bevor es sich mit Erneut versuchen wieder verbinden kann.",
  "docs.install.pairingStep4":
    "Das Handy merkt sich den Laptop und verbindet sich neu, wenn die App geöffnet wird. Bricht die Verbindung nach einem abgeschlossenen Handshake ab, versucht es das Handy bis zu zehnmal im Abstand von zwei Sekunden und sagt es auch; eine Schaltfläche **Stoppen** beendet das früher. Ein absichtliches Trennen führt zu keinem neuen Versuch. Das Handy bleibt mit jedem Laptop verbunden, mit dem du dich verbindest, und du wählst, welchen du steuerst; ist Im Hintergrund verbunden bleiben an, hält eine Benachrichtigung die Verbindung und versucht es weiter mit „Verbinde erneut mit NAME…“, während Edgepad minimiert ist. Zwischenablage teilen ist anfangs aus und Im Hintergrund verbunden bleiben anfangs an; beides wird beim ersten Start angezeigt.",
  "docs.install.wifiHeading": "WLAN- und USB-Verbindungen",
  "docs.install.wifiIntro":
    "Optional, aus, bis du sie einschaltest. WLAN und USB wurden mit einem Android-Handy und einem Windows-Laptop ausprobiert, nicht mit einem Mac- oder Linux-Laptop, rechne dort also mit Ecken und Kanten.",
  "docs.install.wifiStep1":
    "Schalte auf dem Laptop **WLAN- und USB-Verbindungen** im Menü im Infobereich ein (auf einem Mac **WLAN-Verbindungen**; USB wird dort nicht unterstützt). Beim ersten Start fragt der Laptop **Handys diesen Laptop finden lassen?**: Wähle **Erlauben**.",
  "docs.install.wifiStep2":
    "Erlaube unter Windows die Firewall-Abfrage oder wähle einmal **In der Windows-Firewall zulassen…** im Menü. Edgepad lauscht auf Port 47321.",
  "docs.install.wifiStep3":
    "Für WLAN bringst du beide ins selbe Netzwerk. Für USB verbindest du das Kabel und schaltest **USB-Tethering** auf dem Handy ein. Öffne dann Edgepad auf dem Handy, wähle den Laptop unter Geräte und erlaube **Geräte in der Nähe**, wenn du gefragt wirst. Wenn der Laptop nicht aufgeführt ist, nutze **Per Adresse hinzufügen** und gib seine Adresse ein (`192.168.1.20`, oder mit Port, wenn er nicht 47321 ist).",
  "docs.install.wifiStep4":
    "Das Handy zeigt einen sechsstelligen Kopplungscode. Gib ihn vor Ablauf in das Kopplungsfenster des Laptops ein („Gib den Kopplungscode ein, der auf dem Handy steht:“). Unter Windows hat das Fenster ein Feld pro Ziffer, und Einfügen füllt alle. Tippe dann auf dem Handy auf **Ja, gekoppelt**, wenn der Laptop gesagt hat, dass der Code übereinstimmt. Danach ist der Laptop gemerkt.",
  "docs.install.wifiStep5":
    "Oder überspringe den Code: Wähle auf dem Laptop **Handy koppeln**, das zwei Minuten lang einen QR-Code zeigt, und scanne ihn über **Geräte › QR scannen** auf dem Handy. Jeder QR-Code koppelt einmal.",
} satisfies Record<keyof typeof en, string>;

export default install;
