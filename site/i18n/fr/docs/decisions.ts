import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Référence",
  "docs.decisions.title": "Décisions de conception",
  "docs.decisions.lede":
    "Chacune avait une vraie alternative, examinée puis rejetée. La raison est conservée avec la règle, parce qu'une règle privée de son raisonnement est remise en cause par la personne qui la lit ensuite.",
  "docs.decisions.rejected": "Rejeté",
  "docs.decisions.transportQ": "Pourquoi Bluetooth Classic RFCOMM ?",
  "docs.decisions.transportA":
    "Il donne un flux d'octets ordonné et chiffré aux deux extrémités entre deux appareils déjà associés, sans serveur et sans découverte. Le Bluetooth était aussi l'exigence. Les Connexions Wi-Fi et USB sont un supplément facultatif depuis la 4.0.0.",
  "docs.decisions.transportR":
    "BLE GATT : Windows comme serveur GATT n'est pas fiable selon les adaptateurs, et le GATT se présente en datagrammes là où l'on veut un flux ordonné. Wi-Fi ou réseau local : il faut un réseau partagé et une étape de découverte, c'est donc un supplément facultatif plutôt que le mode par défaut.",
  "docs.decisions.csharpQ":
    "Pourquoi C# sur .NET pour la moitié qui tourne sur l'ordinateur ?",
  "docs.decisions.csharpA":
    "Les API Bluetooth de Windows (WinRT), SendInput, Core Audio et WMI sont toutes des API de premier ordre depuis .NET, et un exe autonome en un seul fichier n'a besoin de rien d'installé sur l'ordinateur. L'appli Linux est aussi en C#, elle partage donc le code du protocole, de l'approbation et de l'aiguillage avec celle sous Windows.",
  "docs.decisions.csharpR": "Python, qui restait une possibilité ouverte.",
  "docs.decisions.trayQ":
    "Pourquoi une appli de la zone de notification plutôt qu'un service Windows ?",
  "docs.decisions.trayA":
    "Les services tournent dans la session 0 et ne peuvent ni injecter de la saisie dans le bureau ni atteindre la session audio de l'utilisateur. Edgepad est une appli de la zone de notification lancée pour chaque utilisateur, qui démarre à l'ouverture de session par la clé Run de HKCU.",
  "docs.decisions.binaryQ":
    "Pourquoi des trames binaires de taille fixe plutôt que des lignes JSON ?",
  "docs.decisions.binaryA":
    "La latence est devenue la priorité, donc chaque trame est un type d'un octet suivi d'une charge utile dont la longueur est fixée par ce type. Un type inconnu ferme la connexion.",
  "docs.decisions.semanticQ":
    "Pourquoi le téléphone envoie-t-il des trames sémantiques plutôt que des frappes de touches ?",
  "docs.decisions.semanticA":
    "Le téléphone reconnaît les gestes ; l'ordinateur détient la table de ce que fait chaque identifiant d'action. Cela permet de versionner les deux moitiés indépendamment et fait d'un identifiant inconnu une chose à écarter plutôt qu'à mal exécuter.",
  "docs.decisions.fixturesQ":
    "Pourquoi les tables du protocole sont-elles des fichiers texte brut ?",
  "docs.decisions.fixturesA":
    "Les deux suites de tests lisent protocol/frames.txt et protocol/actions.txt à l'exécution, si bien qu'un seul fichier alimente les assertions de deux bases de code et qu'un changement de codec d'un seul côté fait échouer un test. Du texte brut plutôt que du JSON, parce qu'org.json est une implémentation factice qui lève une exception dans les tests unitaires JVM.",
  "docs.decisions.viewsQ":
    "Pourquoi des vues de plateforme sous Android plutôt que Compose ?",
  "docs.decisions.viewsA":
    "AGP 9 compile lui-même le Kotlin et son guide de migration ne dit rien du greffon du compilateur Compose qui va avec. L'écran principal doit de toute façon être une View personnalisée, pour les MotionEvents bruts et une répartition sans mise en tampon. Résultat : JUnit est la seule dépendance de l'appli.",
  "docs.decisions.trustQ":
    "Pourquoi approuver à la première utilisation plutôt qu'avec un code d'association ?",
  "docs.decisions.trustA":
    "L'association Bluetooth a déjà eu lieu dans les paramètres Bluetooth de l'ordinateur, et redemander un code à chaque connexion serait une seconde version, plus faible, d'une étape que le système a faite correctement. Chaque téléphone est interrogé une fois et enregistré par son adresse quand le propriétaire dit oui ; la fenêtre Sécurité… les liste, chacun avec Oublier, et propose Oublier tout…. Depuis la 4.0.0, le propriétaire peut choisir le niveau 2 ou 3 pour ajouter par-dessus un code PIN à six chiffres. Cela ne fait qu'un million de valeurs, donc ce qui arrête les suppositions, c'est le blocage, et l'association reste la porte d'entrée.",
  "docs.decisions.dropQ":
    "Pourquoi les identifiants inconnus sont-ils écartés plutôt que refusés ?",
  "docs.decisions.dropA":
    "Une trame malformée (type, longueur, octet magique ou octet d'indicateur invalide) ferme la connexion. Une trame bien formée qui nomme une chose que ce côté ne connaît pas est écartée et comptée. Cela permet à un téléphone plus récent de parler à un ordinateur plus ancien, et c'est pourquoi de nouveaux identifiants n'obligent pas à changer la version du protocole.",
  "docs.decisions.brightnessQ":
    "Pourquoi la luminosité a-t-elle son propre fil d'exécution ?",
  "docs.decisions.brightnessA":
    "Un appel WMI est bien plus lent qu'une trame. Mettre les écritures de luminosité en file ferait prendre au glissement d'une règle de plus en plus de retard sur le doigt à mesure qu'il avance, alors le fil dédié ne garde que la dernière valeur.",
  "docs.decisions.releaseQ":
    "Pourquoi l'injecteur relâche-t-il tout quand une session se termine ?",
  "docs.decisions.releaseA":
    "Alt est réellement maintenu d'une trame à l'autre pendant un changement d'appli. Sinon, une connexion qui tombe en plein geste laisserait Alt (ou un bouton de souris) enfoncé sur l'ordinateur.",
  "docs.decisions.lockQ":
    "Pourquoi Verrouiller appelle-t-il LockWorkStation au lieu d'envoyer Win+L ?",
  "docs.decisions.lockA": "Windows ignore un Win+L injecté.",
  "docs.decisions.placementQ": "Pourquoi les règles sont-elles fixes dans les coins ?",
  "docs.decisions.placementA":
    "Les règles pouvaient se placer librement le long du bord pendant plusieurs versions. Elles sont revenues dans les quatre coins parce que onze types qui se disputent quatre emplacements nommés forment un choix qu'un écran de paramètres peut présenter, alors qu'une position arbitraire le long d'un bord est un bricolage. L'arc du coin suit l'arrondi de l'afficheur.",
  "docs.decisions.twofingerQ":
    "Pourquoi les gestes à deux doigts ne sont-ils plus assignables ?",
  "docs.decisions.twofingerA":
    "Faire glisser pour défiler, pincer pour zoomer, appuyer pour un clic droit : c'est ce qu'une main attend déjà d'un pavé tactile. Un téléphone qui y répond autrement se lit comme défaillant plutôt que comme configuré. Trois et quatre doigts restent assignables.",
  "docs.decisions.vigemQ":
    "Pourquoi la manette a-t-elle besoin d'un pilote que vous installez vous-même ?",
  "docs.decisions.vigemA":
    "Windows n'offre aucun moyen à un programme en mode utilisateur de présenter une manette. Un jeu qui lit XInput lit un appareil sur le bus, donc en produire un passe par un pilote noyau, et ViGEmBus est le pilote signé qui existe déjà. Edgepad référence sa bibliothèque cliente, parle au pilote s'il est là, et à défaut se rabat sur l'envoi de touches de clavier, ce qui est l'état de la plupart des ordinateurs, et l'ordinateur indique dans quel état il est plutôt que de laisser la manette échouer en silence.",
  "docs.decisions.vigemR":
    "Livrer ou installer le pilote depuis Edgepad : un exe autonome qui installe discrètement un pilote noyau n'est pas une chose à faire à l'ordinateur de quelqu'un, et l'exe n'est pas signé. Écrire le nôtre : un pilote non signé demande le mode de signature de test, ce qui est la même raison qui a fait rejeter un pavé tactile de précision virtuel. Rester sur les touches : un joystick réduit à huit secteurs de boussole ne peut pas être analogique, et un jeu qui ne lit que des manettes ne voit rien du tout.",
  "docs.decisions.unistrokeQ":
    "Pourquoi une forme qui ne correspond à rien ne fait-elle rien ?",
  "docs.decisions.unistrokeA":
    "Le comparateur note un tracé face à chaque forme que vous avez dessinée et exige à la fois un score suffisant et une marge suffisante sur le deuxième avant de se déclencher. En dessous de l'un ou de l'autre, rien ne s'exécute. L'alternative, c'est que l'assignation la plus proche se déclenche sur un gribouillis, ce qui est pire que pas de réponse : une mauvaise macro a déjà ouvert quelque chose.",
  "docs.decisions.unistrokeR":
    "Toujours exécuter la correspondance la plus proche. Aussi l'ajustement de boîte par axe de $1, qui fait d'un I haut et d'un O rond la même tache, et la normalisation de rotation de $1, parce qu'un C retourné n'est pas un C.",
  "docs.decisions.layoutnamesQ":
    "Pourquoi un nom de disposition de manette déjà pris coûte-t-il un numéro ?",
  "docs.decisions.layoutnamesA":
    "Enregistrer une seconde disposition sous le nom Elden Ring vous donne Elden Ring 2. Écraser jetterait un arrangement qu'on ne peut pas récupérer, et refuser demanderait un endroit où afficher une erreur, ce qu'une fenêtre par-dessus une toile plein écran n'a pas. Enregistrer sous un nom intégré prend le pas sur cette disposition au lieu d'ajouter une seconde ligne du même nom, si bien que le modèle Xbox d'Edgepad peut toujours être récupéré et ne peut jamais être perdu par un renommage.",
  "docs.decisions.monogramQ":
    "Pourquoi l'appli en cours de lecture est-elle un monogramme plutôt que son icône ?",
  "docs.decisions.monogramA":
    "L'ordinateur envoie le nom de l'appli comme TEXT de type 1 et le téléphone dessine sa première lettre dans un anneau. Envoyer l'image de l'icône donnerait des trames bien plus grosses sur RFCOMM, et les applis Win32 et les applis empaquetées rangent leurs icônes à des endroits différents. Les logos de lecteur fournis en SVG sont dessinés exactement tels quels.",
  "docs.decisions.themeQ":
    "Pourquoi le thème utilise-t-il le mode nuit par appli du système ?",
  "docs.decisions.themeA":
    "Le système retient UiModeManager.setApplicationNightMode, donc Edgepad n'enregistre aucune préférence à lui pour cela. L'écran principal est noir sur blanc ou blanc sur noir ; le produit n'a pas de couleur d'accentuation.",
  "docs.decisions.singleinstanceQ":
    "Pourquoi une nouvelle copie sur l'ordinateur demande-t-elle à l'ancienne de quitter ?",
  "docs.decisions.singleinstanceA":
    "Un mutex nommé plus un événement de fermeture : la nouvelle copie déclenche l'événement et attend le verrou jusqu'à dix secondes, et s'explique si elle ne l'obtient pas. Tuer l'autre processus a été rejeté comme brutal, et tuerait aussi une copie que vous vouliez garder.",
  "docs.decisions.versionednamesQ":
    "Pourquoi les fichiers publiés portent-ils leur version dans leur nom ?",
  "docs.decisions.versionednamesA":
    "Pour qu'on puisse distinguer plusieurs téléchargements sur un même téléphone ou ordinateur : Edgepad-4.0.0.apk, et non un quatrième Edgepad (3).apk. Jusqu'en septembre 2026, ils avaient des noms stables pour que releases/latest/download/Edgepad.apk pointe toujours vers la compilation la plus récente, mais personne n'utilisait ce lien. Les artefacts de CI ont été rejetés comme canal de distribution parce qu'ils expirent et demandent une connexion à GitHub.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
