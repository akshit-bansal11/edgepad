import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "Dein Laptop, quer durch den Raum.",
  "hero.download": "Download",

  "demo.title": "Ein Rundgang durch eine frühere Version, in unter drei Minuten.",
  "demo.captions": "Englisch (entspricht den Untertiteln im Bild)",
  "demo.fallback": "Demo-Video herunterladen",
  "demo.chaptersNav": "Demo-Kapitel",
  "demo.chapters": "Kapitel",
  "demo.download": "Demo herunterladen (MP4, 13 MB)",
  "demo.chapter.what": "Was es ist",
  "demo.chapter.surface": "Die Steuerfläche",
  "demo.chapter.type": "Tippen und spielen",
  "demo.chapter.present": "Präsentieren und aufnehmen",
  "demo.chapter.move": "Dinge bewegen",
  "demo.chapter.developers": "Für Entwickler",
  "demo.chapter.small": "Kleine Dinge",
  "demo.chapter.straight": "Klartext",
  "demo.chapter.get": "Download",

  "setup.title": "Der Schreibtisch, an dem Edgepad entsteht.",
  "setup.lede":
    "Das Handy steht in der Halterung der Tastatur und zeigt Lautstärke, den laufenden Titel, die Auslastung des Laptops, seine Netzwerkgeschwindigkeit und KI-Nutzungslimits auf einem Bildschirm.",
  "setup.deskAlt":
    "Ein dunkler Schreibtisch mit Monitor, Laptop, Tastatur und Maus. Ein Handy mit Edgepad steht in der Halterung über der Tastatur.",
  "setup.phoneAlt":
    "Das Handy in Nahaufnahme mit den Eckreglern von Edgepad, Uhr, Nutzungsringen, Netzwerkgeschwindigkeit, CPU- und Speicherringen sowie Medientasten.",
  "setup.screenAlt":
    "Ein Screenshot desselben Edgepad-Bildschirms: Lautstärke 35, Zoom-, Apps- und Tabs-Regler in den Ecken und ein laufender Titel in der Mitte.",

  "features.title": "Der ganze Handy-Bildschirm ist die Steuerfläche.",
  "features.lede":
    "Jede Berührung wird dort eingeordnet, wo sie beginnt: innerhalb einer Ecke gehört sie für ihre gesamte Dauer zu diesem Regler, auf einem Medienelement oder einer oberen Taste ist sie ein Tastendruck, überall sonst das Touchpad.",
  "features.more": "Weitere Funktionen",
  "feature.dials.title": "Eckregler",
  "feature.dials.body":
    "Streiche entlang einer Skala in jeder Ecke, um Lautstärke, Helligkeit, Zoom und mehr zu ändern. Im Uhrzeigersinn erhöht.",
  "feature.trackpad.title": "Touchpad",
  "feature.trackpad.body":
    "Alles zwischen den Ecken bewegt den Mauszeiger. Ein Finger klickt, zwei scrollen und rechtsklicken, drei und vier tun, was du festlegst.",
  "feature.media.title": "Medien",
  "feature.media.body":
    "Sieh, was gerade läuft und wo es läuft. Zurück, Wiedergabe/Pause und Weiter sitzen dort, wo du sie platzierst. Sind mehrere Player offen, wische auf der Karte zum Wechseln.",
  "feature.keyboard.title": "Tastatur",
  "feature.keyboard.body":
    "Eine vollständige Bildschirmtastatur. Halte oder tippe die Modifizierertasten. Sie öffnet sich im Querformat.",
  "feature.files.title": "Dateien senden",
  "feature.files.body":
    "Dateien oder Ordner in beide Richtungen übertragen, über WLAN und USB in jeder Größe, über Bluetooth bis 2 GB: über Steuerung › Senden, das Teilen-Menü oder das Tray und „Senden an“ am Laptop. Mehrere Dateien gehen nacheinander, und eine abgebrochene Übertragung wird fortgesetzt.",
  "feature.presenter.title": "Präsentation und Laserpointer",
  "feature.presenter.body":
    "Nächste und vorherige Folie vom Handy aus, auch über die Lautstärketasten. Das Laserfeld zeichnet einen roten Punkt auf den Laptop und hinterlässt keine Spuren.",
  "feature.stats.title": "Statistiken",
  "feature.stats.body":
    "Steuerung › Statistiken zeigt Prozessor, Speicher, Datenträger und Akku eines Laptops oder dieses Handys, dazu die Netzwerkgeschwindigkeit und einen Geschwindigkeitstest, den du selbst startest. Schalte „System-Statistiken“ im Fenster „Integrationen“ des Laptops ein.",
  "feature.history.title": "Zwischenablage-Historie",
  "feature.history.body":
    "Die letzten Kopien von Laptop und Handy. Tippe eine an, um sie erneut zu senden. Windows hat außerdem ein Zwischenablage-Feld unter Win+Alt+V.",
  "feature.overlays.title": "Overlays",
  "feature.overlays.body":
    "Uhr, Statistik, Netzwerk und Aktuelle Wiedergabe liegen hinter dem Touchpad und fangen nie eine Berührung ab, jeweils in 10 oder mehr Stilen. Einstellungen › Aussehen und Bedienung › Overlays.",
  "feature.profiles.title": "App-Profile",
  "feature.profiles.body":
    "Regler und Gesten wechseln mit der App, die auf dem Laptop im Vordergrund ist. Automatische Profile sind standardmäßig an. Windows, Mac und Linux mit X11.",
  "feature.airMouse.title": "Luftmaus",
  "feature.airMouse.body":
    "Neige das Handy, um den Mauszeiger zu bewegen, solange ein Finger auf dem Touchpad liegt. Sobald der Finger abhebt, stoppt sie.",
  "feature.floating.title": "Schwebende Regler",
  "feature.floating.body":
    "Behalte die Regler über anderen Apps auf dem Handy. Erfordert die Android-Berechtigung zum Zeichnen über anderen Apps und „Verbunden bleiben“.",
  "feature.power.title": "Ein/Aus",
  "feature.power.body":
    "Sperren, Standby, Ruhezustand, Neu starten oder Herunterfahren direkt über das Popup „Steuerung“. Neustart und Herunterfahren warten 60 Sekunden und lassen sich auf Handy oder Laptop abbrechen. Jeder Laptop zeigt nur, was er unterstützt.",
  "feature.tile.title": "Schnelleinstellungen-Kachel",
  "feature.tile.body":
    "Eine Kachel in den Schnelleinstellungen von Android sowie Tasten für Wiedergabe/Pause und Lautstärke in der Benachrichtigung „Verbunden bleiben“.",
  "feature.update.title": "Direkte Updates",
  "feature.update.body":
    "Das Handy bietet „Später“ und „Diese Version überspringen“. Windows, Mac und Linux prüfen eine signierte Liste von Datei-Hashes, bevor sie sich selbst ersetzen.",
  "feature.notifications.title": "Laptop-Benachrichtigungen",
  "feature.notifications.body":
    "Benachrichtigungen eines Windows- oder Linux-Laptops auf dem Handy anzeigen und die des Handys auf dem Laptop. Beides ist aus, bis Sie es einschalten.",
  "feature.ai.title": "Für Entwickler: Entwicklerbildschirm",
  "feature.ai.body":
    "Optional, aus bis zur Verbindung im Fenster „Integrationen“ des Laptops. Sieh Limits und Ausgaben für Sitzungen von Claude Code, Codex, Gemini CLI und OpenCode und gib ihre Anfragen vom Handy aus frei.",
  "feature.uses.title": "Was Edgepad verwendet",
  "feature.uses.body":
    "Eine Seite, die jede angeforderte Berechtigung der Apps und jedes Netzwerkziel auflistet – samt Zweck. Einstellungen › Über und Updates.",
  "feature.gamepad.title": "Gamepad",
  "feature.gamepad.body":
    "Spiele quer durch den Raum. Mit ViGEmBus unter Windows ist es ein echter Xbox-Controller; ohne ihn sendet es Tastaturtasten und weist darauf hin.",
  "feature.bindings.title": "Dein Pad, deine Belegung",
  "feature.bindings.body":
    "Platziere, skaliere, beschrifte und belege jedes Steuerelement. Layouts werden pro Spiel gespeichert.",
  "feature.shapes.title": "Formen",
  "feature.shapes.body":
    "Halte gedrückt und zeichne dann eine Form, um eine Aktion oder ein Makro auszulösen. Eine Geste ohne Treffer tut nichts.",
  "feature.macros.title": "Makros",
  "feature.macros.body":
    "Tasten, die eine App, ein Dokument, einen Ordner oder eine Webadresse öffnen, ein Tastenkürzel drücken, Text eingeben oder einen Befehl ausführen. Gruppiere sie in Ordnern oder mache einen Ordner zur Szene, die alle enthaltenen Apps mit einem Tippen öffnet. Du wählst sie auf dem Laptop; das Handy drückt sie nur.",
  "feature.annotate.title": "Zeichnen und unterschreiben",
  "feature.annotate.body":
    "Zeichne mit dem Handy als Stift auf dem Laptop-Bildschirm, radiere oder zeige mit einem verblassenden Laserstift auf einem Bild des Bildschirms. Oder unterschreibe und speichere ein transparentes PNG.",
  "feature.capture.title": "Aufnahme",
  "feature.capture.body":
    "Mache einen Screenshot oder starte eine Aufnahme mit dem eigenen Tastenkürzel des Laptops und ziehe den Bereich vom Handy aus auf.",
  "feature.clipboard.title": "Zwischenablage teilen",
  "feature.clipboard.body":
    "Auf einem kopieren, auf dem anderen einfügen: Text und Bilder. Aus, bis du es beim ersten Start wählst.",
  "feature.laptops.title": "Mehrere Laptops",
  "feature.laptops.body":
    "Bleibe mit mehreren Laptops verbunden und wechsle mit dem Regler „Laptop wechseln“.",
  "feature.connected.title": "Verbunden bleiben",
  "feature.connected.body":
    "Eine Benachrichtigung hält die Verbindung aktiv, während Edgepad minimiert ist. Standardmäßig an; in den Einstellungen abschaltbar.",
  "feature.security.title": "Sicherheitsstufen und eine PIN",
  "feature.security.body":
    "Vertraue einem Handy einmalig oder frage zusätzlich eine PIN ab: einmal pro Handy oder bei jeder Verbindung.",
  "feature.live.title": "Live-Status",
  "feature.live.body":
    "Die Regler zeigen die echte Lautstärke, Stummschaltung und Helligkeit des Laptops und folgen Änderungen auf dem Laptop.",

  "how.title": "Zwei Programme, eine Nahtstelle, nichts dazwischen.",
  "how.lede":
    "Die üblichen Alternativen sind eine Fernbedienungs-App, die nur Medientasten sendet, oder eine Remote-Desktop-App, die ein Konto und einen Server verlangt, um die Lautstärke zu ändern. Edgepad ist zuerst eine Steuerfläche: Bildschirm- und Kameraansichten sind Extras, die zwischen Ihren eigenen beiden Geräten laufen.",
  "how.pair.title": "Einmal koppeln, wie ein Headset",
  "how.pair.body":
    "Kopple das Handy in den Bluetooth-Einstellungen des Laptops und bestätige den Code auf beiden Seiten. Es gibt kein Konto. WLAN und USB sind optional, aus bis du sie im Menü des Laptops einschaltest, und nutzen einen einmaligen Kopplungscode. Der Laptop fragt einmalig „NAME vertrauen?“; du kannst ein Handy später unter „Sicherheit…“ vergessen.",
  "how.send.title": "Das Handy sendet Berührungen, der Laptop handelt",
  "how.send.body":
    "Das Handy macht aus einer Berührung eine kleine Nachricht wie Bewegen, Klicken oder Scrollen. Der Laptop entscheidet, was jede Nachricht bewirkt – ein Handy kann also eine Aktion anfordern, aber nie eine erfinden. Ein gekoppeltes Handy ist ein vertrauenswürdiges Eingabegerät: Vertraue nur deinem eigenen.",
  "how.report.title": "Der Laptop meldet zurück",
  "how.report.body":
    "Lautstärke, Helligkeit und laufende Wiedergabe kommen zurück, sodass die Regler mit dem Laptop synchron bleiben. Die Protokolldetails stehen in der Dokumentation.",
  "how.transport.title": "Die Übertragung",
  "how.transport.body":
    "Standardmäßig Bluetooth Classic RFCOMM: ein geordneter, verschlüsselter Bytestrom zwischen zwei bereits gekoppelten Geräten, ohne Server und ohne Suche. Die optionalen WLAN- und USB-Verbindungen lauschen auf Port 47321 und koppeln einmalig mit einem sechsstelligen Code. Frames sind 2 bis 258 Byte groß und gehen gebündelt in einem Schreibvorgang heraus; ein Rückstau von Mauszeiger-Bewegungen wird vor dem Senden zu einer zusammengefasst, sodass eine langsame Verbindung aufholt statt nachzuhinken.",
  "how.protocol": "Das Übertragungsprotokoll, Byte für Byte",

  "beam.phone": "Handy",
  "beam.phoneDetail": "Erkennt die Berührung",
  "beam.link": "Verbindung",
  "beam.linkDetail": "Bluetooth oder WLAN und USB, wenn aktiv",
  "beam.laptop": "Laptop",
  "beam.laptopDetail": "Führt die Aktion aus",
  "beam.caption":
    "Frames gehen an den Laptop. Lautstärke, Stummschaltung, Helligkeit und laufende Wiedergabe kommen zurück.",

  "figure.label":
    "Die Steuerfläche des Handys: ein Regler um jede der vier Ecken, vier Tasten oben, die Medienelemente in der Mitte und das Touchpad auf allem Übrigen.",
  "figure.title": "Die Steuerfläche des Handys",
  "figure.volume": "LAUT",
  "figure.brightness": "HELL",
  "figure.scrub": "SPUL",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Touchpad",

  "limits.title": "Was es nicht tut.",
  "limits.lede":
    "Die Grenzen der standardmäßigen Bluetooth-Verbindung sind der Preis dafür, dass kein Server dazwischensteht. Hier wird nichts verschwiegen, nur weil es unbequem ist.",
  "limits.link":
    "Die Standardverbindung ist Bluetooth, daher brauchen es beide Seiten, und es reicht nicht ins Nebenzimmer oder ins Internet. WLAN- und USB-Verbindungen sind optional, getestet mit einem Android-Handy und einem Windows-Laptop, nicht mit einem Mac- oder Linux-Laptop.",
  "limits.testing":
    "Mac und Linux sind noch in der Testphase. Nutzung auf eigenes Risiko. Die Apps für Android-Handy und Windows-Laptop wurden auf echten Geräten benutzt; die Mac- und Linux-Apps werden überwiegend durch automatische Tests in CI geprüft, und der Linux-arm64-Build lief noch nie auf einem Gerät.",
  "limits.release":
    "Handy und Laptop müssen aus demselben Release stammen. Eine 6.x-Hälfte spricht Protokoll 7, lehnt eine ältere Hälfte ab und sagt, welche Seite aktualisiert werden muss.",
  "limits.system":
    "Manche Funktionen hängen vom System ab: Laptop-Benachrichtigungen zeigt das Handy nur von Windows und Linux, unter Android 9 kann das Handy seinen Ton nicht an den Laptop senden, App-Profile funktionieren unter Windows, Mac und Linux mit X11, und das Zwischenablage-Fenster mit Win+Alt+V gibt es unter Windows. Unter Windows 10 ist die Webcam eine Kamera, die Zoom, Teams und Browser sehen, die Windows-Kamera-App aber nicht.",
  "limits.requirements":
    "Die Laptop-Seite benötigt Windows 10 Version 2004 oder neuer (64-Bit), macOS 13 oder neuer oder einen 64-Bit-Linux-Laptop mit BlueZ. Die Handy-Seite benötigt Android 9 oder neuer.",
  "limits.unsigned":
    "Edgepad.exe ist nicht code-signiert, daher warnt SmartScreen beim ersten Start.",
  "limits.gamepad":
    "Der virtuelle Controller des Gamepads benötigt ViGEmBus, einen signierten Kernel-Treiber eines Drittanbieters, den du selbst installierst. Er wurde vom Autor im November 2023 archiviert und erhält keine Updates mehr, bleibt aber signiert und funktionsfähig. Ohne ihn sendet das Gamepad stattdessen Tastaturtasten, und der Laptop teilt dem Handy mit, welcher Modus aktiv ist.",
  "limits.elevated":
    "Der Task-Manager und alles, was als Administrator läuft, ignoriert das Handy, sofern Edgepad nicht ebenfalls als Administrator läuft. Sperrbildschirm, UAC-Abfragen und Strg+Alt+Entf sind überhaupt nicht erreichbar.",
  "limits.all": "Jede bekannte Grenze, benannt",

  "proof.title": "Stimmen zweier Nutzer und ein Video.",
  "proof.video": "Video auf YouTube",
  "proof.videoLanguage": "Auf Portugiesisch",
  "proof.numbers": "Gemessene Werte",
  "proof.response": "Antwortzeit hin und zurück (Median und Spanne)",
  "proof.wifi": "WLAN",
  "proof.bluetooth": "Bluetooth",
  "review.source": "Quelle",

  "get.title": "Beide Seiten aus Release {version}.",
  "get.lede":
    "Installiere immer beide aus demselben Release: Weichen ihre Protokollversionen ab, lehnen sich beide beim Handshake gegenseitig ab und weisen darauf hin. Dieses Release spricht Protokollversion {protocol}.",
  "get.laptop": "Laptop",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1":
    "Herunterladen. Eine eigenständige 64-Bit-Datei; der Laptop braucht kein .NET.",
  "get.laptopStep2":
    "Ausführen. SmartScreen fragt zuerst: „Weitere Informationen“, dann „Trotzdem ausführen“.",
  "get.laptopStep3":
    "Sie läuft im Infobereich der Taskleiste. Schalte dort WLAN- und USB-Verbindungen ein, falls gewünscht: Die Schritte für WLAN und USB stehen in der Installationsanleitung.",
  "get.laptopStep4":
    "Optional: Installiere ViGEmBus, wenn das Gamepad einen echten Controller steuern soll. Alles andere funktioniert auch ohne.",
  "get.phone": "Handy",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "Herunterladen und öffnen. Falls der Browser oder Android warnt, zulassen: „Trotzdem herunterladen“, dann „Einstellungen“, um die Installation zu erlauben, und „Trotzdem installieren“, falls Play Protect fragt.",
  "get.phoneStep2":
    "Beim ersten Start „Geräte in der Nähe“ erlauben. Es zeigt die bereits per Bluetooth gekoppelten Laptops und findet Laptops in deinem Netzwerk, wenn du WLAN und USB einschaltest.",
  "get.phoneStep3": "Öffnen, auf den Laptop tippen – und die Steuerfläche ist da.",
  "get.testingTitle":
    "Mac und Linux befinden sich noch in der Testphase. Nutzung auf eigene Gefahr.",
  "get.testingBody":
    "Die Windows-App wurde auf einem echten Laptop getestet. Die Mac-App wurde in CI kompiliert und mit Unit-Tests geprüft, und die Linux-App wurde noch nicht im Einsatz auf einem Linux-Laptop beobachtet. Rechne mit rauen Kanten und melde, was dir auffällt. Auf dem Mac heißt die Laptop-App {mac}; macOS blockiert sie zunächst, wähle daher „Dennoch öffnen“ unter Systemeinstellungen > Datenschutz & Sicherheit. Unter Linux heißt sie {linux}{arm} und wird mit sudo ./install.sh installiert.",
  "get.testingArm": "(oder {file} auf einem ARM-Gerät)",
  "get.testingSteps": "Installationsschritte für Mac und Linux",
  "get.windows": "Für Windows herunterladen",
  "get.android": "Für Android herunterladen",
  "get.all": "Alle Downloads",
  "get.guide": "Vollständige Installationsanleitung",
  "get.free":
    "Kostenlos und MIT-lizenziert. Es gibt kein Konto anzulegen, keinen Server zu erreichen und nichts wird zurückgemeldet: Beide Seiten liegen im Repository, und das Release wird daraus von GitHub Actions gebaut.",
  "hero.sub":
    "Edgepad macht aus einem Android-Handy ein Touchpad, eine Medienfernbedienung und ein Bedienfeld für deinen Windows-, Mac- oder Linux-Laptop.",
  "hero.demo": "Demo ansehen",
  "stage.hint": "Probier es: Wische über das Handy.",
  "figure.volumeRange": "Lautstärke",
  "how.facts":
    "Beide werden einmal gekoppelt und sprechen dann direkt miteinander. WLAN und USB sind optional und nur für Bildschirme und Kameras nötig; es gibt kein Konto, keinen Server und keine Telemetrie, unter MIT-Lizenz.",
  "review.rating": "{rating} von 5",
  "feature.screen.title": "Laptop-Bildschirm auf dem Handy",
  "feature.screen.body":
    "Ansehen und berühren über WLAN oder USB, von einem Windows- oder Mac-Laptop oder Linux unter X11. Ein gesperrter Laptop wird nie gezeigt.",
  "feature.phoneScreen.title": "Handy-Bildschirm auf dem Laptop",
  "feature.phoneScreen.body":
    "Über WLAN oder USB, auf einem Windows-Laptop. Android fragt jedes Mal, und die Steuerung vom Laptop ist aus, bis du sie einschaltest.",
  "feature.webcam.title": "Handy als Webcam",
  "feature.webcam.body":
    "Über WLAN oder USB, unter Windows 10 und 11: Wähle Edgepad Camera in Zoom, Meet, Teams oder OBS. Die Windows-Kamera-App zeigt sie nur unter Windows 11.",
  "feature.laptopCamera.title": "Laptop-Kamera auf dem Handy",
  "feature.laptopCamera.body":
    "Sieh die Kamera eines Windows-Laptops über WLAN oder USB. Aus, bis du sie am Laptop erlaubst.",
  "proof.conditions":
    "Android 13 und Windows 11. Andere Geräte und Netzwerke ergeben andere Werte.",
  "proof.reconnect": "Neu verbinden nach einem Tippen",
  "proof.wifi5": "WLAN mit 5 GHz",
  "proof.wifi24": "etwa 11 ms bei 2,4 GHz ({range})",
  "proof.screenValue":
    "60 Bilder pro Sekunde bei Einstellung 60 (58–60); etwa 100 bei Einstellung 120 auf einem 120-Hz-Handy (94–107)",
  "proof.webcamValue": "etwa 30 Bilder pro Sekunde, nach höchstens 2 s live",
  "proof.files": "Dateien über 5-GHz-WLAN",
  "proof.filesValue": "14–17 MB/s zum Handy, 15–16 MB/s zum Laptop",
  "proof.reconnectValue":
    "unter 0,5 s über USB und 2,4-GHz-WLAN, etwa 0,5 s über Bluetooth (0,31–0,56)",
  "proof.phoneApp": "Die Handy-App",
  "proof.phoneAppValue":
    "öffnet in etwa 0,22 s und belegt verbunden 51–65 MB Arbeitsspeicher",
} satisfies Record<keyof typeof en, string>;

export default home;
