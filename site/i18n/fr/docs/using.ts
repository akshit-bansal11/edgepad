import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "Commencez ici",
  "docs.using.title": "Utilisation",
  "docs.using.lede":
    "Tout l'écran du téléphone est l'écran principal. Un contact est classé là où il commence : dans la zone d'un coin, il appartient à cette règle pendant toute sa durée ; sur un élément média ou un bouton du haut au centre, c'est un appui de bouton ; partout ailleurs, c'est le pavé tactile.",
  "docs.using.surfaceHeading": "L'écran principal",
  "docs.using.colWhere": "Où",
  "docs.using.colTouch": "Toucher",
  "docs.using.colLaptopDoes": "Ce que fait l'ordinateur",
  "docs.using.surfaceCornerWhere": "Une règle d'angle",
  "docs.using.surfaceCornerSlideTouch": "glissement",
  "docs.using.surfaceCornerSlideLaptop":
    "Tourne cette règle. Dans le sens horaire, la valeur augmente.",
  "docs.using.surfaceCornerTapTouch": "appui",
  "docs.using.surfaceCornerTapLaptop":
    "L'action de la règle : couper le son, lecture/pause, vue des tâches, réinitialiser le zoom.",
  "docs.using.surfaceOneFingerWhere": "Partout ailleurs, un doigt",
  "docs.using.surfaceOneFingerTouch": "déplacer / appuyer / maintenir puis déplacer",
  "docs.using.surfaceOneFingerLaptop": "Pointeur / clic gauche / glissement.",
  "docs.using.surfaceTwoWhere": "Deux doigts",
  "docs.using.surfaceTwoDragTouch": "faire glisser",
  "docs.using.surfaceTwoDragLaptop": "Défilement, sur les deux axes.",
  "docs.using.surfaceTwoPinchTouch": "pincement",
  "docs.using.surfaceTwoPinchLaptop": "Zoom (Ctrl+molette).",
  "docs.using.surfaceTwoTapTouch": "appui",
  "docs.using.surfaceTwoTapLaptop": "Clic droit.",
  "docs.using.surfaceMultiWhere": "Trois ou quatre doigts",
  "docs.using.surfaceMultiTouch":
    "appui, balayage vers le haut, le bas, la gauche, la droite",
  "docs.using.surfaceMultiLaptop":
    "Ce que les Paramètres attribuent. Dix emplacements en tout.",
  "docs.using.surfaceShapeWhere": "Partout ailleurs, deux doigts",
  "docs.using.surfaceShapeTouch": "maintenir jusqu'au retour, puis dessiner",
  "docs.using.surfaceShapeLaptop":
    "L'action ou la macro assignée à la forme dessinée. Un tracé non reconnu ne fait rien.",
  "docs.using.surfaceTopWhere": "Haut au centre",
  "docs.using.surfaceTopTouch": "appui sur l'un des quatre boutons",
  "docs.using.surfaceTopLaptop":
    "De gauche à droite : Commandes (clavier, manette, macros, annotation, capture), Saisir du texte, Paramètres et le verrou. Le verrou reste sur le téléphone.",
  "docs.using.surfaceBackWhere": "Retour",
  "docs.using.surfaceBackLaptop":
    "Quitte l'écran principal. La connexion reste établie.",
  "docs.using.twoFingerNoteLabel": "Un et deux doigts sont fixes",
  "docs.using.twoFingerNote":
    "Un doigt : déplacer, appuyer pour cliquer, maintenir puis déplacer pour faire glisser. Deux doigts : faire glisser pour défiler, pincer pour zoomer, appuyer pour un clic droit. Depuis la 2.0.0, ils ne sont plus assignables : ils correspondent à ce qu'une main attend déjà d'un pavé tactile, et un téléphone qui y répond différemment se lit comme défaillant plutôt que comme configuré. Trois et quatre doigts restent assignables.",
  "docs.using.gesturesHeading": "Gestes par défaut à trois et quatre doigts",
  "docs.using.gesturesIntro":
    "Volontairement différents de ceux de Windows. Chacun se modifie dans **Paramètres > Gestes**.",
  "docs.using.colFingers": "Doigts",
  "docs.using.colGesture": "Geste",
  "docs.using.fingersThree": "Trois",
  "docs.using.fingersFour": "Quatre",
  "docs.using.gestureLeftRight": "gauche / droite",
  "docs.using.gestureUp": "vers le haut",
  "docs.using.gestureDown": "vers le bas",
  "docs.using.gestureTap": "appui",
  "docs.using.gestureThreeLeftRight": "Bureau virtuel précédent / suivant",
  "docs.using.gestureThreeUp": "Vue des tâches",
  "docs.using.gestureThreeDown": "Afficher le bureau",
  "docs.using.gestureThreeTap": "Recherche",
  "docs.using.gestureFourLeftRight":
    "Passer d'une appli à l'autre. Alt reste maintenu tant que les doigts sont posés",
  "docs.using.gestureFourTap": "Notifications",
  "docs.using.dialsHeading": "Les règles d'angle",
  "docs.using.dialsP1":
    "Une règle est un trait gradué posé le long du bord de l'écran, qui épouse le coin selon l'arrondi de l'afficheur. Le doigt fait glisser la règle sous un repère fixe ; dans le sens horaire, la valeur augmente partout, comme en tournant un bouton. Un glissement au-delà d'un léger jeu l'arme ; il n'y a pas de maintien. Les graduations s'allongent quand elle est armée, et un retour haptique se déclenche à chaque cran qui passe. Un appui sans glissement exécute à la place l'action de la règle.",
  "docs.using.dialsP2":
    "Onze types se disputent quatre places : volume, luminosité, position multimédia, zoom, sélecteur d’applications, fréquence de rafraîchissement, défilement, défilement horizontal, bureaux, onglets du navigateur et la règle Appareils. Un coin peut aussi rester vide. Avec **Coins divisés** activé dans **Paramètres > Coins**, chaque coin reçoit une règle sur chacun de ses deux bords, soit huit places. La règle déjà en place reste sur son bord latéral, chaque place accepte toute règle, et la désactivation rétablit les quatre règles simples telles quelles. Une règle affiche la vraie valeur du portable d’après les trames `STATE`, et le glissement envoie des trames `SET` absolues.",
  "docs.using.focusHeading": "Masquer les règles et le média, et verrouiller le pavé",
  "docs.using.focusP1":
    "Le dernier des quatre boutons du haut est le verrou. Un toucher masque les règles et le multimédia et laisse le pavé tactile. Un second toucher dans le délai du double toucher verrouille au contraire le pavé et remet les règles et le multimédia, pour que le téléphone tienne dans une poche ou sous la paume et ne réponde qu’à ses règles. Tout toucher ultérieur rend toute la surface. Un pavé verrouillé garde le bouton dessiné en pleine encre, car une surface qui avale les touchers en silence ressemble à un plantage.",
  "docs.using.focusP2":
    "Le mode vit dans la vue : il n'est ni enregistré ni proposé comme paramètre, car un téléphone qui reviendrait silencieusement verrouillé se lirait comme défaillant.",
  "docs.using.shapesHeading": "Formes",
  "docs.using.shapesP1":
    "Maintenez deux doigts immobiles sur le pavé jusqu’à ce que la ligne devienne pleine (vous sentez aussi un déclic si le retour haptique est activé), levez-en un et dessinez avec l’autre. Dans **Paramètres > Formes**, dessinez-en une et donnez-lui quelque chose à lancer. Au lever, le tracé est comparé à vos formes et celle qui correspond s’exécute : une action du portable, une macro, ou la mise au point ou le verrou du pavé. Un tracé qui ne correspond à rien ne fait rien, et c’est la bonne réponse : sinon un gribouillis déclencherait la liaison la plus proche.",
  "docs.using.shapesP2":
    "Le mode Formes ne s'arme pas pendant un glissement et s'arrête dès qu'un second doigt se pose, de sorte que le défilement, le pincement et les balayages à trois et quatre doigts restent intacts. Un téléphone sans aucune forme dessinée se comporte exactement comme avant qu'il n'y en ait.",
  "docs.using.shapesP3":
    "Une nouvelle forme trop proche d'une que vous avez déjà, ou trop petite pour être distinguée, est refusée : dessinez-en une plus distincte ou plus grande. Supprimer une forme signifie que la dessiner n'exécute plus ce à quoi elle était assignée.",
  "docs.using.macrosHeading": "Boutons de macros",
  "docs.using.macrosP1":
    "Jusqu'à 1000 macros, nommées depuis le menu de la zone de notification ou de la barre des menus de l'ordinateur, ou sous Linux depuis un fichier texte. Un téléphone en version 5.5 ou ultérieure les charge page par page. Un téléphone plus ancien ne reçoit que les 15 premières, ce qu'une trame peut nommer : quinze noms de seize octets avec quatorze séparateurs font 254 des 255 octets que porte une trame `TEXT`. Une macro enregistrée dans l'éditeur Windows ou Mac pendant que le téléphone est connecté apparaît aussitôt. Tant que l'ordinateur n'a pas envoyé sa liste, l'écran est vide : ajoutez des macros depuis le menu Macros… d'Edgepad dans la zone de notification de l'ordinateur (dans la barre des menus sur un Mac), et elles apparaissent dès qu'il envoie la liste.",
  "docs.using.macrosP2":
    "L’écran montre jusqu’à 15 macros à la fois, réglé par **Macros à l’écran** dans **Paramètres > Macros** (15 par défaut). Les autres macros du portable, jusqu’à 1000, continuent sur des pages atteintes en glissant le doigt de côté ; chaque page a la même grille, et des points indiquent la page. Un champ de recherche trouve une macro par son nom. Les macros sont dans Commandes. Avec un portable antérieur à 5.5, le téléphone montre les 15 premières.",
  "docs.using.macrosP3":
    "Maintenez un bouton appuyé pour le soulever, et les autres s'écartent sur votre passage pendant que vous le faites glisser vers une nouvelle place dans sa propre page ; relâchez et il se pose. Un appui le lance toujours, il n'y a pas de mode d'édition séparé, et TalkBack propose Déplacer avant et Déplacer après sur chacun. L'ordre est conservé sur le téléphone, et un bouton lance toujours la même macro où qu'il soit placé. Les boutons reposent directement sur le fond, les retours d'appui et de focus étant conservés, et une dernière rangée qui compte moins de boutons que les autres se place sous leur milieu.",
  "docs.using.macrosP4":
    "Les paramètres de macro peuvent lister les applis de l'ordinateur parmi lesquelles choisir, sous Windows, Linux et sur Mac, afin qu'une macro puisse être ajoutée depuis le téléphone. Choisir une appli crée une macro qui l'ouvre sur l'ordinateur. Sous Windows, une appli absente de la liste doit d'abord être ajoutée au menu Démarrer de l'ordinateur ; actualisez ensuite la liste. Une appli qui est déjà une macro apparaît comme ajoutée, et un ordinateur qui détient déjà son jeu complet de macros vous demande d'en supprimer une avant d'en ajouter une autre.",
  "docs.using.clipboardHeading": "Partager le presse-papiers",
  "docs.using.clipboardP1":
    "Le texte et les images copiés sur l'ordinateur arrivent aussitôt sur le téléphone. Android ne laisse Edgepad lire le presse-papiers que tant qu'il est à l'écran ; donc pour envoyer une copie depuis le téléphone, revenez à Edgepad après avoir copié et elle part à ce moment-là ; appuyer sur la notification d'Edgepad fait de même. Copier sur le téléphone et coller sur l'ordinateur sans revenir à Edgepad ne peut pas fonctionner.",
  "docs.using.clipboardP2":
    "Depuis Android 10, seule l'appli à l'écran peut lire le presse-papiers ; une copie faite dans une autre appli parvient donc à l'ordinateur quand vous revenez à Edgepad. Une option **Partager vers Edgepad** dans la feuille de partage envoie du texte ou une image directement à l'ordinateur actif.",
  "docs.using.clipboardP3":
    "Une grande photo est envoyée en plus petit, et une copie d'un gestionnaire de mots de passe n'est jamais envoyée. Seul l'ordinateur que vous pilotez partage, et le téléphone comme l'ordinateur ont chacun un interrupteur.",
  "docs.using.securityHeading": "Niveaux de sécurité et code PIN",
  "docs.using.securityP1":
    "Réglés depuis le menu de la zone de notification ou de la barre des menus de l'ordinateur, sous **Sécurité…**, jamais depuis le téléphone. Le niveau 1, celui par défaut, est la question Approuver NAME ? et rien d'autre. Le niveau 2 demande en plus à chaque téléphone un code PIN à six chiffres la première fois qu'il se connecte, et le niveau 3 le demande à chaque connexion.",
  "docs.using.securityP2":
    "Le téléphone le demande sur son propre pavé de saisie, de sorte qu'aucune appli de clavier ne voit les chiffres. Il n'enregistre jamais le code PIN, et l'écran ne peut pas être capturé. Une mauvaise réponse affiche les tentatives restantes ; après cinq mauvaises réponses, l'ordinateur refuse ce téléphone pendant 30 secondes, en doublant à chaque nouvelle série de cinq, jusqu'à une heure. Les compteurs sont gardés en mémoire ; quitter l'appli de l'ordinateur les remet donc à zéro, et changer le code PIN ou le niveau oblige chaque téléphone à saisir de nouveau le code PIN.",
  "docs.using.securityP3":
    "Un code PIN oublié ne peut être réinitialisé que sur l'ordinateur, avec Réinitialiser le PIN et oublier les téléphones…, qui supprime le code PIN, revient au niveau 1 et oublie tous les téléphones approuvés, afin que chacun se voie redemander Approuver NAME ?. Un code PIN à six chiffres ne représente qu'un million de valeurs ; ce qui arrête les tentatives, c'est le blocage. Il ne protège pas contre quelqu'un qui peut copier le fichier de paramètres de l'ordinateur, et l'ordinateur ne stocke qu'un hachage salé du code PIN.",
  "docs.using.controlsHeading": "Commandes, annoter, signer et capturer",
  "docs.using.controlsP1":
    "**Commandes** sur la surface ouvre une fenêtre intitulée Commandes, avec le crayon de modification à côté. Sa rangée du haut est Commandes, Saisie, Verrou et Paramètres. Les tuiles remplissent la fenêtre : Clavier, Manette, Macros, Annoter, Capture, Presse-papiers, Présentateur, Envoyer, Recopie, Caméra, Servir d’écran et Statistiques, et Développeur quand le Mode développeur est activé et un outil connecté. Un portable n’affiche que ce qu’il sait faire : pas de tuile Annoter s’il ne le propose pas, pas de tuile Capture s’il ne peut pas capturer. Sous les tuiles, une rangée de puces réunit Masquer les règles, Masquer le multimédia, Écran noir au repos, Air mouse et Règles flottantes. Une tuile Alimentation contient Verrouiller, Veille, Veille prolongée, Redémarrer et Éteindre. La puce Modifier affiche toutes les tuiles ; touchez-en une pour la masquer ou l’afficher, maintenez et glissez pour la déplacer. Retour depuis le clavier, la manette et la capture revient à Commandes.",
  "docs.using.controlsP2":
    "Annoter dessine sur l'écran principal de l'ordinateur, le téléphone servant de stylo absolu : un contact tombe au même endroit sur l'ordinateur, et cela ne fonctionne qu'au toucher. Il propose un stylo, un surligneur, une ligne, une flèche, un rectangle et une ellipse, en huit couleurs ou toute couleur de votre choix, avec l'épaisseur et l'opacité que vous définissez, plus Annuler et Effacer. Le commutateur Signer transforme le même pavé en zone de signature : rien ne s'affiche sur l'ordinateur, seul le stylo est proposé, et Enregistrer la signature copie un PNG transparent dans le presse-papiers et l'enregistre sous `signature-yyyyMMdd-HHmmss.png` dans un dossier `Edgepad` de Images, jamais par-dessus un précédent. Effacer retire tous les traits de l'écran de l'ordinateur et ne peut pas être annulé. Passer à Signer abandonne le dessin en cours et l'ordinateur repart d'une page blanche ; revenir en arrière abandonne une signature qui n'a pas été enregistrée. Annoter fonctionne sous Windows, sur le Mac et sous Linux ; sous Linux, il fonctionne au mieux.",
  "docs.using.controlsP3":
    "Capture déclenche le raccourci de capture d'écran ou d'enregistrement propre à l'ordinateur. Pour une zone, pointez un coin, appuyez sur Zone, puis faites glisser sur le pavé tactile sous les boutons jusqu'au coin opposé ; il n'y a pas de maintien. Jusqu'à ce glissement, les appuis n'envoient rien sous Windows et sur Mac, et sous Windows, Enregistrement démarre de la même manière. Avec Enregistrer vers : Téléphone, l'ordinateur envoie au téléphone ce qu'il vient de capturer, ce qui n'est pas vérifié sur de vrais ordinateurs.",
  "docs.using.colLaptop": "Ordinateur",
  "docs.using.colRegion": "Zone",
  "docs.using.colWholeScreen": "Tout l'écran",
  "docs.using.colRecording": "Enregistrement",
  "docs.using.captureWindowsRegion": "Windows+Maj+S",
  "docs.using.captureWindowsScreen": "Impr. écran",
  "docs.using.captureWindowsRecord":
    "Windows+Maj+R (nécessite un Outil Capture récent ; non vérifié)",
  "docs.using.captureMacRegion": "Cmd+Maj+4",
  "docs.using.captureMacScreen": "Cmd+Maj+3",
  "docs.using.captureMacRecord": "Cmd+Maj+5",
  "docs.using.captureLinuxRegion": "Impr. écran",
  "docs.using.captureLinuxScreen": "Impr. écran",
  "docs.using.captureLinuxRecord":
    "Ctrl+Maj+Alt+R sous GNOME, Meta+Alt+R sous KDE (non vérifié)",
  "docs.using.screensP1":
    "**Recopie** montre l’écran de l’ordinateur sur le téléphone. **Caméra** montre la caméra de l’ordinateur Windows, avec Photo et Enregistrer ; les photos et les enregistrements (sans son) sont gardés sur le téléphone dans Pictures/Edgepad et Movies/Edgepad. **Servir d’écran** fait du téléphone un second écran d’un ordinateur Windows, en Wi-Fi ou USB. Étendre et Téléphone seul sont réservés à Windows et demandent le pilote d’affichage d’Edgepad, qui n’est pas encore sur tous les ordinateurs : il n’est pas signé, aucune version ne le contient donc. Dupliquer fonctionne sans lui.",
  "docs.using.screensP2":
    "Sur un ordinateur Windows, **Voir l'écran du téléphone** et **Afficher la caméra du téléphone** dans le menu de la zone de notification ouvrent le téléphone dans une fenêtre. Une barre au-dessus de l’écran du téléphone contient Retour, Accueil, Applications récentes, Notifications, le volume et la luminosité du téléphone, Capture d’écran, le plein écran et, tant que le téléphone propose son son, le bouton du haut-parleur ; pour la caméra, elle contient Photo, Enregistrer et le plein écran. De Retour à la luminosité, il faut **Contrôle depuis l’ordinateur** sur le téléphone, et la luminosité demande aussi l’autorisation Android de modifier les paramètres système, que le téléphone demande par une notification. F11 active ou quitte le plein écran, où la barre revient quand la souris atteint le bord supérieur. Sans Contrôle depuis l’ordinateur, Échap quitte aussi le plein écran ; avec, Échap est Retour sur le téléphone. Les captures et les photos sont enregistrées sur l’ordinateur dans Pictures\\Edgepad, les enregistrements (sans son) dans Videos\\Edgepad.",

  "docs.using.sendFileHeading": "Envoyer des fichiers",
  "docs.using.sendFileP1":
    "Un fichier se déplace dans les deux sens, sans limite de taille en Wi-Fi et USB et jusqu’à 2 Go en Bluetooth. Un dossier part avec ses sous-dossiers. Sur le téléphone, choisissez **Commandes > Envoyer** ou le Partage d’Android. Sur un portable, utilisez **Envoyer** dans le menu de la zone de notification ou de la barre des menus ; Windows a aussi « Envoyer vers » de l’Explorateur, le Mac « Ouvrir avec » et le dépôt sur l’icône, et Linux `edgepad --send` et une entrée Envoyer au téléphone. Plusieurs fichiers partent l’un après l’autre. Une carte montre le nom, la progression et le débit, puis le résultat, avec « Réessayer » pour les échecs. Les noms sont assainis, le SHA-256 vérifié, un transfert interrompu reprend, et un seul fichier circule à la fois dans chaque sens. En Wi-Fi ou USB, les données passent par un second socket qui ne peut se rattacher qu’à un téléphone déjà connecté.",
  "docs.using.presenterHeading": "Présentateur et pointeur laser",
  "docs.using.presenterP1":
    "**Commandes > Présentateur** a Diapositive suivante et précédente, et les touches de volume changent de diapositive tant que l’écran est ouvert. Le pavé laser est toujours affiché. Le pointeur laser dessine un point rouge vif et lumineux sur le portable (Windows, Mac, Linux) ; rien ne reste, et le portable efface le point si la liaison tombe. **Paramètres > Présentateur** contient la taille du laser (cinq crans) et Afficher la traînée, une queue qui s’estompe sur 250 ms.",
  "docs.using.historyStatsHeading": "Historique du presse-papiers et Stats",
  "docs.using.historyStatsP1":
    "**Commandes > Presse-papiers** liste les dernières copies de l'ordinateur et du téléphone, chacune avec sa provenance et son ancienneté. Appuyez sur une copie pour l'envoyer de nouveau ; une liste vide indique Rien n'a encore été copié. Sous Windows, **Windows+Alt+V** (ou Historique du presse-papiers dans la zone de notification) ouvre un panneau des copies récentes, de la plus récente à la plus ancienne : Clic ou Entrée colle dans l'appli où vous étiez, Ctrl+Entrée l'envoie au téléphone, Échap ferme. Il ne contient que du texte, 25 éléments, en mémoire, et seulement tant que Partager le presse-papiers est activé.",
  "docs.using.historyStatsP2":
    "**Commandes > Stats** est une seule page, avec une liste déroulante d'appareils pour vos ordinateurs et ce téléphone. Elle affiche les infos de l'appareil, le processeur, la carte graphique, la mémoire, les disques, la batterie, et les débits de réception et d'envoi. Tester le débit, à côté des débits, lance un test de débit, plafonné à 25 MB en réception et 10 MB en envoi, uniquement quand vous appuyez dessus, et affiche le résultat en dessous. Activez les stats système dans la fenêtre Intégrations de l'ordinateur. Une mesure qu'un ordinateur ne peut pas fournir s'affiche par un tiret, et aucune page n'affiche de nom Wi-Fi.",
  "docs.using.overlaysHeading": "Surcouches, souris aérienne et plus encore",
  "docs.using.overlaysP1":
    "Les **surcouches** (horloge, statistiques, réseau, lecture en cours, boutons multimédias et, une fois connecté, utilisation de l’IA) se placent derrière le pavé tactile et ne captent jamais un toucher : **Paramètres > Apparence et ressenti > Surcouches**. Dans la disposition des surcouches, touchez-en une deux fois pour sa taille, son style (64 en tout) et ses parties. **Air mouse** déplace le pointeur quand vous inclinez le téléphone, un doigt posé sur le pavé, quelle que soit la prise, et s’arrête quand le doigt se lève. **Règles flottantes** dessine les règles par-dessus d’autres applications et nécessite l’autorisation d’affichage par-dessus les applications d’Android et Rester connecté. Les **profils d’application** changent règles et gestes selon l’application au premier plan du portable ; les automatiques sont activés par défaut et marchent sous Windows, Mac et Linux avec X11. Les profils **automatiques** suivent le type d’application (multimédia, chronologie ou navigateur), et vos propres profils l’emportent. Le portable n’envoie que le type, jamais un titre de fenêtre. Commandes a ses propres réglages de taille d’icône, libellés et tuiles par page. La **tuile des réglages rapides** et les boutons lecture/pause et volume de la notification de connexion sont sur le téléphone. Les **notifications du portable** sont désactivées tant que les deux côtés ne les activent pas, et viennent des portables Windows et Linux.",
  "docs.using.aiHeading": "Pour les développeurs : écran Développeur",
  "docs.using.aiP1":
    "Il est désactivé tant que le Mode développeur n’est pas activé et qu’aucun outil d’IA n’est connecté dans Edgepad sur le portable, qui donne des étapes numérotées pour Claude Code, Codex, Gemini CLI et OpenCode. La tuile Développeur apparaît alors dans Commandes. L’écran liste les limites d’usage (Claude Code et Codex), les dépenses du jour, sur 7 et 30 jours, et l’usage du contexte de chaque session ouverte. Les demandes d’approbation se traitent depuis un volet sur n’importe quel écran ; sans réponse en 30 secondes, ou en cas d’échec, la question reste dans le terminal.",
  "docs.using.dataHeading": "Ce qu'utilise Edgepad",
  "docs.using.dataP1":
    "Une page qui liste chaque autorisation demandée par les applis et chaque destination réseau, avec ce à quoi sert chacune. Le téléphone y renvoie à la première ouverture et depuis **Paramètres > À propos et mises à jour** ; le même contenu se trouve dans `docs/DATA-AND-PERMISSIONS.md`. Nouveau dans la version 5.5.0 : les notifications du téléphone n'atteignent l'ordinateur que lorsque les deux côtés ont leur interrupteur activé, elles s'affichent en direct et ne sont jamais stockées ni journalisées, et elles utilisent l'autorisation « Accès aux notifications » d'Android. L'adresse matérielle de l'ordinateur ne parvient au téléphone que par Wi-Fi ou USB, uniquement tant que l'option de réveil de l'ordinateur est activée, et elle est supprimée quand vous oubliez l'ordinateur. Le verrouillage automatique envoie une seule valeur, activé ou désactivé. La saisie vocale utilise le moteur de reconnaissance de votre téléphone, qui peut envoyer l'audio à son fournisseur ; Edgepad n'a pas l'autorisation du micro. Le mode clavier Bluetooth demande l'autorisation « Appareils à proximité (visible) », et ce que vous tapez ne va qu'à l'appareil que vous avez associé. La version du store n'a pas de programme de mise à jour ni aucune des deux autorisations d'installation. Nouveau dans la 6.0.0 : les clics et la saisie dans la fenêtre qui affiche l’écran du téléphone sur un ordinateur Windows n’atteignent le téléphone que si « Contrôle depuis l’ordinateur » est activé, et ne sont jamais journalisés. **Contrôle depuis l’ordinateur** demande aussi l’interrupteur d’accessibilité d’Android, et reste désactivé tant que vous ne l’activez pas. Il touche, fait défiler et saisit uniquement pendant que l’ordinateur affiche l’écran du téléphone. Sous Android 10 à 12, il peut lire le contenu des fenêtres, dont il ne lit que le champ de texte en cours, et la saisie dans les champs de mot de passe n’y fonctionne pas ; à partir d’Android 13, il ne lit pas le contenu des fenêtres.",
} satisfies Record<keyof typeof en, string>;

export default using;
