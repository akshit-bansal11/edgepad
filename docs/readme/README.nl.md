<h1 align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="../../assets/brand/edgepad/edgepad-wordmark-dark.svg"><img src="../../assets/brand/edgepad/edgepad-wordmark-light.svg" width="360" alt="Edgepad"></picture></h1>

<p align="center">Maak van een Android-telefoon een touchpad, een media-afstandsbediening en een bedieningspaneel voor een Windows-, Mac- of Linux-laptop, via Bluetooth, of naar keuze via Wi-Fi of USB.</p>

<p align="center">
<a href="https://github.com/akshit-bansal11/edgepad/actions/workflows/ci.yml"><img src="https://github.com/akshit-bansal11/edgepad/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
<a href="https://github.com/akshit-bansal11/edgepad/releases/latest"><img src="https://img.shields.io/github/v/release/akshit-bansal11/edgepad" alt="Nieuwste release"></a>
<a href="https://github.com/akshit-bansal11/edgepad/releases"><img src="https://img.shields.io/github/downloads/akshit-bansal11/edgepad/total" alt="Totaal aantal downloads"></a>
<a href="https://github.com/akshit-bansal11/edgepad/stargazers"><img src="https://img.shields.io/github/stars/akshit-bansal11/edgepad?style=flat" alt="Sterren"></a>
<a href="../../LICENSE"><img src="https://img.shields.io/github/license/akshit-bansal11/edgepad" alt="Licentie"></a>
<a href="https://github.com/akshit-bansal11/edgepad/commits/main"><img src="https://img.shields.io/github/last-commit/akshit-bansal11/edgepad" alt="Laatste commit"></a>
<img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Windows%20%C2%B7%20macOS%20%C2%B7%20Linux-informational" alt="Platforms: Android, Windows, macOS, Linux">
<a href="https://getedgepad.com/docs"><img src="https://img.shields.io/badge/docs-getedgepad.com-black" alt="Documentatie"></a>
<a href="https://discord.gg/3TmAEYzX5"><img src="https://img.shields.io/badge/Discord-Join%20our%20server-5865F2?logo=discord&logoColor=white" alt="Kom op onze Discord"></a>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.ar.md">العربية</a> · <a href="README.de.md">Deutsch</a> · <a href="README.es.md">Español</a> · <a href="README.fr.md">Français</a> · <a href="README.hi.md">हिन्दी</a> · <a href="README.it.md">Italiano</a> · <a href="README.ja.md">日本語</a> · <a href="README.ko.md">한국어</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.pl.md">Polski</a> · <a href="README.pt-BR.md">Português (Brasil)</a> · <a href="README.ru.md">Русский</a> · <a href="README.tr.md">Türkçe</a> · <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">Vertaald met hulp van AI. De Engelse README is het meest actueel en verbeteringen zijn welkom: zie <a href="../../CONTRIBUTING.md">CONTRIBUTING.md</a>.</p>

<p align="center"><a href="https://getedgepad.com/#demo"><img src="../../assets/demo-poster.jpg" width="880" alt="De Edgepad-demo: een telefoon als touchpad, regelaars en bediening voor een laptop. Bekijk hem op de website."></a></p>

## Waarom Edgepad

Edgepad is bedoeld voor de momenten waarop de laptop aan de andere kant van de kamer staat in plaats van onder je handen: aangesloten op een televisie, op een bureau waar je niet zit, of ergens neergezet waar de ontvanger van een muis niet reikt. De alternatieven zijn een afstandsbedieningsapp die alleen mediatoetsen stuurt, of een app voor extern bureaublad die een account en een omweg over het netwerk vraagt om het volume aan te passen. Edgepad is geen van beide: het kan het laptopscherm op de telefoon tonen wanneer je daarom vraagt, en al het andere werkt ook zonder. De telefoon en de laptop koppelen één keer, net als een headset, en praten daarna rechtstreeks met elkaar: geen account, geen dienst ertussen en via Bluetooth zelfs geen Wi-Fi. Het nadeel is dat van Bluetooth zelf: beide kanten hebben het nodig en het bereik is kort. Wi-Fi- en USB-verbindingen zijn optioneel, staan uit tot je ze aanzet en gebruiken een eenmalige koppelcode. Schermen en camera's hebben een van beide nodig.

