import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Hier starten",
  "docs.settings.title": "Einstellungen",
  "docs.settings.lede":
    "Eine einzige SharedPreferences-Datei enthält all das. Reglerpositionen und die Gestenzuordnung sind unter dem Enum-Namen gespeichert, deshalb kann das Umnummerieren einer Aktion niemals stillschweigend eine Ecke neu belegen.",
  "docs.settings.intro":
    "Das Handy hat einen Einstellungsbildschirm mit Suchfeld, und alle Einstellungen. Das Zahnrad auf dem Touchpad und in der Steuerung öffnet ihn; auf anderen Bildschirmen öffnet es deren eigene Seite, sofern es eine gibt. Seine Gruppen sind Verbindung, Touchpad und Regler, Bildschirme und Werkzeuge, Aussehen und Bedienung sowie Hilfe. Overlays hat eine eigene Zeile, als erste unter Aussehen und Bedienung.",
  "docs.settings.cardSurfaceTitle": "Touchpad und Regler",
  "docs.settings.cardSurfaceBody":
    "Gesten (was ein still gehaltener Finger tut, die Belegung für drei und vier Finger, Formen, Zeiger- und Scrolltempo, natürliches Scrollen), Regler (Ecken und geteilte Ecken, Reglergefühl, Regler ausblenden, schwebende Regler) und App-Profile.",
  "docs.settings.cardControlsTitle": "Bildschirme und Werkzeuge",
  "docs.settings.cardControlsBody":
    "Steuerung (Symbolgröße, Beschriftungen, Kacheln pro Seite), Tastatur, der Layout-Editor des Gamepads, Makros (wie viele pro Seite, Symbole und Beschriftungen, Hinzufügen aus den Apps des Laptops), Aufnahme und Zeichnen sowie Presenter.",
  "docs.settings.cardSystemTitle": "Verbindung, Aussehen und Bedienung, Hilfe",
  "docs.settings.cardSystemBody":
    "Verbindung enthält Ihre Laptops und das Teilen (Zwischenablage, Benachrichtigungen, Kamera, Steuerung vom Laptop, Bildrate). Aussehen und Bedienung enthält Overlays, Darstellung (Design, Ausrichtung, Sprache, Hintergrund) und Bedienungshilfen. Hilfe enthält die Anleitung, den Entwicklermodus und Über Edgepad mit Updates.",
  "docs.settings.themeP":
    "Ab Android 12 wird das Design über den systemeigenen Nachtmodus pro App angewendet, gesetzt mit `UiModeManager.setApplicationNightMode`; Edgepad merkt sich zusätzlich, ob Sie System, Dunkel oder Hell gewählt haben. Die Positionen der Medienelemente werden als Anteile von Breite und Höhe der Fläche gespeichert, sodass ein Layout aus dem Hochformat im Querformat seine Form behält.",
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
