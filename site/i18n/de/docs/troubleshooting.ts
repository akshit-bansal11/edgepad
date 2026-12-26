import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Hier starten",
  "docs.troubleshooting.title": "Fehlerbehebung",
  "docs.troubleshooting.lede":
    "Das Handy sagt, warum eine Verbindung fehlgeschlagen ist. Finde seine Meldung unten; Ursache und Lösung stehen in derselben Zeile.",
  "docs.troubleshooting.colSays": "Das sagt das Handy",
  "docs.troubleshooting.colFix": "Was es bedeutet und was du tun kannst",
  "docs.troubleshooting.hungUpSays": "Der Laptop hat vor dem Handshake aufgelegt.",
  "docs.troubleshooting.hungUpFix":
    "Schau auf den Laptop: Antworte mit „Vertrauen“, wenn er nach diesem Handy fragt, und aktualisiere Edgepad dort, wenn es älter ist als die App auf dem Handy. Wenn gerade ein anderes Handy den Laptop übernommen hat, versuch es in 30 Sekunden erneut.",
  "docs.troubleshooting.refusedSays": "Der Laptop hat die Verbindung nicht angenommen.",
  "docs.troubleshooting.refusedFix":
    "Prüfe, ob Edgepad auf dem Laptop läuft und ob sein Bluetooth oder seine WLAN- und USB-Verbindungen an sind. Wenn ein Laptop über Bluetooth weiterhin fehlschlägt, entferne die Kopplung sowohl auf dem Handy als auch auf dem Laptop und koppel die beiden dann erneut.",
  "docs.troubleshooting.noAnswerSays":
    "Der Laptop hat die Verbindung angenommen und nie geantwortet.",
  "docs.troubleshooting.noAnswerFix":
    "Prüfe, ob Edgepad dort läuft, und versuch es dann erneut.",
  "docs.troubleshooting.unrecognisedSays": "Der Laptop hat dieses Handy nicht erkannt.",
  "docs.troubleshooting.unrecognisedFix":
    "Wähle auf dem Handy „Erneut koppeln“, um mit einem neuen Code zu koppeln.",
  "docs.troubleshooting.unprovenSays":
    "Ein Gerät hat als dieser Laptop geantwortet, konnte es aber nicht beweisen.",
  "docs.troubleshooting.unprovenFix": "Prüfe, ob das Handy im richtigen Netzwerk ist.",
  "docs.troubleshooting.pairingFailedSays": "Die Kopplung wurde nicht abgeschlossen.",
  "docs.troubleshooting.pairingFailedFix":
    "Der Code wurde nicht rechtzeitig oder nicht richtig auf dem Laptop eingegeben. Tippe auf den Laptop, um es mit einem neuen Code erneut zu versuchen.",
  "docs.troubleshooting.pairingPausedSays":
    "Der Laptop koppelt gerade ein anderes Handy oder hat die Kopplung pausiert.",
  "docs.troubleshooting.pairingPausedFix":
    "Nach falschen Codes pausiert sie. Versuch es in ein paar Minuten erneut.",
  "docs.troubleshooting.tooManyPinsSays": "Zu viele falsche PINs.",
  "docs.troubleshooting.tooManyPinsFix":
    "Warte die angezeigte Zeit ab; die Sperre beginnt bei 30 Sekunden und wächst. Eine vergessene PIN wird auf dem Laptop unter „Sicherheit…“ zurückgesetzt.",
  "docs.troubleshooting.unpairedSays":
    "Dieser Laptop ist nicht mehr mit diesem Handy gekoppelt.",
  "docs.troubleshooting.unpairedFix":
    "Koppel ihn in den Bluetooth-Einstellungen des Handys erneut.",
  "docs.troubleshooting.noLaptopsSays": "Keine Laptops gefunden.",
  "docs.troubleshooting.noLaptopsFix":
    "Öffne Edgepad auf dem Laptop im selben WLAN, oder verbinde dich per USB und schalte USB-Tethering ein. Oder schalte Bluetooth ein und koppel ihn.",
  "docs.troubleshooting.mismatchHeading": "Beide Hälften aus einer Version",
  "docs.troubleshooting.mismatchP":
    "Wenn der Laptop älter ist, sagt das Handy: „Edgepad auf LAPTOP ist älter als diese App. Aktualisiere Edgepad auf dem Laptop.“ Wenn das Handy älter ist, sagt es: „Diese App ist älter als Edgepad auf LAPTOP. Aktualisiere diese App unter Einstellungen > Info und Updates.“ Das Menü des Laptops bezeichnet die ältere Hälfte auf dieselbe Weise. Beide Hälften müssen aus derselben Version stammen.",
  "docs.troubleshooting.gamepadHeading": "Das Gamepad sagt Tastaturmodus",
  "docs.troubleshooting.gamepadP":
    "Der Laptop hat keinen virtuellen Controller, deshalb sendet das Gamepad stattdessen Tastaturtasten. Unter Windows installiere ViGEmBus (siehe oben unter Windows); der Gamepad-Bildschirm sagt, welcher der drei Gründe es war. Die Mac- und Linux-Apps haben keinen virtuellen Controller.",
  "docs.troubleshooting.macInputHeading": "Eingabe bewirkt auf einem Mac nichts",
  "docs.troubleshooting.macInputP":
    "Wähle **Edgepad erlauben, diesen Mac zu steuern …** im Menü in der Menüleiste und aktiviere Edgepad im Bereich, der sich öffnet. Nach jedem Update behandelt macOS Edgepad als neue App, erteile die Berechtigung also erneut, und beende Edgepad dann und öffne es neu.",
  "docs.troubleshooting.removeHeading": "Edgepad entfernen",
  "docs.troubleshooting.removeWindows":
    "**Windows:** schalte **Mit Windows starten** aus, wähle **Edgepad beenden** und lösche dann die .exe. Die Einstellungen bleiben in `%LOCALAPPDATA%\\Edgepad`, bis du diesen Ordner löschst.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, installiert:** Deinstalliere Edgepad unter **Einstellungen > Apps > Installierte Apps**. Deine Einstellungen bleiben erhalten.",
  "docs.troubleshooting.removeMac":
    "**Mac:** schalte **Bei der Anmeldung starten** aus, beende Edgepad über die Menüleiste und lösche `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. Die Einstellungen bleiben in `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Handy:** deinstalliere Edgepad wie jede andere App.",
  "docs.troubleshooting.forgetHeading": "Einen Laptop vergessen oder Handys",
  "docs.troubleshooting.forgetP":
    "Auf dem Handy entfernt **Vergessen** bei einem Laptop ihn aus der Liste und löscht seinen Kopplungscode; Androids eigene Bluetooth-Kopplung bleibt, entferne also auch sie in den Bluetooth-Einstellungen. Auf dem Laptop listet **Sicherheit…** die vertrauten Handys auf, jedes mit **Vergessen**, und hat **Alle vergessen…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
