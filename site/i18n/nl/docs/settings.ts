import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Begin hier",
  "docs.settings.title": "Instellingen",
  "docs.settings.lede":
    "Eén SharedPreferences-bestand bevat het allemaal. Posities van regelaars en de gebarenkaart worden opgeslagen op enum-naam, zodat het hernummeren van een actie nooit stilzwijgend een hoek opnieuw toewijst.",
  "docs.settings.intro":
    "De telefoon heeft één scherm Instellingen met zoekfunctie, en alle instellingen. Het tandwiel op het touchpad en in Bediening opent het; het tandwiel op een ander scherm opent de eigen pagina van dat scherm, als die er is. De groepen zijn Verbinding, Touchpad en regelaars, Schermen en hulpmiddelen, Uiterlijk en gevoel, en Help. Overlays heeft een eigen regel, als eerste onder Uiterlijk en gevoel.",
  "docs.settings.cardSurfaceTitle": "Touchpad en regelaars",
  "docs.settings.cardSurfaceBody":
    "Gebaren (wat één stilgehouden vinger doet, de indeling voor drie en vier vingers, Vormen, aanwijzer- en scrollsnelheid, natuurlijk scrollen), Regelaars (Hoeken en Gesplitste hoeken, Gevoel van regelaars, Regelaars verbergen, Zwevende regelaars) en App-profielen.",
  "docs.settings.cardControlsTitle": "Schermen en hulpmiddelen",
  "docs.settings.cardControlsBody":
    "Bediening (pictogramgrootte, labels, tegels per pagina), Toetsenbord, de indelingseditor van de gamepad, Macro’s (hoeveel per pagina, pictogrammen en labels, toevoegen uit de apps van de laptop), Vastleggen en annoteren, en Presenter.",
  "docs.settings.cardSystemTitle": "Verbinding, Uiterlijk en gevoel, Help",
  "docs.settings.cardSystemBody":
    "Verbinding bevat je laptops en Delen (klembord, meldingen, camera, bediening vanaf de laptop, beeldsnelheid). Uiterlijk en gevoel bevat Overlays, weergave (thema, oriëntatie, taal, achtergrond) en toegankelijkheid. Help bevat de gids, de Ontwikkelaarsmodus en Over Edgepad, met updates.",
  "docs.settings.themeP":
    "Vanaf Android 12 wordt het thema toegepast via de nachtmodus per app van het systeem, met `UiModeManager.setApplicationNightMode`; Edgepad onthoudt ook of je Systeem, Donker of Licht koos. De posities van de mediaonderdelen worden opgeslagen als delen van de breedte en hoogte van het vlak, zodat een staande indeling liggend haar vorm houdt.",
  "docs.settings.orientationP":
    "Stand is een schakelaar (staand of liggend), geen vrije rotatie. Sinds 4.0.0 geldt dit voor elk scherm behalve het toetsenbord, de gamepad en de editor van de gamepad, die altijd liggend staan. Van 3.0.0 tot dan toe gold dit alleen voor het bedieningsvlak en de twee canvassen die ervoor invallen: de editor voor de media-indeling en het vormcanvas; elk ander scherm volgde de telefoon.",
  "docs.settings.devicesHeading": "Apparaten en verbinding",
  "docs.settings.devicesP1":
    "Onthouden laptops verbinden zodra Edgepad opent. Verbinding verbreken stopt dat totdat je opnieuw op de laptop tikt; als er niets is onthouden, tik je op een laptop om te verbinden. Je kunt meerdere laptops tegelijk verbinden. De actieve laptop is degene die door de bediening wordt aangestuurd; tik op **Actief maken** om te wisselen. Verbind eerst met een laptop om de bediening te openen.",
  "docs.settings.devicesP2":
    "**Automatisch opnieuw verbinden** verbindt onthouden laptops zodra Edgepad opent en probeert het opnieuw als een verbinding wegvalt. **Op de achtergrond verbonden blijven** houdt je laptops verbonden terwijl Edgepad is geminimaliseerd, met een melding om de verbinding te verbreken; de laptops blijven verbonden als je de app verlaat, en je verbreekt de verbinding vanuit die melding. Dit staat standaard aan. Staat het uit, dan verbreken ze kort nadat je de app verlaat de verbinding en kunnen bestandsoverdrachten mislukken.",
  "docs.settings.devicesP3":
    "Als een laptop niet meer antwoordt, meldt de telefoon dat hij buiten bereik is; elke bediening wordt gepauzeerd en niets wat je indrukt komt in een wachtrij. De telefoon toont bij welke nieuwe poging hij is. Nadat hij het opgeeft, controleer je of de laptop wakker is en Edgepad actief is, of ga je naar Apparaten.",
  "docs.settings.devicesP4":
    "Als er een Wi-Fi- of USB-koppelcode op de telefoon staat, typ je die in Edgepad op die laptop; daar opent een venster, en zo niet, open dan het menu van Edgepad op de laptop. Als de laptop zei dat de code fout was, tik je op **Ze komen niet overeen**: mogelijk antwoordt een ander apparaat namens de laptop.",
  "docs.settings.devicesP5":
    "De telefoon-app bijwerken vanuit Instellingen downloadt de update en herstart Edgepad, waardoor de verbinding met je laptops wordt verbroken; Android kan om bevestiging vragen. Werk bij een grote uitgave ook Edgepad op de laptop bij naar dezelfde versie. Als Android de update blokkeert, sta Edgepad dan in de Android-instellingen toe om updates te installeren en probeer het opnieuw.",
  "docs.settings.filesHeading": "Waar de laptop dingen bewaart",
  "docs.settings.filesTitle": "Laptopbestanden",
  "docs.settings.filesCaption":
    "Het logboek staat ook in het menu van het meldingsgebied, onder Logboek openen.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   de Bluetooth-adressen van de vertrouwde telefoons, één per regel
%LOCALAPPDATA%\\Edgepad\\edgepad.log         verbindingen, weigeringen, weggevallen frames
                                           en invoerbatches die Windows heeft geweigerd
~/Library/Application Support/Edgepad/trusted-phone.txt   hetzelfde, op een Mac
~/Library/Logs/Edgepad/edgepad.log                        het logboek, op een Mac
~/.config/edgepad/trusted-phone.txt                       hetzelfde, op Linux
~/.local/share/Edgepad/edgepad.log                        het logboek, op Linux`,
} satisfies Record<keyof typeof en, string>;

export default settings;
