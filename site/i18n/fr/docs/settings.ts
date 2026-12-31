import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Commencez ici",
  "docs.settings.title": "Paramètres",
  "docs.settings.lede":
    "Un seul fichier SharedPreferences contient tout cela. Les positions des règles et la carte des gestes sont enregistrées par nom d'énumération, si bien que renuméroter une action ne peut jamais réassigner silencieusement un coin.",
  "docs.settings.intro":
    "Le téléphone a un seul écran Paramètres avec une recherche, qui réunit tous les réglages. La roue dentée du pavé tactile et des commandes l’ouvre ; celle d’un autre écran ouvre la page propre à cet écran, s’il en a une. Ses groupes sont Connexion, Pavé tactile et règles, Écrans et outils, Apparence et ressenti, et Aide. Surcouches a sa propre ligne, la première sous Apparence et ressenti.",
  "docs.settings.cardSurfaceTitle": "Pavé tactile et règles",
  "docs.settings.cardSurfaceBody":
    "Gestes (ce que fait un doigt maintenu immobile, la carte à trois et quatre doigts, Formes, vitesse du pointeur et du défilement, défilement naturel), Règles (Coins et Coins divisés, Ressenti des règles, Masquer les règles, Règles flottantes) et Profils d’application.",
  "docs.settings.cardControlsTitle": "Écrans et outils",
  "docs.settings.cardControlsBody":
    "Commandes (taille d’icône, libellés, tuiles par page), Clavier, l’éditeur de dispositions de la manette, Macros (nombre par page, icônes et libellés, ajout depuis les applications du portable), Capture et annotation, et Présentateur.",
  "docs.settings.cardSystemTitle": "Connexion, Apparence et ressenti, Aide",
  "docs.settings.cardSystemBody":
    "Connexion réunit vos portables et le Partage (presse-papiers, notifications, caméra, contrôle depuis le portable, fréquence d’images). Apparence et ressenti réunit les Surcouches, l’apparence (thème, orientation, langue, arrière-plan) et l’accessibilité. Aide réunit le guide, le Mode développeur et À propos d’Edgepad, avec les mises à jour.",
  "docs.settings.themeP":
    "Sur Android 12 et ultérieur, le thème passe par le mode nuit par application du système, via `UiModeManager.setApplicationNightMode` ; Edgepad retient aussi si vous avez choisi Système, Sombre ou Clair. Les positions des éléments multimédias sont stockées en fractions de la largeur et de la hauteur de la surface, pour qu’une disposition faite en portrait garde sa forme en paysage.",
  "docs.settings.orientationP":
    "L'orientation est une bascule (Portrait ou Paysage), pas une rotation libre. Depuis la version 4.0.0, elle s'applique à chaque écran sauf le clavier, la manette et l'éditeur de la manette, qui sont en Paysage quoi qu'elle dise. De la version 3.0.0 jusqu'alors, elle ne parlait que pour l'écran principal et les deux toiles qui le remplacent, l'éditeur de disposition du média et la toile de formes ; tous les autres écrans suivaient le téléphone.",
  "docs.settings.devicesHeading": "Appareils et connexion",
  "docs.settings.devicesP1":
    "Les ordinateurs enregistrés se connectent à l'ouverture d'Edgepad. Déconnecter interrompt cela jusqu'à ce que vous appuyiez de nouveau sur l'ordinateur ; sans rien d'enregistré, appuyez sur un ordinateur pour vous connecter. Vous pouvez connecter plusieurs ordinateurs à la fois. L'actif est l'ordinateur que les commandes pilotent ; appuyez sur **Activer** pour changer. Pour ouvrir les commandes, connectez-vous d'abord à un ordinateur.",
  "docs.settings.devicesP2":
    "**Reconnexion automatique** connecte les ordinateurs enregistrés à l'ouverture d'Edgepad et réessaie quand une connexion tombe. **Rester connecté en arrière-plan** garde vos ordinateurs connectés pendant qu'Edgepad est réduit, avec une notification pour déconnecter ; les ordinateurs restent connectés quand vous partez, et vous déconnectez depuis cette notification. L'option est activée par défaut. Désactivée, ils se déconnectent peu après que vous quittez l'appli, et les transferts de fichiers peuvent échouer.",
  "docs.settings.devicesP3":
    "Quand un ordinateur cesse de répondre, le téléphone indique qu'il est hors de portée, chaque commande est suspendue et rien de ce que vous appuyez n'est mis en file. Il affiche la tentative de reconnexion en cours. Une fois qu'il abandonne, vérifiez que l'ordinateur est éveillé et qu'Edgepad y est en cours d'exécution, ou allez dans Appareils.",
  "docs.settings.devicesP4":
    "Quand un code d'association Wi-Fi ou USB est affiché sur le téléphone, saisissez-le dans Edgepad sur cet ordinateur ; une fenêtre s'ouvre là-bas, et sinon, ouvrez le menu d'Edgepad sur l'ordinateur. Si l'ordinateur a signalé que le code était faux, appuyez sur **Ils ne correspondent pas** : un autre appareil répond peut-être à sa place.",
  "docs.settings.devicesP5":
    "Mettre à jour l'appli du téléphone depuis les Paramètres télécharge la mise à jour et redémarre Edgepad, ce qui déconnecte vos ordinateurs ; Android peut vous demander de confirmer. Pour une version majeure, mettez aussi Edgepad à jour sur l'ordinateur vers la même version. Si Android bloque la mise à jour, autorisez Edgepad à installer des mises à jour dans les paramètres Android, puis réessayez.",
  "docs.settings.filesHeading": "Où l'ordinateur range ses fichiers",
  "docs.settings.filesTitle": "Fichiers de l'ordinateur",
  "docs.settings.filesCaption":
    "Le journal se trouve aussi dans le menu d'Edgepad dans la zone de notification, sous Ouvrir le journal.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   les adresses Bluetooth des téléphones approuvés, une par ligne
%LOCALAPPDATA%\\Edgepad\\edgepad.log         connexions, refus, images perdues,
                                           et lots de saisie que Windows a refusés
~/Library/Application Support/Edgepad/trusted-phone.txt   la même chose, sur un Mac
~/Library/Logs/Edgepad/edgepad.log                        le journal, sur un Mac
~/.config/edgepad/trusted-phone.txt                       la même chose, sous Linux
~/.local/share/Edgepad/edgepad.log                        le journal, sous Linux`,
} satisfies Record<keyof typeof en, string>;

export default settings;
