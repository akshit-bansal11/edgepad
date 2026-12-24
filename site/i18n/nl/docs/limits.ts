import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Naslag",
  "docs.limits.title": "Bekende beperkingen",
  "docs.limits.lede":
    "Wat niet is gebouwd, wat niet is gecontroleerd en wat een bewuste afweging is. Niets hier is weggelaten omdat het ongemakkelijk is.",
  "docs.limits.kindNotBuilt": "niet gebouwd",
  "docs.limits.kindUnverified": "niet gecontroleerd",
  "docs.limits.kindAccepted": "geaccepteerd",
  "docs.limits.rttTitle": "Heen-en-terugtijden zijn gemeten op één paar apparaten",
  "docs.limits.rttBody":
    "Op 17 december 2026 toonde de eigen uitlezing van de app ongeveer 8 ms via USB, 15 ms via Wi-Fi en 36 ms via Bluetooth, tussen één Android 13-telefoon en één Windows-laptop. Dat is één bericht heen en terug, niet de tijd van een aanraking tot het bewegen van de aanwijzer, en andere apparaten zullen verschillen.",
  "docs.limits.feelTitle": "De gevoelsconstanten zijn eerste schattingen",
  "docs.limits.feelBody":
    "Aanwijzerversterking, scrolleenheden per dp, stapgroottes voor zoomen en wisselen in TrackpadRecognizer; basiseenheden per dp, eenheden per stap en de grootte van het haptische streepje in Dial; de schaalgroottes en raakdieptes in ControlSurface; de dode zone van de stick in PadAxis. Ze zijn op gevoel afgesteld in plaats van gemeten, dus verwacht dat je de gevoeligheidsinstellingen naar smaak moet aanpassen.",
  "docs.limits.shapesTitle":
    "Geen enkele echte lijn is beoordeeld tegen de vormdrempels",
  "docs.limits.shapesBody":
    "MIN_SCORE en MIN_MARGIN in Shapes bepalen hoe dichtbij dichtbij genoeg is en met hoeveel de beste match de nummer twee moet verslaan voordat hij afgaat. Beide zijn ongemeten schattingen, net als elke andere gevoelsconstante hier, en het zijn de twee getallen die de moeite waard zijn om aan te passen als vormen te snel of juist niet snel genoeg reageren.",
  "docs.limits.vigemArchivedTitle":
    "ViGEmBus is gearchiveerd en wordt niet onderhouden",
  "docs.limits.vigemArchivedBody":
    "De virtuele controller is een ondertekende kerneldriver van derden die de auteur in november 2023 heeft gearchiveerd; hij krijgt geen updates meer. Hij blijft ondertekend, installeert en werkt vandaag nog, en niets aan Edgepad kan dat veranderen. Edgepad levert hem niet mee en installeert hem niet, werkt zonder, en geeft op het gamepadscherm aan in welke van de twee modi hij staat. Een Windows-uitgave die de driver niet langer accepteert zou de controller meenemen en de toetsenbordmodus overlaten.",
  "docs.limits.vigemReconnectTitle":
    "Een tijdens een sessie geïnstalleerde ViGEmBus wordt pas na opnieuw verbinden opgemerkt",
  "docs.limits.vigemReconnectBody":
    "De driver wordt één keer per verbinding gezocht en het antwoord wordt bewaard, omdat de telefoon PAD_ATTACH stuurt telkens wanneer het gamepadscherm opent en een ontbrekende driver opnieuw proberen een controle en een logregel per druk zou opleveren. De prijs is één keer opnieuw verbinden na een installatie waar je toch al naar kijkt.",
  "docs.limits.layout2xTitle":
    "Een gamepad-indeling die in 2.x is opgeslagen wordt geweigerd, niet gemigreerd",
  "docs.limits.layout2xBody":
    "Een 2.x-indeling bevat geen controllertoewijzingen om te migreren, dus migreren zou misleidend zijn; de eerste ingebouwde indeling, nu een echte controller, neemt die plaats in. Gesleepte posities gaan eenmalig verloren. De oude sleutel voor één indeling wordt bij het bijwerken nog eenmaal gelezen, zodat een indeling die al in de 3.0-codering staat het eerste item in de bibliotheek wordt in plaats van te verdwijnen.",
  "docs.limits.overlayTitle": "Overlaymodus is niet gebouwd",
  "docs.limits.overlayBody":
    "Een modus die alleen de regelaars tekent over wat er op het scherm staat, draaiend gehouden door een voorgrondservice, is gepland maar bestaat niet. In de overlaymodus kan niets worden teruggeëist van de eigen gebaren van Android, dus hoeksleeps kunnen worden gekaapt door het assistentgebaar of het meldingenpaneel.",
  "docs.limits.backlightTitle": "Geen regelaar voor toetsenbordverlichting",
  "docs.limits.backlightBody":
    "Er is om gevraagd. Windows heeft geen algemene API voor de toetsenbordverlichting van een laptop: die loopt via de eigen driver en software van de fabrikant. Windows Dynamic Lighting dekt alleen compatibele RGB-apparaten, en of het toetsenbord van een bepaalde laptop daarbij hoort is niet gecontroleerd. Opengelaten in plaats van gegokt.",
  "docs.limits.backGestureTitle":
    "Het teruggebaar van Android wint een deel van de rand",
  "docs.limits.backGestureBody":
    "Voor elke regelaar wordt uitsluiting van het teruggebaar aangevraagd, maar Android staat maximaal 200 dp per verticale rand toe en de onderrand kan helemaal niet worden opgeëist. Bij sommige indelingen verliest een deel van een schaal het van het teruggebaar bij gebarennavigatie. Volledig scherm kan het verzachten; niet getest.",
  "docs.limits.seekingTitle": "Spoelen hangt af van de speler",
  "docs.limits.seekingBody":
    "De mediapositie wordt gelezen uit de systeemmediabediening van Windows en spoelen gebruikt TryChangePlaybackPositionAsync, wat wordt genegeerd als de speler het niet toestaat. Browsers verschillen per site.",
  "docs.limits.backgroundTabTitle":
    "Een browsertabblad op de achtergrond houdt de naam van de browser",
  "docs.limits.backgroundTabBody":
    "Alleen het voorste tabblad bepaalt de venstertitel, dus een stream die op een achtergrondtabblad speelt wordt als de browser gemeld. Een verpakte app wordt in plaats daarvan op zijn eigen id herkend.",
  "docs.limits.elevatedTitle": "SendInput bereikt geen vensters met verhoogde rechten",
  "docs.limits.elevatedBody":
    "Een venster met verhoogde rechten, een UAC-melding of het beveiligde bureaublad weigert geïnjecteerde invoer stilzwijgend. Dat is Windows dat ze beschermt. De weigeringen worden per sessie één keer geteld en gelogd.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe is niet code-ondertekend",
  "docs.limits.unsignedExeBody":
    "SmartScreen waarschuwt bij elke download. Acceptabel voor een klein publiek; het is het grootste afhaakpunt als er ooit veel bezoekers naartoe gaan.",
  "docs.limits.macAdHocTitle": "De Mac-app is ad hoc ondertekend en niet genotariseerd",
  "docs.limits.macAdHocBody":
    "Het project heeft geen Apple Developer ID, dus macOS weigert de app bij de eerste keer openen totdat je Toch openen kiest, en behandelt elke nieuwe versie als een andere app, zodat de toestemming voor invoerbediening na elke update opnieuw moet worden gegeven. Controleer de zip aan de hand van SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle": "De Mac-app is niet op een echte Mac uitgevoerd",
  "docs.limits.macHardwareBody":
    "Hij is gecompileerd en met unittests getest in CI. Niets wat Bluetooth, invoerinjectie, audio of het scherm raakt is op echte hardware uitgeprobeerd, en er is nog geen nu aan het spelen, waarde-uitlezing of virtuele controller.",
  "docs.limits.linuxHardwareTitle":
    "De Linux-app is niet werkend gezien op een Linux-laptop",
  "docs.limits.linuxHardwareBody":
    "De app is gebouwd en met unittests getest in CI. Niets wat BlueZ, uinput, de geluidsserver, het meldingsgebied of de annotatie-overlay raakt, is werkend gezien op een Linux-laptop. De sneltoetsen voor taakweergave, bureaublad weergeven, zoeken, meldingen en wisselen van bureaublad zijn per desktop gekozen voor GNOME en KDE en uit het hoofd opgeschreven; een andere desktop negeert ze, en op Wayland werkt annoteren naar beste vermogen omdat de compositor het verzoek om altijd bovenaan te blijven kan negeren. docs/LINUX.md somt elk niet-gecontroleerd punt op.",
  "docs.limits.artifactSizesTitle": "Bestandsgroottes",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe is ongeveer 58,5 MB als gecomprimeerd enkel bestand, tegenover ruwweg 143 MB ongecomprimeerd. Edgepad.apk is ongeveer 2,3 MB met R8 uit, vooral de standaardbibliotheek van Kotlin. Aandachtspunten, geen defecten.",
  "docs.limits.notGoalsTitle": "Geen doelen",
  "docs.limits.notGoalsBody":
    "Geen account, geen server, geen telemetrie en geen webimplementatie: Edgepad verschijnt als native apps via GitHub Releases en er valt niets te hosten. De standaard Bluetooth-verbinding reikt niet tot een andere kamer of het internet en is daar ook niet voor bedoeld; de optionele Wi-Fi-verbinding blijft op het lokale netwerk.",
} satisfies Record<keyof typeof en, string>;

export default limits;
