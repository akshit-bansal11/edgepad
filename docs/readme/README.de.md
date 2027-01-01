<h1 align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="../../assets/brand/edgepad/edgepad-wordmark-dark.svg"><img src="../../assets/brand/edgepad/edgepad-wordmark-light.svg" width="360" alt="Edgepad"></picture></h1>

<p align="center">Mach aus einem Android-Handy ein Touchpad, eine Medienfernbedienung und ein Steuerfeld für einen Windows-, Mac- oder Linux-Laptop, über Bluetooth oder auf Wunsch auch über WLAN oder USB.</p>

<p align="center">
<a href="https://github.com/akshit-bansal11/edgepad/actions/workflows/ci.yml"><img src="https://github.com/akshit-bansal11/edgepad/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
<a href="https://github.com/akshit-bansal11/edgepad/releases/latest"><img src="https://img.shields.io/github/v/release/akshit-bansal11/edgepad" alt="Neueste Version"></a>
<a href="https://github.com/akshit-bansal11/edgepad/releases"><img src="https://img.shields.io/github/downloads/akshit-bansal11/edgepad/total" alt="Downloads insgesamt"></a>
<a href="https://github.com/akshit-bansal11/edgepad/stargazers"><img src="https://img.shields.io/github/stars/akshit-bansal11/edgepad?style=flat" alt="Sterne"></a>
<a href="../../LICENSE"><img src="https://img.shields.io/github/license/akshit-bansal11/edgepad" alt="Lizenz"></a>
<a href="https://github.com/akshit-bansal11/edgepad/commits/main"><img src="https://img.shields.io/github/last-commit/akshit-bansal11/edgepad" alt="Letzter Commit"></a>
<img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Windows%20%C2%B7%20macOS%20%C2%B7%20Linux-informational" alt="Plattformen: Android, Windows, macOS, Linux">
<a href="https://getedgepad.com/docs"><img src="https://img.shields.io/badge/docs-getedgepad.com-black" alt="Dokumentation"></a>
<a href="https://discord.gg/3TmAEYzX5"><img src="https://img.shields.io/badge/Discord-Join%20our%20server-5865F2?logo=discord&logoColor=white" alt="Unserem Discord beitreten"></a>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.ar.md">العربية</a> · <a href="README.de.md">Deutsch</a> · <a href="README.es.md">Español</a> · <a href="README.fr.md">Français</a> · <a href="README.hi.md">हिन्दी</a> · <a href="README.it.md">Italiano</a> · <a href="README.ja.md">日本語</a> · <a href="README.ko.md">한국어</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.pl.md">Polski</a> · <a href="README.pt-BR.md">Português (Brasil)</a> · <a href="README.ru.md">Русский</a> · <a href="README.tr.md">Türkçe</a> · <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">Mit KI-Hilfe übersetzt. Die englische README ist die aktuellste Fassung, und Korrekturen sind willkommen: siehe <a href="../../CONTRIBUTING.md">CONTRIBUTING.md</a>.</p>

<p align="center"><a href="https://getedgepad.com/#demo"><img src="../../assets/demo-poster.jpg" width="880" alt="Die Edgepad-Demo: ein Handy als Touchpad, Regler und Steuerung für einen Laptop. Auf der Website ansehen."></a></p>

## Warum Edgepad

Edgepad ist für Momente gedacht, in denen der Laptop am anderen Ende des Raums steht statt direkt vor dir: am Fernseher angeschlossen, im Dock auf einem Schreibtisch, an dem du gerade nicht sitzt, oder irgendwo, wo kein Maus-Dongle hinreicht. Die Alternativen sind Fernbedienungs-Apps, die nur Medientasten senden, oder Remote-Desktop-Apps, die für eine Lautstärkeänderung ein Konto und einen Umweg über das Netz verlangen. Edgepad ist nichts davon: Es kann den Laptop-Bildschirm auf dem Handy zeigen, wenn du darum bittest, und alles andere funktioniert auch ohne. Handy und Laptop koppeln sich einmal wie ein Headset und sprechen danach direkt miteinander: ohne Konto, ohne Dienst dazwischen und über Bluetooth ganz ohne WLAN. Der Preis dafür liegt in Bluetooth selbst: Beide Geräte brauchen es, und seine Reichweite ist kurz. WLAN- und USB-Verbindungen sind optional, standardmäßig aus und nutzen einen einmaligen Kopplungscode. Bildschirme und Kameras brauchen eine davon.

> [!WARNING]
> **Mac und Linux befinden sich noch in der Testphase. Nutzung auf eigene Gefahr.** Die Windows-App wurde auf einem echten Laptop getestet; die Mac-App wurde in CI kompiliert und mit Unit-Tests geprüft, und die Linux-App wurde noch nicht im Einsatz auf einem Linux-Laptop beobachtet. Rechne mit rauen Kanten und melde, was dir auffällt.

