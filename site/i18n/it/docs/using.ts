import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "Inizia da qui",
  "docs.using.title": "Come si usa",
  "docs.using.lede":
    "Tutto lo schermo del telefono è l’area di controllo. Un tocco viene classificato dove inizia: dentro la zona di un angolo appartiene a quel righello per tutta la sua vita, su un elemento dei media o su un pulsante in alto al centro è una pressione di pulsante, ovunque altro è il touchpad.",
  "docs.using.surfaceHeading": "L’area di controllo",
  "docs.using.colWhere": "Dove",
  "docs.using.colTouch": "Tocco",
  "docs.using.colLaptopDoes": "Il portatile fa",
  "docs.using.surfaceCornerWhere": "Un righello d’angolo",
  "docs.using.surfaceCornerSlideTouch": "scorri",
  "docs.using.surfaceCornerSlideLaptop": "Gira quel righello. In senso orario alza.",
  "docs.using.surfaceCornerTapTouch": "tocca",
  "docs.using.surfaceCornerTapLaptop":
    "L’azione del righello: muto, riproduci/pausa, Visualizzazione attività, reimposta zoom.",
  "docs.using.surfaceOneFingerWhere": "Ovunque altro, un dito",
  "docs.using.surfaceOneFingerTouch": "muovi / tocca / resta fermo, poi muovi",
  "docs.using.surfaceOneFingerLaptop": "Puntatore / clic sinistro / trascinamento.",
  "docs.using.surfaceTwoWhere": "Due dita",
  "docs.using.surfaceTwoDragTouch": "trascina",
  "docs.using.surfaceTwoDragLaptop": "Scorrimento, sui due assi.",
  "docs.using.surfaceTwoPinchTouch": "pizzica",
  "docs.using.surfaceTwoPinchLaptop": "Zoom (Ctrl+rotella).",
  "docs.using.surfaceTwoTapTouch": "tocca",
  "docs.using.surfaceTwoTapLaptop": "Clic destro.",
  "docs.using.surfaceMultiWhere": "Tre o quattro dita",
  "docs.using.surfaceMultiTouch": "tocca, scorri su, giù, a sinistra, a destra",
  "docs.using.surfaceMultiLaptop":
    "Quello che assegna Impostazioni. Dieci posizioni in tutto.",
  "docs.using.surfaceShapeWhere": "Ovunque altro, due dita",
  "docs.using.surfaceShapeTouch": "resta fermo finché non fa uno scatto, poi disegna",
  "docs.using.surfaceShapeLaptop":
    "L’azione o la macro assegnata alla forma disegnata. Un tratto non riconosciuto non fa nulla.",
  "docs.using.surfaceTopWhere": "In alto al centro",
  "docs.using.surfaceTopTouch": "tocca uno dei quattro pulsanti",
  "docs.using.surfaceTopLaptop":
    "Da sinistra a destra: Controlli (tastiera, gamepad, macro, annota, cattura), Scrivi testo, Impostazioni e il blocco. Il blocco resta sul telefono.",
  "docs.using.surfaceBackWhere": "Indietro",
  "docs.using.surfaceBackLaptop":
    "Esce dall’area di controllo. Il collegamento resta attivo.",
  "docs.using.twoFingerNoteLabel": "Uno e due dita sono fissi",
  "docs.using.twoFingerNote":
    "Un dito: muovi, tocca per fare clic, resta fermo e poi muovi per trascinare. Due dita: trascina per scorrere, pizzica per lo zoom, tocca per il clic destro. Dalla 2.0.0 non sono più assegnabili: sono ciò che una mano si aspetta già da un touchpad, e un telefono che risponde diversamente sembra rotto invece che configurato. Tre e quattro dita restano assegnabili.",
  "docs.using.gesturesHeading": "Gesti predefiniti con tre e quattro dita",
  "docs.using.gesturesIntro":
    "Volutamente diversi da quelli di Windows. Ognuno si cambia in **Impostazioni > Gesti**.",
  "docs.using.colFingers": "Dita",
  "docs.using.colGesture": "Gesto",
  "docs.using.fingersThree": "Tre",
  "docs.using.fingersFour": "Quattro",
  "docs.using.gestureLeftRight": "sinistra / destra",
  "docs.using.gestureUp": "su",
  "docs.using.gestureDown": "giù",
  "docs.using.gestureTap": "tocca",
  "docs.using.gestureThreeLeftRight": "Desktop virtuale precedente / successivo",
  "docs.using.gestureThreeUp": "Visualizzazione attività",
  "docs.using.gestureThreeDown": "Mostra il desktop",
  "docs.using.gestureThreeTap": "Cerca",
  "docs.using.gestureFourLeftRight":
    "Scorri il cambio app. Alt resta premuto finché le dita sono appoggiate",
  "docs.using.gestureFourTap": "Notifiche",
  "docs.using.dialsHeading": "I righelli d’angolo",
  "docs.using.dialsP1":
    "Un righello è una riga che sta lungo il bordo dello schermo, piegandosi attorno all’angolo secondo la curvatura del display. Il dito fa scorrere la riga sotto un indicatore fisso; in senso orario il valore sale ovunque, come girando una manopola. Scorrendo oltre un piccolo margine si arma; non c’è nulla da tenere premuto. Le tacche si allungano mentre è armato, e parte uno scatto aptico per ogni tacca che passa. Un tocco senza scorrimento esegue invece l’azione del righello.",
  "docs.using.dialsP2":
    "Undici tipi si contendono quattro posti: volume, luminosità, posizione multimediale, zoom, cambio app, frequenza di aggiornamento, scorrimento, scorrimento orizzontale, desktop, schede del browser e il righello Dispositivi. Un angolo può anche restare vuoto. Con **Angoli divisi** attivo in **Impostazioni > Angoli**, ogni angolo riceve un righello su ciascuno dei suoi due bordi, otto posti in tutto. Il righello già presente resta sul bordo laterale, ogni posto accetta qualsiasi righello, e disattivandolo tornano i quattro righelli singoli com’erano. Un righello mostra il valore reale del portatile dai frame `STATE`, e trascinando invia frame `SET` assoluti.",
  "docs.using.focusHeading": "Mettere a fuoco e bloccare il pad",
  "docs.using.focusP1":
    "L’ultimo dei quattro pulsanti in alto è il blocco. Un tocco nasconde righelli e multimedia e lascia il touchpad. Un secondo tocco entro il tempo del doppio tocco blocca invece il touchpad e rimette righelli e multimedia, così il telefono può stare in tasca o sotto il palmo e rispondere solo ai righelli. Ogni tocco successivo restituisce l’intera superficie. Un pannello bloccato tiene il pulsante disegnato in inchiostro pieno, perché una superficie che inghiotte i tocchi in silenzio sembra un arresto anomalo.",
  "docs.using.focusP2":
    "La modalità vive nella vista: non viene né salvata né offerta come impostazione, visto che un telefono che tornasse su silenziosamente bloccato sembrerebbe rotto.",
  "docs.using.shapesHeading": "Forme",
  "docs.using.shapesP1":
    "Tieni due dita ferme sul touchpad finché la linea diventa continua (senti anche uno scatto se il feedback aptico è attivo), alzane uno e disegna con l’altro. In **Impostazioni > Forme**, disegnane una e assegnale qualcosa da eseguire. Al rilascio il tratto viene confrontato con le tue forme e viene eseguita quella corrispondente: un’azione del portatile, una macro, oppure la messa a fuoco o il blocco del pannello. Un tratto che non corrisponde a nulla non fa nulla, ed è la risposta giusta: altrimenti uno scarabocchio attiverebbe l’associazione più vicina.",
  "docs.using.shapesP2":
    "La modalità forme non si arma mentre trascini, e si ferma nell’istante in cui atterra un secondo dito, quindi lo scorrimento, il pizzico e gli scorrimenti con tre e quattro dita restano intatti. Un telefono senza forme disegnate si comporta esattamente come prima che ce ne fossero.",
  "docs.using.shapesP3":
    "Una nuova forma troppo vicina a una che hai già, o troppo piccola per distinguerla, viene rifiutata: disegnane una più distinta o più grande. Eliminare una forma significa che disegnarla non esegue più ciò a cui era assegnata.",
  "docs.using.macrosHeading": "Pulsanti macro",
  "docs.using.macrosP1":
    "Fino a 1000 macro, con un nome dato dal menu dell’area di notifica o della barra dei menu del portatile, o su Linux da un file di testo. Un telefono con la 5.5 o successiva le carica una pagina alla volta. Un telefono più vecchio riceve le prime 15, che è quanto un frame può nominare: quindici nomi da sedici byte con quattordici separatori fanno 254 dei 255 byte che un frame `TEXT` porta. Una macro salvata nell’editor di Windows o Mac mentre il telefono è connesso compare subito. Finché il portatile non ha inviato la sua lista lo schermo è vuoto: aggiungi macro dal menu Macro… di Edgepad nell’area di notifica del portatile (nella barra dei menu su un Mac), e compaiono appena invia la lista.",
  "docs.using.macrosP2":
    "La schermata mostra fino a 15 macro alla volta, impostate con **Macro sullo schermo** in **Impostazioni > Macro** (15 in partenza). Le altre macro del portatile, fino a 1000, proseguono su altre pagine che raggiungi scorrendo di lato; ogni pagina ha la stessa griglia e dei punti indicano la pagina. Una casella di ricerca trova una macro per nome. Le macro stanno in Controlli. Con un portatile precedente alla 5.5, il telefono mostra le prime 15.",
  "docs.using.macrosP3":
    "Tieni premuto un pulsante per sollevarlo, e gli altri si fanno da parte mentre lo trascini in un nuovo posto dentro la sua pagina; lascia e si sistema. Un tocco lo esegue comunque, non c’è una modalità di modifica separata, e TalkBack offre Sposta prima e Sposta dopo su ciascuno. L’ordine resta sul telefono, e un pulsante esegue sempre la stessa macro dovunque sia messo. I pulsanti stanno direttamente sullo sfondo con il feedback di pressione e di focus conservato, e un’ultima riga con meno pulsanti delle altre sta al centro sotto di essi.",
  "docs.using.macrosP4":
    "Le impostazioni delle macro possono elencare le app del portatile da cui scegliere, su Windows, Linux e Mac, così una macro si può aggiungere dal telefono. Scegliere un’app crea una macro che la apre sul portatile. Su Windows, un’app che non è nell’elenco va prima aggiunta al menu Start sul portatile; poi aggiorna l’elenco. Un’app che è già una macro compare come aggiunta, e un portatile che ha già il suo set completo di macro ti chiede di eliminarne una prima di aggiungerne un’altra.",
  "docs.using.clipboardHeading": "Condividi appunti",
  "docs.using.clipboardP1":
    "Il testo e le immagini copiati sul portatile arrivano subito sul telefono. Android lascia a Edgepad leggere gli appunti solo mentre è sullo schermo, quindi per inviare una copia dal telefono torna su Edgepad dopo aver copiato e parte in quel momento; toccare la notifica di Edgepad fa lo stesso. Copiare sul telefono e incollare sul portatile senza tornare su Edgepad non può funzionare.",
  "docs.using.clipboardP2":
    "Da Android 10 solo l’app sullo schermo può leggere gli appunti, quindi una copia fatta in un’altra app arriva al portatile quando torni su Edgepad. Un’opzione **Condividi su Edgepad** nel pannello di condivisione invia testo o un’immagine direttamente al portatile attivo.",
  "docs.using.clipboardP3":
    "Una foto grande viene inviata più piccola, e la copia di un gestore di password non viene mai inviata. Condivide solo il portatile che stai controllando, e il telefono e il portatile hanno ciascuno un interruttore.",
  "docs.using.securityHeading": "Livelli di sicurezza e PIN",
  "docs.using.securityP1":
    "Si impostano dal menu dell’area di notifica o della barra dei menu del portatile sotto **Sicurezza…**, mai dal telefono. Il livello 1, quello predefinito, è la domanda Autorizza NAME? e nient’altro. Il livello 2 chiede anche a ogni telefono un PIN di sei cifre la prima volta che si connette, e il livello 3 lo chiede a ogni connessione.",
  "docs.using.securityP2":
    "Il telefono lo chiede sul proprio tastierino, così nessuna app di tastiera vede le cifre. Non memorizza mai il PIN, e lo schermo non può essere catturato. Una risposta sbagliata mostra i tentativi rimasti; dopo cinque risposte sbagliate il portatile rifiuta quel telefono per 30 secondi, raddoppiando ogni altre cinque, fino a un’ora. I contatori stanno in memoria, quindi uscire dall’app del portatile li azzera, e cambiare il PIN o il livello fa reinserire il PIN a ogni telefono.",
  "docs.using.securityP3":
    "Un PIN dimenticato si può reimpostare solo sul portatile, con Reimposta PIN e dimentica i telefoni…, che rimuove il PIN, torna al livello 1 e dimentica ogni telefono autorizzato, così a ciascuno viene chiesto di nuovo Autorizza NAME?. Un PIN di sei cifre è solo un milione di valori, quindi quello che ferma i tentativi è il blocco. Non protegge da chi può copiare il file delle impostazioni del portatile, e il portatile conserva solo un hash con salt del PIN.",
  "docs.using.controlsHeading": "Controlli, annota, firma e cattura",
  "docs.using.controlsP1":
    "**Controlli** sulla superficie apre una finestra intitolata Controlli, con accanto la matita di modifica. La riga in alto è Controlli, Scrivi, Blocco e Impostazioni. I riquadri riempiono la finestra: Tastiera, Gamepad, Macro, Annota, Cattura, Appunti, Presentatore, Invia, Duplica schermo, Fotocamera, Usa come schermo e Statistiche, e Sviluppatore quando la Modalità sviluppatore è attiva e c’è uno strumento collegato. Un portatile mostra solo ciò che sa fare: niente riquadro Annota se non lo offre, niente riquadro Cattura se non può catturare. Sotto i riquadri, una riga di chip contiene Nascondi righelli, Nascondi multimedia, Oscura quando inattivo, Air mouse e Righelli fluttuanti. Un riquadro Alimentazione contiene Blocca, Sospendi, Iberna, Riavvia e Arresta. Il chip Modifica mostra tutti i riquadri; toccane uno per nasconderlo o mostrarlo, tieni e trascina per spostarlo. Indietro da tastiera, gamepad e cattura torna a Controlli.",
  "docs.using.controlsP2":
    "Annota disegna sullo schermo principale del portatile, con il telefono come penna assoluta: un tocco arriva nello stesso punto sul portatile, e funziona solo col tocco. Ha una penna, un evidenziatore, una linea, una freccia, un rettangolo e un’ellisse in otto colori o in qualunque colore scegli, con lo spessore e l’opacità che imposti, più Annulla e Cancella. L’interruttore Firma trasforma lo stesso pad in una firma: sul portatile non si vede nulla, viene offerta solo la penna, e Salva firma copia negli appunti un PNG trasparente e lo salva come `signature-yyyyMMdd-HHmmss.png` in una cartella `Edgepad` in Immagini, mai sopra una precedente. Cancella rimuove ogni tratto dallo schermo del portatile e non si può annullare. Passando a Firma il disegno fatto finora viene scartato e il portatile inizia una pagina nuova; tornando indietro una firma non salvata viene scartata. Annota funziona su Windows, sul Mac e su Linux; su Linux funziona come meglio può.",
  "docs.using.controlsP3":
    "Cattura preme la scorciatoia di cattura o di registrazione del portatile stesso. Per un’area, indica un angolo, tocca Area, poi trascina sul touchpad sotto i pulsanti fino all’angolo opposto; non c’è nulla da tenere premuto. Fino a quel trascinamento, su Windows e Mac i tocchi non inviano nulla, e su Windows Registra parte allo stesso modo. Con Salva su: Telefono, il portatile invia al telefono quello che ha appena catturato, non verificato su portatili veri.",
  "docs.using.colLaptop": "Portatile",
  "docs.using.colRegion": "Area",
  "docs.using.colWholeScreen": "Schermo intero",
  "docs.using.colRecording": "Registrazione",
  "docs.using.captureWindowsRegion": "Win+Maiusc+S",
  "docs.using.captureWindowsScreen": "PrtScn",
  "docs.using.captureWindowsRecord":
    "Win+Maiusc+R (serve uno Strumento di cattura recente; non verificato)",
  "docs.using.captureMacRegion": "Cmd+Maiusc+4",
  "docs.using.captureMacScreen": "Cmd+Maiusc+3",
  "docs.using.captureMacRecord": "Cmd+Maiusc+5",
  "docs.using.captureLinuxRegion": "Print",
  "docs.using.captureLinuxScreen": "Print",
  "docs.using.captureLinuxRecord":
    "Ctrl+Maiusc+Alt+R su GNOME, Meta+Alt+R su KDE (non verificato)",
  "docs.using.screensP1":
    "**Duplica schermo** mostra lo schermo del computer sul telefono. **Fotocamera** mostra la fotocamera del computer Windows, con Foto e Registra; foto e registrazioni (senza audio) si salvano sul telefono in Pictures/Edgepad e Movies/Edgepad. **Usa come schermo** trasforma il telefono in un secondo schermo di un computer Windows, via Wi-Fi o USB. Estendi e Solo telefono esistono solo su Windows e richiedono il driver video di Edgepad, che non è ancora su tutti i computer: non è firmato, quindi nessuna versione lo include. Duplica funziona senza.",
  "docs.using.screensP2":
    "Su un computer Windows, **Mostra lo schermo del telefono** e **Mostra la fotocamera del telefono** nel menu dell’area di notifica aprono il telefono in una finestra. Una barra sopra lo schermo del telefono ha Indietro, Home, App recenti, Notifiche, volume e luminosità del telefono, Screenshot, schermo intero e, finché il telefono offre il suo audio, il pulsante dell’altoparlante; per la fotocamera ha Foto, Registra e schermo intero. Da Indietro alla luminosità serve **Controllo dal computer** sul telefono, e la luminosità richiede anche l’autorizzazione Android a modificare le impostazioni di sistema, che il telefono chiede con una notifica. F11 attiva o lascia lo schermo intero, dove la barra torna quando il mouse tocca il bordo superiore. Senza Controllo dal computer, anche Esc lascia lo schermo intero; con esso, Esc è Indietro sul telefono. Screenshot e foto si salvano sul computer in Pictures\\Edgepad, le registrazioni (senza audio) in Videos\\Edgepad.",

  "docs.using.sendFileHeading": "Inviare file",
  "docs.using.sendFileP1":
    "Un file si muove nei due sensi, senza limite di dimensione via Wi-Fi e USB e fino a 2 GB via Bluetooth. Una cartella va con le sottocartelle. Sul telefono scegli **Controlli > Invia** o usa Condividi di Android. Su un portatile usa **Invia** nel menu dell’area di notifica o della barra dei menu; Windows ha anche «Invia a» di Esplora file, il Mac «Apri con» e il rilascio sull’icona, Linux `edgepad --send` e una voce Invia al telefono. Più file vanno uno dopo l’altro. Una scheda mostra nome, avanzamento e velocità, poi l’esito, con «Riprova» per quelli falliti. I nomi vengono resi sicuri, lo SHA-256 è controllato, un trasferimento interrotto riprende, e si muove un file alla volta per direzione. Via Wi-Fi o USB i dati usano un secondo socket che può agganciarsi solo a un telefono già collegato.",
  "docs.using.presenterHeading": "Presentatore e puntatore laser",
  "docs.using.presenterP1":
    "**Controlli > Presentatore** ha Diapositiva successiva e precedente, e i tasti del volume cambiano diapositiva mentre la schermata è aperta. Il pannello laser è sempre visibile. Il puntatore laser disegna un punto rosso vivo con alone sul portatile (Windows, Mac, Linux); non resta nulla, e il portatile cancella il punto se cade il collegamento. **Impostazioni > Presentatore** contiene la dimensione del laser (cinque passi) e Mostra scia, una coda che sfuma in 250 ms.",
  "docs.using.historyStatsHeading": "Cronologia degli appunti e Statistiche",
  "docs.using.historyStatsP1":
    "**Controlli > Appunti** elenca le ultime copie dal portatile e dal telefono, ciascuna con da dove viene e quanto tempo fa. Toccane una per inviarla di nuovo; un elenco vuoto dice Ancora nulla di copiato. Su Windows, **Win+Alt+V** (o Cronologia degli appunti nell’area di notifica) apre un pannello delle copie recenti, dalla più nuova: Clic o Invio incolla nell’app in cui eri, Ctrl+Invio la invia al telefono, Esc chiude. Contiene solo testo, 25 elementi, in memoria, e solo mentre Condividi appunti è attivo.",
  "docs.using.historyStatsP2":
    "**Controlli > Statistiche** è una pagina sola, con un menu a discesa dei dispositivi per i tuoi portatili e questo telefono. Mostra informazioni sul dispositivo, processore, grafica, memoria, dischi, la batteria e le velocità di download e upload. Il pulsante Prova la velocità accanto alle velocità esegue un test di velocità, limitato a 25 MB in download e 10 MB in upload, solo quando lo tocchi, e mostra il risultato sotto. Attiva Statistiche di sistema nella finestra Integrazioni del portatile. Un valore che un portatile non può dare mostra un trattino, e nessuna pagina mostra un nome Wi-Fi.",
  "docs.using.overlaysHeading": "Overlay, mouse aereo e altro",
  "docs.using.overlaysP1":
    "Gli **Overlay** (orologio, statistiche, rete, in riproduzione, pulsanti multimediali e, una volta collegato, uso dell’IA) stanno dietro il touchpad e non ricevono mai un tocco: **Impostazioni > Aspetto e sensazioni > Overlay**. Nella disposizione degli overlay, un doppio tocco su uno apre dimensione, stile (64 in tutto) e parti mostrate. **Air mouse** muove il puntatore quando inclini il telefono con un dito appoggiato sul touchpad, con qualsiasi presa, e si ferma al sollevamento. **Righelli fluttuanti** disegna i righelli sopra le altre app e richiede il permesso Android di mostrare sopra le app e Resta connesso. I **profili per app** cambiano righelli e gesti con l’app in primo piano sul portatile; quelli automatici sono attivi in partenza e funzionano su Windows, Mac e Linux con X11. I profili **automatici** seguono il tipo di app (multimedia, linea temporale o browser), e i tuoi profili hanno la precedenza. Il portatile invia solo il tipo, mai il titolo di una finestra. Controlli ha impostazioni proprie per dimensione icone, etichette e riquadri per pagina. Il **riquadro delle impostazioni rapide** e i pulsanti play/pausa e volume della notifica di connessione stanno sul telefono. Le **notifiche del portatile** sono disattivate finché entrambi i lati non le attivano, e arrivano da portatili Windows e Linux.",
  "docs.using.aiHeading": "Per sviluppatori: schermata Sviluppatore",
  "docs.using.aiP1":
    "È disattivata finché la Modalità sviluppatore non è attiva e non colleghi uno strumento di IA in Edgepad sul portatile, che ha passi numerati per Claude Code, Codex, Gemini CLI e OpenCode. Allora il riquadro Sviluppatore compare in Controlli. La schermata elenca i limiti d’uso (Claude Code e Codex), la spesa di oggi, 7 e 30 giorni, e l’uso del contesto di ogni sessione aperta. Le richieste di approvazione si gestiscono da un pannello sopra qualsiasi schermata; senza risposta in 30 secondi, o in caso di errore, la domanda resta nel terminale.",
  "docs.using.dataHeading": "Cosa usa Edgepad",
  "docs.using.dataP1":
    "Una pagina che elenca ogni autorizzazione che le app chiedono e ogni destinazione di rete, con a cosa serve ciascuna. Il telefono la collega alla prima apertura e da **Impostazioni > Informazioni e aggiornamenti**; lo stesso contenuto è in `docs/DATA-AND-PERMISSIONS.md`. Novità della 5.5.0: le notifiche del telefono arrivano al portatile solo quando entrambe le parti hanno il proprio interruttore attivo, sono mostrate in diretta e non vengono mai salvate né registrate nei log, e usano l’accesso alle notifiche di Android. L’indirizzo hardware del portatile arriva al telefono solo via Wi-Fi o USB, solo mentre l’opzione di risveglio del portatile è attiva, e viene eliminato quando Dimentichi il portatile. Il blocco automatico invia un unico valore acceso o spento. La digitazione vocale usa il riconoscitore del tuo telefono, che può inviare l’audio al suo fornitore; Edgepad non ha l’autorizzazione al microfono. La modalità tastiera Bluetooth chiede Dispositivi nelle vicinanze (visibile), e quello che digiti va solo al dispositivo che hai associato. La versione dello store non ha l’aggiornamento automatico e nessuna delle due autorizzazioni all’installazione. Novità della 6.0.0: i clic e il testo digitato nella finestra che mostra lo schermo del telefono su un portatile Windows arrivano al telefono solo mentre «Controllo dal computer» è attivo, e non vengono mai registrati. **Controllo dal computer** richiede anche l’interruttore Accessibilità di Android ed è disattivato finché non lo attivi. Tocca, scorre e scrive solo mentre il computer mostra lo schermo del telefono. Su Android da 10 a 12 può leggere il contenuto delle finestre, di cui legge solo il campo di testo in cui stai scrivendo, e lì non si può scrivere nei campi password; da Android 13 non legge il contenuto delle finestre.",
} satisfies Record<keyof typeof en, string>;

export default using;
