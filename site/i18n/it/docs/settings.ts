import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Inizia da qui",
  "docs.settings.title": "Impostazioni",
  "docs.settings.lede":
    "Un solo file SharedPreferences contiene tutto. Le posizioni dei righelli e la mappa dei gesti sono salvate per nome di enum, così rinumerare un’azione non può mai rimappare un angolo in silenzio.",
  "docs.settings.intro":
    "Ogni schermata ha le proprie impostazioni dietro il proprio ingranaggio, e le impostazioni di una funzione stanno solo lì. Dalla 4.0.0 il vecchio centro impostazioni unico è diviso così. La schermata Impostazioni del telefono è a sezioni, in questo ordine: Area di controllo, Tastiera, Gamepad, Macro, Presentatore, Cattura e annota, Appunti e file, Sviluppatore, Dispositivi e connessione, Aspetto dell’app, Lingua, Aiuto, e Informazioni e aggiornamenti. Cattura e annota contiene anche il colore, lo spessore e l’opacità della penna.",
  "docs.settings.cardSurfaceTitle": "Impostazioni dell’area di controllo",
  "docs.settings.cardSurfaceBody":
    "Dall’ingranaggio dell’area di controllo: Touchpad (velocità del puntatore e dello scorrimento, scorrimento naturale, la mappa a tre e quattro dita e i suggerimenti sullo schermo, che sono disattivati per impostazione predefinita), Forme (disegnane una, assegnala, eliminala), Pressione con un dito, Righelli (Angoli e Angoli divisi, Profili app, Comportamento dei righelli (sensibilità allo scorrimento, condivisa o per tipo di righello, lunghezza e altezza del righello, scatti aptici, aggancio ai valori tondi, con un’anteprima dal vivo), Nascondi righelli e Dial flottanti) e Schermo (Overlay, e Sfondo: un colore dei controlli, un colore, una sfumatura o un’immagine dietro l’area di controllo, e una griglia, dei punti o una scacchiera sopra).",
  "docs.settings.cardControlsTitle": "Tastiera, gamepad e macro",
  "docs.settings.cardControlsBody":
    "Ognuno ha il proprio ingranaggio e contiene tutto ciò che riguarda il proprio controllo: la dimensione del testo della tastiera, la tela e la libreria dei layout del gamepad, quante macro si vedono in una pagina, se un pulsante macro mostra solo l’icona o l’icona e l’etichetta, e l’aggiunta di una macro dalle app del portatile.",
  "docs.settings.cardSystemTitle": "Impostazioni di sistema",
  "docs.settings.cardSystemBody":
    "Dall’ingranaggio della schermata Dispositivi o dall’ultima riga delle impostazioni dell’area di controllo, e solo ciò che vale ovunque: il portatile, il tema, verticale o orizzontale, Resta connesso in background, Lingua (15 lingue su Android 13 e versioni successive), la guida e gli aggiornamenti. La guida si apre alla prima esecuzione e di nuovo da qui.",
  "docs.settings.themeP":
    "Il tema è la modalità notte per app del sistema stesso, impostata tramite `UiModeManager.setApplicationNightMode`, quindi Edgepad non ne salva una propria preferenza. Le posizioni dei pezzi dei media sono salvate come frazioni della larghezza e dell’altezza dell’area di controllo, così un layout fatto in verticale mantiene la sua forma in orizzontale.",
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
