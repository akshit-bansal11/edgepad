import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Begin hier",
  "docs.settings.title": "Instellingen",
  "docs.settings.lede":
    "Eén SharedPreferences-bestand bevat het allemaal. Posities van regelaars en de gebarenkaart worden opgeslagen op enum-naam, zodat het hernummeren van een actie nooit stilzwijgend een hoek opnieuw toewijst.",
  "docs.settings.intro":
    "Elk scherm heeft zijn eigen instellingen achter zijn eigen tandwiel, en de instellingen van een functie staan alleen daar. Sinds 4.0.0 is het oude ene instellingenoverzicht op die manier opgesplitst. Het scherm Instellingen van de telefoon is verdeeld in secties, in deze volgorde: Bedieningsvlak, Toetsenbord, Gamepad, Macro’s, Presentator, Vastleggen en annoteren, Klembord en bestanden, Ontwikkelaar, Apparaten en verbinding, Weergave van de app, Taal, Help, en Over en updates. Vastleggen en annoteren bevat ook de penkleur, -dikte en -dekking.",
  "docs.settings.cardSurfaceTitle": "Instellingen voor bedieningsvlak",
  "docs.settings.cardSurfaceBody":
    "Via het tandwiel op het bedieningsvlak: Touchpad (snelheid van aanwijzer en scrollen, natuurlijk scrollen, de toewijzing voor drie en vier vingers en de hints op het scherm, die standaard uit staan), Vormen (tekenen, toewijzen, verwijderen), Eén vinger vasthouden, Regelaars (Hoeken en Hoeken splitsen, App-profielen, Gevoel van regelaars (schuifgevoeligheid, gedeeld of per soort regelaar, lengte en hoogte, haptische tikken, vastklikken op ronde getallen, met een live voorbeeld), Regelaars verbergen en Zwevende draaiknoppen) en Weergave (Overlays, en Achtergrond: kleur van bediening, een kleur, verloop of afbeelding achter het vlak, en een raster, puntjes of ruitjes eroverheen).",
  "docs.settings.cardControlsTitle": "Toetsenbord, gamepad en macro’s",
  "docs.settings.cardControlsBody":
    "Elk heeft een eigen tandwiel met alles wat bij die bediening hoort: de tekstgrootte van het toetsenbord, het canvas en de indelingsbibliotheek van de gamepad, hoeveel macro’s er op een pagina staan, of een macroknop alleen het pictogram of pictogram en label toont, en het toevoegen van een macro uit de apps van de laptop.",
  "docs.settings.cardSystemTitle": "Systeeminstellingen",
  "docs.settings.cardSystemBody":
    "Via het tandwiel van het scherm Apparaten of de laatste rij van Instellingen voor bedieningsvlak, met alleen wat overal geldt: de laptop, thema, staand of liggend, Verbonden blijven, Taal (15 talen op Android 13 en nieuwer), de handleiding en updates. De handleiding opent bij het eerste gebruik en daarna weer vanaf hier.",
  "docs.settings.themeP":
    "Het thema is de eigen donkere modus per app van het systeem, ingesteld via `UiModeManager.setApplicationNightMode`, zodat Edgepad er zelf geen voorkeur voor opslaat. Posities van mediaonderdelen worden opgeslagen als breuken van de breedte en hoogte van het bedieningsvlak, zodat een indeling die staand is gemaakt zijn vorm behoudt als het scherm liggend staat.",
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
