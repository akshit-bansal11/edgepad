import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Inizia da qui",
  "docs.install.title": "Download e installazione",
  "docs.install.lede":
    "Entrambe le metà vengono dalla stessa versione, {version}. I link qui sotto portano dritti a ciascun file; [tutti i download](allDownloads) sono nella pagina di rilascio su GitHub. Installa sempre entrambe dalla stessa versione: le due si rifiutano a vicenda durante lo scambio iniziale quando le versioni sono diverse, e ognuna dice quale delle due è più vecchia.",
  "docs.install.testingNoteLabel": "In prova",
  "docs.install.testingNoteP1":
    "**Mac e Linux sono ancora in prova. Usali a tuo rischio.**",
  "docs.install.testingNoteP2":
    "L’app per Windows è quella che è stata eseguita su un portatile vero. L’app per Mac è stata compilata e testata con unit test in CI, e l’app per Linux non è ancora stata vista funzionare su un portatile Linux. Aspettati qualche spigolo, e segnala quello che trovi.",
  "docs.install.tabPhone": "Telefono",
  "docs.install.windowsVersionBadge": "Windows 10 versione 2004 o successiva",
  "docs.install.windowsArchBadge": "64 bit",
  "docs.install.windowsStep1":
    "Scarica {file}. È un unico file autonomo; non serve installare altro, e il portatile non ha bisogno di .NET.",
  "docs.install.windowsStep1Setup":
    "Scarica {file} ed eseguilo: installa Edgepad per il tuo account, senza diritti di amministratore e senza bisogno di .NET. Per usarlo senza installarlo, scarica invece {portable}: la stessa app in un unico file portatile.",
  "docs.install.windowsStep2":
    "Eseguilo. Non è firmato digitalmente, quindi prima chiede SmartScreen: scegli **Ulteriori informazioni**, poi **Esegui comunque**.",
  "docs.install.windowsStep3":
    "Sta nell’area di notifica. Il menu, dall’alto in basso: se un telefono è connesso, **Aggiornamento disponibile** quando ce n’è uno, una riga per qualunque cosa richieda la tua attenzione (come **Consenti tramite Firewall di Windows…**), poi **Connessioni Wi-Fi e USB**, **Condividi appunti**, **Avvia con Windows**, **Macro…**, **Sicurezza…**, **Documentazione**, **Apri il log** e **Esci da Edgepad**. Ha anche **Invia un file**, **Cronologia degli appunti**, **Integrazioni…** e **Riavvia come amministratore**, che permette all’input di raggiungere le finestre con privilegi elevati.",
  "docs.install.windowsUpdateP":
    "L’app si aggiorna sul posto: controlla l’elenco firmato degli hash dei file della versione, poi sostituisce se stessa. Eseguire a mano un {file} più recente chiede alla copia in esecuzione di uscire e ne prende il posto. Avviare due volte la stessa versione mostra «Edgepad è già in esecuzione» e la seconda copia esce.",
  "docs.install.vigemNoteLabel": "Facoltativo: ViGEmBus, per il gamepad",
  "docs.install.vigemNoteP1":
    "Il gamepad funziona anche senza. Ogni controllo può essere assegnato a un tasto della tastiera, ed è quello che il pad invia quando il portatile non ha un driver per i controller, che è lo stato in cui si trovano quasi tutti i portatili.",
  "docs.install.vigemNoteP2":
    "Installa {vigemBus} e Edgepad collega invece a Windows un vero controller Xbox virtuale. I giochi che hanno sempre accettato solo un controller si possono allora giocare dal telefono, e uno stick è uno stick e non quattro tasti: stick e grilletti portano tutta la loro gamma analogica. È un driver kernel firmato di terze parti, installato da te e non da Edgepad.",
  "docs.install.vigemNoteP3":
    "Non devi mai indovinare in quale dei due casi ti trovi. Il portatile risponde a ogni richiesta del controller con un token `PAD_STATUS`, e la schermata del gamepad dice *modalità tastiera* e quale dei tre motivi è stato, invece di restare muta. Un ViGEmBus installato mentre Edgepad è in esecuzione viene notato alla riconnessione successiva.",
  "docs.install.macVersionBadge": "macOS 13 o successivo",
  "docs.install.macArchBadge": "Apple Silicon e Intel",
  "docs.install.macStep1":
    "Scarica {file}, che contiene `Edgepad.app`. Spostalo in Applicazioni e aprilo.",
  "docs.install.macStep2":
    "Non è notarizzato, quindi macOS lo rifiuta la prima volta: scegli **Apri comunque** in Impostazioni di Sistema > Privacy e sicurezza.",
  "docs.install.macStep3":
    "Sta nella barra dei menu. Consenti il Bluetooth quando viene chiesto, poi scegli **Consenti a Edgepad di controllare questo Mac…** nel suo menu per aprire il riquadro del controllo dell’input (Accessibilità, che da macOS 27 si chiama «Device Control and Data Access»). Senza di esso macOS scarta in silenzio ogni movimento del puntatore e ogni pressione di tasto che l’app invia.",
  "docs.install.macStep4":
    "**Avvia al login** nello stesso menu lo tiene in esecuzione. Se l’input continua a non fare nulla dopo averla concessa, esci da Edgepad dalla barra dei menu e aprilo di nuovo.",
  "docs.install.macAfterUpdateLabel": "Dopo un aggiornamento",
  "docs.install.macAfterUpdateNote":
    "La firma è ad hoc, quindi macOS tratta ogni nuova versione come un’app diversa e l’autorizzazione per l’input va concessa di nuovo dopo un aggiornamento.",
  "docs.install.macTestingNote":
    "L’app per Mac è stata compilata e testata con unit test in CI, ma non è ancora stata eseguita su un Mac vero, e non ha un controller virtuale. Mostra In riproduzione e la posizione per Musica e Spotify. Offre Connessioni Wi-Fi; l’USB non è supportato lì. Il README elenca che cosa è diverso.",
  "docs.install.linuxBadge": "Linux a 64 bit con BlueZ",
  "docs.install.linuxStep1": "Scarica {file} e controllalo rispetto a {sums}.",
  "docs.install.linuxStep1WithArm":
    "Scarica {file} (o, su una macchina ARM, {armFile}) e controllalo rispetto a {sums}.",
  "docs.install.linuxStep2":
    "Estrailo ed esegui l’installer come root (comandi qui sotto).",
  "docs.install.linuxStep3":
    "Esci e rientra una volta così la tua sessione ottiene l’accesso a `/dev/uinput`, poi avvia Edgepad dal launcher o esegui `edgepad`.",
  "docs.install.linuxCodeTitle": "Installazione su Linux",
  "docs.install.linuxCodeCaption":
    "Poi esci e rientra una volta. sudo ./install.sh /opt/edgepad installa sotto un altro prefisso, e sudo ./install.sh --uninstall lo rimuove.",
  "docs.install.linuxInstallerLabel": "Che cosa fa l’installer",
  "docs.install.linuxInstallerP1":
    "`install.sh` copia solo file e carica un modulo; non scarica nulla. Mette `edgepad` in `/usr/local/bin`, la voce del launcher e l’icona sotto `/usr/local/share`, una regola udev in `/etc/udev/rules.d` e `uinput` in `/etc/modules-load.d`, poi esegue `modprobe uinput`. `--uninstall` rimuove tutto e lascia le tue impostazioni in `~/.config/edgepad`.",
  "docs.install.linuxInstallerP2":
    "L’app è un unico file autonomo, quindi non serve installare .NET. Le servono BlueZ per il Bluetooth, `wpctl` (PipeWire) o `pactl` per il righello del volume, systemd-logind per Blocca e la luminosità, e `xdg-open` per le macro che aprono un file, una cartella o un indirizzo web e per Apri il log e Documentazione. `wl-copy` su Wayland o `xclip` su X11 è facoltativo, per digitare testo che non sia ASCII semplice. GNOME ha bisogno dell’estensione AppIndicator per mostrare l’icona nell’area di notifica.",
  "docs.install.linuxTestingNote":
    "Su Wayland, annota gira sotto XWayland e il compositor può ignorare la sua richiesta di stare sempre in primo piano, quindi funziona come meglio può: il telefono mostra il riquadro Annota solo quando può funzionare. Le scorciatoie per Visualizzazione attività, mostra desktop, ricerca, notifiche e cambio di desktop cambiano da desktop a desktop; le tabelle per GNOME e KDE sono state scritte a memoria e non sono verificate, e su qualsiasi altro desktop quelle azioni non fanno nulla. Il file `docs/LINUX.md` nel repository elenca tutto ciò che non è stato visto funzionare.",
  "docs.install.phoneVersionBadge": "Android 10 o successivo",
  "docs.install.phoneStep1":
    "Scarica {file} sul telefono e aprilo. Se il browser avverte che questo tipo di file può danneggiare il dispositivo, tocca **Scarica comunque**.",
  "docs.install.phoneStep2":
    "Se Android dice che il browser (o File) potrebbe non poter installare app, tocca **Impostazioni** e consentigli di installare app sconosciute, poi torna indietro. Se Play Protect chiede, scegli **Installa comunque**. Le richieste esatte cambiano con la versione di Android e con il produttore.",
  "docs.install.phoneStep3":
    "Al primo avvio, consenti l’autorizzazione **Dispositivi nelle vicinanze**. Edgepad la usa per vedere i portatili già associati via Bluetooth e, se attivi Connessioni Wi-Fi e USB, per trovare portatili sulla tua rete.",
  "docs.install.phoneStep4":
    "Le versioni successive si installano sopra questa e mantengono le tue impostazioni. Il telefono pubblica un avviso e offre **Più tardi** e **Salta questa versione**; anche **Impostazioni > Informazioni e aggiornamenti** e la riga **Aggiornamento disponibile** del portatile te lo dicono. Aggiorna entrambe le metà insieme.",
  "docs.install.pairingHeading": "Associazione e prima connessione",
  "docs.install.pairingStep1":
    "Per il Bluetooth, associa una volta il telefono al portatile nelle impostazioni del portatile stesso: su Windows **Impostazioni > Bluetooth e dispositivi**, su macOS **Impostazioni di Sistema > Bluetooth**, oppure nelle impostazioni Bluetooth del tuo desktop Linux. Conferma il codice su entrambi i lati quando il sistema operativo lo mostra. Edgepad non aggiunge nulla a questo passaggio. Wi-Fi e USB usano invece un proprio codice di associazione monouso (vedi sotto).",
  "docs.install.pairingStep2":
    "Tieni Edgepad in esecuzione nell’area di notifica del portatile o, su un Mac, nella barra dei menu. Deve essere già in esecuzione prima che il telefono provi a connettersi: dal lato del portatile non c’è né ricerca automatica né nuovo tentativo.",
  "docs.install.pairingStep3":
    "Apri Edgepad sul telefono e tocca il portatile. La prima volta il portatile chiede **Autorizzare NAME?** (NAME è il telefono); scegli **Autorizza**. A ogni telefono associato viene chiesto una volta, e ogni telefono che autorizzi viene memorizzato. Per dimenticare dei telefoni, apri **Sicurezza…** nel menu dell’area di notifica o della barra dei menu: elenca i telefoni autorizzati, ognuno con **Dimentica**, e ha **Dimentica tutti…**. Un telefono alla volta pilota il portatile: un telefono autorizzato che si connette prende il posto di quello connesso, e il telefono che ha sostituito viene rifiutato per 30 secondi prima di potersi riconnettere con Riprova.",
  "docs.install.pairingStep4":
    "Il telefono ricorda il portatile e si riconnette quando l’app si apre. Se il collegamento cade dopo uno scambio iniziale completato, il telefono riprova fino a dieci volte, a due secondi di distanza, e lo dice; un pulsante **Smetti di riprovare** lo chiude prima del previsto. Disconnettersi di proposito non fa riprovare. Il telefono resta connesso a ogni portatile a cui ti colleghi e scegli tu quale controllare; con Rimani connesso attivo, una notifica tiene il collegamento e continua a riprovare con «Riconnessione a NAME…» mentre Edgepad è ridotta a icona. Condividi appunti parte disattivato e Rimani connesso parte attivo; entrambi sono mostrati al primo avvio.",
  "docs.install.wifiHeading": "Connessioni Wi-Fi e USB",
  "docs.install.wifiIntro":
    "Facoltative, disattivate finché non le attivi. Wi-Fi e USB sono state provate con un telefono Android e un portatile Windows, non con un Mac né con un portatile Linux, quindi lì aspettati qualche spigolo.",
  "docs.install.wifiStep1":
    "Sul portatile, attiva **Connessioni Wi-Fi e USB** nel menu dell’area di notifica (su un Mac, **Connessioni Wi-Fi**; l’USB non è supportato lì). Al primo avvio il portatile chiede **Permettere ai telefoni di trovare questo portatile?**: scegli **Consenti**.",
  "docs.install.wifiStep2":
    "Su Windows, consenti la richiesta del firewall, oppure scegli una volta **Consenti tramite Firewall di Windows…** nel menu. Edgepad ascolta sulla porta 47321.",
  "docs.install.wifiStep3":
    "Per il Wi-Fi, metti entrambi sulla stessa rete. Per l’USB, collega il cavo e attiva **Tethering USB** sul telefono. Poi apri Edgepad sul telefono, scegli il portatile sotto Dispositivi e consenti **Dispositivi nelle vicinanze** se viene chiesto. Se il portatile non è nell’elenco, usa **Aggiungi tramite indirizzo** e digita il suo indirizzo (`192.168.1.20`, oppure con una porta se non è 47321).",
  "docs.install.wifiStep4":
    "Il telefono mostra un codice di associazione di sei cifre. Digitalo nella finestra di associazione del portatile («Digita il codice di associazione mostrato sul telefono:») prima che scada. Su Windows la finestra ha una casella per cifra, e incollando le riempie tutte. Poi tocca **Sì, associato** sul telefono se il portatile ha detto che il codice corrisponde. Dopo di che il portatile viene memorizzato.",
  "docs.install.wifiStep5":
    "Oppure salta il codice: scegli **Associa un telefono** sul portatile, che mostra un codice QR per due minuti, e scansionalo da **Dispositivi › Scansiona QR** sul telefono. Ogni codice QR associa una volta sola.",
} satisfies Record<keyof typeof en, string>;

export default install;
