import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "Hier starten",
  "docs.using.title": "Verwenden",
  "docs.using.lede":
    "Der ganze Bildschirm des Handys ist die Steuerfläche. Eine Berührung wird dort eingeteilt, wo sie beginnt: Innerhalb der Zone einer Ecke gehört sie für ihr ganzes Leben zu diesem Regler, auf einem Teil der Medien oder einer Schaltfläche oben in der Mitte ist sie ein Tastendruck, und überall sonst ist sie das Touchpad.",
  "docs.using.surfaceHeading": "Die Steuerfläche",
  "docs.using.colWhere": "Wo",
  "docs.using.colTouch": "Berührung",
  "docs.using.colLaptopDoes": "Das tut der Laptop",
  "docs.using.surfaceCornerWhere": "Eine Skala an der Ecke",
  "docs.using.surfaceCornerSlideTouch": "gleiten",
  "docs.using.surfaceCornerSlideLaptop":
    "Dreht diesen Regler. Im Uhrzeigersinn erhöht es.",
  "docs.using.surfaceCornerTapTouch": "tippen",
  "docs.using.surfaceCornerTapLaptop":
    "Die Aktion des Reglers: Stummschalten, Wiedergabe/Pause, Aufgabenansicht, Zoom zurücksetzen.",
  "docs.using.surfaceOneFingerWhere": "Sonst überall, ein Finger",
  "docs.using.surfaceOneFingerTouch": "bewegen / tippen / still halten, dann bewegen",
  "docs.using.surfaceOneFingerLaptop": "Mauszeiger / Linksklick / Ziehen.",
  "docs.using.surfaceTwoWhere": "Zwei Finger",
  "docs.using.surfaceTwoDragTouch": "ziehen",
  "docs.using.surfaceTwoDragLaptop": "Scrollen, auf beiden Achsen.",
  "docs.using.surfaceTwoPinchTouch": "zusammenziehen",
  "docs.using.surfaceTwoPinchLaptop": "Zoom (Strg+Mausrad).",
  "docs.using.surfaceTwoTapTouch": "tippen",
  "docs.using.surfaceTwoTapLaptop": "Rechtsklick.",
  "docs.using.surfaceMultiWhere": "Drei oder vier Finger",
  "docs.using.surfaceMultiTouch": "tippen, nach oben, unten, links, rechts wischen",
  "docs.using.surfaceMultiLaptop":
    "Was immer Einstellungen zuweist. Zehn Plätze insgesamt.",
  "docs.using.surfaceShapeWhere": "Sonst überall, zwei Finger",
  "docs.using.surfaceShapeTouch": "still halten, bis es tickt, dann zeichnen",
  "docs.using.surfaceShapeLaptop":
    "Die Aktion oder das Makro, das an die gezeichnete Form gebunden ist. Ein unbekannter Strich tut nichts.",
  "docs.using.surfaceTopWhere": "Oben in der Mitte",
  "docs.using.surfaceTopTouch": "auf eine der vier Schaltflächen tippen",
  "docs.using.surfaceTopLaptop":
    "Einstellungen, Text eingeben, die Sperre, Steuerung (Tastatur, Gamepad, Makros, Zeichnen, Aufnahme), von links nach rechts. Die Sperre bleibt auf dem Handy.",
  "docs.using.surfaceBackWhere": "Zurück",
  "docs.using.surfaceBackLaptop":
    "Verlässt die Steuerfläche. Die Verbindung bleibt bestehen.",
  "docs.using.twoFingerNoteLabel": "Ein und zwei Finger sind fest",
  "docs.using.twoFingerNote":
    "Ein Finger: bewegen, tippen zum Klicken, still halten und dann bewegen zum Ziehen. Zwei Finger: ziehen zum Scrollen, zusammenziehen zum Zoomen, tippen für einen Rechtsklick. Seit 2.0.0 sind diese nicht mehr belegbar: Sie sind, was eine Hand von einem Touchpad schon erwartet, und ein Handy, das sie anders beantwortet, wirkt kaputt und nicht konfiguriert. Drei und vier Finger bleiben belegbar.",
  "docs.using.gesturesHeading": "Standardgesten mit drei und vier Fingern",
  "docs.using.gesturesIntro":
    "Absichtlich gegenüber den eigenen Standardwerten von Windows vertauscht. Jede davon änderst du unter **Einstellungen der Steuerfläche > Gesten**.",
  "docs.using.colFingers": "Finger",
  "docs.using.colGesture": "Geste",
  "docs.using.fingersThree": "Drei",
  "docs.using.fingersFour": "Vier",
  "docs.using.gestureLeftRight": "links / rechts",
  "docs.using.gestureUp": "oben",
  "docs.using.gestureDown": "unten",
  "docs.using.gestureTap": "tippen",
  "docs.using.gestureThreeLeftRight": "Vorheriger / nächster virtueller Desktop",
  "docs.using.gestureThreeUp": "Aufgabenansicht",
  "docs.using.gestureThreeDown": "Desktop anzeigen",
  "docs.using.gestureThreeTap": "Suche",
  "docs.using.gestureFourLeftRight":
    "Den App-Wechsler durchgehen. Alt bleibt gehalten, solange die Finger unten sind",
  "docs.using.gestureFourTap": "Benachrichtigungen",
  "docs.using.dialsHeading": "Die Eckregler",
  "docs.using.dialsP1":
    "Ein Regler ist eine Skala, die am Rand des Bildschirms liegt und sich um die Ecke biegt, entlang der eigenen Rundung des Displays. Der Finger schiebt die Skala unter einem festen Zeiger; im Uhrzeigersinn steigt der Wert überall, wie beim Drehen an einem Knopf. Ein Gleiten über einen kleinen Spielraum hinaus aktiviert ihn; es gibt kein Halten. Solange er aktiv ist, werden die Striche länger, und jede Raste, die vorbeikommt, löst ein haptisches Ticken aus. Ein Tipp ohne Gleiten führt stattdessen die Aktion des Reglers aus.",
  "docs.using.dialsP2":
    "Elf Arten streiten um vier Plätze: Lautstärke, Helligkeit, Spulen, Zoom, App-Wechsler, Bildwiederholrate, Scrollen, Horizontal scrollen, virtuelle Desktops, Browser-Tabs und der Geräte-Regler. Eine Ecke kann auch nichts halten. Unter **Einstellungen der Steuerfläche > Ecken** nimmt jede Ecke mit **Ecken teilen** an jeder der beiden Kanten, die sie verbindet, einen Regler, insgesamt acht Plätze. Der Regler, den eine Ecke schon hatte, bleibt an ihrer Seitenkante, jeder Platz kann jeden Regler nehmen, und das Ausschalten bringt die vier einzelnen Regler so zurück, wie sie waren. Ein Regler zeigt den tatsächlichen Wert des Laptops aus `STATE`-Frames, und Ziehen sendet absolute `SET`-Frames.",
  "docs.using.focusHeading": "Fokussieren und das Touchpad sperren",
  "docs.using.focusP1":
    "Die dritte der vier oberen Schaltflächen ist die Sperre. Ein Tipp blendet die Regler und die Medien aus und lässt das Touchpad. Ein zweiter Tipp innerhalb des Doppeltipp-Fensters sperrt stattdessen das Touchpad und bringt die Regler und die Medien zurück, sodass das Handy in einer Tasche oder unter einer Handfläche liegen kann und nur noch seine Skalen beantwortet. Jeder weitere Tipp bringt die ganze Steuerfläche zurück. Ein gesperrtes Touchpad behält die Sperr-Schaltfläche in voller Tinte gezeichnet, weil eine Steuerfläche, die jeden Fingertipp still verschluckt, wie ein Absturz wirkt und nicht wie ein Modus.",
  "docs.using.focusP2":
    "Der Modus lebt in der Ansicht: Er wird weder gespeichert noch als Einstellung angeboten, denn ein Handy, das still gesperrt wieder hochkäme, wirkte kaputt.",
  "docs.using.shapesHeading": "Formen",
  "docs.using.shapesP1":
    "Halte zwei Finger still auf dem Touchpad, bis die Linie durchgehend wird (ist das haptische Feedback an, fühlst du auch ein Ticken), hebe dann den einen und zeichne mit dem anderen. Unter Einstellungen der Steuerfläche > Formen zeichnest du eine und gibst ihr etwas zum Ausführen. Beim Abheben wird der Strich mit den unter **Einstellungen der Steuerfläche > Formen** gezeichneten Formen verglichen, und die passende wird ausgeführt: eine Laptop-Aktion, ein Makro-Platz oder das Ausblenden der Regler und Medien bzw. das Sperren des Touchpads selbst. Ein Strich, der zu nichts passt, tut nichts, und das ist die richtige Antwort: Die Alternative wäre, dass die nächste Belegung bei einem Gekritzel auslöst.",
  "docs.using.shapesP2":
    "Der Formenmodus aktiviert sich nicht, während du ziehst, und endet, sobald ein zweiter Finger landet, sodass Scrollen, Zusammenziehen und die Wischbewegungen mit drei und vier Fingern unberührt bleiben. Ein Handy ohne gezeichnete Formen verhält sich genau wie vorher.",
  "docs.using.shapesP3":
    "Eine neue Form, die einer vorhandenen zu nah kommt oder zu klein ist, um sie zu unterscheiden, wird abgelehnt: Zeichne eine deutlichere oder eine größere. Eine Form zu löschen bedeutet, dass ihr Zeichnen nicht mehr ausführt, woran sie gebunden war.",
  "docs.using.macrosHeading": "Makro-Schaltflächen",
  "docs.using.macrosP1":
    "Bis zu 1000 Makros, benannt über das Menü im Infobereich oder in der Menüleiste des Laptops, unter Linux auch aus einer Textdatei. Ein Handy mit 5.5 oder neuer lädt sie Seite für Seite. Ein älteres Handy bekommt die ersten 15, denn so viele kann ein Frame benennen: fünfzehn Namen mit sechzehn Bytes und vierzehn Trennern sind 254 der 255 Bytes, die ein `TEXT`-Frame trägt. Ein Makro, das im Windows- oder Mac-Editor gespeichert wird, während das Handy verbunden ist, erscheint sofort. Bis der Laptop seine Liste gesendet hat, ist der Bildschirm leer: Füge Makros über Makros… im Edgepad-Menü des Laptops hinzu (auf einem Mac in der Menüleiste), und sie erscheinen, sobald er die Liste sendet.",
  "docs.using.macrosP2":
    "Der Bildschirm zeigt 2 bis 15 Makros auf einmal, eingestellt mit **Makros pro Seite** in den Makro-Einstellungen (standardmäßig 15). Die übrigen Makros des Laptops, bis zu 1000, gehen auf weiteren Seiten weiter, die du durch seitliches Gleiten eines Fingers erreichst; jede Seite hat dasselbe Raster, und Punkte darunter zeigen, auf welcher Seite du bist. Ein Suchfeld findet ein Makro nach Namen. Makros liegen in der Steuerung. Bei einem Laptop, der nicht auf 5.5 ist, zeigt das Handy die ersten 15.",
  "docs.using.macrosP3":
    "Halte eine Schaltfläche gedrückt, um sie zu heben, und die anderen weichen aus, während du sie an eine neue Stelle innerhalb ihrer eigenen Seite ziehst; lass los, und sie setzt sich. Ein Tipp führt sie weiterhin aus, es gibt keinen eigenen Bearbeitungsmodus, und TalkBack bietet bei jeder Nach vorn und Nach hinten an. Die Reihenfolge bleibt auf dem Handy erhalten, und eine Schaltfläche führt dasselbe Makro aus, wo immer sie steht. Die Schaltflächen sitzen direkt auf dem Hintergrund, mit dem Feedback für Drücken und Fokus, und eine letzte Reihe mit weniger Schaltflächen als die übrigen sitzt unter deren Mitte.",
  "docs.using.macrosP4":
    "Die Makro-Einstellungen können die Apps des Laptops zum Auswählen auflisten, unter Windows, Linux und auf dem Mac, sodass ein Makro vom Handy aus hinzugefügt werden kann. Wählst du eine App, entsteht ein Makro, das sie auf dem Laptop öffnet. Unter Windows muss eine App, die nicht in der Liste steht, zuerst im Startmenü des Laptops hinzugefügt werden; dann lade die Liste neu. Eine App, die schon ein Makro ist, wird als hinzugefügt gezeigt, und ein Laptop, der seinen vollen Satz Makros schon hat, bittet dich, eines zu löschen, bevor du ein weiteres hinzufügst.",
  "docs.using.clipboardHeading": "Zwischenablage teilen",
  "docs.using.clipboardP1":
    "Text und Bilder, die auf dem Laptop kopiert werden, kommen sofort auf dem Handy an. Android lässt Edgepad die Zwischenablage nur lesen, während es auf dem Bildschirm ist; um eine Kopie vom Handy zu senden, geh also nach dem Kopieren zu Edgepad zurück, dann geht sie los; ein Tipp auf die Benachrichtigung von Edgepad tut dasselbe. Auf dem Handy kopieren und auf dem Laptop einfügen, ohne zu Edgepad zurückzukehren, kann nicht funktionieren.",
  "docs.using.clipboardP2":
    "Seit Android 10 kann nur die App auf dem Bildschirm die Zwischenablage lesen, deshalb erreicht eine Kopie aus einer anderen App den Laptop, wenn du zu Edgepad zurückwechselst. Eine Option **An Edgepad teilen** im Teilen-Menü sendet Text oder ein Bild direkt an den aktiven Laptop.",
  "docs.using.clipboardP3":
    "Ein großes Foto wird kleiner gesendet, und eine Kopie aus einem Passwortmanager wird nie gesendet. Nur der Laptop, den du steuerst, teilt, und Handy und Laptop haben jeweils einen Schalter.",
  "docs.using.securityHeading": "Sicherheitsstufen und die PIN",
  "docs.using.securityP1":
    "Eingestellt im Menü im Infobereich oder in der Menüleiste des Laptops unter **Sicherheit…**, nie vom Handy aus. Stufe 1, Nur Vertrauen, die Standardstufe, ist die Frage „NAME vertrauen?“ und nichts weiter. Stufe 2, PIN einmal pro Handy, fragt jedes Handy zusätzlich beim ersten Verbinden nach einer sechsstelligen PIN, und Stufe 3, PIN bei jeder Verbindung, fragt bei jeder Verbindung.",
  "docs.using.securityP2":
    "Das Handy fragt auf seiner eigenen Tastatur, sodass keine Tastatur-App die Ziffern sieht. Es speichert die PIN nie, und der Bildschirm lässt sich nicht aufnehmen. Eine falsche Antwort zeigt die verbleibenden Versuche; nach fünf falschen Antworten lehnt der Laptop dieses Handy 30 Sekunden lang ab, und das verdoppelt sich mit je weiteren fünf, bis zu einer Stunde. Die Zähler liegen im Arbeitsspeicher, deshalb setzt das Beenden der Laptop-App sie zurück, und eine geänderte PIN oder Stufe lässt jedes Handy die PIN neu eingeben.",
  "docs.using.securityP3":
    "Eine vergessene PIN lässt sich nur am Laptop zurücksetzen, mit PIN zurücksetzen und Handys vergessen…, was die PIN entfernt, zu Stufe 1 zurückgeht und jedes vertraute Handy vergisst, sodass jedes erneut „NAME vertrauen?“ gefragt wird. Eine sechsstellige PIN hat nur eine Million Werte, deshalb ist es die Sperre, die das Durchprobieren aufhält. Sie schützt nicht gegen jemanden, der die Einstellungsdatei des Laptops kopieren kann, und der Laptop speichert nur einen Hash der PIN mit Salt.",
  "docs.using.controlsHeading": "Steuerung, Zeichnen, Unterschreiben und Aufnahme",
  "docs.using.controlsP1":
    "**Steuerung** auf der Steuerfläche öffnet ein Popup mit der Überschrift Steuerung, daneben der Stift zum Bearbeiten. Seine obere Reihe ist Steuerung, Tippen, Sperren und Einstellungen. Die Kacheln füllen das Popup: Tastatur, Gamepad, Makros, Zeichnen, Aufnahme, Zwischenablage, Präsentation, Datei senden und Statistiken sowie Entwickler (die KI-Seite), sobald der Entwicklermodus an ist und ein Werkzeug verbunden ist. Ein Laptop zeigt nur, was er kann, deshalb zeigt ein Handy keine Kachel Zeichnen, wenn der Laptop es nicht anbietet, und keine Kachel Aufnahme, wenn er nicht aufnehmen kann. Unter den Kacheln hält eine Reihe Schalter Regler ausblenden, Medien ausblenden, Bei Inaktivität schwarz schalten, Luftmaus und Schwebende Regler. Eine Kachel Energie hält Sperren, Energie sparen, Ruhezustand, Neu starten und Herunterfahren. Der Schalter Bearbeiten zeigt jede Kachel; tippe eine an, um sie auszublenden oder zu zeigen, und halte sie und ziehe sie, um sie zu verschieben. Zurück führt aus der Tastatur, dem Gamepad und aus Aufnahme wieder zur Steuerung.",
  "docs.using.controlsP2":
    "Zeichnen zeichnet auf dem Hauptbildschirm des Laptops, mit dem Handy als absoluter Stift: Eine Berührung landet an derselben Stelle auf dem Laptop, und es funktioniert nur per Berührung. Es hat einen Stift, einen Textmarker, eine Linie, einen Pfeil, ein Rechteck und eine Ellipse in acht Farben oder jeder Farbe, die du wählst, in der Breite und Deckkraft, die du einstellst, dazu Rückgängig und Leeren. Der Schalter Unterschreiben macht dasselbe Feld zu einer Unterschrift: Auf dem Laptop erscheint nichts, nur der Stift wird angeboten, und Unterschrift speichern kopiert ein transparentes PNG in die Zwischenablage und speichert es als `signature-yyyyMMdd-HHmmss.png` in einem Ordner `Edgepad` unter Bilder, nie über einem früheren. Leeren entfernt jeden Strich vom Bildschirm des Laptops und lässt sich nicht rückgängig machen. Der Wechsel zu Unterschreiben verwirft das bisherige Bild, und der Laptop beginnt ein neues Blatt; der Rückwechsel verwirft eine Unterschrift, die nicht gespeichert wurde. Zeichnen funktioniert unter Windows, auf dem Mac und unter Linux; unter Linux ist es ein Versuch.",
  "docs.using.controlsP3":
    "Aufnahme drückt das eigene Tastenkürzel des Laptops für Bildschirmfoto oder Aufzeichnung. Für einen Bereich zeigst du auf eine Ecke, tippst auf Bereich und ziehst dann auf dem Touchpad unter den Schaltflächen zur gegenüberliegenden Ecke; es gibt kein Halten. Bis zu diesem Ziehen senden Tipps unter Windows und Mac nichts, und unter Windows startet Aufzeichnen auf dieselbe Weise. Mit Speichern auf: Handy sendet der Laptop das eben Aufgenommene an das Handy, auf echten Laptops ungeprüft.",
  "docs.using.colLaptop": "Laptop",
  "docs.using.colRegion": "Bereich",
  "docs.using.colWholeScreen": "Ganzer Bildschirm",
  "docs.using.colRecording": "Aufzeichnen",
  "docs.using.captureWindowsRegion": "Win+Umschalt+S",
  "docs.using.captureWindowsScreen": "Druck",
  "docs.using.captureWindowsRecord":
    "Win+Umschalt+R (braucht ein aktuelles Snipping Tool; ungeprüft)",
  "docs.using.captureMacRegion": "Cmd+Umschalt+4",
  "docs.using.captureMacScreen": "Cmd+Umschalt+3",
  "docs.using.captureMacRecord": "Cmd+Umschalt+5",
  "docs.using.captureLinuxRegion": "Druck",
  "docs.using.captureLinuxScreen": "Druck",
  "docs.using.captureLinuxRecord":
    "Strg+Umschalt+Alt+R unter GNOME, Meta+Alt+R unter KDE (ungeprüft)",
  "docs.using.sendFileHeading": "Datei senden",
  "docs.using.sendFileP1":
    "Eine Datei geht in beide Richtungen, ohne Größenlimit über WLAN und USB und bis 2 GB über Bluetooth. Ein Ordner geht mit seinen Unterordnern. Wähle auf dem Handy **Steuerung > Datei senden** oder nutze Androids Teilen. Auf einem Laptop nutze die Zeile Datei senden im Infobereich oder in der Menüleiste; Windows hat außerdem Senden an im Explorer, der Mac hat Öffnen mit und ein Ablegen auf seinem Symbol, und Linux hat `edgepad --send` und einen Eintrag An Handy senden. Mehrere Dateien gehen nacheinander. Das Handy zeigt den Dateinamen, „2 von 5“, einen Balken mit Prozent und Tempo und Abbrechen, dann „N Dateien gesendet“ oder welche Dateien fehlgeschlagen sind, mit Erneut versuchen für diese. Namen werden sicher gemacht, die SHA-256 wird geprüft, eine unterbrochene Übertragung wird fortgesetzt, und pro Richtung geht eine Datei auf einmal. Über WLAN oder USB nutzen die Bytes einen zweiten Socket, der sich nur mit einem bereits verbundenen Handy verbinden kann.",
  "docs.using.presenterHeading": "Präsentation und Laserzeiger",
  "docs.using.presenterP1":
    "**Steuerung > Präsentation** hat Weiter und Vorherige Folie, und die Lautstärketasten wechseln die Folie, solange der Bildschirm offen ist. Das Laserfeld ist immer zu sehen. Der Laserzeiger zeichnet einen hellen roten Punkt mit einem Leuchten auf dem Laptop (Windows, Mac, Linux); nichts bleibt zurück, und der Laptop löscht den Punkt, wenn die Verbindung abbricht. **Einstellungen > Präsentation** enthält Lasergröße (drei Stufen) und Spur anzeigen, einen Schweif, der über 250 ms schmaler wird.",
  "docs.using.historyStatsHeading": "Zwischenablageverlauf und Statistiken",
  "docs.using.historyStatsP1":
    "**Steuerung > Zwischenablage** listet die letzten Kopien vom Laptop und vom Handy auf, jede mit ihrer Herkunft und damit, wie lange sie her ist. Tippe eine an, um sie erneut zu senden; eine leere Liste sagt Noch nichts kopiert. Unter Windows öffnet **Win+Alt+V** (oder Zwischenablageverlauf im Infobereich) eine Leiste mit den letzten Kopien, die neueste zuerst: Klick oder Eingabe fügt in die App ein, in der du warst, Strg+Eingabe sendet sie an das Handy, Esc schließt. Sie hält nur Text, 25 Einträge, im Arbeitsspeicher, und nur solange Zwischenablage teilen an ist.",
  "docs.using.historyStatsP2":
    "**Steuerung > Statistiken** ist eine Seite, mit einer Geräteliste zum Ausklappen für deine Laptops und dieses Handy. Sie zeigt Geräteinfo, Prozessor, Grafik, Arbeitsspeicher, Datenträger, den Akku sowie Download- und Upload-Geschwindigkeiten. Tempo testen daneben führt nur dann einen Geschwindigkeitstest aus, wenn du darauf tippst, begrenzt auf 25 MB herunter und 10 MB hoch, und zeigt das Ergebnis darunter. Schalte Systemstatistiken im Fenster Integrationen des Laptops ein. Einen Wert, den ein Laptop nicht liefern kann, zeigt ein Strich, und keine Seite zeigt einen WLAN-Namen.",
  "docs.using.overlaysHeading": "Overlays, Luftmaus und mehr",
  "docs.using.overlaysP1":
    "**Overlays** (Uhr, Statistiken, Netzwerk, Aktuelle Wiedergabe, die Medientasten und KI-Nutzung, sobald verbunden) liegen hinter dem Touchpad und nehmen nie eine Berührung an: Einstellungen der Steuerfläche > Anzeige > Overlays. Im Layout Overlays hältst du eines gedrückt und lässt los, um seine Größe, seinen Stil (64 insgesamt) und die Teile, die es zeigt, zu ändern. **Luftmaus** bewegt den Mauszeiger, während du das Handy neigst und ein Finger auf dem Touchpad liegt, in jedem Griff, und stoppt, wenn der Finger abhebt. **Schwebende Regler** zeichnen die Regler über anderen Apps und brauchen Androids Berechtigung zum Zeichnen über anderen Apps und Im Hintergrund verbunden bleiben. **App-Profile** wechseln Regler und Gesten mit der App, die auf dem Laptop im Vordergrund ist; sie sind standardmäßig an und funktionieren unter Windows, Mac und Linux unter X11. **Automatisch** bei Profilen folgt der Art der App im Vordergrund (Medien, Timeline oder Browser), und deine eigenen Profile gewinnen. Der Laptop sendet nur die Art, nie einen Fenstertitel. Die Steuerung hat eigene Einstellungen für Symbolgröße, Beschriftungen und Steuerelemente pro Seite. Die **Kachel in den Schnelleinstellungen** und die Wiedergabe/Pause- und Lautstärketasten der Benachrichtigung von Im Hintergrund verbunden bleiben sind auf dem Handy. **Laptop-Benachrichtigungen** sind aus, bis beide Seiten sie einschalten, und funktionieren nur unter Linux.",
  "docs.using.aiHeading": "Für Entwickler: der KI-Bildschirm",
  "docs.using.aiP1":
    "Er ist aus, bis du im Fenster **Integrationen…** des Laptops ein KI-Werkzeug verbindest (im Infobereich oder über den Eintrag in der Menüleiste des Macs), das nummerierte Schritte für Claude Code, Codex, Gemini CLI und OpenCode hat. Danach erscheint seine Kachel in der Steuerung. Der KI-Bildschirm listet Nutzungsgrenzen (Claude Code und Codex), Ausgaben für heute, 7 Tage und 30 Tage und die Kontextnutzung jeder offenen Sitzung von Claude Code, Codex, Gemini CLI oder OpenCode auf. Freigabeanfragen lassen sich über ein Blatt beantworten, das über jedem Bildschirm liegt; ohne Antwort in 30 Sekunden oder bei jedem Fehler bleibt die Frage im Terminal.",
  "docs.using.dataHeading": "Was Edgepad verwendet",
  "docs.using.dataP1":
    "Eine Seite, die jede Berechtigung auflistet, die die Apps anfragen, und jedes Ziel im Netzwerk, jeweils mit seinem Zweck. Das Handy verlinkt sie beim ersten Öffnen und aus **Einstellungen > Info und Updates**; derselbe Inhalt steht in `docs/DATA-AND-PERMISSIONS.md`. Neu in 5.5.0: Benachrichtigungen des Handys erreichen den Laptop nur, wenn auf beiden Seiten der Schalter an ist, werden live angezeigt und nie gespeichert oder protokolliert, und nutzen Androids Benachrichtigungszugriff. Die Hardwareadresse des Laptops geht nur über WLAN oder USB an das Handy, nur solange die Aufweck-Option des Laptops an ist, und wird gelöscht, wenn du den Laptop vergisst. Automatisches Sperren sendet einen einzelnen Wert: an oder aus. Die Spracheingabe nutzt die eigene Erkennung deines Handys, die Audio an ihren Anbieter senden kann; Edgepad hat keine Mikrofonberechtigung. Der Tastaturmodus über Bluetooth fragt nach Geräte in der Nähe (sichtbar), und was du tippst, geht nur an das Gerät, das du gekoppelt hast. Die Store-Version hat kein Update-Programm und keine der beiden Installationsberechtigungen. Neu in 6.0.0: Klicks und Eingaben im Fenster, das den Telefonbildschirm auf einem Windows-Laptop zeigt, erreichen das Telefon nur, solange „Vom Laptop steuern“ eingeschaltet ist, und werden nie protokolliert. **Vom Laptop steuern** braucht außerdem den Schalter unter Bedienungshilfen von Android und ist aus, bis du es einschaltest. Es tippt, scrollt und schreibt nur, solange der Laptop den Bildschirm des Handys zeigt. Unter Android 10 bis 12 darf es Fensterinhalte lesen, liest davon aber nur das Textfeld, in das du schreibst, und das Tippen in Passwortfelder funktioniert dort nicht; ab Android 13 liest es keine Fensterinhalte.",
} satisfies Record<keyof typeof en, string>;

export default using;