> [!WARNING]
> **Mac en Linux worden nog getest. Gebruik ze op eigen risico.** De Windows-app is op een echte laptop gebruikt; de Mac-app is in CI gecompileerd en met unit-tests getest, en de Linux-app is nog niet werkend op een Linux-laptop gezien. Reken op ruwe randjes en meld wat je tegenkomt.

## Functies

- **Het bedieningsvlak:** Hoekregelaars · Touchpad en gebaren · Media · Live status
- **Bediening:** Toetsenbord en Tekst typen · Gamepad · Macro’s · Annoteren en ondertekenen · Vastleggen
- **Delen:** Gedeeld klembord · Klembordgeschiedenis · Delen > Edgepad · Bestanden verzenden · Bijwerken vanuit de app
- **Presenteren en bewegen:** Presentatiebediening en laserpen · Luchtmuis · Zwevende regelaars · App-profielen · Twee gamepads
- **Schermen en camera's:** Laptopscherm op de telefoon · Telefoonscherm op de laptop · Telefoon als webcam · Laptopcamera op de telefoon
- **Op de telefoon:** Statistieken · Touchpad-widgets · Voeding · Tegel in Snelle instellingen · Laptopmeldingen
- **Voor ontwikkelaars (optioneel, staat uit tot je het koppelt):** Ontwikkelaarsscherm
- **En:** 15 talen · Wat Edgepad gebruikt · Beveiligingsniveaus · Licht of donker, staand of liggend

<details>
<summary><b>Alle functies</b></summary>

**Het bedieningsvlak**

- **Hoekregelaars.** Elke hoek bevat een regelaar die als een schaal om de ronding loopt: volume, helderheid, spoelen, zoom, app-wisselaar, vernieuwingsfrequentie, scrollen, virtuele bureaubladen, browsertabbladen of de regelaar Laptop wisselen. Met **Hoeken splitsen** krijgt elke hoek twee regelaars.
- **Touchpad en gebaren.** Met één vinger beweeg en klik je, met twee scroll en knijp je om te zoomen, en met drie of vier vingers voer je acties uit die je zelf toewijst. Houd één vinger stil om te slepen; houd twee vingers stil en teken daarna een vorm om een actie of een macro uit te voeren.
- **Media.** Het nummer, de app die het afspeelt en waar het gebleven is, met vorige, afspelen/pauzeren en volgende.
- **Live status.** De regelaars tonen het echte volume, de dempstatus, de helderheid en de afspeelpositie van de laptop.

**Bediening**

- **Toetsenbord en Tekst typen.** Een volledig schermtoetsenbord en een vak Tekst typen (via het toetsenbord of rechtstreeks vanaf een knop op het bedieningsvlak) dat getypte, ingesproken of geplakte tekst naar de laptop stuurt.
- **Gamepad.** Een virtuele Xbox-controller met analoge sticks en triggers waar een stuurprogramma beschikbaar is, en toetsaanslagen waar dat niet zo is. Indelingen bouw je zelf en bewaar je per spel.
- **Macro’s.** Knoppen die een programma, bestand, map of webadres op de laptop openen.
- **Annoteren en ondertekenen.** De telefoon als directe pen op het laptopscherm, of als handtekeningpad.
- **Vastleggen.** Schermafbeelding van een gebied, volledig scherm en schermopname, desgewenst opgeslagen op de telefoon.

**Schermen en camera's** (via Wi-Fi of USB)

- **Het laptopscherm op de telefoon.** Bekijk en bedien het, van een Windows- of Mac-laptop, of Linux met X11. Een vergrendelde laptop wordt nooit getoond.
- **Het telefoonscherm op een Windows-laptop.** Android vraagt het elke keer. Bediening vanaf de laptop staat uit tot je die aanzet.
- **De telefoon als webcam** (Windows 10 en 11). Kies Edgepad Camera in Zoom, Meet, Teams of OBS. De Camera-app van Windows toont hem alleen op Windows 11.
- **De camera van de Windows-laptop op de telefoon.** Uit tot je die op de laptop toestaat.

