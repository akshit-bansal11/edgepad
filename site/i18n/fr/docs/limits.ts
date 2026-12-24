import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Référence",
  "docs.limits.title": "Limites connues",
  "docs.limits.lede":
    "Ce qui n'est pas construit, ce qui n'est pas vérifié, et ce qui est un compromis délibéré. Rien ici n'est caché parce que c'est gênant.",
  "docs.limits.kindNotBuilt": "non construit",
  "docs.limits.kindUnverified": "non vérifié",
  "docs.limits.kindAccepted": "accepté",
  "docs.limits.rttTitle":
    "Les temps de réponse sont mesurés sur une seule paire d'appareils",
  "docs.limits.rttBody":
    "Le 17 décembre 2026, le relevé de l'appli elle-même indiquait environ 8 ms par USB, 15 ms par Wi-Fi et 36 ms par Bluetooth, entre un téléphone Android 13 et un ordinateur Windows. C'est un message aller-retour, pas le temps entre un contact et le mouvement du pointeur, et d'autres appareils différeront.",
  "docs.limits.feelTitle": "Les constantes de ressenti sont des premières estimations",
  "docs.limits.feelBody":
    "Le gain du pointeur, les unités de défilement par dp, les pas de zoom et de changement d'appli dans TrackpadRecognizer ; les unités de base par dp, les unités par cran et la taille du cran haptique dans Dial ; les tailles de règle et les profondeurs de prise dans ControlSurface ; la zone morte du joystick dans PadAxis. Ils sont réglés au ressenti plutôt que mesurés, alors attendez-vous à ajuster les paramètres de sensibilité à votre goût.",
  "docs.limits.shapesTitle":
    "Aucun tracé réel n'a été évalué face aux seuils des formes",
  "docs.limits.shapesBody":
    "MIN_SCORE et MIN_MARGIN dans Shapes décident de ce qui est assez proche et de combien la meilleure correspondance doit dépasser la deuxième avant de se déclencher. Toutes deux sont des suppositions non mesurées, comme toute autre constante de ressenti ici, et ce sont les deux nombres à ajuster si les formes se déclenchent trop facilement ou pas assez.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus est archivé et n'est plus maintenu",
  "docs.limits.vigemArchivedBody":
    "La manette virtuelle est un pilote noyau signé d'un tiers, que son auteur a archivé en novembre 2023 ; il ne reçoit plus de mises à jour. Il reste signé, s'installe et fonctionne aujourd'hui, et rien dans Edgepad ne peut y changer quoi que ce soit. Edgepad ne le livre pas, ne l'installe pas, fonctionne sans lui, et indique sur l'écran de la manette dans lequel des deux modes il est. Une version de Windows qui cesserait d'accepter le pilote emporterait la manette avec elle et laisserait le mode clavier.",
  "docs.limits.vigemReconnectTitle":
    "Un ViGEmBus installé en cours de session n'est remarqué qu'à la reconnexion",
  "docs.limits.vigemReconnectBody":
    "Le pilote est cherché une fois par connexion et la réponse est gardée, parce que le téléphone envoie PAD_ATTACH chaque fois que l'écran de la manette s'ouvre et que réessayer un pilote absent ferait un sondage et une ligne de journal par appui. Le coût, c'est une reconnexion après une installation que vous êtes déjà en train de regarder.",
  "docs.limits.layout2xTitle":
    "Une disposition de manette enregistrée par la 2.x est refusée, pas migrée",
  "docs.limits.layout2xBody":
    "Une disposition 2.x ne contient aucune assignation de manette à migrer, donc migrer serait un mensonge ; la première disposition intégrée, désormais une vraie manette, prend sa place. Les positions glissées sont perdues, une fois. L'ancienne clé de disposition unique est encore lue une fois à la mise à jour, si bien qu'un arrangement déjà au format 3.0 devient la première entrée de la bibliothèque au lieu d'être perdu avec elle.",
  "docs.limits.overlayTitle": "Le mode surcouche n'est pas construit",
  "docs.limits.overlayBody":
    "Un mode qui ne dessine que les règles par-dessus ce qui est à l'écran, maintenu en vie par un service de premier plan, est prévu et n'existe pas. En mode surcouche, rien ne peut être repris aux gestes propres d'Android, donc les glissements dans les coins peuvent être volés par le geste de l'assistant ou le panneau de notifications.",
  "docs.limits.backlightTitle": "Pas de règle pour le rétroéclairage du clavier",
  "docs.limits.backlightBody":
    "Cela a été demandé. Windows n'a pas d'API générale pour le rétroéclairage du clavier d'un ordinateur : cela passe par le pilote et l'utilitaire du fabricant. L'éclairage dynamique de Windows ne couvre que les appareils RGB compatibles, et personne n'a vérifié si le clavier d'un ordinateur donné en fait partie. Laissé ouvert plutôt que deviné.",
  "docs.limits.backGestureTitle": "Le geste Retour d'Android gagne une partie du bord",
  "docs.limits.backGestureBody":
    "L'exclusion du geste Retour est demandée pour chaque règle, mais Android n'en honore que 200 dp au plus par bord vertical et le bas ne peut pas être revendiqué du tout. Avec certaines dispositions, des parties d'une règle perdront contre le geste Retour en navigation par gestes. Le mode immersif peut l'atténuer ; non testé.",
  "docs.limits.seekingTitle": "Le déplacement dépend du lecteur",
  "docs.limits.seekingBody":
    "La position de lecture est lue dans les commandes de transport multimédia du système Windows, et le déplacement dans le média passe par TryChangePlaybackPositionAsync, ignoré là où le lecteur ne l'autorise pas. Les navigateurs varient selon le site.",
  "docs.limits.backgroundTabTitle":
    "Un onglet de navigateur en arrière-plan garde le nom du navigateur",
  "docs.limits.backgroundTabBody":
    "Seul l'onglet au premier plan donne son titre à la fenêtre, donc un flux qui joue dans un onglet en arrière-plan est signalé comme le navigateur. Une appli empaquetée est en revanche reconnue par son propre identifiant.",
  "docs.limits.elevatedTitle": "SendInput ne peut pas atteindre les fenêtres élevées",
  "docs.limits.elevatedBody":
    "Une fenêtre élevée, une invite UAC ou le bureau sécurisé refuse silencieusement la saisie injectée. C'est Windows qui les protège. Les refus sont comptés et journalisés une fois par session.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe n'est pas signé",
  "docs.limits.unsignedExeBody":
    "SmartScreen avertit à chaque téléchargement. Acceptable pour un petit public ; c'est le plus gros point d'abandon si du trafic y est un jour dirigé.",
  "docs.limits.macAdHocTitle": "L'appli Mac est signée ad hoc et n'est pas notariée",
  "docs.limits.macAdHocBody":
    "Le projet n'a pas d'Apple Developer ID, donc macOS refuse l'appli au premier lancement tant que vous ne choisissez pas Ouvrir quand même, et traite chaque nouvelle version comme une appli différente, si bien que l'autorisation de saisie doit être accordée de nouveau après chaque mise à jour. Vérifiez le zip par rapport à SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle": "L'appli Mac n'a pas été lancée sur un vrai Mac",
  "docs.limits.macHardwareBody":
    "Elle est compilée et testée unitairement en CI. Rien de ce qui touche au Bluetooth, à l'injection de saisie, à l'audio ou à l'écran n'a été exercé sur du matériel, et elle n'a encore ni Lecture en cours, ni relevé de niveau, ni manette virtuelle.",
  "docs.limits.linuxHardwareTitle":
    "L'appli Linux n'a pas été vue fonctionner sur un ordinateur Linux",
  "docs.limits.linuxHardwareBody":
    "Elle est compilée et testée unitairement en CI. Rien de ce qui touche BlueZ, uinput, le serveur de son, la zone de notification ou la surcouche d'annotation n'a été vu fonctionner sur un ordinateur Linux. Les raccourcis derrière Vue des tâches, Afficher le bureau, la recherche, les notifications et le changement de bureau virtuel sont choisis par bureau pour GNOME et KDE et ont été écrits de mémoire, un bureau qui n'est ni l'un ni l'autre les ignore, et sous Wayland l'annotation fonctionne au mieux parce que le compositeur peut ignorer la demande de la surcouche de rester au-dessus. docs/LINUX.md liste chaque point non vérifié.",
  "docs.limits.artifactSizesTitle": "Taille des artefacts",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe fait environ 58,5 MB en un seul fichier compressé, contre environ 143 MB non compressé. Edgepad.apk fait environ 2,3 MB avec R8 désactivé, surtout la bibliothèque standard de Kotlin. Des points à suivre, pas des défauts.",
  "docs.limits.notGoalsTitle": "Ce qui n'est pas un objectif",
  "docs.limits.notGoalsBody":
    "Pas de compte, pas de serveur, pas de télémétrie et pas de déploiement web : Edgepad est distribué en applis natives depuis GitHub Releases et il n'y a rien à héberger. La connexion Bluetooth par défaut n'atteint pas une autre pièce ni Internet, et ce n'est pas voulu ; la connexion Wi-Fi facultative reste sur le réseau local.",
} satisfies Record<keyof typeof en, string>;

export default limits;