## Funktionen

- **Die Steuerfläche:** Eckskalen · Touchpad und Gesten · Medien · Live-Status
- **Steuerung:** Tastatur und Text eingeben · Gamepad · Makros · Zeichnen und Unterschreiben · Aufnahme
- **Teilen:** Geteilte Zwischenablage · Zwischenablage-Verlauf · Teilen > Edgepad · Dateien senden · Direkte Updates
- **Präsentieren und Bewegen:** Presenter und Laserpointer · Luftmaus · Schwebende Regler · App-Profile · Zwei Gamepads
- **Bildschirme und Kameras:** Laptop-Bildschirm auf dem Handy · Handy-Bildschirm auf dem Laptop · Handy als Webcam · Laptop-Kamera auf dem Handy
- **Auf dem Handy:** Statistiken · Touchpad-Widgets · Ein/Aus · Schnelleinstellungen-Kachel · Laptop-Benachrichtigungen
- **Für Entwickler (optional, erst nach Verbindung aktiv):** Entwicklerbildschirm
- **Und außerdem:** 15 Sprachen · Was Edgepad verwendet · Sicherheitsstufen · Hell oder dunkel, Hoch- oder Querformat

<details>
<summary><b>Alle Funktionen</b></summary>

**Die Steuerfläche**

- **Eckskalen.** In jeder Ecke sitzt ein Regler in Form einer Skala, die um die Rundung läuft: Lautstärke, Helligkeit, Spulen, Zoom, App-Wechsler, Bildwiederholrate, Scrollen, Desktops, Browser-Tabs oder der Regler „Laptop wechseln“. Mit geteilten Ecken hat jede Ecke zwei Regler.
- **Touchpad und Gesten.** Ein Finger bewegt den Mauszeiger und klickt, zwei scrollen und zoomen, drei und vier führen Aktionen aus, die du selbst festlegst. Halte einen Finger still, um zu ziehen; halte zwei still und zeichne dann eine Form, um eine Aktion oder ein Makro auszulösen.
- **Medien.** Der aktuelle Titel, die abspielende App und die Position, dazu Zurück, Wiedergabe/Pause und Weiter.
- **Live-Status.** Die Regler zeigen die echte Lautstärke, Stummschaltung, Helligkeit und Wiedergabeposition des Laptops.

**Steuerung**

- **Tastatur und Text eingeben.** Eine vollständige Bildschirmtastatur sowie ein Feld „Text eingeben“ (über die Tastatur oder direkt über eine Taste auf der Steuerfläche), das getippten, diktierten oder eingefügten Text an den Laptop schickt.
- **Gamepad.** Ein virtueller Xbox-Controller mit analogen Sticks und Triggern, sofern ein Treiber vorhanden ist, sonst mit Tastendrücken; eigene Layouts speicherst du pro Spiel.
- **Makros.** Tasten, die auf dem Laptop ein Programm, eine Datei, einen Ordner oder eine Webadresse öffnen.
- **Zeichnen und Unterschreiben.** Das Handy als absoluter Stift direkt auf dem Laptop-Bildschirm oder als Unterschriftenfeld.
- **Aufnahme.** Bereichs-Screenshot, ganzer Bildschirm und Bildschirmaufzeichnung, auf Wunsch direkt auf dem Handy gespeichert.

**Bildschirme und Kameras** (über WLAN oder USB)

- **Der Laptop-Bildschirm auf dem Handy.** Ansehen und antippen, von einem Windows- oder Mac-Laptop oder Linux unter X11. Ein gesperrter Laptop wird nie gezeigt.
- **Der Handy-Bildschirm auf einem Windows-Laptop.** Android fragt jedes Mal. Die Steuerung vom Laptop aus ist aus, bis du sie einschaltest.
- **Das Handy als Webcam** (Windows 10 und 11). Wähle Edgepad Camera in Zoom, Meet, Teams oder OBS. Die Windows-Kamera-App zeigt sie nur unter Windows 11.
- **Die Kamera des Windows-Laptops auf dem Handy.** Aus, bis du sie auf dem Laptop erlaubst.

**Teilen**