**Delen**

- **Gedeeld klembord.** Tekst en afbeeldingen die je op de laptop kopieert, komen op de telefoon aan. Wat je op de telefoon kopieert, wordt verstuurd zodra je terugkeert naar Edgepad.
- **Klembordgeschiedenis.** Bediening > Klembord toont de laatste kopieën van de laptop en de telefoon; tik erop om ze opnieuw te versturen. Op Windows opent Win+Alt+V dezelfde geschiedenis als paneel.
- **Delen > Edgepad.** Stuur één tekst of afbeelding vanuit elke Android-app, na een bevestigingsscherm dat de laptop noemt.
- **Bestanden verzenden.** Zet één of meerdere bestanden, of een hele map, beide kanten op: Bediening > Bestand verzenden op de telefoon, of het item in het meldingsgebied of de menubalk op de laptop. Geen limiet op bestandsgrootte via Wi-Fi en USB, 2 GB via Bluetooth. Gecontroleerd met SHA-256, en een onderbroken overdracht wordt hervat.
- **Bijwerken vanuit de app.** De telefoon- en laptopapps werken zichzelf bij vanuit een ondertekende release. Zie [docs/UPDATES.md](../UPDATES.md).

**Presenteren en bewegen**

- **Presentatiebediening en laserpen.** Volgende en vorige dia, bladeren met de volumeknoppen en een laserstip op het laptopscherm die niets achterlaat.
- **Luchtmuis.** Kantel de telefoon om de aanwijzer te verplaatsen terwijl een vinger op het touchpad rust.
- **Zwevende regelaars.** De regelaars over andere apps heen, met de Android-toestemming om over andere apps te tekenen.
- **App-profielen.** Regelaars en gebaren schakelen mee met de app die op de laptop vooraan staat. Staat standaard aan. Windows, Mac en Linux met X11.
- **Twee gamepads** (Windows en Linux). Een tweede vertrouwde telefoon wordt een tweede gamepad en niets anders. Staat standaard uit.

**Op de telefoon**

- **Statistieken.** Bediening > Statistieken toont één pagina voor elke laptop en voor de telefoon, met een knop Snelheid testen naast de netwerksnelheden.
- **Touchpad-widgets.** Klok, systeem en netwerk getekend achter het touchpad.
- **Voeding.** Vergrendel, zet in slaapstand of sluimerstand, start opnieuw op of sluit de laptop af vanuit het pop-upvenster Bediening. Opnieuw opstarten en afsluiten wachten 60 seconden en zijn op de telefoon of de laptop te annuleren. Elke laptop toont alleen wat hij kan.
- **Tegel in Snelle instellingen** en knoppen voor afspelen/pauzeren en volume in de melding die de verbinding openhoudt.
- **Laptopmeldingen.** Van een Windows- of Linux-laptop. Staat standaard uit.

**Voor ontwikkelaars (optioneel, staat uit tot je het koppelt)**

