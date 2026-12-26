import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Commencez ici",
  "docs.troubleshooting.title": "Dépannage",
  "docs.troubleshooting.lede":
    "Le téléphone explique pourquoi une connexion a échoué. Trouvez son message ci-dessous ; la cause et le remède sont sur la même ligne.",
  "docs.troubleshooting.colSays": "Le téléphone indique",
  "docs.troubleshooting.colFix": "Ce que cela signifie, et quoi faire",
  "docs.troubleshooting.hungUpSays":
    "L'ordinateur a raccroché avant l'échange initial.",
  "docs.troubleshooting.hungUpFix":
    "Regardez l'ordinateur : répondez Approuver s'il pose une question sur ce téléphone, et mettez Edgepad à jour là-bas s'il est plus ancien que l'appli du téléphone. Si un autre téléphone vient de prendre l'ordinateur, réessayez dans 30 secondes.",
  "docs.troubleshooting.refusedSays": "L'ordinateur n'a pas accepté la connexion.",
  "docs.troubleshooting.refusedFix":
    "Vérifiez qu'Edgepad est en cours d'exécution sur l'ordinateur et que son Bluetooth, ou ses Connexions Wi-Fi et USB, sont activés. Si un ordinateur Bluetooth échoue encore, supprimez l'association sur le téléphone comme sur l'ordinateur, puis associez-les à nouveau.",
  "docs.troubleshooting.noAnswerSays":
    "L'ordinateur a accepté la connexion et n'a jamais répondu.",
  "docs.troubleshooting.noAnswerFix":
    "Vérifiez qu'Edgepad y est en cours d'exécution, puis réessayez.",
  "docs.troubleshooting.unrecognisedSays": "L'ordinateur n'a pas reconnu ce téléphone.",
  "docs.troubleshooting.unrecognisedFix":
    "Choisissez Associer à nouveau sur le téléphone pour associer avec un nouveau code.",
  "docs.troubleshooting.unprovenSays":
    "Un appareil a répondu comme cet ordinateur, mais n'a pas pu le prouver.",
  "docs.troubleshooting.unprovenFix":
    "Vérifiez que le téléphone est sur le bon réseau.",
  "docs.troubleshooting.pairingFailedSays": "L'association n'a pas abouti.",
  "docs.troubleshooting.pairingFailedFix":
    "Le code n'a pas été saisi sur l'ordinateur à temps, ou pas correctement. Appuyez sur l'ordinateur pour réessayer avec un nouveau code.",
  "docs.troubleshooting.pairingPausedSays":
    "L'ordinateur associe un autre téléphone, ou a suspendu l'association.",
  "docs.troubleshooting.pairingPausedFix":
    "L'association se suspend après des codes faux. Réessayez dans quelques minutes.",
  "docs.troubleshooting.tooManyPinsSays": "Trop de codes PIN faux.",
  "docs.troubleshooting.tooManyPinsFix":
    "Attendez le temps indiqué ; le blocage commence à 30 secondes et augmente. Un code PIN oublié se réinitialise sur l'ordinateur, dans Sécurité….",
  "docs.troubleshooting.unpairedSays":
    "Cet ordinateur n'est plus associé à ce téléphone.",
  "docs.troubleshooting.unpairedFix":
    "Associez-le à nouveau dans les paramètres Bluetooth du téléphone.",
  "docs.troubleshooting.noLaptopsSays": "Aucun ordinateur trouvé.",
  "docs.troubleshooting.noLaptopsFix":
    "Ouvrez Edgepad sur l'ordinateur, sur le même Wi-Fi, ou connectez-vous par USB et activez le Partage de connexion par USB. Ou activez le Bluetooth et associez-le.",
  "docs.troubleshooting.mismatchHeading": "Les deux moitiés issues d'une même version",
  "docs.troubleshooting.mismatchP":
    "Si l'ordinateur est plus ancien, le téléphone affiche « Edgepad sur LAPTOP est plus ancien que cette appli. Mettez Edgepad à jour sur l'ordinateur. » Si c'est le téléphone qui est plus ancien, il affiche « Cette appli est plus ancienne qu'Edgepad sur LAPTOP. Mettez cette appli à jour dans Paramètres > À propos et mises à jour. » Le menu de l'ordinateur nomme la moitié la plus ancienne de la même façon. Les deux moitiés doivent venir de la même version.",
  "docs.troubleshooting.gamepadHeading": "La manette indique le mode clavier",
  "docs.troubleshooting.gamepadP":
    "L'ordinateur n'a pas de manette virtuelle, alors le pavé envoie des touches de clavier à la place. Sous Windows, installez ViGEmBus (voir Windows plus haut) ; l'écran de la manette indique laquelle des trois raisons c'était. Les applis Mac et Linux n'ont pas de manette virtuelle.",
  "docs.troubleshooting.macInputHeading": "La saisie ne fait rien sur un Mac",
  "docs.troubleshooting.macInputP":
    "Choisissez **Autoriser Edgepad à contrôler ce Mac…** dans le menu de la barre des menus et activez Edgepad dans le volet qui s'ouvre. Après chaque mise à jour, macOS traite Edgepad comme une nouvelle appli, alors accordez-le de nouveau, puis quittez et rouvrez Edgepad.",
  "docs.troubleshooting.removeHeading": "Supprimer Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows :** désactivez **Démarrer avec Windows**, choisissez **Quitter Edgepad**, puis supprimez le .exe. Les paramètres restent dans `%LOCALAPPDATA%\\Edgepad` jusqu'à ce que vous supprimiez ce dossier.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, installé :** désinstallez Edgepad dans **Paramètres > Applications > Applications installées**. Vos réglages sont conservés.",
  "docs.troubleshooting.removeMac":
    "**Mac :** désactivez **Démarrer à l'ouverture de session**, quittez Edgepad depuis la barre des menus et supprimez `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux :** `sudo ./install.sh --uninstall`. Les paramètres restent dans `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Téléphone :** désinstallez Edgepad comme n'importe quelle appli.",
  "docs.troubleshooting.forgetHeading": "Oublier un ordinateur, ou des téléphones",
  "docs.troubleshooting.forgetP":
    "Sur le téléphone, **Oublier** sur un ordinateur le retire de la liste et supprime son code d'association ; l'association Bluetooth d'Android reste, alors retirez-la aussi dans les paramètres Bluetooth. Sur l'ordinateur, **Sécurité…** liste les téléphones approuvés, chacun avec **Oublier**, et propose **Oublier tout…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
