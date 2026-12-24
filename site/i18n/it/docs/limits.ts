import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Riferimento",
  "docs.limits.title": "Limiti noti",
  "docs.limits.lede":
    "Ciò che non è realizzato, ciò che non è verificato e ciò che è un compromesso voluto. Niente qui è nascosto perché scomodo.",
  "docs.limits.kindNotBuilt": "non realizzato",
  "docs.limits.kindUnverified": "non verificato",
  "docs.limits.kindAccepted": "accettato",
  "docs.limits.rttTitle":
    "I tempi di andata e ritorno sono misurati su un solo paio di dispositivi",
  "docs.limits.rttBody":
    "Il 24 dicembre 2026 la lettura dell’app stessa mostrava circa 7 ms via USB, 11 ms via Wi-Fi e 33 ms via Bluetooth, tra un telefono con Android 13 e un portatile Windows. È il tempo di un messaggio di andata e ritorno, non quello da un tocco al movimento del puntatore, e altri dispositivi daranno valori diversi.",
  "docs.limits.feelTitle": "Le costanti della sensazione sono solo prime stime",
  "docs.limits.feelBody":
    "Il guadagno del puntatore, le unità di scorrimento per dp, le dimensioni dei passi di zoom e di cambio app in TrackpadRecognizer; le unità di base per dp, le unità per passo e la dimensione della tacca aptica in Dial; le dimensioni dei righelli e la profondità della zona di tocco in ControlSurface; la zona morta dello stick in PadAxis. Sono tarati a occhio invece che misurati, quindi aspettati di regolare le impostazioni di sensibilità secondo i tuoi gusti.",
  "docs.limits.shapesTitle":
    "Nessun tratto reale è stato confrontato con le soglie delle forme",
  "docs.limits.shapesBody":
    "MIN_SCORE e MIN_MARGIN in Shapes decidono quanto vicino è abbastanza vicino e di quanto la corrispondenza migliore deve superare la seconda prima di scattare. Entrambe sono stime non misurate, come ogni altra costante della sensazione qui, e sono i due numeri da tarare se le forme scattano troppo facilmente o non abbastanza.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus è archiviato e non mantenuto",
  "docs.limits.vigemArchivedBody":
    "Il controller virtuale è un driver kernel firmato di terze parti che il suo autore ha archiviato a novembre 2023; non riceve aggiornamenti. Resta firmato e oggi si installa e funziona, e nulla di Edgepad può cambiarlo. Edgepad non lo distribuisce né lo installa, funziona senza, e sulla schermata del gamepad dice in quale delle due modalità si trova. Una versione di Windows che smettesse di accettare il driver si porterebbe via il controller e lascerebbe la modalità tastiera.",
  "docs.limits.vigemReconnectTitle":
    "Un ViGEmBus installato a metà sessione non viene notato finché non ti riconnetti",
  "docs.limits.vigemReconnectBody":
    "Il driver viene cercato una volta per connessione e la risposta tenuta, perché il telefono invia PAD_ATTACH ogni volta che si apre la schermata del gamepad e riprovare con un driver assente sarebbe una sonda e una riga di log per ogni pressione. Il costo è una riconnessione dopo un’installazione a cui stai già assistendo.",
  "docs.limits.layout2xTitle":
    "Un layout del gamepad salvato dalla 2.x viene rifiutato, non migrato",
  "docs.limits.layout2xBody":
    "Un layout della 2.x non contiene assegnazioni del controller da migrare, quindi migrare sarebbe una bugia; al suo posto subentra il primo layout predefinito, che ora è un vero controller. Le posizioni trascinate vanno perse, una volta sola. La vecchia chiave del layout singolo viene ancora letta una volta all’aggiornamento, così una disposizione già nella codifica 3.0 diventa la prima voce della libreria invece di sparire con essa.",
  "docs.limits.overlayTitle": "La modalità overlay non è realizzata",
  "docs.limits.overlayBody":
    "Una modalità che disegna solo i righelli sopra qualunque cosa ci sia sullo schermo, tenuta viva da un servizio in primo piano, è in programma e non esiste. In modalità overlay non si può rivendicare nulla dai gesti di Android, quindi i trascinamenti dagli angoli possono essere rubati dal gesto dell’assistente o dalla tendina delle notifiche.",
  "docs.limits.backlightTitle":
    "Nessun righello per la retroilluminazione della tastiera",
  "docs.limits.backlightBody":
    "È stato richiesto. Windows non ha un’API generale per la retroilluminazione della tastiera di un portatile: passa dal driver e dall’utilità del produttore. Windows Dynamic Lighting copre solo dispositivi RGB conformi, e non è stato verificato se la tastiera di un dato portatile lo sia. Lasciato aperto invece di tirato a indovinare.",
  "docs.limits.backGestureTitle":
    "Il gesto Indietro di Android si prende una parte del bordo",
  "docs.limits.backGestureBody":
    "L’esclusione dal gesto Indietro è richiesta per ogni righello, ma Android ne rispetta al massimo 200 dp per bordo verticale e il lato inferiore non si può rivendicare affatto. Con alcuni layout parti di un righello perderanno contro il gesto Indietro con la navigazione a gesti. La modalità immersiva può attenuarlo; non testato.",
  "docs.limits.seekingTitle": "Lo spostamento dipende dal lettore",
  "docs.limits.seekingBody":
    "La posizione dei media viene letta dai controlli di trasporto dei media di sistema di Windows e lo spostamento usa TryChangePlaybackPositionAsync, che viene ignorato dove il lettore non lo consente. I browser variano da sito a sito.",
  "docs.limits.backgroundTabTitle":
    "Una scheda del browser in secondo piano mantiene il nome del browser",
  "docs.limits.backgroundTabBody":
    "Solo la scheda in primo piano dà il titolo alla finestra, quindi un flusso in riproduzione in una scheda in secondo piano viene indicato come il browser. Un’app pacchettizzata viene invece riconosciuta dal suo id.",
  "docs.limits.elevatedTitle":
    "SendInput non arriva alle finestre con privilegi elevati",
  "docs.limits.elevatedBody":
    "Una finestra con privilegi elevati, una richiesta UAC o il desktop sicuro rifiutano in silenzio l’input iniettato. È Windows che li protegge. I rifiuti vengono contati e registrati nel log una volta per sessione.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe non è firmato",
  "docs.limits.unsignedExeBody":
    "SmartScreen avvisa a ogni download. Accettabile per un pubblico piccolo; è il punto di abbandono più grande se mai ci si porta del traffico.",
  "docs.limits.macAdHocTitle": "L’app per Mac è firmata ad hoc e non è notarizzata",
  "docs.limits.macAdHocBody":
    "Il progetto non ha un Apple Developer ID, quindi macOS rifiuta l’app al primo avvio finché non scegli Apri comunque, e tratta ogni nuova versione come un’app diversa, così l’autorizzazione a controllare l’input va concessa di nuovo dopo ogni aggiornamento. Controlla lo zip rispetto a SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle": "L’app per Mac non è stata eseguita su un Mac vero",
  "docs.limits.macHardwareBody":
    "È stata compilata e testata a livello unitario nella CI. Niente di ciò che tocca il Bluetooth, l’iniezione dell’input, l’audio o lo schermo è stato provato su hardware, e non ha ancora In riproduzione, lettura del livello o un controller virtuale.",
  "docs.limits.linuxHardwareTitle":
    "L’app per Linux non è stata vista funzionare su un portatile Linux",
  "docs.limits.linuxHardwareBody":
    "È compilata e testata a livello unitario nella CI. Niente di ciò che tocca BlueZ, uinput, il server audio, l’area di notifica o l’overlay delle annotazioni è stato visto funzionare su un portatile Linux. Le scorciatoie dietro Visualizzazione attività, Mostra desktop, ricerca, notifiche e cambio di desktop sono scelte per desktop per GNOME e KDE e sono state scritte a memoria, un desktop che non è né l’uno né l’altro le scarta, e su Wayland annota funziona come meglio può perché il compositor può ignorare la richiesta dell’overlay di restare sempre in primo piano. docs/LINUX.md elenca ogni voce non verificata.",
  "docs.limits.artifactSizesTitle": "Dimensioni degli artefatti",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe è di circa 58,5 MB come singolo file compresso, in calo dai circa 143 MB non compressi. Edgepad.apk è di circa 2,3 MB con R8 disattivato, in gran parte la libreria standard di Kotlin. Cose da fare in seguito, non difetti.",
  "docs.limits.notGoalsTitle": "Cosa non è un obiettivo",
  "docs.limits.notGoalsBody":
    "Nessun account, nessun server, nessuna telemetria e nessuna versione web: Edgepad viene distribuita come app native da GitHub Releases e non c’è nulla da ospitare. Il collegamento Bluetooth predefinito non arriva in un’altra stanza né su internet, e non è pensato per farlo; il collegamento Wi-Fi facoltativo resta sulla rete locale.",
} satisfies Record<keyof typeof en, string>;

export default limits;
