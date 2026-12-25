import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Riferimento",
  "docs.decisions.title": "Decisioni di progetto",
  "docs.decisions.lede":
    "Ognuna di queste aveva un’alternativa reale, considerata e scartata. Il motivo resta accanto alla regola, perché una regola privata del suo ragionamento viene rimessa in discussione dalla persona successiva che la legge.",
  "docs.decisions.rejected": "Scartata",
  "docs.decisions.transportQ": "Perché Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Dà un flusso di byte ordinato e cifrato su entrambe le estremità tra due dispositivi già associati, senza server e senza ricerca. Il Bluetooth era anche il requisito. Le connessioni Wi-Fi e USB sono un extra facoltativo dalla 4.0.0.",
  "docs.decisions.transportR":
    "BLE GATT: Windows come server GATT non è affidabile tra adattatori diversi, e GATT ha la forma di un datagramma dove si vuole un flusso ordinato. Wi-Fi o LAN: richiede una rete condivisa e un passo di ricerca, quindi è un extra facoltativo invece che la scelta predefinita.",
  "docs.decisions.csharpQ": "Perché C# su .NET per la metà del portatile?",
  "docs.decisions.csharpA":
    "Le API Windows Bluetooth (WinRT), SendInput, Core Audio e WMI sono tutte di prima classe da .NET, e un exe autonomo in un unico file non richiede nulla di installato sul portatile. Anche l’app per Linux è in C#, quindi condivide con quella per Windows il codice del protocollo, dell’autorizzazione e dello smistamento.",
  "docs.decisions.csharpR": "Python, che era stato lasciato aperto come scelta.",
  "docs.decisions.trayQ":
    "Perché un’app nell’area di notifica invece di un servizio di Windows?",
  "docs.decisions.trayA":
    "I servizi girano nella sessione 0 e non possono né iniettare input nel desktop né raggiungere la sessione audio dell’utente. Edgepad è un’app per singolo utente nell’area di notifica che parte all’accesso tramite la chiave Run di HKCU.",
  "docs.decisions.binaryQ":
    "Perché frame binari a dimensione fissa invece di righe JSON?",
  "docs.decisions.binaryA":
    "La latenza è diventata la priorità, quindi ogni frame è un tipo da 1 byte più dei dati la cui lunghezza è fissata da quel tipo. Un tipo sconosciuto chiude la connessione.",
  "docs.decisions.semanticQ":
    "Perché il telefono invia frame semantici invece di sequenze di tasti?",
  "docs.decisions.semanticA":
    "Il telefono riconosce i gesti; il portatile possiede la tabella di ciò che fa ogni id di azione. Così le due metà possono essere versionate in modo indipendente e un id sconosciuto diventa qualcosa da scartare invece che qualcosa da eseguire male.",
  "docs.decisions.fixturesQ":
    "Perché le tabelle del protocollo sono file di testo semplice?",
  "docs.decisions.fixturesA":
    "Entrambe le suite di test leggono protocol/frames.txt e protocol/actions.txt in fase di esecuzione, quindi un solo file guida le asserzioni in due basi di codice e una modifica al codec fatta su un solo lato fa fallire un test. Testo semplice invece di JSON perché org.json è uno stub che lancia un’eccezione nei test unitari JVM.",
  "docs.decisions.viewsQ":
    "Perché le view di piattaforma su Android invece di Compose?",
  "docs.decisions.viewsA":
    "AGP 9 compila Kotlin da solo e la sua guida alla migrazione non dice nulla del plugin del compilatore Compose che gli sta sotto. L’area di controllo deve comunque essere una View personalizzata, per i MotionEvent grezzi e uno smistamento senza buffer. Il risultato è che JUnit è l’unica dipendenza dell’app.",
  "docs.decisions.trustQ":
    "Perché autorizzare al primo utilizzo invece di usare un codice di associazione?",
  "docs.decisions.trustA":
    "L’associazione Bluetooth è già avvenuta nelle impostazioni Bluetooth del portatile, e chiedere di nuovo un codice a ogni connessione sarebbe una seconda versione, più debole, di un passo che il sistema operativo ha fatto per bene. A ogni telefono viene chiesto una volta e viene memorizzato per indirizzo quando il proprietario dice di sì; la finestra Sicurezza… li elenca, ognuno con Dimentica, e ha Dimentica tutti…. Dalla 4.0.0 il proprietario può scegliere il livello 2 o 3 per aggiungere sopra un PIN di sei cifre. Sono solo un milione di valori, quindi ciò che ferma chi prova a indovinare è il blocco dopo i tentativi, e l’associazione resta il filtro principale.",
  "docs.decisions.dropQ":
    "Perché gli id sconosciuti vengono scartati invece che rifiutati?",
  "docs.decisions.dropA":
    "Un frame malformato (tipo, lunghezza o byte magic o di flag sbagliati) chiude la connessione. Un frame ben formato che nomina qualcosa che questo lato non conosce viene scartato e contato. Così un telefono più nuovo può parlare con un portatile più vecchio, ed è per questo che i nuovi id non impongono un cambio di versione del protocollo.",
  "docs.decisions.brightnessQ": "Perché la luminosità gira su un thread a sé?",
  "docs.decisions.brightnessA":
    "Una chiamata WMI è molto più lenta di un frame. Mettere in coda le scritture della luminosità farebbe restare il trascinamento di un righello sempre più indietro rispetto al dito man mano che si muove, quindi il thread tiene solo l’ultimo valore.",
  "docs.decisions.releaseQ":
    "Perché l’iniettore rilascia tutto quando una sessione finisce?",
  "docs.decisions.releaseA":
    "Alt resta davvero premuto tra un frame e l’altro durante un cambio app. Altrimenti un collegamento che cade a metà gesto lascerebbe Alt (o un pulsante del mouse) premuto sul portatile.",
  "docs.decisions.lockQ":
    "Perché Blocca chiama LockWorkStation invece di inviare Win+L?",
  "docs.decisions.lockA": "Windows ignora un Win+L iniettato.",
  "docs.decisions.placementQ": "Perché i righelli sono fissi negli angoli?",
  "docs.decisions.placementA":
    "Per diverse versioni i righelli si potevano posizionare liberamente lungo il bordo. Ora sono tornati nei quattro angoli perché undici tipi che si contendono quattro posti con un nome sono una scelta che una schermata impostazioni può presentare, mentre una posizione arbitraria lungo un bordo è un impiccio. L’arco dell’angolo segue l’arrotondamento dello schermo stesso.",
  "docs.decisions.twofingerQ": "Perché i gesti a due dita non sono più assegnabili?",
  "docs.decisions.twofingerA":
    "Trascinare per scorrere, pizzicare per lo zoom e toccare per il clic destro sono ciò che una mano già si aspetta da un touchpad. Un telefono che risponde in modo diverso sembra rotto, non configurato. Tre e quattro dita restano assegnabili.",
  "docs.decisions.vigemQ":
    "Perché il gamepad ha bisogno di un driver che installi da te?",
  "docs.decisions.vigemA":
    "Windows non ha modo, per un programma in modalità utente, di presentare un controller. Un gioco che legge XInput legge un dispositivo sul bus, quindi produrne uno significa un driver kernel, e ViGEmBus è quello firmato che esiste già. Edgepad fa riferimento alla sua libreria client, parla con il driver se c’è, e altrimenti ripiega sull’invio di tasti della tastiera, che è lo stato in cui si trova la maggior parte dei portatili, e il portatile dice in quale stato è invece di lasciare che il pad fallisca in silenzio.",
  "docs.decisions.vigemR":
    "Distribuire o installare il driver da Edgepad: un exe autonomo che installa in silenzio un driver kernel non è una cosa da fare al portatile di qualcun altro, e l’exe non è firmato. Scriverne uno nostro: un driver non firmato richiede la modalità di firma di test, ed è lo stesso motivo per cui è stato scartato un Precision Touchpad virtuale. Restare con i tasti: uno stick quantizzato a otto settori della bussola non può essere analogico, e un gioco che legge solo i controller non vede proprio nulla.",
  "docs.decisions.unistrokeQ":
    "Perché una forma che non corrisponde a nulla non fa nulla?",
  "docs.decisions.unistrokeA":
    "Il comparatore valuta un tratto rispetto a ogni forma che hai disegnato e richiede sia un punteggio abbastanza buono sia un margine abbastanza ampio sulla seconda classificata prima di scattare. Sotto l’uno o l’altro, non parte niente. L’alternativa è l’assegnazione più vicina che parte su uno scarabocchio, che è peggio di nessuna risposta: una macro sbagliata ha già aperto qualcosa.",
  "docs.decisions.unistrokeR":
    "Eseguire sempre la corrispondenza più vicina. Anche l’adattamento al riquadro per asse di $1, che rende una I alta e una O rotonda la stessa macchia, e la normalizzazione della rotazione di $1, perché una C girata non è una C.",
  "docs.decisions.layoutnamesQ":
    "Perché un nome di layout del gamepad in conflitto costa un numero?",
  "docs.decisions.layoutnamesA":
    "Salvare un secondo layout con il nome Elden Ring ti dà Elden Ring 2. Sovrascrivere getterebbe via una disposizione che non si può recuperare, e rifiutare richiederebbe un posto per mostrare un errore, che una finestra a comparsa sopra una tela a schermo intero non ha. Salvare con il nome di un layout predefinito lo oscura invece di aggiungere una seconda riga con lo stesso nome, così l’Xbox di Edgepad si può sempre recuperare e non si può mai rinominare via.",
  "docs.decisions.monogramQ":
    "Perché l’app in riproduzione è un monogramma invece della sua icona?",
  "docs.decisions.monogramA":
    "Il portatile invia il nome dell’app come TEXT tipo 1 e il telefono ne disegna la prima lettera in un cerchio. Inviare il bitmap dell’icona significherebbe frame molto più grandi su RFCOMM, e le app Win32 e quelle pacchettizzate tengono le icone in posti diversi. I loghi dei lettori forniti come SVG vengono disegnati esattamente come sono.",
  "docs.decisions.themeQ": "Perché il tema usa la modalità notte per app del sistema?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode viene ricordato dal sistema, quindi Edgepad non ne salva una preferenza propria. L’area di controllo è nero su bianco o bianco su nero; nel prodotto non c’è un colore d’accento.",
  "docs.decisions.singleinstanceQ":
    "Perché una nuova copia sul portatile chiede a quella vecchia di uscire?",
  "docs.decisions.singleinstanceA":
    "Un mutex con un nome più un evento di uscita: la nuova copia imposta l’evento e aspetta fino a dieci secondi di ottenere il blocco, e spiega la situazione se non lo ottiene. Uccidere l’altro processo è stato scartato perché troppo brutale, e ucciderebbe anche una copia che volevi tenere.",
  "docs.decisions.versionednamesQ":
    "Perché i file di rilascio prendono il nome dalla loro versione?",
  "docs.decisions.versionednamesA":
    "Così diversi download su un telefono o un portatile si distinguono: Edgepad-4.0.0.apk, non un quarto Edgepad (3).apk. Fino a settembre 2026 avevano nomi stabili, così releases/latest/download/Edgepad.apk puntava sempre alla versione più recente, ma nessuno usava quel link. Gli artefatti della CI sono stati scartati come canale di distribuzione perché scadono e richiedono un accesso a GitHub.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