- **Geteilte Zwischenablage.** Auf dem Laptop kopierter Text und kopierte Bilder landen auf dem Handy; was du auf dem Handy kopierst, wird gesendet, sobald du zu Edgepad zurückkehrst.
- **Zwischenablage-Verlauf.** Unter Steuerung > Zwischenablage stehen die letzten Kopien von Laptop und Handy; tippe eine an, um sie erneut zu senden. Unter Windows öffnet Win+Alt+V denselben Verlauf als Fenster.
- **Teilen > Edgepad.** Sende einen Text oder ein Bild aus einer beliebigen Android-App nach einer Bestätigung, die den Laptop beim Namen nennt.
- **Dateien senden.** Übertrage eine oder mehrere Dateien oder einen ganzen Ordner in beide Richtungen: Steuerung > Datei senden auf dem Handy, im Infobereich oder in der Menüleiste auf dem Laptop. Ohne Größenlimit über WLAN und USB, bis 2 GB über Bluetooth. Per SHA-256 geprüft, und unterbrochene Übertragungen werden fortgesetzt.
- **Direkte Updates.** Handy- und Laptop-App aktualisieren sich selbst aus einem signierten Release. Siehe [docs/UPDATES.md](../UPDATES.md).

**Präsentieren und Bewegen**

- **Presenter und Laserpointer.** Nächste und vorherige Folie, Folienwechsel über die Lautstärketasten und ein Laserpunkt auf dem Laptop-Bildschirm, der keine Spuren hinterlässt.
- **Luftmaus.** Neige das Handy, um den Mauszeiger zu bewegen, solange ein Finger auf dem Touchpad liegt.
- **Schwebende Regler.** Die Regler über anderen Apps, mit der Android-Berechtigung zum Zeichnen über anderen Apps.
- **App-Profile.** Regler und Gesten wechseln automatisch mit der App im Vordergrund auf dem Laptop. Standardmäßig an. Windows, Mac und Linux unter X11.
- **Zwei Gamepads** (Windows und Linux). Ein zweites vertrautes Handy wird zum zweiten Gamepad und zu nichts sonst. Standardmäßig aus.

**Auf dem Handy**

- **Statistiken.** Steuerung > Statistiken zeigt je eine Seite für jeden Laptop und für das Handy, mit der Schaltfläche „Tempo testen“ neben den Netzwerkgeschwindigkeiten.
- **Touchpad-Widgets.** Uhr, Systemwerte und Netzwerk hinter dem Touchpad.
- **Ein/Aus.** Sperre den Laptop, versetze ihn in Standby oder Ruhezustand, starte ihn neu oder fahre ihn herunter, direkt über das Popup „Steuerung“. Neustart und Herunterfahren warten 60 Sekunden und lassen sich auf dem Handy oder Laptop abbrechen. Jeder Laptop zeigt nur, was er unterstützt.
- **Schnelleinstellungen-Kachel** sowie Tasten für Wiedergabe/Pause und Lautstärke in der Benachrichtigung für die aktive Verbindung.
- **Laptop-Benachrichtigungen.** Von einem Windows- oder Linux-Laptop. Standardmäßig aus.

**Für Entwickler (optional, erst nach Verbindung aktiv)**

