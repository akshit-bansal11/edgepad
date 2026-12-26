import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Begin hier",
  "docs.troubleshooting.title": "Problemen oplossen",
  "docs.troubleshooting.lede":
    "De telefoon zegt waarom een verbinding mislukte. Zoek de melding hieronder op; de oorzaak en de oplossing staan op dezelfde rij.",
  "docs.troubleshooting.colSays": "De telefoon zegt",
  "docs.troubleshooting.colFix": "Wat het betekent, en wat je moet doen",
  "docs.troubleshooting.hungUpSays": "De laptop heeft opgehangen vóór de handshake.",
  "docs.troubleshooting.hungUpFix":
    "Kijk op de laptop: beantwoord Vertrouwen als hij vraagt naar deze telefoon, en werk Edgepad daar bij als die ouder is dan de telefoon-app. Als een andere telefoon zojuist de laptop heeft overgenomen, probeer het over 30 seconden opnieuw.",
  "docs.troubleshooting.refusedSays": "De laptop heeft de verbinding niet aangenomen.",
  "docs.troubleshooting.refusedFix":
    "Controleer of Edgepad actief is op de laptop en of Bluetooth, of de Wi-Fi- en USB-verbindingen, aan staan. Als een Bluetooth-laptop nog steeds faalt, verwijder dan de koppeling op zowel de telefoon als de laptop en koppel ze opnieuw.",
  "docs.troubleshooting.noAnswerSays":
    "De laptop nam de verbinding aan, maar antwoordde niet.",
  "docs.troubleshooting.noAnswerFix":
    "Controleer of Edgepad daar actief is en probeer het opnieuw.",
  "docs.troubleshooting.unrecognisedSays": "De laptop herkende deze telefoon niet.",
  "docs.troubleshooting.unrecognisedFix":
    "Kies Opnieuw koppelen op de telefoon om met een nieuwe code te koppelen.",
  "docs.troubleshooting.unprovenSays":
    "Een apparaat antwoordde als deze laptop, maar kon dat niet bewijzen.",
  "docs.troubleshooting.unprovenFix":
    "Controleer of de telefoon op het juiste netwerk zit.",
  "docs.troubleshooting.pairingFailedSays": "Koppelen is niet voltooid.",
  "docs.troubleshooting.pairingFailedFix":
    "De code is niet op tijd of niet juist op de laptop ingetypt. Tik op de laptop om het opnieuw te proberen met een nieuwe code.",
  "docs.troubleshooting.pairingPausedSays":
    "De laptop koppelt een andere telefoon of heeft koppelen gepauzeerd.",
  "docs.troubleshooting.pairingPausedFix":
    "Het koppelen pauzeert na foute codes. Probeer het over een paar minuten opnieuw.",
  "docs.troubleshooting.tooManyPinsSays": "Te veel foute pincodes.",
  "docs.troubleshooting.tooManyPinsFix":
    "Wacht de getoonde tijd af; de blokkering begint bij 30 seconden en loopt op. Een vergeten pincode reset je op de laptop, onder Beveiliging…",
  "docs.troubleshooting.unpairedSays":
    "Die laptop is niet meer met deze telefoon gekoppeld.",
  "docs.troubleshooting.unpairedFix":
    "Koppel de laptop opnieuw in de Bluetooth-instellingen van de telefoon.",
  "docs.troubleshooting.noLaptopsSays": "Geen laptops gevonden.",
  "docs.troubleshooting.noLaptopsFix":
    "Open Edgepad op de laptop op dezelfde Wi-Fi, of verbind via USB en zet USB-tethering aan. Of zet Bluetooth aan en koppel hem.",
  "docs.troubleshooting.mismatchHeading": "Beide helften uit dezelfde uitgave",
  "docs.troubleshooting.mismatchP":
    "Als de laptop ouder is, zegt de telefoon “Edgepad op LAPTOP is ouder dan deze app. Werk Edgepad op de laptop bij.” Als de telefoon ouder is, zegt hij “Deze app is ouder dan Edgepad op LAPTOP. Werk deze app bij in Instellingen > Over en updates.” Het menu van de laptop noemt de oudere helft op dezelfde manier. Beide helften moeten uit dezelfde uitgave komen.",
  "docs.troubleshooting.gamepadHeading": "De gamepad zegt toetsenbordmodus",
  "docs.troubleshooting.gamepadP":
    "De laptop heeft geen virtuele controller, dus stuurt de pad in plaats daarvan toetsenbordtoetsen. Installeer op Windows ViGEmBus (zie Windows hierboven); het gamepadscherm geeft aan welke van de drie redenen het was. De Mac- en Linux-apps hebben geen virtuele controller.",
  "docs.troubleshooting.macInputHeading": "Invoer doet niets op een Mac",
  "docs.troubleshooting.macInputP":
    "Kies **Edgepad toestaan deze Mac te bedienen…** in het menubalkmenu en schakel Edgepad in het venster in dat opent. Na elke update behandelt macOS Edgepad als een nieuwe app, dus geef de toestemming opnieuw, sluit Edgepad daarna af en open de app opnieuw.",
  "docs.troubleshooting.removeHeading": "Edgepad verwijderen",
  "docs.troubleshooting.removeWindows":
    "**Windows:** zet **Starten met Windows** uit, kies **Edgepad afsluiten** en verwijder het .exe-bestand. Instellingen blijven staan in `%LOCALAPPDATA%\\Edgepad` totdat je die map verwijdert.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, geïnstalleerd:** verwijder Edgepad via **Instellingen > Apps > Geïnstalleerde apps**. Je instellingen blijven bewaard.",
  "docs.troubleshooting.removeMac":
    "**Mac:** zet **Starten bij inloggen** uit, sluit Edgepad af via de menubalk en verwijder `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. Instellingen blijven staan in `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Telefoon:** verwijder Edgepad zoals elke andere app.",
  "docs.troubleshooting.forgetHeading": "Eén laptop of telefoons vergeten",
  "docs.troubleshooting.forgetP":
    "Op de telefoon verwijdert **Vergeten** bij een laptop die uit de lijst en wist de koppelcode; de eigen Bluetooth-koppeling van Android blijft bestaan, dus verwijder die ook in de Bluetooth-instellingen. Op de laptop toont **Beveiliging…** de vertrouwde telefoons, elk met **Vergeten**, en heeft het venster **Alles vergeten…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
