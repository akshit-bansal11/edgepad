import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Naslag",
  "docs.decisions.title": "Ontwerpkeuzes",
  "docs.decisions.lede":
    "Elk van deze keuzes had een echt alternatief dat is overwogen en afgewezen. De reden blijft bij de regel bewaard, omdat een regel zonder uitleg opnieuw ter discussie wordt gesteld door de volgende die hem leest.",
  "docs.decisions.rejected": "Afgewezen",
  "docs.decisions.transportQ": "Waarom Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Het biedt aan beide kanten een geordende, versleutelde bytestroom tussen twee al gekoppelde apparaten, zonder server en zonder ontdekking. Bluetooth was bovendien de vereiste. Wi-Fi- en USB-verbindingen zijn sinds 4.0.0 een optionele extra.",
  "docs.decisions.transportR":
    "BLE GATT: Windows als GATT-server is onbetrouwbaar over verschillende adapters, en GATT werkt met datagrammen terwijl hier een geordende stroom gewenst is. Wi-Fi of LAN: vereist een gedeeld netwerk en een ontdekkingsstap, dus het is een optionele extra in plaats van de standaard.",
  "docs.decisions.csharpQ": "Waarom C# op .NET voor de laptophelft?",
  "docs.decisions.csharpA":
    "De Windows-API’s voor Bluetooth (WinRT), SendInput, Core Audio en WMI zijn allemaal eersteklas vanuit .NET, en een op zichzelf staande single-file exe vereist niets extra’s op de laptop. De Linux-app is ook in C# geschreven, zodat hij de code voor protocol, vertrouwen en afhandeling deelt met de Windows-app.",
  "docs.decisions.csharpR": "Python, wat als optie openstond.",
  "docs.decisions.trayQ":
    "Waarom een app in het meldingsgebied in plaats van een Windows-service?",
  "docs.decisions.trayA":
    "Services draaien in sessie 0 en kunnen noch invoer in het bureaublad injecteren, noch bij de audiosessie van de gebruiker komen. Edgepad is een app in het meldingsgebied per gebruiker die bij inloggen start via de HKCU Run-sleutel.",
  "docs.decisions.binaryQ":
    "Waarom binaire frames van vaste grootte in plaats van JSON-regels?",
  "docs.decisions.binaryA":
    "Latentie kreeg de hoogste prioriteit, dus elk frame bestaat uit een type van 1 byte plus een lading waarvan de lengte door dat type vastligt. Een onbekend type sluit de verbinding.",
  "docs.decisions.semanticQ":
    "Waarom stuurt de telefoon semantische frames in plaats van toetsaanslagen?",
  "docs.decisions.semanticA":
    "De telefoon herkent gebaren; de laptop bezit de tabel met wat elk actie-id doet. Daardoor zijn beide helften los van elkaar te versioneren en is een onbekend id iets om weg te gooien in plaats van verkeerd uit te voeren.",
  "docs.decisions.fixturesQ": "Waarom zijn de protocoltabellen platte tekstbestanden?",
  "docs.decisions.fixturesA":
    "Beide testsuites lezen protocol/frames.txt en protocol/actions.txt tijdens het uitvoeren, zodat één bestand controles in twee codebases aanstuurt en een eenzijdige codec-wijziging een test laat falen. Platte tekst in plaats van JSON omdat org.json een stub is die fouten gooit in JVM-unittests.",
  "docs.decisions.viewsQ": "Waarom platformweergaven op Android in plaats van Compose?",
  "docs.decisions.viewsA":
    "AGP 9 compileert Kotlin zelf en de migratiegids zegt niets over de Compose-compilerplug-in daaronder. Het bedieningsvlak moet hoe dan ook een eigen View zijn, voor ruwe MotionEvents en ongebufferde verwerking. Het resultaat is dat JUnit de enige afhankelijkheid van de app is.",
  "docs.decisions.trustQ":
    "Waarom vertrouwen bij eerste gebruik in plaats van een koppelcode?",
  "docs.decisions.trustA":
    "Bluetooth-koppeling gebeurde al in de Bluetooth-instellingen van de laptop zelf, en bij elke verbinding opnieuw om een code vragen zou een tweede, zwakkere versie zijn van een stap die het besturingssysteem al goed uitvoerde. Elke telefoon wordt één keer ter goedkeuring voorgelegd en op adres onthouden als de eigenaar ja zegt; het venster Beveiliging… toont ze allemaal, elk met Vergeten, en heeft Alles vergeten…. Sinds 4.0.0 kan de eigenaar niveau 2 of 3 kiezen om daar een zescijferige pincode bovenop te zetten. Dat zijn maar een miljoen mogelijke waarden, dus wat gokken tegenhoudt is de blokkering, en de koppeling blijft de poort.",
  "docs.decisions.dropQ":
    "Waarom worden onbekende id’s weggegooid in plaats van geweigerd?",
  "docs.decisions.dropA":
    "Een misvormd frame (verkeerd type, lengte, magische byte of vlagbyte) sluit de verbinding. Een goed gevormd frame dat iets noemt wat deze kant niet kent, wordt weggegooid en geteld. Daardoor kan een nieuwere telefoon met een oudere laptop praten, en hoeven nieuwe id’s geen protocolwijziging af te dwingen.",
  "docs.decisions.brightnessQ": "Waarom draait helderheid op een eigen thread?",
  "docs.decisions.brightnessA":
    "Een WMI-aanroep is veel trager dan een frame. Schrijfacties voor helderheid in een wachtrij zetten zou ervoor zorgen dat het slepen aan een regelaar steeds verder achter de vinger aan loopt naarmate je langer beweegt, dus bewaart de worker alleen de nieuwste waarde.",
  "docs.decisions.releaseQ":
    "Waarom laat de injector alles los wanneer een sessie eindigt?",
  "docs.decisions.releaseA":
    "Alt wordt tijdens het wisselen van app echt over meerdere frames ingedrukt gehouden. Een verbinding die midden in een gebaar wegvalt, zou Alt (of een muisknop) anders ingedrukt op de laptop achterlaten.",
  "docs.decisions.lockQ":
    "Waarom roept Vergrendelen LockWorkStation aan in plaats van Win+L te sturen?",
  "docs.decisions.lockA": "Windows negeert een geïnjecteerde Win+L.",
  "docs.decisions.placementQ": "Waarom zitten de regelaars vast in de hoeken?",
  "docs.decisions.placementA":
    "Regelaars waren meerdere uitgaven lang vrij langs de rand te plaatsen. Ze staan terug in de vier hoeken omdat elf soorten die om vier vaste plekken dingen een keuze is die een instellingenscherm overzichtelijk kan tonen, terwijl een willekeurige plek langs een rand gepriegel is. De hoekboog volgt de eigen afronding van het scherm.",
  "docs.decisions.twofingerQ":
    "Waarom zijn gebaren met twee vingers niet meer aanpasbaar?",
  "docs.decisions.twofingerA":
    "Slepen om te scrollen, knijpen om te zoomen en tikken voor een rechtsklik zijn wat een hand al van een touchpad verwacht. Een telefoon die daar anders op reageert lijkt eerder kapot dan ingesteld. Drie en vier vingers blijven aanpasbaar.",
  "docs.decisions.vigemQ":
    "Waarom heeft de gamepad een driver nodig die je zelf installeert?",
  "docs.decisions.vigemA":
    "Windows heeft geen manier voor een user-modeprogramma om een controller aan te bieden. Een game die XInput leest, leest een apparaat op de bus; er een maken vereist dus een kerneldriver, en ViGEmBus is de ondertekende driver die al bestaat. Edgepad verwijst naar de clientbibliotheek, praat met de driver als die er is, en valt terug op het sturen van toetsenbordtoetsen als die ontbreekt — wat op de meeste laptops het geval is — en de laptop zegt in welke stand hij staat in plaats van de pad stilzwijgend te laten falen.",
  "docs.decisions.vigemR":
    "De driver meeleveren of installeren vanuit Edgepad: een losse exe die stilletjes een kerneldriver installeert doe je niet zomaar bij iemands laptop, en de exe is niet code-ondertekend. Zelf een schrijven: een niet-ondertekende driver vereist test-signingmodus, om dezelfde reden waarom een virtueel Precision Touchpad is afgewezen. Bij toetsen blijven: een stick die tot acht kompasrichtingen wordt afgerond kan niet analoog zijn, en een game die alleen controllers leest ziet helemaal niets.",
  "docs.decisions.unistrokeQ": "Waarom doet een vorm die nergens op lijkt niets?",
  "docs.decisions.unistrokeA":
    "De herkenner geeft elke lijn een score tegenover elke vorm die je hebt getekend en vereist zowel een voldoende hoge score als een voldoende ruime voorsprong op de nummer twee voordat hij afgaat. Onder een van beide gebeurt er niets. Het alternatief is dat bij een krabbel de dichtstbijzijnde toewijzing afgaat, wat erger is dan geen antwoord: een verkeerde macro heeft dan al iets geopend.",
  "docs.decisions.unistrokeR":
    "Altijd de dichtstbijzijnde match uitvoeren. Ook de aparte schaling per as van $1, waardoor een hoge I en een ronde O dezelfde vlek worden, en de rotatienormalisatie van $1, omdat een omgedraaide C geen C is.",
  "docs.decisions.layoutnamesQ":
    "Waarom krijgt een botsende naam voor een gamepad-indeling een nummer?",
  "docs.decisions.layoutnamesA":
    "Een tweede indeling opslaan als Elden Ring levert Elden Ring 2 op. Overschrijven zou een indeling weggooien die je niet meer terugkrijgt, en weigeren vereist een plek om een fout te tonen die een pop-up over een schermvullend canvas niet heeft. Opslaan onder een ingebouwde naam overschaduwt die indeling in plaats van een tweede rij met dezelfde naam toe te voegen, zodat Xbox van Edgepad zelf altijd terug te halen is en nooit kan worden hernoemd.",
  "docs.decisions.monogramQ":
    "Waarom is de spelende app een monogram in plaats van het pictogram?",
  "docs.decisions.monogramA":
    "De laptop stuurt de naam van de app als een TEXT-frame van type 1 en de telefoon tekent de eerste letter in een ring. De pictogrambitmap meesturen betekent veel grotere frames via RFCOMM, en Win32- en verpakte apps bewaren hun pictogrammen op verschillende plekken. Spelerlogo’s die als SVG’s worden aangeleverd, worden precies zoals gegeven getekend.",
  "docs.decisions.themeQ":
    "Waarom gebruikt het thema de donkere modus per app van het systeem?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode wordt door het systeem onthouden, zodat Edgepad er zelf geen voorkeur voor opslaat. Het bedieningsvlak is zwart op wit of wit op zwart; er zit geen accentkleur in het product.",
  "docs.decisions.singleinstanceQ":
    "Waarom vraagt een nieuw laptopexemplaar het oude om af te sluiten?",
  "docs.decisions.singleinstanceA":
    "Een benoemde mutex plus een sluitgebeurtenis: het nieuwe exemplaar zet de gebeurtenis aan, wacht tot tien seconden op het slot en legt het uit als het die niet krijgt. Het andere proces beëindigen werd als te grof afgewezen, en zou ook een exemplaar sluiten dat je wilde houden.",
  "docs.decisions.versionednamesQ":
    "Waarom zijn de releasebestanden naar hun versienummer vernoemd?",
  "docs.decisions.versionednamesA":
    "Zodat meerdere downloads op één telefoon of laptop uit elkaar te houden zijn: Edgepad-4.0.0.apk, niet een vierde Edgepad (3).apk. Tot september 2026 hadden ze vaste namen zodat releases/latest/download/Edgepad.apk altijd naar de nieuwste build verwees, maar niets gebruikte die link. CI-artefacten werden als distributiekanaal afgewezen omdat ze verlopen en een GitHub-login vereisen.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