- **Ontwikkelaarsscherm.** Limieten, uitgaven en sessies voor Claude Code, Codex, Gemini CLI en OpenCode, met goedkeuringen die je vanaf de telefoon beantwoordt. Zie [Optionele extra’s](#optionele-extras).

**En**

- **15 talen** op de telefoon en in de Windows-app; de Mac- en Linux-apps volgen de systeemtaal in 14 talen.
- **Wat Edgepad gebruikt.** Eén pagina met elke toestemming en elke netwerkbestemming, bereikbaar bij het eerste openen op de telefoon en via Instellingen > Over en updates.
- **Beveiligingsniveaus.** Vertrouw de telefoon één keer, of voeg een zescijferige pincode toe: eenmalig per telefoon of bij elke verbinding.
- **Licht of donker, staand of liggend,** en een handleiding bij het eerste gebruik.

Alle details staan in de [gebruikershandleiding](../USER-GUIDE.md).

</details>

<details>
<summary><b>Opstelling van de ontwikkelaar</b></summary>

Het bureau waar Edgepad wordt gebouwd. De telefoon staat in de sleuf van het toetsenbord met het volume, het nummer dat speelt, de belasting van de laptop, de netwerksnelheid en de AI-gebruikslimieten op één scherm.

<p align="center">
<img src="../../site/public/setup-desk.jpg" width="100%" alt="Een donker bureau met een monitor, een laptop, een toetsenbord en een muis. Een telefoon met Edgepad staat in de sleuf boven het toetsenbord.">
<img src="../../site/public/setup-phone.jpg" width="40%" alt="De telefoon van dichtbij, met de hoekregelaars van Edgepad, de klok, gebruiksringen, netwerksnelheid, CPU- en geheugenringen en mediaknoppen.">
<img src="../../site/public/setup-screen.jpg" width="59%" alt="Een schermafbeelding van hetzelfde Edgepad-scherm: volume 35, regelaars voor zoom, apps en tabbladen in de hoeken en een nummer dat in het midden speelt.">
</p>

</details>

## Bewijs

**▶ [Canal WINchester: "MEU CELULAR AGORA CONTROLA TUDO NO MEU PC!"](https://www.youtube.com/watch?v=WMgWtFNndXM)** (YouTube, in het Portugees)

> For years I looked for a way to sync the clipboard between my phone and my laptop over Bluetooth, and never found one I was happy with — until Edgepad. It treats the Bluetooth link as a first-class part of the product, and the features built on top of it are inventive, genuinely useful, and put together in a way that feels coherent and looks good. It went far beyond what I expected.
>
> ★★★★★ 5/5 — [@HaujetZhao](https://github.com/HaujetZhao), a daily user ([source](https://github.com/akshit-bansal11/edgepad/issues/63#issuecomment-6854915197))

> Thanks, this is a good app. My laptop keyboard died and this is now the only way I can use my PC, so I'm in it every day. I was going to make my own app for copying between my phone and PC. Luckily I don't have to. You are way better than Unified Remote.
>
> — Nitesh ([@nitesh28688](https://github.com/nitesh28688)), a daily user

Gemeten op 24 december 2026 met één Samsung Galaxy M42 5G (Android 13) en één Windows 11-laptop, testbuild 5.6.1, telefoon op 2,4 GHz-wifi.

| | USB | Wi-Fi | Bluetooth |
| --- | --- | --- | --- |
| Reactietijd heen en terug, mediaan (bereik) | 7 ms (6-7) | ~11 ms (5-27) | 33 ms (29-44) |
| Opnieuw verbinden na een tik | minder dan 0,5 s | minder dan 0,5 s | ongeveer 0,5 s |

De telefoonapp opent in ongeveer 0,22 s en gebruikte verbonden 51-65 MB geheugen. Eén telefoon en één laptop, dus jouw waarden zullen afwijken.

**Uitgelicht op:** [Aura++](https://auraplusplus.com/projects/edgepad) · [ScrollLaunch](https://www.scrolllaunch.com/products/edgepad?ref=badge)

## Installeren

Download beide apps bij de [nieuwste release](https://github.com/akshit-bansal11/edgepad/releases/latest), onder **Assets**. Elk bestand is vernoemd naar zijn release. **Installeer de telefoon- en laptopapp uit dezelfde release:** beide apps weigeren elkaar bij de handshake wanneer hun protocolversies verschillen, en melden dat ook.

| Waar | Nodig | Download | Opmerking |
| --- | --- | --- | --- |
| Telefoon | Android 10 of nieuwer | `Edgepad-<version>.apk` | Sta installeren uit deze bron toe. Latere releases worden eroverheen geïnstalleerd en de app kan ze zelf ophalen. |
| Windows-laptop | Windows 10 versie 2004 of nieuwer, 64-bit | `Edgepad-<version>-setup.exe` | Installatieprogramma, zonder beheerdersrechten. `Edgepad-<version>.exe` is dezelfde app als één draagbaar bestand. Niet ondertekend met een codecertificaat, dus SmartScreen vraagt: **Meer informatie**, dan **Toch uitvoeren**. |
| Mac-laptop | macOS 13 of nieuwer | `Edgepad-<version>-mac.zip` | Apple Silicon en Intel. Ad hoc ondertekend, niet genotariseerd: **Open toch** in Systeeminstellingen. In testfase. |
| Linux-laptop | 64-bit, BlueZ, systemd-logind | `Edgepad-<version>-linux-x64.tar.gz`, of `-linux-arm64.tar.gz` op een ARM-laptop | Voer `install.sh` uit als root en meld je daarna eenmalig af en weer aan. In testfase; de arm64-build is nog niet op een apparaat uitgevoerd. |

Releases bevatten ook `SHA256SUMS.txt`, en met `gh attestation verify <file> --repo akshit-bansal11/edgepad` controleer je of een bestand door de releaseworkflow van deze repository is gebouwd. GitHub documenteert dit type verklaring als SLSA Build Level 2 provenance; de releaseworkflow controleert dit vóór publicatie. Alle stappen per platform, het optionele ViGEmBus-stuurprogramma voor gamepads en de Linux-vereisten staan in de [gebruikershandleiding](../USER-GUIDE.md#install).

## Beleid voor codeondertekening

De Windows-releases zijn nog niet ondertekend. Edgepad vraagt bij SignPath Foundation een gratis certificaat aan.

[Beleid voor codeondertekening](../CODE-SIGNING.md): wat wordt ondertekend, wie het goedkeurt en hoe je een probleem meldt.

## Snel aan de slag

1. Installeer de telefoonapp en één laptopapp uit dezelfde release (hierboven) en start de laptopapp. Die staat in het meldingsgebied van de taakbalk, of op een Mac in de menubalk.
2. Koppel de telefoon één keer met de laptop in de Bluetooth-instellingen van de laptop en bevestig de code aan beide kanten.
3. Open Edgepad op de telefoon en tik op de laptop.
4. De eerste keer vraagt de laptop **Deze telefoon vertrouwen?**. Kies daar **Vertrouwen**.
5. Gebruik de hoeken en het touchpad. De telefoon onthoudt de laptop en verbindt opnieuw zodra je de app opent.

Meer over verbinden, Wi-Fi en USB en wat je doet als de laptop de telefoon negeert, staat in de [gebruikershandleiding](../USER-GUIDE.md).

<details>
<summary><b>Hoe het werkt</b></summary>

De telefoon herkent gebaren en stuurt kleine, duidelijke pakketten (verplaats de aanwijzer, druk op een knop, voer actie 3 uit, zet regelaar 0 op 55). De laptop beheert de tabel met wat elke actie doet en voert die uit via de eigen API’s van het platform, en geeft daarna de status terug zodat de regelaars de echte waarden tonen. De standaardverbinding is Bluetooth Classic RFCOMM tussen twee al gekoppelde apparaten; de optionele Wi-Fi- of USB-verbinding is versleuteld en begint met een eenmalige koppelcode.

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

Een eerste koppeling en verbinding via Bluetooth. Vertrouwen komt vóór de pincode, en de pincode wordt alleen gevraagd als het beveiligingsniveau van de laptop dat vereist.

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

Lees verder: [docs/ARCHITECTURE.md](../ARCHITECTURE.md) voor de apps, hun threads en het vertrouwensmodel, [docs/PROTOCOL.md](../PROTOCOL.md) voor het protocolformaat, en de [online documentatie](https://getedgepad.com/docs).

</details>

<a id="optionele-extras"></a>

<details>
<summary><b>Optionele extra’s</b></summary>

Edgepad doet alles hierboven zonder deze extra’s. Ze zijn er voor wie ze wil, en staan allemaal uit tot je ze aanzet. Open in de laptopapp het menu en kies **Integraties…**. Er wordt niet vanuit gegaan dat er iets geïnstalleerd is.

- **Touchpad-widgets.** Klok, systeemcijfers en netwerk (en AI-gebruik zodra Claude Code of Codex verbonden is), getekend achter het touchpad. Verplaats ze in de indelingseditor.
- **Statistieken.** Processor, geheugen, schijven en netwerk van de laptop, via Bediening > Statistieken op de telefoon. Zet Systeemstatistieken aan in het venster Integraties.

Voor ontwikkelaars is er ook een Ontwikkelaarsscherm. Dat verschijnt nooit bij Bediening op de telefoon totdat je een AI-tool op de laptop verbindt, en elke tegel in Bediening kun je verbergen met **Bewerken**.

- **AI-tools.** Claude Code, Codex, Gemini CLI en OpenCode. Keur hun verzoeken goed vanaf de telefoon en bekijk hun sessies. Gebruikslimieten worden alleen getoond voor Claude Code en Codex. Je hebt Claude Code, Codex 0.159 of nieuwer, Gemini CLI of OpenCode nodig. Verder hoef je niets te installeren: de hooks voeren de Edgepad-app zelf uit en de app leest de Claude-uitgaven uit de eigen transcripten van Claude Code.

Wat de laptop verlaat:

- De snelheidstest, alleen wanneer je op Snelheid testen tikt op de pagina Statistieken op de telefoon.
- De updatecontrole: de laptopapp vraagt github.com bij het starten en daarna één keer per dag naar de nieuwste versie, tenzij je **Dagelijks op updates controleren** uitzet. Een update die je kiest, wordt daar gedownload.
- Voor een macro die een webadres opent, haalt de laptop het pictogram van die site van het web.
- Verder niets. Er is geen server en geen telemetrie. Elke bestemming staat vermeld in [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md).

Wat de laptop lokaal leest:

- Claude Code-transcripten, om tokens te tellen.
- Codex `sessions`-bestanden, voor status, tokens en limieten. De `auth.json` van Codex wordt nooit geopend.

Dollarbedragen zijn schattingen op basis van de catalogusprijzen van de API, en dat staat ook op het scherm. Bij een model zonder gepubliceerde prijs staat “minstens”.

Codex moet de Edgepad-plug-in vertrouwen voordat de goedkeuringen werken. Dat doe je in Codex zelf, niet in Edgepad. Typ in de Codex CLI `/hooks` en vertrouw Edgepad. Ga in de Codex-desktopapp naar Settings > Hooks > Review hooks. Het venster Integraties wacht tot de eerste gebeurtenis binnenkomt.

Open het venster Integraties via het pictogram in het meldingsgebied > **Integraties…** op Windows en Linux, of het pictogram in de menubalk > **Integraties…** op macOS. De AI-tegel verschijnt pas bij Bediening op de telefoon nadat je hier iets hebt verbonden.

Claude Code verbinden:

1. Installeer Claude Code op deze computer als je dat nog niet hebt gedaan: https://claude.com/claude-code
2. Klik op **Verbinden**. Edgepad voegt zijn plug-in toe aan Claude Code.
3. Start open Claude Code-sessies opnieuw, of typ daarin `/reload-plugins`.
4. Zet op je telefoon Instellingen › Ontwikkelaarsmodus aan en open daarna Bediening › Ontwikkelaar.

Codex verbinden:

1. Installeer Codex op deze computer als je dat nog niet hebt gedaan: https://developers.openai.com/codex
2. Klik op **Verbinden**. Edgepad voegt zijn plug-in toe aan Codex.
3. Typ in Codex `/hooks` en vertrouw Edgepad. In de Codex-app: Settings > Hooks > Review hooks.
4. Zet op je telefoon Instellingen › Ontwikkelaarsmodus aan en open daarna Bediening › Ontwikkelaar. Het verschijnt zodra Codex zijn eerste gebeurtenis stuurt.

Na een Edgepad-update die de hooks van de plug-in wijzigt, slaat Codex ze over tot je ze opnieuw vertrouwt. Edgepad toont dan een melding: typ `/hooks` in Codex en vertrouw Edgepad opnieuw.

Gemini CLI verbinden:

1. Installeer Gemini CLI op deze computer als je dat nog niet hebt gedaan.
2. Klik op **Verbinden**. Edgepad voegt zijn hooks toe aan de instellingen van Gemini CLI.
3. Start geopende Gemini CLI-sessies opnieuw.

OpenCode verbinden:

1. Installeer OpenCode op deze computer als je dat nog niet hebt gedaan.
2. Klik op **Verbinden**. Edgepad voegt zijn plug-in toe aan de plug-inmap van OpenCode.
3. Start geopende OpenCode-sessies opnieuw.

Druk voor elke AI-tool op **Loskoppelen** in het venster Integraties voordat je Edgepad verwijdert. Anders blijft er in elke tool een oude vermelding achter.

</details>

<details>
<summary><b>Ontwikkelen</b></summary>

Je hebt JDK 17 en de Android SDK nodig voor de telefoon, de .NET SDK uit `global.json` voor Windows en Linux, een Mac met Xcode voor de Mac-app, Node 26.15.1 of nieuwer voor de website en PowerShell 7 voor de controle. Installeer alleen wat je nodig hebt voor het onderdeel dat je aanpast. Eén opdracht controleert alles wat uitgevoerd kan worden:

```powershell
pwsh scripts/check.ps1                  # formats in place, then checks everything
pwsh scripts/check.ps1 -Ci              # what CI runs: fails on unformatted code instead of fixing it
```

Releases worden gebouwd en gepubliceerd door de beheerder; [CHANGELOG.md](../../CHANGELOG.md) somt op wat elke release veranderde.

</details>

## Documentatie

- [docs/USER-GUIDE.md](../USER-GUIDE.md)
- [docs/ARCHITECTURE.md](../ARCHITECTURE.md)
- [docs/PROTOCOL.md](../PROTOCOL.md)
- [docs/DEVELOPING.md](../DEVELOPING.md)
- [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md)
- [getedgepad.com/docs](https://getedgepad.com/docs)

## Beveiliging

Alleen een telefoon die met de laptop is gekoppeld, kan verbinden, en alleen een telefoon waarvoor je **Vertrouwen** kiest, wordt toegelaten. Elke vertrouwde telefoon heeft volledige controle op toetsenbordniveau over de laptop, tenzij hij beperkt is tot speler 2 (alleen een gamepad), dus vertrouw alleen je eigen apparaten. Een optionele pincode, die alleen op de laptop wordt ingesteld, voegt een blokkering toe tegen raden. Er is geen server, geen account en geen telemetrie. Elke toestemming, gegevensstroom en internethost staat vermeld in [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md). De grenzen en bekende beperkingen staan in [SECURITY.md](../../SECURITY.md) (meld een beveiligingslek privé, zoals daar beschreven); de niveaus en de pincode worden uitgelegd in de [gebruikershandleiding](../USER-GUIDE.md#security-levels-and-the-pin).

## Bijdragen

- **Een bug, of iets wat Edgepad zou moeten kunnen:** [open een issue](https://github.com/akshit-bansal11/edgepad/issues/new/choose). De sjablonen voor bugmeldingen en functieverzoeken vragen precies om de gegevens die nodig zijn om ermee aan de slag te gaan. Open er eerst een voordat je iets groters dan een kleine fix begint, zodat we het ontwerp kunnen bespreken voordat de code er staat.
- **Een beveiligingslek:** meld het privé, zoals [SECURITY.md](../../SECURITY.md) beschrijft, en niet in een openbaar issue.
- **Iemand die zich misdraagt:** iedereen hier valt onder de [gedragscode](../../CODE_OF_CONDUCT.md), en daar staat hoe je een overtreding privé meldt.

De indeling van de repository, de controles per app, hoe je alles lokaal draait en wat de tests controleren, staan in [docs/DEVELOPING.md](../DEVELOPING.md); hoe je een wijziging terugstuurt, staat in [CONTRIBUTING.md](../../CONTRIBUTING.md).

## Ondersteuning

Edgepad is gratis en blijft gratis. Als je het handig vindt en dat met een bijdrage wilt laten merken, zijn er drie manieren:

- **[Ko-fi](https://ko-fi.com/akshit_bansal11)**, vanuit de hele wereld.
- **[PayPal](https://paypal.me/AkshitBansal141)**, vanuit de hele wereld.
- **UPI**, vanuit elke UPI-app in India: `artistbansal2004@okaxis`

Een ster, een bugmelding of het doorvertellen aan iemand helpt net zo veel. Vragen, ideeën en opstellingen zijn welkom op de [Discord-server](https://discord.gg/3TmAEYzX5), en al het andere via [support@getedgepad.com](mailto:support@getedgepad.com).

## Licentie

[MIT](../../LICENSE).

## Dankwoord

- Met dank aan [@HaujetZhao](https://github.com/HaujetZhao) voor het vragen om vertalingen ([#63](https://github.com/akshit-bansal11/edgepad/issues/63)) en om Tekst typen op het bedieningsvlak ([#65](https://github.com/akshit-bansal11/edgepad/issues/65)), beide zo duidelijk beschreven dat ze vlot te bouwen waren, en voor de beoordeling hierboven.

<details>
<summary><b>Licenties van derden en handelsmerken</b></summary>

- De pictogrammen van de telefoonapp zijn van Edgepad zelf, ervoor ontworpen (24 px-raster, lijndikte 1,5, afgeronde uiteinden). De pictogrammen van de desktopapps zijn van [Lucide](https://lucide.dev), ISC licence; de enkele die van Feather komen, vallen onder MIT. De desktopapps tekenen de eigen paden van Lucide en de licentietekst wordt naast de pictogrammen in de exe meegeleverd. De APK bevat deze ook als `assets/licenses/Lucide-LICENSE.txt`, omdat de muzieknoot in het applogo nog van Lucide is.
- Het lettertype is [Lato](https://www.latofonts.com), door Łukasz Dziedzic, SIL Open Font License 1.1. Beide apps leveren het mee, en de licentie zit in de APK als `assets/licenses/Lato-OFL.txt` en in de exe naast de lettertypen. De website gebruikt voor code ook [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), onder dezelfde licentie.
- De logo’s van de mediaspelers (Spotify, Netflix, YouTube en de rest, in `android/app/src/main/res/raw`) zijn handelsmerken van hun eigenaren. De telefoon toont er alleen een om aan te geven welke app op de laptop afspeelt; dat houdt geen aanbeveling door of verbondenheid met een van hen in. De SVG-bestanden zijn door de beheerder aangeleverd en worden getekend zoals aangeleverd.
- De Windows-app gebruikt [NAudio](https://github.com/naudio/NAudio) (MIT), `System.Management` en [Nefarius.ViGEm.Client](https://github.com/nefarius/ViGEm.NET) (MIT); de Linux-app gebruikt [Avalonia](https://avaloniaui.net), Avalonia.Desktop en Avalonia.Themes.Fluent (12.2.1, MIT) en Tmds.DBus.Protocol (0.95.2, MIT), waarvan elke licentie uit de nuspec van het pakket is gelezen; Avalonia brengt ook SkiaSharp (3.119.4) en HarfBuzzSharp (8.3.1.3) mee met hun `NativeAssets.Linux`-pakketten (MIT), waarvan de native bibliotheken in de Linux-app worden gebundeld en code bevatten van Skia, HarfBuzz, FreeType, libpng, zlib en andere onder hun eigen licenties, vermeld in de `THIRD-PARTY-NOTICES.txt` van die pakketten; de telefoonapp gebruikt [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (Apache 2.0), [ZXing](https://github.com/zxing/zxing) core en AndroidX CameraX en Transition (alle Apache 2.0); de Windows- en Linux-app tekenen de koppel-QR-code met [QRCoder](https://github.com/codebude/QRCoder) (MIT). De licentievermeldingen van elk pakket dat elke desktopapp bundelt en van de .NET-runtime worden tijdens het bouwen geschreven door `scripts/notices.sh`: ingesloten in de exe als `THIRD-PARTY-NOTICES.txt` en in het Linux-archief onder `licenses/`. [ViGEmBus](https://github.com/nefarius/ViGEmBus) (BSD 3-Clause) is een aparte installatie en wordt niet met Edgepad meegeleverd.

</details>

<details>
<summary><b>Sterrengeschiedenis</b></summary>

[![Grafiek met sterrengeschiedenis](https://api.star-history.com/svg?repos=akshit-bansal11/edgepad&type=Date)](https://star-history.com/#akshit-bansal11/edgepad&Date)

</details>
