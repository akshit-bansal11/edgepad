import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Referenz",
  "docs.limits.title": "Bekannte Grenzen",
  "docs.limits.lede":
    "Was nicht gebaut ist, was nicht geprüft ist und was ein bewusster Kompromiss ist. Nichts hier wird verborgen, weil es unbequem ist.",
  "docs.limits.kindNotBuilt": "nicht gebaut",
  "docs.limits.kindUnverified": "ungeprüft",
  "docs.limits.kindAccepted": "akzeptiert",
  "docs.limits.rttTitle": "Laufzeiten sind auf einem einzigen Gerätepaar gemessen",
  "docs.limits.rttBody":
    "Am 24. Dezember 2026 zeigte die Anzeige der App etwa 7 ms über USB, 11 ms über WLAN und 33 ms über Bluetooth, zwischen einem Handy mit Android 13 und einem Windows-Laptop. Das ist eine Nachricht hin und zurück, nicht die Zeit von einer Berührung bis zur Bewegung des Mauszeigers, und andere Geräte werden abweichen.",
  "docs.limits.feelTitle": "Die Gefühlskonstanten sind erste Schätzungen",
  "docs.limits.feelBody":
    "Mauszeiger-Verstärkung, Scroll-Einheiten pro dp sowie die Schrittweiten für Zoom und App-Wechsler in TrackpadRecognizer; Basiseinheiten pro dp, Einheiten pro Schritt und die Schrittweite des haptischen Tickens in Dial; die Skalengrößen und Treffertiefen in ControlSurface; die Totzone des Sticks in PadAxis. Sie sind nach Gefühl eingestellt und nicht gemessen, rechne also damit, die Empfindlichkeitseinstellungen nach Geschmack anzupassen.",
  "docs.limits.shapesTitle":
    "Kein echter Strich wurde gegen die Formschwellen bewertet",
  "docs.limits.shapesBody":
    "MIN_SCORE und MIN_MARGIN in Shapes entscheiden, wie nah nah genug ist und um wie viel der beste Treffer den Zweitplatzierten übertreffen muss, bevor er auslöst. Beide sind ungemessene Vermutungen, wie jede andere Gefühlskonstante hier, und sie sind die beiden Zahlen, die sich einzustellen lohnen, wenn Formen zu bereitwillig oder nicht bereitwillig genug auslösen.",
  "docs.limits.vigemArchivedTitle":
    "ViGEmBus ist archiviert und wird nicht mehr gepflegt",
  "docs.limits.vigemArchivedBody":
    "Der virtuelle Controller ist ein von einem Dritten signierter Kernel-Treiber, den sein Autor im November 2023 archiviert hat; er bekommt keine Updates. Er bleibt signiert und lässt sich heute installieren und funktioniert, und nichts an Edgepad kann das ändern. Edgepad liefert ihn weder aus noch installiert es ihn, funktioniert ohne ihn und sagt auf dem Gamepad-Bildschirm, in welchem der beiden Modi es ist. Ein Windows-Release, das den Treiber nicht mehr akzeptiert, würde den Controller mitnehmen und den Tastaturmodus übrig lassen.",
  "docs.limits.vigemReconnectTitle":
    "Ein mitten in einer Sitzung installierter ViGEmBus wird erst beim erneuten Verbinden bemerkt",
  "docs.limits.vigemReconnectBody":
    "Der Treiber wird einmal pro Verbindung gesucht und die Antwort behalten, weil das Handy PAD_ATTACH sendet, sobald der Gamepad-Bildschirm aufgeht, und ein erneuter Versuch bei fehlendem Treiber wäre eine Prüfung und eine Protokollzeile pro Druck. Der Preis ist ein einmaliges erneutes Verbinden nach einer Installation, die du gerade ohnehin beobachtest.",
  "docs.limits.layout2xTitle":
    "Ein von 2.x gespeichertes Gamepad-Layout wird abgelehnt, nicht übertragen",
  "docs.limits.layout2xBody":
    "Ein Layout aus 2.x enthält keine Controller-Belegungen, die sich übertragen ließen, also wäre ein Übertragen eine Lüge; das erste eingebaute Layout, jetzt ein echter Controller, tritt an seine Stelle. Gezogene Positionen gehen einmal verloren. Der alte Schlüssel für das einzelne Layout wird beim Update noch einmal gelesen, deshalb wird eine Anordnung, die schon in der 3.0-Kodierung vorliegt, der erste Eintrag in der Bibliothek statt mit ihr verworfen.",
  "docs.limits.overlayTitle": "Der Overlay-Modus ist nicht gebaut",
  "docs.limits.overlayBody":
    "Ein Modus, der nur die Regler über alles legt, was auf dem Bildschirm ist, am Leben gehalten von einem Vordergrunddienst, ist geplant und existiert nicht. Im Overlay-Modus lässt sich von Androids eigenen Gesten nichts zurückgewinnen, deshalb können Züge an den Ecken von der Assistenten-Geste oder der Benachrichtigungsleiste gestohlen werden.",
  "docs.limits.backlightTitle": "Kein Regler für die Tastaturbeleuchtung",
  "docs.limits.backlightBody":
    "Es wurde gewünscht. Windows hat keine allgemeine API für die Tastaturbeleuchtung eines Laptops: Sie läuft über den Treiber und das Werkzeug des Herstellers. „Dynamische Beleuchtung“ deckt nur kompatible RGB-Geräte ab, und ob die Tastatur eines bestimmten Laptops dazu gehört, wurde nicht geprüft. Offengelassen statt geraten.",
  "docs.limits.backGestureTitle":
    "Androids Zurück-Geste nimmt sich etwas von der Kante",
  "docs.limits.backGestureBody":
    "Für jeden Regler wird der Ausschluss der Zurück-Geste beantragt, aber Android berücksichtigt höchstens 200 dp pro senkrechter Kante, und der untere Rand lässt sich überhaupt nicht beanspruchen. Bei manchen Layouts verlieren Teile einer Skala gegen die Zurück-Geste unter der Gesten-Navigation. Der Immersivmodus kann es mildern; ungetestet.",
  "docs.limits.seekingTitle": "Spulen hängt vom Player ab",
  "docs.limits.seekingBody":
    "Die Medienposition wird aus den systemweiten Mediensteuerungen von Windows gelesen, und das Spulen nutzt TryChangePlaybackPositionAsync, das fallengelassen wird, wo der Player es nicht zulässt. Browser verhalten sich je nach Website unterschiedlich.",
  "docs.limits.backgroundTabTitle":
    "Ein Browser-Tab im Hintergrund behält den Namen des Browsers",
  "docs.limits.backgroundTabBody":
    "Nur der vordere Tab bestimmt den Titel des Fensters, deshalb wird ein Stream, der in einem Hintergrund-Tab läuft, als Browser gemeldet. Eine paketierte App wird stattdessen über ihre eigene ID erkannt.",
  "docs.limits.elevatedTitle": "SendInput erreicht keine erhöhten Fenster",
  "docs.limits.elevatedBody":
    "Ein erhöhtes Fenster, eine UAC-Aufforderung oder der sichere Desktop lehnt injizierte Eingabe still ab. Das ist Windows, das sie schützt. Die Ablehnungen werden gezählt und einmal pro Sitzung protokolliert.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe ist nicht codesigniert",
  "docs.limits.unsignedExeBody":
    "SmartScreen warnt bei jedem Download. Für eine kleine Zielgruppe akzeptabel; es wäre die größte Abbruchstelle, falls je Traffic dorthin gelenkt wird.",
  "docs.limits.macAdHocTitle": "Die Mac-App ist ad hoc signiert und nicht notarisiert",
  "docs.limits.macAdHocBody":
    "Das Projekt hat keine Apple Developer ID, deshalb lehnt macOS die App beim ersten Start ab, bis du „Trotzdem öffnen“ wählst, und behandelt jede neue Version als andere App, deshalb muss die Berechtigung zur Eingabesteuerung nach jedem Update erneut erteilt werden. Prüfe das Zip gegen SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle":
    "Die Mac-App ist noch nicht auf einem echten Mac gelaufen",
  "docs.limits.macHardwareBody":
    "Sie wurde kompiliert und in der CI mit Unit-Tests geprüft. Nichts, was Bluetooth, Eingabeinjektion, Audio oder den Bildschirm berührt, wurde auf echter Hardware erprobt, und sie hat noch keine aktuelle Wiedergabe, keine Pegelanzeige und keinen virtuellen Controller.",
  "docs.limits.linuxHardwareTitle":
    "Die Linux-App wurde noch nicht auf einem Linux-Laptop funktionierend gesehen",
  "docs.limits.linuxHardwareBody":
    "Sie ist gebaut und in der CI mit Unit-Tests geprüft. Nichts, was BlueZ, uinput, den Soundserver, den Infobereich oder das Overlay fürs Zeichnen berührt, wurde auf einem Linux-Laptop funktionierend gesehen. Die Tastenkürzel hinter Aufgabenansicht, Desktop anzeigen, Suche, Benachrichtigungen und dem Wechsel zwischen Desktops sind je Desktop für GNOME und KDE gewählt und aus dem Gedächtnis geschrieben, ein Desktop, der keiner von beiden ist, lässt sie weg, und unter Wayland ist Zeichnen nur so gut wie möglich, weil der Compositor die Anfrage des Overlays, immer oben zu bleiben, ignorieren kann. docs/LINUX.md listet jeden ungeprüften Punkt auf.",
  "docs.limits.artifactSizesTitle": "Artefaktgrößen",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe ist als komprimierte einzelne Datei etwa 58,5 MB groß, statt ungefähr 143 MB unkomprimiert. Edgepad.apk ist mit abgeschaltetem R8 etwa 2,3 MB groß, überwiegend die Kotlin-Standardbibliothek. Folgepunkte, keine Defekte.",
  "docs.limits.notGoalsTitle": "Keine Ziele",
  "docs.limits.notGoalsBody":
    "Kein Konto, kein Server, keine Telemetrie und keine Web-Bereitstellung: Edgepad wird als native Apps über GitHub Releases ausgeliefert, und es gibt nichts zu hosten. Die standardmäßige Bluetooth-Verbindung reicht nicht in einen anderen Raum oder ins Internet, und das soll sie auch nicht; die optionale WLAN-Verbindung bleibt im lokalen Netz.",
} satisfies Record<keyof typeof en, string>;

export default limits;
