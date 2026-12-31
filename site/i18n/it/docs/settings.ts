import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Inizia da qui",
  "docs.settings.title": "Impostazioni",
  "docs.settings.lede":
    "Un solo file SharedPreferences contiene tutto. Le posizioni dei righelli e la mappa dei gesti sono salvate per nome di enum, così rinumerare un’azione non può mai rimappare un angolo in silenzio.",
  "docs.settings.intro":
    "Il telefono ha un’unica schermata Impostazioni con la ricerca, e raccoglie tutte le impostazioni. L’ingranaggio del touchpad e dei Controlli la apre; quello di un’altra schermata apre la pagina di quella schermata, se ne ha una. I suoi gruppi sono Connessione, Touchpad e righelli, Schermate e strumenti, Aspetto e sensazioni, e Guida. Overlay ha una riga propria, la prima sotto Aspetto e sensazioni.",
  "docs.settings.cardSurfaceTitle": "Touchpad e righelli",
  "docs.settings.cardSurfaceBody":
    "Gesti (cosa fa un dito tenuto fermo, la mappa a tre e quattro dita, Forme, velocità di puntatore e scorrimento, scorrimento naturale), Righelli (Angoli e Angoli divisi, Sensazione dei righelli, Nascondi righelli, Righelli fluttuanti) e Profili per app.",
  "docs.settings.cardControlsTitle": "Schermate e strumenti",
  "docs.settings.cardControlsBody":
    "Controlli (dimensione icone, etichette, riquadri per pagina), Tastiera, l’editor delle disposizioni del gamepad, Macro (quante per pagina, icone ed etichette, aggiunta dalle app del portatile), Cattura e annotazione, e Presentatore.",
  "docs.settings.cardSystemTitle": "Connessione, Aspetto e sensazioni, Guida",
  "docs.settings.cardSystemBody":
    "Connessione raccoglie i tuoi portatili e la Condivisione (appunti, notifiche, fotocamera, controllo dal portatile, fotogrammi). Aspetto e sensazioni raccoglie Overlay, aspetto (tema, orientamento, lingua, sfondo) e accessibilità. Guida raccoglie la guida, la Modalità sviluppatore e Informazioni su Edgepad, con gli aggiornamenti.",
  "docs.settings.themeP":
    "Da Android 12 il tema è applicato con la modalità notte per app del sistema, tramite `UiModeManager.setApplicationNightMode`; Edgepad ricorda anche se hai scelto Sistema, Scuro o Chiaro. Le posizioni degli elementi multimediali sono salvate come frazioni di larghezza e altezza della superficie, così una disposizione fatta in verticale mantiene la forma in orizzontale.",
  "docs.settings.orientationP":
    "L’orientamento è un interruttore (verticale o orizzontale), non una rotazione libera. Dalla 4.0.0 vale per ogni schermata tranne la tastiera, il gamepad e l’editor del gamepad, che restano orizzontali qualunque sia l’impostazione. Dalla 3.0.0 fino ad allora valeva solo per l’area di controllo e per le due tele che la rappresentano, l’editor del layout dei media e la tela delle forme; ogni altra schermata seguiva il telefono.",
  "docs.settings.devicesHeading": "Dispositivi e connessione",
  "docs.settings.devicesP1":
    "I portatili memorizzati si connettono all’apertura di Edgepad. Disconnetti lo interrompe finché non tocchi di nuovo il portatile; se non c’è nulla di memorizzato, tocca un portatile per connetterti. Puoi connettere più portatili insieme. Quello attivo è il portatile che i controlli stanno pilotando; tocca **Rendi attivo** per cambiare. Per aprire Controlli, connettiti prima a un portatile.",
  "docs.settings.devicesP2":
    "**Riconnetti automaticamente** connette i portatili memorizzati all’apertura di Edgepad e riprova quando una connessione cade. **Resta connesso in background** mantiene connessi i tuoi portatili mentre Edgepad è ridotta a icona, con una notifica per disconnettere; i portatili restano connessi quando te ne vai, e ti disconnetti da quella notifica. È attivo per impostazione predefinita. Se lo disattivi, si disconnettono poco dopo che hai lasciato l’app, e i trasferimenti di file possono non riuscire.",
  "docs.settings.devicesP3":
    "Quando un portatile smette di rispondere, il telefono dice che è fuori portata, ogni controllo viene messo in pausa e nulla di ciò che premi viene messo in coda. Mostra a quale tentativo di riprova è. Quando rinuncia, controlla che il portatile sia sveglio con Edgepad in esecuzione, oppure vai in Dispositivi.",
  "docs.settings.devicesP4":
    "Quando c’è un codice di associazione Wi-Fi o USB sul telefono, digitalo in Edgepad su quel portatile; lì si apre una finestra e, se non succede, apri il menu di Edgepad sul portatile. Se il portatile dice che il codice era sbagliato, tocca **Non corrispondono**: al suo posto potrebbe rispondere un altro dispositivo.",
  "docs.settings.devicesP5":
    "Aggiornare l’app del telefono da Impostazioni scarica l’aggiornamento e riavvia Edgepad, che disconnette i tuoi portatili; Android può chiederti di confermare. Per una versione principale, aggiorna anche Edgepad sul portatile alla stessa versione. Se Android blocca l’aggiornamento, consenti a Edgepad di installare gli aggiornamenti nelle impostazioni di Android, poi riprova.",
  "docs.settings.filesHeading": "Dove il portatile tiene le cose",
  "docs.settings.filesTitle": "File del portatile",
  "docs.settings.filesCaption":
    "Il log è anche nel menu dell’area di notifica, sotto Apri il log.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   gli indirizzi Bluetooth dei telefoni autorizzati, uno per riga
%LOCALAPPDATA%\\Edgepad\\edgepad.log         connessioni, rifiuti, frame persi,
                                           e i lotti di input che Windows ha rifiutato
~/Library/Application Support/Edgepad/trusted-phone.txt   lo stesso, su un Mac
~/Library/Logs/Edgepad/edgepad.log                        il log, su un Mac
~/.config/edgepad/trusted-phone.txt                       lo stesso, su Linux
~/.local/share/Edgepad/edgepad.log                        il log, su Linux`,
} satisfies Record<keyof typeof en, string>;

export default settings;
