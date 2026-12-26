import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Inizia da qui",
  "docs.troubleshooting.title": "Risoluzione dei problemi",
  "docs.troubleshooting.lede":
    "Il telefono dice perché una connessione è fallita. Trova il suo messaggio qui sotto; la causa e la soluzione sono sulla stessa riga.",
  "docs.troubleshooting.colSays": "Il telefono dice",
  "docs.troubleshooting.colFix": "Che cosa significa e che cosa fare",
  "docs.troubleshooting.hungUpSays":
    "Il portatile ha riattaccato prima dello scambio iniziale.",
  "docs.troubleshooting.hungUpFix":
    "Guarda il portatile: rispondi Autorizza se ti chiede di questo telefono, e aggiorna Edgepad lì se è più vecchio dell’app del telefono. Se un altro telefono ha appena preso il controllo del portatile, riprova tra 30 secondi.",
  "docs.troubleshooting.refusedSays": "Il portatile non ha preso la connessione.",
  "docs.troubleshooting.refusedFix":
    "Controlla che Edgepad sia in esecuzione sul portatile e che il suo Bluetooth, o le sue connessioni Wi-Fi e USB, siano attivi. Se un portatile Bluetooth continua a fallire, rimuovi l’associazione sia sul telefono sia sul portatile, poi associali di nuovo.",
  "docs.troubleshooting.noAnswerSays":
    "Il portatile ha preso la connessione e non ha mai risposto.",
  "docs.troubleshooting.noAnswerFix":
    "Controlla che Edgepad sia in esecuzione lì, poi riprova.",
  "docs.troubleshooting.unrecognisedSays":
    "Il portatile non ha riconosciuto questo telefono.",
  "docs.troubleshooting.unrecognisedFix":
    "Scegli Associa di nuovo sul telefono per associarti con un nuovo codice.",
  "docs.troubleshooting.unprovenSays":
    "Un dispositivo ha risposto come questo portatile ma non ha potuto dimostrarlo.",
  "docs.troubleshooting.unprovenFix":
    "Controlla che il telefono sia sulla rete giusta.",
  "docs.troubleshooting.pairingFailedSays": "Associazione non completata.",
  "docs.troubleshooting.pairingFailedFix":
    "Il codice non è stato digitato sul portatile in tempo, o non correttamente. Tocca il portatile per riprovare con un nuovo codice.",
  "docs.troubleshooting.pairingPausedSays":
    "Il portatile sta associando un altro telefono, o ha messo in pausa l’associazione.",
  "docs.troubleshooting.pairingPausedFix":
    "Si mette in pausa dopo codici sbagliati. Riprova tra qualche minuto.",
  "docs.troubleshooting.tooManyPinsSays": "Troppi PIN sbagliati.",
  "docs.troubleshooting.tooManyPinsFix":
    "Aspetta il tempo mostrato; il blocco parte da 30 secondi e cresce. Un PIN dimenticato si reimposta sul portatile, in Sicurezza….",
  "docs.troubleshooting.unpairedSays":
    "Quel portatile non è più associato a questo telefono.",
  "docs.troubleshooting.unpairedFix":
    "Associalo di nuovo nelle impostazioni Bluetooth del telefono.",
  "docs.troubleshooting.noLaptopsSays": "Nessun portatile trovato.",
  "docs.troubleshooting.noLaptopsFix":
    "Apri Edgepad sul portatile, sullo stesso Wi-Fi, oppure connettiti via USB e attiva il tethering USB. Oppure attiva il Bluetooth e associalo.",
  "docs.troubleshooting.mismatchHeading": "Le due metà dalla stessa versione",
  "docs.troubleshooting.mismatchP":
    "Se il portatile è più vecchio, il telefono dice «Edgepad su LAPTOP è più vecchio di questa app. Aggiorna Edgepad sul portatile.» Se è più vecchio il telefono dice «Questa app è più vecchia di Edgepad su LAPTOP. Aggiorna questa app in Impostazioni > Informazioni e aggiornamenti.» Il menu del portatile nomina la metà più vecchia allo stesso modo. Entrambe le metà devono venire dalla stessa versione.",
  "docs.troubleshooting.gamepadHeading": "Il gamepad dice modalità tastiera",
  "docs.troubleshooting.gamepadP":
    "Il portatile non ha un controller virtuale, quindi il pad invia tasti della tastiera. Su Windows, installa ViGEmBus (vedi Windows sopra); la schermata del gamepad dice quale dei tre motivi sia stato. Le app per Mac e Linux non hanno un controller virtuale.",
  "docs.troubleshooting.macInputHeading": "L’input non fa nulla su un Mac",
  "docs.troubleshooting.macInputP":
    "Scegli **Consenti a Edgepad di controllare questo Mac…** dal menu della barra dei menu e attiva Edgepad nel pannello che si apre. Dopo ogni aggiornamento macOS tratta Edgepad come un’app nuova, quindi concedi di nuovo l’autorizzazione, poi esci e riapri Edgepad.",
  "docs.troubleshooting.removeHeading": "Rimuovi Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows:** disattiva **Avvia con Windows**, scegli **Esci da Edgepad**, poi elimina il file .exe. Le impostazioni restano in `%LOCALAPPDATA%\\Edgepad` finché non elimini quella cartella.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, installato:** disinstalla Edgepad in **Impostazioni > App > App installate**. Le tue impostazioni restano.",
  "docs.troubleshooting.removeMac":
    "**Mac:** disattiva **Avvia al login**, esci da Edgepad dalla barra dei menu ed elimina `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. Le impostazioni restano in `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Telefono:** disinstalla Edgepad come qualsiasi app.",
  "docs.troubleshooting.forgetHeading": "Dimentica un portatile, o dei telefoni",
  "docs.troubleshooting.forgetP":
    "Sul telefono, **Dimentica** su un portatile lo toglie dall’elenco e cancella il suo codice di associazione; l’associazione Bluetooth di Android resta, quindi togli anche quella nelle impostazioni Bluetooth. Sul portatile, **Sicurezza…** elenca i telefoni autorizzati, ciascuno con **Dimentica**, e ha **Dimentica tutti…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
