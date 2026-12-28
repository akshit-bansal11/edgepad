import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Commencez ici",
  "docs.settings.title": "Paramètres",
  "docs.settings.lede":
    "Un seul fichier SharedPreferences contient tout cela. Les positions des règles et la carte des gestes sont enregistrées par nom d'énumération, si bien que renuméroter une action ne peut jamais réassigner silencieusement un coin.",
  "docs.settings.intro":
    "Chaque écran a ses propres paramètres derrière son propre engrenage, et les paramètres d'une fonction ne vivent que là. Depuis la version 4.0.0, l'ancien centre de paramètres unique est découpé de cette façon. L'écran Paramètres du téléphone est divisé en sections, dans cet ordre : Écran principal, Clavier, Manette, Macros, Présentateur, Capture et annoter, Presse-papiers et fichiers, Développeur, Appareils et connexion, Apparence de l'appli, Langue, Aide, et À propos et mises à jour. Capture et annoter contient aussi la couleur, l'épaisseur et l'opacité du stylo.",
  "docs.settings.cardSurfaceTitle": "Paramètres de l'écran principal",
  "docs.settings.cardSurfaceBody":
    "Depuis l'engrenage de l'écran principal : Pavé tactile (vitesse du pointeur et du défilement, Défilement naturel, la carte à trois et quatre doigts et les repères à l'écran, désactivés par défaut), Formes (en dessiner une, l'assigner, la supprimer), Maintien d'un doigt, Règles (Coins et Coins doubles, Profils d'apps, Comportement des règles (sensibilité au glissement, partagée ou par type de règle, longueur et hauteur de la règle, crans haptiques, aimantation aux nombres ronds, avec un aperçu en direct), Masquer les règles et Molettes flottantes) et Affichage (Surcouches, et Fond : une couleur des règles, une couleur, un dégradé ou une image derrière l'écran principal, et une grille, des points ou un damier par-dessus).",
  "docs.settings.cardControlsTitle": "Clavier, manette et macros",
  "docs.settings.cardControlsBody":
    "Chacun a son propre engrenage et rassemble tout ce qui concerne sa propre commande : la taille du texte du clavier, la toile et la bibliothèque de dispositions de la manette, le nombre de macros affichées sur une page, si un bouton de macro montre seulement son icône ou son icône et son libellé, et l'ajout d'une macro depuis les applis de l'ordinateur.",
  "docs.settings.cardSystemTitle": "Paramètres système",
  "docs.settings.cardSystemBody":
    "Depuis l'engrenage de l'écran Appareils ou la dernière rangée des Paramètres de l'écran principal, et seulement ce qui s'applique partout : l'ordinateur, le thème, Portrait ou Paysage, Rester connecté en arrière-plan, Langue (15 langues sous Android 13 et versions ultérieures), le guide et les mises à jour. Le guide s'ouvre à la première ouverture, puis de nouveau depuis ici.",
  "docs.settings.themeP":
    "Le thème est le mode nuit par appli du système, défini par `UiModeManager.setApplicationNightMode`, donc Edgepad n'enregistre aucune préférence à lui pour cela. Les positions des éléments de média sont enregistrées en fractions de la largeur et de la hauteur de l'écran principal, si bien qu'une disposition faite en Portrait garde sa forme en Paysage.",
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
