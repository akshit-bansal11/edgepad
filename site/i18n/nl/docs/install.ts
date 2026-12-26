import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Begin hier",
  "docs.install.title": "Downloaden en installeren",
  "docs.install.lede":
    "Beide helften komen uit dezelfde release, {version}. De links hieronder gaan rechtstreeks naar elk bestand; [alle downloads](allDownloads) staan op de releasepagina van GitHub. Installeer altijd beide uit dezelfde release: de twee weigeren elkaar bij de handshake wanneer hun versies verschillen, en elk zegt welke van de twee ouder is.",
  "docs.install.testingNoteLabel": "In testfase",
  "docs.install.testingNoteP1":
    "**Mac en Linux worden nog getest. Gebruik ze op eigen risico.**",
  "docs.install.testingNoteP2":
    "De Windows-app is degene die op een echte laptop is gedraaid. De Mac-app is gecompileerd en met unittests getest in CI, en de Linux-app is nog niet werkend op een Linux-laptop gezien. Verwacht ruwe kantjes, en meld wat je tegenkomt.",
  "docs.install.tabPhone": "Telefoon",
  "docs.install.windowsVersionBadge": "Windows 10 versie 2004 of later",
  "docs.install.windowsArchBadge": "64-bit",
  "docs.install.windowsStep1":
    "Download {file}. Het is één op zichzelf staand bestand; er hoeft niets anders te worden geïnstalleerd, en de laptop heeft geen .NET nodig.",
  "docs.install.windowsStep1Setup":
    "Download {file} en voer het uit: het installeert Edgepad voor je account, zonder beheerdersrechten en zonder .NET. Wil je niet installeren, download dan {portable}: dezelfde app als één draagbaar bestand.",
  "docs.install.windowsStep2":
    "Voer het uit. Het is niet ondertekend, dus SmartScreen vraagt eerst: kies **Meer informatie** en dan **Toch uitvoeren**.",
  "docs.install.windowsStep3":
    "Hij staat in het meldingsgebied. Het menu, van boven naar beneden: of er een telefoon is verbonden, **Update beschikbaar** wanneer die er is, een rij voor alles wat je aandacht nodig heeft (zoals **Toestaan via Windows-firewall…**), dan **Wi-Fi- en USB-verbindingen**, **Klembord delen**, **Starten met Windows**, **Macro’s…**, **Beveiliging…**, **Documentatie**, **Logboek openen** en **Edgepad afsluiten**. Het heeft ook **Bestand verzenden**, **Klembordgeschiedenis**, **Integraties…** en **Opnieuw starten als administrator**, waardoor invoer vensters met verhoogde rechten kan bereiken.",
  "docs.install.windowsUpdateP":
    "De app werkt zichzelf ter plaatse bij: hij controleert de ondertekende lijst met bestandshashes van de release en vervangt zichzelf dan. Als je met de hand een nieuwere {file} uitvoert, wordt de draaiende kopie gevraagd af te sluiten en neemt de nieuwe zijn plaats in. Dezelfde versie twee keer starten toont “Edgepad draait al” en de tweede kopie sluit af.",
  "docs.install.vigemNoteLabel": "Optioneel: ViGEmBus, voor de gamepad",
  "docs.install.vigemNoteP1":
    "De gamepad werkt zonder. Elk bedieningselement kan aan een toetsenbordtoets worden toegewezen, en dat is wat de pad stuurt wanneer de laptop geen controllerstuurprogramma heeft, wat bij de meeste laptops het geval is.",
  "docs.install.vigemNoteP2":
    "Installeer {vigemBus} en dan sluit Edgepad in plaats daarvan een echte virtuele Xbox-controller op Windows aan. Games die alleen ooit een controller accepteerden, kun je dan vanaf de telefoon spelen, en een stick is een stick in plaats van vier toetsen: de sticks en triggers hebben hun volledige analoge bereik. Het is een ondertekend kernelstuurprogramma van een derde partij, dat jij installeert en niet Edgepad.",
  "docs.install.vigemNoteP3":
    "Je hoeft nooit te raden in welke van de twee je zit. De laptop beantwoordt elk verzoek om de controller met een token `PAD_STATUS`, en het gamepadscherm zegt *toetsenbordmodus* en welke van de drie redenen het was, in plaats van stilletjes niets te doen. Een ViGEmBus die wordt geïnstalleerd terwijl Edgepad draait, wordt bij de volgende keer opnieuw verbinden opgemerkt.",
  "docs.install.macVersionBadge": "macOS 13 of later",
  "docs.install.macArchBadge": "Apple Silicon en Intel",
  "docs.install.macStep1":
    "Download {file}, met daarin `Edgepad.app`. Verplaats het naar Programma’s en open het.",
  "docs.install.macStep2":
    "Hij is niet genotariseerd, dus macOS weigert hem in eerste instantie: kies **Toch openen** onder Systeeminstellingen > Privacy en beveiliging.",
  "docs.install.macStep3":
    "Hij staat in de menubalk. Sta Bluetooth toe wanneer daarom wordt gevraagd, en kies dan **Edgepad toestaan deze Mac te bedienen…** in het menu om het paneel voor invoerbeheer te openen (Toegankelijkheid, vanaf macOS 27 Device Control en Data Access geheten). Zonder die machtiging gooit macOS elke aanwijzerbeweging en toetsaanslag die de app stuurt stilzwijgend weg.",
  "docs.install.macStep4":
    "**Starten bij inloggen** in hetzelfde menu houdt hem actief. Als invoer na het verlenen van de machtiging nog steeds niets doet, sluit Edgepad dan af via de menubalk en open hem opnieuw.",
  "docs.install.macAfterUpdateLabel": "Na een update",
  "docs.install.macAfterUpdateNote":
    "De ondertekening is ad hoc, dus macOS ziet elke nieuwe versie als een andere app en de invoermachtiging moet na een update opnieuw worden verleend.",
  "docs.install.macTestingNote":
    "De Mac-app is gecompileerd en met unittests getest in CI, maar nog niet op een echte Mac gedraaid, en hij heeft geen virtuele controller. Hij toont nu aan het spelen en de positie voor Muziek en Spotify. Hij biedt Wifi-verbindingen aan; USB wordt daar niet ondersteund. De README somt op wat er anders is.",
  "docs.install.linuxBadge": "64-bit Linux met BlueZ",
  "docs.install.linuxStep1":
    "Download {file} en controleer het aan de hand van {sums}.",
  "docs.install.linuxStep1WithArm":
    "Download {file} (of, op een ARM-machine, {armFile}) en controleer het aan de hand van {sums}.",
  "docs.install.linuxStep2":
    "Pak het uit en voer het installatieprogramma uit als root (opdrachten hieronder).",
  "docs.install.linuxStep3":
    "Log één keer uit en weer in zodat je sessie toegang krijgt tot `/dev/uinput`, en start Edgepad dan vanuit het applicatiemenu of voer `edgepad` uit.",
  "docs.install.linuxCodeTitle": "Installeren op Linux",
  "docs.install.linuxCodeCaption":
    "Log daarna één keer uit en weer in. sudo ./install.sh /opt/edgepad installeert op een andere locatie, en sudo ./install.sh --uninstall verwijdert het.",
  "docs.install.linuxInstallerLabel": "Wat het installatieprogramma doet",
  "docs.install.linuxInstallerP1":
    "`install.sh` kopieert alleen bestanden en laadt een module; het downloadt niets. Het zet `edgepad` in `/usr/local/bin`, de vermelding in het applicatiemenu en het pictogram onder `/usr/local/share`, een udev-regel in `/etc/udev/rules.d` en `uinput` in `/etc/modules-load.d`, en voert dan `modprobe uinput` uit. `--uninstall` verwijdert alles en laat je instellingen in `~/.config/edgepad` staan.",
  "docs.install.linuxInstallerP2":
    "De app is één op zichzelf staand bestand, dus .NET hoeft niet te worden geïnstalleerd. Hij heeft BlueZ nodig voor Bluetooth, `wpctl` (PipeWire) of `pactl` voor de volumeregelaar, systemd-logind voor Vergrendelen en helderheid, en `xdg-open` voor macro’s die een bestand, map of webadres openen en voor Logboek openen en Documentatie. `wl-copy` op Wayland of `xclip` op X11 is optioneel, voor het typen van tekst die geen gewone ASCII is. GNOME heeft de extensie AppIndicator nodig om het pictogram in het meldingsgebied te tonen.",
  "docs.install.linuxTestingNote":
    "Op Wayland draait Annoteren onder XWayland en kan de compositor zijn verzoek om altijd bovenaan te blijven negeren, dus het is niet gegarandeerd: de telefoon toont de tegel Annoteren alleen wanneer het kan werken. De sneltoetsen voor Taakweergave, bureaublad tonen, zoeken, meldingen en bureaubladen wisselen verschillen per bureaubladomgeving; de tabellen voor GNOME en KDE zijn uit het hoofd opgeschreven en niet gecontroleerd, en op elke andere bureaubladomgeving doen die acties niets. `docs/LINUX.md` in de repository somt alles op wat nog niet werkend is gezien.",
  "docs.install.phoneVersionBadge": "Android 10 of later",
  "docs.install.phoneStep1":
    "Download {file} op de telefoon en open het. Als de browser waarschuwt dat dit soort bestand je apparaat kan schaden, tik dan op **Toch downloaden**.",
  "docs.install.phoneStep2":
    "Als Android zegt dat de browser (of Bestanden) geen apps mag installeren, tik dan op **Instellingen** en sta toe dat hij onbekende apps installeert, en ga dan terug. Als Play Protect het vraagt, kies **Toch installeren**. De precieze meldingen verschillen per Android-versie en fabrikant.",
  "docs.install.phoneStep3":
    "Sta bij de eerste start de machtiging **Apparaten in de buurt** toe. Edgepad gebruikt die om de laptops te zien die al via Bluetooth gekoppeld zijn en, als je Wi-Fi- en USB-verbindingen aanzet, om laptops op je netwerk te vinden.",
  "docs.install.phoneStep4":
    "Latere releases installeren over deze heen en behouden je instellingen. De telefoon plaatst een melding en biedt **Later** en **Deze versie overslaan** aan; **Instellingen > Over en updates** en de rij **Update beschikbaar** van de laptop vertellen het je ook. Werk beide helften samen bij.",
  "docs.install.pairingHeading": "Koppelen en de eerste verbinding",
  "docs.install.pairingStep1":
    "Koppel voor Bluetooth de telefoon één keer met de laptop in de eigen instellingen van de laptop: Windows **Instellingen > Bluetooth en apparaten**, macOS **Systeeminstellingen > Bluetooth**, of de Bluetooth-instellingen van je Linux-bureaubladomgeving. Bevestig de code aan beide kanten wanneer het besturingssysteem die toont. Edgepad voegt aan die stap niets toe. Wi-Fi en USB gebruiken in plaats daarvan hun eigen eenmalige koppelcode (zie hieronder).",
  "docs.install.pairingStep2":
    "Laat Edgepad draaien in het meldingsgebied van de laptop, of op een Mac in de menubalk. Het moet al draaien voordat de telefoon verbinding probeert te maken: er is aan de kant van de laptop geen detectie of nieuwe poging.",
  "docs.install.pairingStep3":
    "Open Edgepad op de telefoon en tik op de laptop. De eerste keer vraagt de laptop **NAME vertrouwen?** (NAME is de telefoon); kies daar **Vertrouwen**. Elke gekoppelde telefoon wordt één keer gevraagd, en elke telefoon die je vertrouwt, wordt onthouden. Om telefoons te vergeten, open je **Beveiliging…** in het meldingsgebied of het menubalkmenu: het toont de vertrouwde telefoons, elk met **Vergeten**, en het heeft **Alles vergeten…**. Er bedient één telefoon tegelijk de laptop: een vertrouwde telefoon die verbinding maakt, neemt het over van de verbonden telefoon, en de telefoon die hij vervangt, wordt 30 seconden geweigerd voordat hij met Opnieuw proberen opnieuw kan verbinden.",
  "docs.install.pairingStep4":
    "De telefoon onthoudt de laptop en maakt opnieuw verbinding wanneer de app opent. Als de verbinding wegvalt na een voltooide handshake, probeert de telefoon het tot tien keer opnieuw, met twee seconden ertussen, en zegt dat; een knop **Stoppen met proberen** maakt er eerder een eind aan. Bij opzettelijk verbreken wordt niet opnieuw geprobeerd. De telefoon blijft verbonden met elke laptop waarmee je verbinding maakt, en je kiest welke je bedient; met Verbonden blijven aan houdt een melding de verbinding vast, en blijft hij het opnieuw proberen met “Opnieuw verbinden met NAME…”, terwijl Edgepad is geminimaliseerd. Klembord delen staat standaard uit en Verbonden blijven staat standaard aan; beide worden bij de eerste start getoond.",
  "docs.install.wifiHeading": "Wi-Fi- en USB-verbindingen",
  "docs.install.wifiIntro":
    "Optioneel, uit tot je ze aanzet. Wi-Fi en USB zijn geprobeerd met één Android-telefoon en één Windows-laptop, niet met een Mac- of Linux-laptop, dus verwacht daar ruwe kantjes.",
  "docs.install.wifiStep1":
    "Zet op de laptop **Wi-Fi- en USB-verbindingen** aan in het meldingsgebiedmenu (op een Mac **Wifi-verbindingen**; USB wordt daar niet ondersteund). Bij de eerste start vraagt de laptop **Telefoons deze laptop laten vinden?**: kies **Toestaan**.",
  "docs.install.wifiStep2":
    "Sta op Windows de firewallmelding toe, of kies één keer **Toestaan via Windows-firewall…** in het menu. Edgepad luistert op poort 47321.",
  "docs.install.wifiStep3":
    "Zet voor Wi-Fi beide op hetzelfde netwerk. Sluit voor USB de kabel aan en zet **USB-tethering** aan op de telefoon. Open dan Edgepad op de telefoon, kies de laptop onder Apparaten, en sta **Apparaten in de buurt** toe als daarom wordt gevraagd. Als de laptop niet in de lijst staat, gebruik je **Toevoegen via adres** en typ je het adres (`192.168.1.20`, of met een poort als die niet 47321 is).",
  "docs.install.wifiStep4":
    "De telefoon toont een koppelcode van zes cijfers. Typ die in het koppelvenster van de laptop (“Typ de koppelcode die op de telefoon staat:”) voordat hij verloopt. Op Windows heeft het venster één vakje per cijfer, en plakken vult ze allemaal. Tik dan op **Ja, gekoppeld** op de telefoon als de laptop zei dat de code overeenkwam. Daarna wordt de laptop onthouden.",
  "docs.install.wifiStep5":
    "Of sla de code over: kies **Telefoon koppelen** op de laptop, die twee minuten lang een QR-code toont, en scan die vanaf **Apparaten › QR scannen** op de telefoon. Elke QR-code koppelt één keer.",
} satisfies Record<keyof typeof en, string>;

export default install;
