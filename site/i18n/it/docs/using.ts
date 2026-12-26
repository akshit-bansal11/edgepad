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
    "Impostazioni, Digita testo, il blocco, Controlli (tastiera, gamepad, macro, annota, cattura), da sinistra a destra. Il blocco resta sul telefono.",
  "docs.using.surfaceBackWhere": "Indietro",
  "docs.using.surfaceBackLaptop":
    "Esce dall’area di controllo. Il collegamento resta attivo.",
  "docs.using.twoFingerNoteLabel": "Uno e due dita sono fissi",
  "docs.using.twoFingerNote":
    "Un dito: muovi, tocca per fare clic, resta fermo e poi muovi per trascinare. Due dita: trascina per scorrere, pizzica per lo zoom, tocca per il clic destro. Dalla 2.0.0 non sono più assegnabili: sono ciò che una mano si aspetta già da un touchpad, e un telefono che risponde diversamente sembra rotto invece che configurato. Tre e quattro dita restano assegnabili.",
  "docs.using.gesturesHeading": "Gesti predefiniti con tre e quattro dita",
  "docs.using.gesturesIntro":
    "Invertiti di proposito rispetto ai predefiniti di Windows. Ognuno di questi si cambia in **Impostazioni dell’area di controllo > Gesti**.",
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
    "Undici tipi si contendono quattro posti: volume, luminosità, avanzamento brano, zoom, cambio app, frequenza di aggiornamento, scorrimento, scorrimento orizzontale, desktop, schede del browser e il righello Dispositivi. Un angolo può anche non avere nulla. Con **Angoli divisi** attivo, in **Impostazioni dell’area di controllo > Angoli**, ogni angolo prende un righello su ciascuno dei due bordi che tocca, otto posti in tutto. Il righello che un angolo aveva già resta sul suo bordo laterale, ogni posto può prendere qualsiasi righello, e disattivandolo i quattro righelli singoli tornano come erano. Un righello mostra il valore reale del portatile dai frame `STATE`, e trascinando invia frame `SET` assoluti.",
  "docs.using.focusHeading": "Mettere a fuoco e bloccare il pad",
  "docs.using.focusP1":
    "Il terzo dei quattro pulsanti in alto è il blocco. Un tocco nasconde i righelli e i media e lascia il touchpad. Un secondo tocco entro la finestra del doppio tocco blocca invece il touchpad e rimette i righelli e i media, così il telefono può stare in una tasca o sotto un palmo e rispondere solo ai suoi righelli. Ogni tocco successivo riporta tutta l’area di controllo. Un pad bloccato tiene il pulsante di blocco disegnato con l’inchiostro pieno, perché un’area di controllo che ingoia in silenzio ogni tocco sembra un crash più che una modalità.",
  "docs.using.focusP2":
    "La modalità vive nella vista: non viene né salvata né offerta come impostazione, visto che un telefono che tornasse su silenziosamente bloccato sembrerebbe rotto.",
  "docs.using.shapesHeading": "Forme",
  "docs.using.shapesP1":
    "Tieni due dita ferme sul touchpad finché la linea non diventa piena (senti anche uno scatto se il feedback aptico è attivo), poi alza un dito e disegna con l’altro. In Impostazioni dell’area di controllo > Forme, disegnane una e dagli qualcosa da eseguire. Al sollevamento il tratto viene confrontato con le forme disegnate sotto **Impostazioni dell’area di controllo > Forme**, e quella che corrisponde si esegue: un’azione del portatile, uno slot di macro, o il focus o il blocco del pad stesso. Un tratto che non corrisponde a nulla non fa nulla, che è la risposta giusta: l’alternativa è l’assegnazione più vicina che parte su uno scarabocchio.",
  "docs.using.shapesP2":
    "La modalità forme non si arma mentre trascini, e si ferma nell’istante in cui atterra un secondo dito, quindi lo scorrimento, il pizzico e gli scorrimenti con tre e quattro dita restano intatti. Un telefono senza forme disegnate si comporta esattamente come prima che ce ne fossero.",
  "docs.using.shapesP3":
    "Una nuova forma troppo vicina a una che hai già, o troppo piccola per distinguerla, viene rifiutata: disegnane una più distinta o più grande. Eliminare una forma significa che disegnarla non esegue più ciò a cui era assegnata.",
  "docs.using.macrosHeading": "Pulsanti macro",
  "docs.using.macrosP1":
    "Fino a 1000 macro, con un nome dato dal menu dell’area di notifica o della barra dei menu del portatile, o su Linux da un file di testo. Un telefono con la 5.5 o successiva le carica una pagina alla volta. Un telefono più vecchio riceve le prime 15, che è quanto un frame può nominare: quindici nomi da sedici byte con quattordici separatori fanno 254 dei 255 byte che un frame `TEXT` porta. Una macro salvata nell’editor di Windows o Mac mentre il telefono è connesso compare subito. Finché il portatile non ha inviato la sua lista lo schermo è vuoto: aggiungi macro dal menu Macro… di Edgepad nell’area di notifica del portatile (nella barra dei menu su un Mac), e compaiono appena invia la lista.",
  "docs.using.macrosP2":
    "Lo schermo mostra da 2 a 10 macro alla volta, impostate con **Macro sullo schermo** nelle impostazioni delle macro (10 per impostazione predefinita). Le altre macro del portatile, fino a 1000, continuano su altre pagine che raggiungi facendo scorrere un dito di lato; ogni pagina ha la stessa griglia, e i puntini sotto mostrano a che pagina sei. Un campo di ricerca trova una macro per nome. Le macro stanno in Controlli. Con un portatile che non è alla 5.5, il telefono mostra le prime 15.",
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
    "**Controlli** sull’area di controllo apre un popup con il titolo Controlli, con la matita di modifica accanto. La sua riga in alto è Controlli, Digita, Blocco e Impostazioni. I riquadri riempiono il popup: Tastiera, Gamepad, Macro, Annota, Cattura, Appunti, Presentatore, Invia un file e Statistiche, e Sviluppatore (la pagina IA) quando la Modalità sviluppatore è attiva e uno strumento è collegato. Un portatile mostra solo ciò che sa fare, quindi un telefono non mostra il riquadro Annota quando il portatile non lo offre, né il riquadro Cattura quando non può catturare. Sotto i riquadri, una riga di chip contiene Nascondi righelli, Nascondi media, Nero quando inattivo, Mouse aereo e Dial flottanti. Un riquadro Alimentazione contiene Blocca, Sospendi, Ibernazione, Riavvia e Arresta. Il riquadro Modifica mostra ogni riquadro; toccane uno per nasconderlo o mostrarlo, e tienilo premuto e trascinalo per spostarlo. Indietro dalla tastiera, dal gamepad e da Cattura torna a Controlli.",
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
  "docs.using.sendFileHeading": "Invia un file",
  "docs.using.sendFileP1":
    "Un file va in entrambe le direzioni, senza limite di dimensione via Wi-Fi e USB e con 2 GB via Bluetooth. Una cartella va con le sue sottocartelle. Sul telefono, scegli **Controlli > Invia un file** o usa Condividi di Android. Su un portatile, usa la riga Invia un file nell’area di notifica o nella barra dei menu; Windows ha anche Invia a di Esplora file, il Mac ha Apri con e un trascinamento sull’icona, e Linux ha `edgepad --send` e una voce Invia al telefono. Più file vanno uno dopo l’altro. Il telefono mostra il nome del file, «2 di 5», una barra con percentuale e velocità, e Annulla, poi «Inviati N file» o quali file non sono riusciti, con Riprova per quelli. I nomi vengono resi sicuri, lo SHA-256 viene controllato, un trasferimento interrotto riprende, e un file alla volta si muove per direzione. Via Wi-Fi o USB i byte usano una seconda socket che può collegarsi solo a un telefono già connesso.",
  "docs.using.presenterHeading": "Presentatore e puntatore laser",
  "docs.using.presenterP1":
    "**Controlli > Presentatore** ha Diapositiva successiva e Diapositiva precedente, e i tasti del volume fanno avanzare le diapositive mentre la schermata è aperta. Il pad del laser è sempre mostrato. Il puntatore laser disegna un punto rosso acceso con un alone sul portatile (Windows, Mac, Linux); non lascia nulla dietro, e il portatile cancella il punto se il collegamento cade. **Impostazioni > Presentatore** contiene Dimensione del laser (tre livelli) e Mostra scia, una coda che si assottiglia in 250 ms.",
  "docs.using.historyStatsHeading": "Cronologia degli appunti e Statistiche",
  "docs.using.historyStatsP1":
    "**Controlli > Appunti** elenca le ultime copie dal portatile e dal telefono, ciascuna con da dove viene e quanto tempo fa. Toccane una per inviarla di nuovo; un elenco vuoto dice Ancora nulla di copiato. Su Windows, **Win+Alt+V** (o Cronologia degli appunti nell’area di notifica) apre un pannello delle copie recenti, dalla più nuova: Clic o Invio incolla nell’app in cui eri, Ctrl+Invio la invia al telefono, Esc chiude. Contiene solo testo, 25 elementi, in memoria, e solo mentre Condividi appunti è attivo.",
  "docs.using.historyStatsP2":
    "**Controlli > Statistiche** è una pagina sola, con un menu a discesa dei dispositivi per i tuoi portatili e questo telefono. Mostra informazioni sul dispositivo, processore, grafica, memoria, dischi, la batteria e le velocità di download e upload. Il pulsante Prova la velocità accanto alle velocità esegue un test di velocità, limitato a 25 MB in download e 10 MB in upload, solo quando lo tocchi, e mostra il risultato sotto. Attiva Statistiche di sistema nella finestra Integrazioni del portatile. Un valore che un portatile non può dare mostra un trattino, e nessuna pagina mostra un nome Wi-Fi.",
  "docs.using.overlaysHeading": "Overlay, mouse aereo e altro",
  "docs.using.overlaysP1":
    "Gli **Overlay** (orologio, statistiche, rete, In riproduzione, i pulsanti dei media e l’Utilizzo IA una volta collegato) stanno dietro il touchpad e non ricevono mai un tocco: Impostazioni dell’area di controllo > Schermo > Overlay. Nel layout Overlay, tienine uno premuto e lascia per la sua dimensione, il suo stile (64 in tutto) e le parti che mostra. Il **Mouse aereo** muove il puntatore inclinando il telefono mentre un dito resta sul touchpad, in qualsiasi presa, e si ferma quando il dito si alza. I **Dial flottanti** disegnano i righelli sopra le altre app e hanno bisogno dell’autorizzazione di Android a disegnare sopra le app e di Rimani connesso. I **Profili app** cambiano righelli e gesti con l’app in primo piano sul portatile; sono attivi per impostazione predefinita e funzionano su Windows, Mac e Linux su X11. I profili **Automatico** seguono il tipo di app in primo piano (media, timeline o browser), e i tuoi profili vincono. Il portatile invia solo il tipo, mai il titolo di una finestra. Controlli ha le sue impostazioni per dimensione delle icone, etichette e controlli per pagina. Il **riquadro delle Impostazioni rapide** e i pulsanti riproduci/pausa e volume della notifica Rimani connesso sono sul telefono. Le **Notifiche del portatile** restano spente finché entrambe le parti non le attivano, e funzionano solo su Linux.",
  "docs.using.aiHeading": "Per sviluppatori: schermata IA",
  "docs.using.aiP1":
    "È disattivata finché non colleghi uno strumento IA nella finestra **Integrazioni…** del portatile (nell’area di notifica o, su un Mac, nella voce della barra dei menu), che ha passi numerati per Claude Code, Codex, Gemini CLI e OpenCode. Il suo riquadro compare poi in Controlli. La schermata IA elenca i limiti di utilizzo (Claude Code e Codex), la spesa di oggi, di 7 giorni e di 30 giorni, e l’uso del contesto di ogni sessione aperta di Claude Code, Codex, Gemini CLI o OpenCode. Alle richieste di approvazione si può rispondere da un pannello sopra qualsiasi schermata; senza risposta entro 30 secondi, o se qualcosa fallisce, la domanda resta nel terminale.",
  "docs.using.dataHeading": "Cosa usa Edgepad",
  "docs.using.dataP1":
    "Una pagina che elenca ogni autorizzazione che le app chiedono e ogni destinazione di rete, con a cosa serve ciascuna. Il telefono la collega alla prima apertura e da **Impostazioni > Informazioni e aggiornamenti**; lo stesso contenuto è in `docs/DATA-AND-PERMISSIONS.md`. Novità della 5.5.0: le notifiche del telefono arrivano al portatile solo quando entrambe le parti hanno il proprio interruttore attivo, sono mostrate in diretta e non vengono mai salvate né registrate nei log, e usano l’accesso alle notifiche di Android. L’indirizzo hardware del portatile arriva al telefono solo via Wi-Fi o USB, solo mentre l’opzione di risveglio del portatile è attiva, e viene eliminato quando Dimentichi il portatile. Il blocco automatico invia un unico valore acceso o spento. La digitazione vocale usa il riconoscitore del tuo telefono, che può inviare l’audio al suo fornitore; Edgepad non ha l’autorizzazione al microfono. La modalità tastiera Bluetooth chiede Dispositivi nelle vicinanze (visibile), e quello che digiti va solo al dispositivo che hai associato. La versione dello store non ha l’aggiornamento automatico e nessuna delle due autorizzazioni all’installazione. Novità della 6.0.0: i clic e il testo digitato nella finestra che mostra lo schermo del telefono su un portatile Windows arrivano al telefono solo mentre «Controllo dal computer» è attivo, e non vengono mai registrati. **Controllo dal computer** richiede anche l’interruttore Accessibilità di Android ed è disattivato finché non lo attivi. Tocca, scorre e scrive solo mentre il computer mostra lo schermo del telefono. Su Android da 10 a 12 può leggere il contenuto delle finestre, di cui legge solo il campo di testo in cui stai scrivendo, e lì non si può scrivere nei campi password; da Android 13 non legge il contenuto delle finestre.",
} satisfies Record<keyof typeof en, string>;

export default using;