- **Entwicklerbildschirm.** Limits, Ausgaben und Sitzungen für Claude Code, Codex, Gemini CLI und OpenCode, mit Freigaben direkt vom Handy. Siehe [Optionale Extras](#optionale-extras).

**Und außerdem**

- **15 Sprachen** auf dem Handy und in der Windows-App; Mac- und Linux-App folgen der Systemsprache in 14 Sprachen.
- **Was Edgepad verwendet.** Eine Übersicht mit jeder Berechtigung und jedem Netzwerkziel, erreichbar beim ersten Öffnen auf dem Handy sowie unter Einstellungen > Über und Updates.
- **Sicherheitsstufen.** Dem Handy einmal vertrauen oder eine sechsstellige PIN einmal pro Handy oder bei jeder Verbindung abfragen.
- **Hell oder dunkel, Hoch- oder Querformat,** dazu eine Anleitung beim ersten Start.

Alle Einzelheiten stehen im [Benutzerhandbuch](../USER-GUIDE.md).

</details>

<details>
<summary><b>Setup des Entwicklers</b></summary>

Der Schreibtisch, an dem Edgepad entsteht. Das Handy steht in der Halterung über der Tastatur und zeigt Lautstärke, den laufenden Titel, die Auslastung des Laptops, seine Netzwerkgeschwindigkeit und KI-Nutzungslimits auf einem Bildschirm.

<p align="center">
<img src="../../site/public/setup-desk.jpg" width="100%" alt="Ein dunkler Schreibtisch mit Monitor, Laptop, Tastatur und Maus. Ein Handy mit Edgepad steht in der Halterung über der Tastatur.">
<img src="../../site/public/setup-phone.jpg" width="40%" alt="Das Handy in Nahaufnahme mit den Eckreglern von Edgepad, Uhr, Nutzungsringen, Netzwerkgeschwindigkeit, CPU- und Speicherringen sowie Medientasten.">
<img src="../../site/public/setup-screen.jpg" width="59%" alt="Ein Screenshot desselben Edgepad-Bildschirms: Lautstärke 35, Zoom-, Apps- und Tabs-Regler in den Ecken und ein laufender Titel in der Mitte.">
</p>

</details>

## Belege

**▶ [Canal WINchester: "MEU CELULAR AGORA CONTROLA TUDO NO MEU PC!"](https://www.youtube.com/watch?v=WMgWtFNndXM)** (YouTube, auf Portugiesisch)

> For years I looked for a way to sync the clipboard between my phone and my laptop over Bluetooth, and never found one I was happy with — until Edgepad. It treats the Bluetooth link as a first-class part of the product, and the features built on top of it are inventive, genuinely useful, and put together in a way that feels coherent and looks good. It went far beyond what I expected.
>
> ★★★★★ 5/5 — [@HaujetZhao](https://github.com/HaujetZhao), a daily user ([source](https://github.com/akshit-bansal11/edgepad/issues/63#issuecomment-6854915197))

> Thanks, this is a good app. My laptop keyboard died and this is now the only way I can use my PC, so I'm in it every day. I was going to make my own app for copying between my phone and PC. Luckily I don't have to. You are way better than Unified Remote.
>
> — Nitesh ([@nitesh28688](https://github.com/nitesh28688)), a daily user

Gemessen am 24. Dezember 2026 mit einem Samsung Galaxy M42 5G (Android 13) und einem Windows-11-Laptop, Testversion 5.6.1, Handy im 2,4-GHz-WLAN.

| | USB | WLAN | Bluetooth |
| --- | --- | --- | --- |
| Antwortzeit hin und zurück, Median (Spanne) | 7 ms (6-7) | ~11 ms (5-27) | 33 ms (29-44) |
| Neu verbinden nach einem Tippen | unter 0,5 s | unter 0,5 s | etwa 0,5 s |

Die Handy-App öffnet sich in etwa 0,22 s und belegte verbunden 51-65 MB Arbeitsspeicher. Ein Handy und ein Laptop, deine Werte werden also abweichen.

**Vorgestellt auf:** [Aura++](https://auraplusplus.com/projects/edgepad) · [ScrollLaunch](https://www.scrolllaunch.com/products/edgepad?ref=badge)

## Installation

Lade beide Apps aus dem [neuesten Release](https://github.com/akshit-bansal11/edgepad/releases/latest) unter **Assets** herunter. Jede Datei trägt die Versionsnummer im Namen. **Installiere Handy- und Laptop-App aus demselben Release:** Weichen die Protokollversionen voneinander ab, lehnen sich beide beim Handshake gegenseitig ab und weisen darauf hin.

| Gerät | Voraussetzung | Download | Hinweis |
| --- | --- | --- | --- |
| Handy | Android 10 oder neuer | `Edgepad-<version>.apk` | Installation aus dieser Quelle erlauben. Spätere Releases installieren sich darüber, und die App kann sie selbst herunterladen. |
| Windows-Laptop | Windows 10 Version 2004 oder neuer, 64-Bit | `Edgepad-<version>-setup.exe` | Installationsprogramm, ohne Administratorrechte. `Edgepad-<version>.exe` ist dieselbe App als eine portable Datei. Nicht code-signiert, daher fragt SmartScreen: **Weitere Informationen**, dann **Trotzdem ausführen**. |
| Mac-Laptop | macOS 13 oder neuer | `Edgepad-<version>-mac.zip` | Apple Silicon und Intel. Ad-hoc-signiert, nicht notarisiert: **Dennoch öffnen** in den Systemeinstellungen. In der Testphase. |
| Linux-Laptop | 64-Bit, BlueZ, systemd-logind | `Edgepad-<version>-linux-x64.tar.gz`, oder `-linux-arm64.tar.gz` auf einem ARM-Laptop | `install.sh` als root ausführen, dann einmal ab- und wieder anmelden. In der Testphase; der arm64-Build wurde noch auf keinem Gerät ausgeführt. |

Zu jedem Release gehört auch `SHA256SUMS.txt`. Mit `gh attestation verify <file> --repo akshit-bansal11/edgepad` kannst du prüfen, dass eine Datei vom Release-Workflow dieses Repositorys gebaut wurde. GitHub führt diese Art der Bestätigung als SLSA Build Level 2 Provenance; der Release-Workflow prüft sie vor der Veröffentlichung. Die vollständigen Schritte für jede Plattform, den optionalen ViGEmBus-Gamepad-Treiber und die Linux-Voraussetzungen findest du im [Benutzerhandbuch](../USER-GUIDE.md#install).

## Richtlinie zur Codesignierung

Die Windows-Versionen sind noch nicht codesigniert. Edgepad bewirbt sich bei der SignPath Foundation um ein kostenloses Zertifikat.

[Richtlinie zur Codesignierung](../CODE-SIGNING.md): was signiert wird, wer es freigibt und wie du ein Problem meldest.

## Schnellstart

1. Installiere die Handy-App und eine Laptop-App aus demselben Release (siehe oben) und starte die Laptop-App. Sie sitzt im Infobereich der Taskleiste oder auf einem Mac in der Menüleiste.
2. Kopple Handy und Laptop einmal in den Bluetooth-Einstellungen des Laptops und bestätige den Code auf beiden Geräten.
3. Öffne Edgepad auf dem Handy und tippe auf den Laptop.
4. Beim ersten Mal fragt der Laptop **Diesem Handy vertrauen?**. Wähle dort **Vertrauen**.
5. Nutze die Ecken und das Touchpad. Das Handy merkt sich den Laptop und verbindet sich beim Öffnen der App erneut.

Mehr zum Verbinden, zu WLAN und USB sowie dazu, was hilft, wenn der Laptop das Handy ignoriert, steht im [Benutzerhandbuch](../USER-GUIDE.md).

<details>
<summary><b>So funktioniert es</b></summary>

Das Handy erkennt Gesten und sendet kleine semantische Frames (Mauszeiger bewegen, Taste drücken, Aktion 3 ausführen, Regler 0 auf 55 setzen). Der Laptop hält die Tabelle, was jede Aktion bewirkt, führt sie mit den eigenen APIs der Plattform aus und meldet den Zustand zurück, damit die Regler echte Werte anzeigen. Standardmäßig läuft die Verbindung über Bluetooth Classic RFCOMM zwischen zwei bereits gekoppelten Geräten; die optionale WLAN- oder USB-Verbindung ist verschlüsselt und startet mit einem einmaligen Kopplungscode.

```mermaid
flowchart LR
  subgraph Phone["Android phone app"]
    Surface["Control surface: gestures, dials, keyboard, gamepad"]
    Link["LaptopLink: reader and writer threads"]
    Surface --> Link
  end

  Link <-->|"Bluetooth RFCOMM, default"| Server
  Link <-.->|"Wi-Fi or USB, encrypted, after a one-time pairing code"| Server

  subgraph Laptop["Laptop app"]
    Server["Session: frame codec and dispatcher"]
    Server --> Parts["Input injection, media, volume and brightness, clipboard, macros, capture"]
    Core["Shared core, C#: protocol, handshake, trust and PIN, dispatcher, macros, strokes"]
  end

  Win["Windows app: WinForms tray, SendInput, Core Audio, ViGEmBus"] --> Core
  Lin["Linux app: Avalonia tray, BlueZ, uinput"] --> Core
  Mac["Mac app in Swift: AppKit menu bar, IOBluetooth, CGEvent, its own copy of the core"]
  Server -.- Win
  Server -.- Lin
  Server -.- Mac
```

Eine erste Kopplung und Verbindung über Bluetooth. Vertrauen kommt vor der PIN, und die PIN-Abfrage läuft nur, wenn die Sicherheitsstufe des Laptops sie verlangt.

```mermaid
sequenceDiagram
  actor Owner
  participant Phone as Phone app
  participant Laptop as Laptop app

  Owner->>Phone: Pair once in the laptop's Bluetooth settings
  Phone->>Laptop: Connect over RFCOMM, paired devices only
  Phone->>Laptop: HELLO with magic EDGP and protocol version
  Laptop->>Laptop: Version check and lock-out check
  alt version differs
    Laptop-->>Phone: HELLO_ACK with the laptop's version, then close
  else same version
    Laptop->>Owner: Trust this phone?
    Owner->>Laptop: Trust
    opt security level 2 first time, or level 3 every connection
      Laptop->>Phone: PIN_REQUEST with attempts left
      Phone->>Laptop: PIN_ANSWER with six digits
    end
    Laptop-->>Phone: HELLO_ACK
    Laptop-->>Phone: STATE snapshot: volume, microphone, brightness, media
  end
  Phone->>Laptop: MOVE, SCROLL, ACTION, KEY and other frames
  Laptop-->>Phone: STATE changes as they happen
```

Weiterlesen: [docs/ARCHITECTURE.md](../ARCHITECTURE.md) beschreibt die Apps, ihre Threads und das Vertrauensmodell, [docs/PROTOCOL.md](../PROTOCOL.md) das Übertragungsformat, und mehr steht in der [Online-Dokumentation](https://getedgepad.com/docs).

</details>

<a id="optionale-extras"></a>

<details>
<summary><b>Optionale Extras</b></summary>

Edgepad kann alles oben Genannte ohne diese Extras. Sie sind optional, und jedes einzelne bleibt aus, bis du es einschaltest. Öffne in der Laptop-App das Menü und wähle **Integrationen…**. Es wird nicht vorausgesetzt, dass irgendetwas installiert ist.

- **Touchpad-Widgets.** Uhr, Systemwerte und Netzwerk (sowie KI-Nutzung, sobald Claude Code oder Codex verbunden ist), gezeichnet hinter dem Touchpad. Im Layout-Editor lassen sie sich verschieben.
- **Statistiken.** Prozessor, Arbeitsspeicher, Datenträger und Netzwerk des Laptops unter Steuerung > Statistiken auf dem Handy. Schalte im Fenster „Integrationen“ die System-Statistiken ein.

Für Entwickler gibt es außerdem einen Entwicklerbildschirm. Er taucht in der Steuerung auf dem Handy erst auf, wenn du auf dem Laptop ein KI-Tool verbindest, und jede Kachel in Steuerung lässt sich über **Bearbeiten** ausblenden.

- **KI-Tools.** Claude Code, Codex, Gemini CLI und OpenCode. Bestätige ihre Anfragen vom Handy aus und sieh dir ihre Sitzungen an. Nutzungslimits werden nur für Claude Code und Codex angezeigt. Vorausgesetzt werden Claude Code, Codex 0.159 oder neuer, Gemini CLI oder OpenCode. Sonst muss nichts installiert werden: Die Hooks führen die Edgepad-App selbst aus, und die App liest die Claude-Ausgaben aus den eigenen Transkripten von Claude Code.

Was den Laptop verlässt:

- Der Geschwindigkeitstest, aber nur, wenn du auf dem Handy unter Statistiken auf „Tempo testen“ tippst.
- Die Update-Prüfung: Die Laptop-App fragt github.com beim Start und danach einmal täglich nach der neuesten Version, außer du schaltest **Täglich nach Updates suchen** aus. Ein Update, das du wählst, wird von dort geladen.
- Bei einem Makro, das eine Webadresse öffnet, lädt der Laptop das Symbol dieser Website aus dem Netz.
- Sonst nichts. Es gibt keinen Server und keine Telemetrie. Jedes Ziel ist in [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md) aufgeführt.

Was der Laptop lokal liest:

- Claude-Code-Transkripte, um Tokens zu zählen.
- Die `sessions`-Dateien von Codex für Status, Tokens und Limits. Die Datei `auth.json` von Codex wird nie geöffnet.

Dollarbeträge sind Schätzungen auf Basis der API-Listenpreise, und die Bildschirme weisen darauf hin. Bei einem Modell ohne veröffentlichten Preis wird „mindestens“ angezeigt.

Codex muss dem Edgepad-Plugin vertrauen, bevor seine Freigaben funktionieren. Das geschieht in Codex selbst, nicht in Edgepad. Gib in der Codex-CLI `/hooks` ein und vertraue Edgepad. In der Codex-Desktop-App gehst du zu Settings > Hooks > Review hooks. Das Fenster „Integrationen“ wartet, bis das erste Ereignis eintrifft.

Öffne das Fenster „Integrationen“ über das Symbol im Infobereich > **Integrationen…** unter Windows und Linux oder über das Menüleisten-Symbol > **Integrationen…** unter macOS. Die KI-Kachel erscheint in der Steuerung des Handys erst, nachdem du hier etwas verbunden hast.

Claude Code verbinden:

1. Installiere Claude Code auf diesem Computer, falls noch nicht geschehen: https://claude.com/claude-code
2. Klicke auf **Verbinden**. Edgepad fügt sein Plugin zu Claude Code hinzu.
3. Starte offene Claude-Code-Sitzungen neu oder gib dort `/reload-plugins` ein.
4. Schalte auf dem Handy Einstellungen › Entwicklermodus ein und öffne dann Steuerung › Entwickler.

Codex verbinden:

1. Installiere Codex auf diesem Computer, falls noch nicht geschehen: https://developers.openai.com/codex
2. Klicke auf **Verbinden**. Edgepad fügt sein Plugin zu Codex hinzu.
3. Gib in Codex `/hooks` ein und vertraue Edgepad. In der Codex-App: Settings > Hooks > Review hooks.
4. Schalte auf dem Handy Einstellungen › Entwicklermodus ein und öffne dann Steuerung › Entwickler. Der Bildschirm erscheint, sobald Codex sein erstes Ereignis sendet.

Nach einem Edgepad-Update, das die Hooks des Plugins ändert, überspringt Codex sie, bis du ihnen erneut vertraust. Edgepad zeigt dann eine Benachrichtigung: Gib in Codex `/hooks` ein und vertraue Edgepad erneut.

Gemini CLI verbinden:

1. Installiere Gemini CLI auf diesem Computer, falls noch nicht geschehen.
2. Klicke auf **Verbinden**. Edgepad trägt seine Hooks in deine Gemini-CLI-Einstellungen ein.
3. Starte offene Gemini-CLI-Sitzungen neu.

OpenCode verbinden:

1. Installiere OpenCode auf diesem Computer, falls noch nicht geschehen.
2. Klicke auf **Verbinden**. Edgepad legt sein Plugin im OpenCode-Plugin-Ordner ab.
3. Starte offene OpenCode-Sitzungen neu.

Bevor du Edgepad deinstallierst, klicke im Fenster „Integrationen“ für jedes KI-Tool auf **Trennen**. Sonst bleibt in jedem Tool ein Eintrag zurück.

</details>

<details>
<summary><b>Entwicklung</b></summary>

Für die Handy-App brauchst du JDK 17 und das Android SDK, für Windows und Linux das in `global.json` festgelegte .NET SDK, für die Mac-App einen Mac mit Xcode, für die Website Node 26.15.1 oder neuer und für die Prüfungen PowerShell 7. Installiere nur, was der Bereich braucht, den du änderst. Ein einziger Befehl prüft alles, was lokal laufen kann:

```powershell
pwsh scripts/check.ps1                  # formats in place, then checks everything
pwsh scripts/check.ps1 -Ci              # what CI runs: fails on unformatted code instead of fixing it
```

Releases werden vom Maintainer gebaut und veröffentlicht; [CHANGELOG.md](../../CHANGELOG.md) listet die Änderungen jeder Version auf.

</details>

## Dokumentation

- [docs/USER-GUIDE.md](../USER-GUIDE.md)
- [docs/ARCHITECTURE.md](../ARCHITECTURE.md)
- [docs/PROTOCOL.md](../PROTOCOL.md)
- [docs/DEVELOPING.md](../DEVELOPING.md)
- [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md)
- [getedgepad.com/docs](https://getedgepad.com/docs)

## Sicherheit

Nur ein Handy, das mit dem Laptop gekoppelt ist, kann sich verbinden, und nur ein Handy, für das du **Vertrauen** wählst, wird zugelassen. Jedes vertraute Handy hat volle Tastaturkontrolle über den Laptop, außer es ist auf Spieler 2 (nur Gamepad) beschränkt, vertraue also nur deinem eigenen. Eine optionale PIN, die ausschließlich auf dem Laptop festgelegt wird, fügt eine Sperre gegen Raten hinzu. Es gibt keinen Server, kein Konto und keine Telemetrie. Jede Berechtigung, jeder Datenfluss und jeder Internet-Host ist in [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md) aufgeführt. Die Grenzen und bekannten Einschränkungen stehen in [SECURITY.md](../../SECURITY.md) (Sicherheitslücken bitte privat melden, wie dort beschrieben); die Sicherheitsstufen und die PIN sind im [Benutzerhandbuch](../USER-GUIDE.md#security-levels-and-the-pin) erklärt.

## Mitwirken

- **Ein Fehler oder ein Wunsch für Edgepad:** [öffne ein Issue](https://github.com/akshit-bansal11/edgepad/issues/new/choose). Die Vorlagen für Fehlerberichte und Funktionswünsche fragen genau das ab, was nötig ist, um darauf einzugehen. Öffne vor allem bei allem, was größer ist als eine kleine Fehlerbehebung, zuerst ein Issue, damit wir das Design besprechen können, bevor Code entsteht.
- **Eine Sicherheitslücke:** melde sie privat, wie in [SECURITY.md](../../SECURITY.md) beschrieben, nicht in einem öffentlichen Issue.
- **Unangemessenes Verhalten:** Hier gilt für alle der [Verhaltenskodex](../../CODE_OF_CONDUCT.md), in dem auch steht, wie du einen Verstoß privat meldest.

Die Struktur des Repositorys, die Prüfungen pro App, wie du alles lokal startest und was die Tests abdecken, findest du in [docs/DEVELOPING.md](../DEVELOPING.md); wie du eine Änderung einreichst, steht in [CONTRIBUTING.md](../../CONTRIBUTING.md).

## Unterstützung

Edgepad ist kostenlos und bleibt kostenlos. Wenn es dir nützlich ist und du das mit einem kleinen Betrag zeigen möchtest, gibt es drei Wege:

- **[Ko-fi](https://ko-fi.com/akshit_bansal11)**, von überall aus.
- **[PayPal](https://paypal.me/AkshitBansal141)**, von überall aus.
- **UPI**, aus jeder UPI-App in Indien: `artistbansal2004@okaxis`

Ein Stern, ein Fehlerbericht oder eine Empfehlung hilft genauso sehr. Fragen, Ideen und Setups sind auf dem [Discord-Server](https://discord.gg/3TmAEYzX5) willkommen, alles andere per E-Mail an [support@getedgepad.com](mailto:support@getedgepad.com).

## Lizenz

[MIT](../../LICENSE).

## Danksagung

- Danke an [@HaujetZhao](https://github.com/HaujetZhao) für die Anregung zu den Übersetzungen ([#63](https://github.com/akshit-bansal11/edgepad/issues/63)) und für „Text eingeben“ auf der Steuerfläche ([#65](https://github.com/akshit-bansal11/edgepad/issues/65)), beides so klar beschrieben, dass es sich direkt umsetzen ließ, sowie für die Bewertung oben.

<details>
<summary><b>Lizenzen Dritter und Marken</b></summary>

- Die Symbole der Handy-App sind eigene Entwürfe für Edgepad (24-px-Raster, Strichstärke 1,5, runde Linienenden). Die Symbole der Desktop-Apps stammen von [Lucide](https://lucide.dev), ISC licence; die wenigen, die von Feather kommen, stehen unter MIT. Die Desktop-Apps zeichnen die originalen Pfade von Lucide, und der Lizenztext liegt in der exe neben den Symbolen. Die APK enthält ihn ebenfalls als `assets/licenses/Lucide-LICENSE.txt`, weil die Musiknote im App-Logo weiterhin von Lucide stammt.
- Die Schriftart ist [Lato](https://www.latofonts.com) von Łukasz Dziedzic unter der SIL Open Font License 1.1. Beide Apps bündeln sie, und ihre Lizenz liegt in der APK als `assets/licenses/Lato-OFL.txt` sowie in der exe neben den Schriften. Die Website setzt Code außerdem in [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) unter derselben Lizenz.
- Die Logos der Mediaplayer (Spotify, Netflix, YouTube und die übrigen, in `android/app/src/main/res/raw`) sind Marken ihrer jeweiligen Inhaber. Das Handy zeigt eines davon nur, um anzugeben, welche App auf dem Laptop abspielt; das bedeutet weder eine Empfehlung durch die Inhaber noch eine Verbindung zu ihnen. Die SVG-Dateien wurden vom Maintainer bereitgestellt und unverändert dargestellt.
- Die Windows-App nutzt [NAudio](https://github.com/naudio/NAudio) (MIT), `System.Management` und [Nefarius.ViGEm.Client](https://github.com/nefarius/ViGEm.NET) (MIT); die Linux-App nutzt [Avalonia](https://avaloniaui.net), Avalonia.Desktop und Avalonia.Themes.Fluent (12.2.1, MIT) sowie Tmds.DBus.Protocol (0.95.2, MIT), wobei jede Lizenz aus der nuspec des Pakets gelesen wird; Avalonia bringt außerdem SkiaSharp (3.119.4) und HarfBuzzSharp (8.3.1.3) mit ihren `NativeAssets.Linux`-Paketen (MIT) mit, deren native Bibliotheken in die Linux-App gebündelt sind und Skia, HarfBuzz, FreeType, libpng, zlib und weiteren Code unter eigenen Lizenzen einkompilieren, die in der jeweiligen `THIRD-PARTY-NOTICES.txt` dieser Pakete aufgeführt sind; die Handy-App nutzt [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (Apache 2.0), [ZXing](https://github.com/zxing/zxing) core sowie AndroidX CameraX und Transition (alle Apache 2.0); die Windows- und die Linux-App zeichnen den Kopplungs-QR-Code mit [QRCoder](https://github.com/codebude/QRCoder) (MIT). Die Hinweise aller Pakete, die jede Desktop-App bündelt, sowie der .NET-Laufzeit werden beim Build von `scripts/notices.sh` geschrieben: eingebettet in die exe als `THIRD-PARTY-NOTICES.txt` und im Linux-Archiv unter `licenses/`. [ViGEmBus](https://github.com/nefarius/ViGEmBus) (BSD 3-Clause) wird separat installiert und nicht mit Edgepad ausgeliefert.

</details>

<details>
<summary><b>Sterneverlauf</b></summary>

[![Sterneverlauf-Diagramm](https://api.star-history.com/svg?repos=akshit-bansal11/edgepad&type=Date)](https://star-history.com/#akshit-bansal11/edgepad&Date)

</details>
