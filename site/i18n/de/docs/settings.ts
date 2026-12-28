import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Hier starten",
  "docs.settings.title": "Einstellungen",
  "docs.settings.lede":
    "Eine einzige SharedPreferences-Datei enthält all das. Reglerpositionen und die Gestenzuordnung sind unter dem Enum-Namen gespeichert, deshalb kann das Umnummerieren einer Aktion niemals stillschweigend eine Ecke neu belegen.",
  "docs.settings.intro":
    "Jeder Bildschirm hat seine eigenen Einstellungen hinter seinem eigenen Zahnrad, und die Einstellungen einer Funktion liegen nur dort. Seit 4.0.0 ist die frühere einzelne Einstellungszentrale so aufgeteilt. Der Bildschirm Einstellungen des Handys ist in Abschnitte gegliedert, in dieser Reihenfolge: Steuerfläche, Tastatur, Gamepad, Makros, Präsentation, Aufnahme & Zeichnen, Zwischenablage & Dateien, Entwickler, Geräte & Verbindung, Darstellung der App, Sprache, Hilfe sowie Info und Updates. Aufnahme & Zeichnen enthält außerdem Stiftfarbe, Breite und Deckkraft.",
  "docs.settings.cardSurfaceTitle": "Einstellungen der Steuerfläche",
  "docs.settings.cardSurfaceBody":
    "Über das Zahnrad der Steuerfläche: Touchpad (Mauszeiger- und Scrollgeschwindigkeit, Natürliches Scrollen, die Gestenzuordnung für drei und vier Finger und die Hinweise auf dem Bildschirm, die standardmäßig aus sind), Formen (eine zeichnen, binden, löschen), Halten mit einem Finger, Regler (Ecken und Ecken teilen, App-Profile, Reglergefühl (Empfindlichkeit beim Gleiten, gemeinsam oder für jede Reglerart einzeln, Länge und Höhe des Reglers, haptisches Ticken, Einrasten auf runde Zahlen, mit einer Live-Vorschau), Regler ausblenden und Schwebende Regler) und Anzeige (Overlays und Hintergrund: eine Reglerfarbe, eine Farbe, ein Verlauf oder ein Bild hinter der Steuerfläche und ein Raster, Punkte oder ein Schachbrettmuster darüber).",
  "docs.settings.cardControlsTitle": "Tastatur, Gamepad und Makros",
  "docs.settings.cardControlsBody":
    "Jede davon hat ihr eigenes Zahnrad und enthält alles, was zu ihr gehört: die Textgröße der Tastatur, die Zeichenfläche und die Layout-Bibliothek des Gamepads, wie viele Makros auf einer Seite erscheinen, ob eine Makro-Schaltfläche nur ihr Symbol zeigt oder Symbol und Beschriftung, und das Hinzufügen eines Makros aus den Apps des Laptops.",
  "docs.settings.cardSystemTitle": "Systemeinstellungen",
  "docs.settings.cardSystemBody":
    "Über das Zahnrad auf dem Bildschirm „Geräte“ oder die letzte Zeile der Einstellungen der Steuerfläche, und nur, was überall gilt: der Laptop, Design, Hochformat oder Querformat, Im Hintergrund verbunden bleiben, Sprache (15 Sprachen unter Android 13 und neuer), die Anleitung und Updates. Die Anleitung öffnet sich beim ersten Start und erneut von hier.",
  "docs.settings.themeP":
    "Das Design ist der eigene Nachtmodus des Systems pro App, gesetzt über `UiModeManager.setApplicationNightMode`, deshalb speichert Edgepad dafür keine eigene Einstellung. Die Positionen der Medienteile werden als Bruchteile der Breite und Höhe der Steuerfläche gespeichert, deshalb behält ein im Hochformat erstelltes Layout seine Form im Querformat.",
  "docs.settings.orientationP":
    "Die Ausrichtung ist ein Umschalter (Hochformat oder Querformat), keine freie Drehung. Seit 4.0.0 gilt sie für jeden Bildschirm außer der Tastatur, dem Gamepad und dem Editor des Gamepads, die im Querformat sind, was auch immer sie sagt. Von 3.0.0 bis dahin galt sie nur für die Steuerfläche und die beiden Zeichenflächen, die sie vertreten, den Editor für das Medienlayout und die Zeichenfläche für Formen; jeder andere Bildschirm folgte dem Handy.",
  "docs.settings.devicesHeading": "Geräte und Verbindung",
  "docs.settings.devicesP1":
    "Gemerkte Laptops verbinden sich, wenn Edgepad geöffnet wird. Trennen beendet das, bis du wieder auf den Laptop tippst; ist keiner gemerkt, tippst du auf einen Laptop, um dich zu verbinden. Du kannst dich mit mehreren Laptops gleichzeitig verbinden. Der aktive ist der Laptop, den die Steuerung gerade ansteuert; tippe auf **Aktivieren**, um zu wechseln. Um die Steuerung zu öffnen, verbinde dich zuerst mit einem Laptop.",
  "docs.settings.devicesP2":
    "**Automatisch verbinden** verbindet gemerkte Laptops, wenn Edgepad geöffnet wird, und versucht es erneut, wenn eine Verbindung abbricht. **Im Hintergrund verbunden bleiben** hält deine Laptops verbunden, während Edgepad minimiert ist, mit einer Benachrichtigung zum Trennen; die Laptops bleiben verbunden, wenn du die App verlässt, und du trennst sie über diese Benachrichtigung. Es ist standardmäßig an. Ist es aus, trennen sie sich kurz, nachdem du die App verlässt, und Dateiübertragungen können fehlschlagen.",
  "docs.settings.devicesP3":
    "Wenn ein Laptop nicht mehr antwortet, sagt das Handy, dass er nicht erreichbar ist, jede Steuerung ist pausiert, und nichts, was du drückst, wird in eine Warteschlange gelegt. Es zeigt an, beim wievielten Versuch es gerade ist. Nachdem es aufgegeben hat, prüfe, ob der Laptop wach ist und Edgepad läuft, oder geh zu Geräte.",
  "docs.settings.devicesP4":
    "Wenn ein WLAN- oder USB-Kopplungscode auf dem Handy steht, tippe ihn in Edgepad auf diesem Laptop ein; dort öffnet sich ein Fenster, und wenn nicht, öffne das Edgepad-Menü auf dem Laptop. Wenn der Laptop gesagt hat, der Code sei falsch, tippe auf **Sie stimmen nicht überein**: Möglicherweise antwortet ein anderes Gerät an seiner Stelle.",
  "docs.settings.devicesP5":
    "Ein Update der Handy-App aus den Einstellungen lädt das Update herunter und startet Edgepad neu, was deine Laptops trennt; Android fragt dich vielleicht nach einer Bestätigung. Bei einem Hauptrelease aktualisiere auch Edgepad auf dem Laptop auf dieselbe Version. Wenn Android das Update blockiert, erlaube Edgepad in den Android-Einstellungen, Updates zu installieren, und versuch es dann erneut.",
  "docs.settings.filesHeading": "Wo der Laptop was ablegt",
  "docs.settings.filesTitle": "Dateien des Laptops",
  "docs.settings.filesCaption":
    "Das Protokoll steht auch im Edgepad-Menü, unter Logdatei öffnen.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   die Bluetooth-Adressen der vertrauten Handys, eine pro Zeile
%LOCALAPPDATA%\\Edgepad\\edgepad.log         Verbindungen, Ablehnungen, verworfene Frames,
                                           und Eingabebatches, die Windows abgelehnt hat
~/Library/Application Support/Edgepad/trusted-phone.txt   dasselbe, auf einem Mac
~/Library/Logs/Edgepad/edgepad.log                        das Protokoll, auf einem Mac
~/.config/edgepad/trusted-phone.txt                       dasselbe, auf Linux
~/.local/share/Edgepad/edgepad.log                        das Protokoll, auf Linux`,
} satisfies Record<keyof typeof en, string>;

export default settings;
