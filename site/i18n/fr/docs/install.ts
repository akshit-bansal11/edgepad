import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Commencez ici",
  "docs.install.title": "Télécharger et installer",
  "docs.install.lede":
    "Les deux moitiés viennent de la même version, {version}. Les liens ci-dessous mènent directement à chaque fichier ; [tous les téléchargements](allDownloads) se trouvent sur la page de la version sur GitHub. Installez toujours les deux depuis la même version : les deux se refusent l'un l'autre à l'échange initial quand leurs versions diffèrent, et chacun indique lequel est le plus ancien.",
  "docs.install.testingNoteLabel": "En cours de test",
  "docs.install.testingNoteP1":
    "**Mac et Linux sont encore en cours de test. Veuillez les utiliser à vos propres risques.**",
  "docs.install.testingNoteP2":
    "L'application Windows est celle qui a été exécutée sur un vrai ordinateur. L'application Mac a été compilée et testée unitairement en CI, et l'application Linux n'a pas encore été vue fonctionner sur un ordinateur Linux. Attendez-vous à des imperfections et signalez ce que vous trouvez.",
  "docs.install.tabPhone": "Téléphone",
  "docs.install.windowsVersionBadge": "Windows 10 version 2004 ou ultérieure",
  "docs.install.windowsArchBadge": "64 bits",
  "docs.install.windowsStep1":
    "Téléchargez {file}. C'est un fichier unique autonome ; rien d'autre n'est à installer, et l'ordinateur n'a pas besoin de .NET.",
  "docs.install.windowsStep1Setup":
    "Téléchargez {file} et lancez-le : il installe Edgepad pour votre compte, sans droits d'administrateur et sans .NET. Pour l'utiliser sans installation, téléchargez plutôt {portable} : la même application en un seul fichier portable.",
  "docs.install.windowsStep2":
    "Exécutez-le. Il n'est pas signé, donc SmartScreen demande d'abord : choisissez **Informations complémentaires**, puis **Exécuter quand même**.",
  "docs.install.windowsStep3":
    "Il vit dans la zone de notification. Le menu, de haut en bas : si un téléphone est connecté, **Mise à jour disponible** quand il y en a une, une ligne pour tout ce qui demande votre attention (par exemple **Autoriser via le Pare-feu Windows…**), puis **Connexions Wi-Fi et USB**, **Partager le presse-papiers**, **Démarrer avec Windows**, **Macros…**, **Sécurité…**, **Documentation**, **Ouvrir le journal** et **Quitter Edgepad**. Il contient aussi **Envoyer un fichier**, **Historique du presse-papiers**, **Intégrations…** et **Redémarrer en tant qu'administrateur**, qui permet à la saisie d'atteindre les fenêtres élevées.",
  "docs.install.windowsUpdateP":
    "L'application se met à jour sur place : elle vérifie la liste signée des empreintes de fichiers de la version, puis se remplace elle-même. Exécuter à la main une version plus récente de {file} demande à la copie en cours de quitter et prend sa place. Démarrer deux fois la même version affiche « Edgepad est déjà lancé » et la seconde copie se ferme.",
  "docs.install.vigemNoteLabel": "Facultatif : ViGEmBus, pour la manette",
  "docs.install.vigemNoteP1":
    "La manette fonctionne sans lui. Chaque commande peut être assignée à une touche du clavier, et c'est ce que la manette envoie quand l'ordinateur n'a pas de pilote de manette, ce qui est le cas de la plupart des ordinateurs.",
  "docs.install.vigemNoteP2":
    "Installez {vigemBus} et Edgepad branche alors une véritable manette Xbox virtuelle dans Windows. Les jeux qui n'ont jamais accepté qu'une manette peuvent alors être joués depuis le téléphone, et un joystick est un joystick plutôt que quatre touches : les joysticks et les gâchettes transmettent toute leur plage analogique. C'est un pilote noyau signé d'un tiers, installé par vous et non par Edgepad.",
  "docs.install.vigemNoteP3":
    "Vous n'avez jamais à deviner dans lequel des deux vous êtes. L'ordinateur répond à chaque demande de manette avec un jeton `PAD_STATUS`, et l'écran de la manette indique *Mode clavier* et laquelle des trois raisons il s'agit, au lieu de rester silencieusement inerte. Un ViGEmBus installé pendant qu'Edgepad tourne est détecté à la reconnexion suivante.",
  "docs.install.macVersionBadge": "macOS 13 ou version ultérieure",
  "docs.install.macArchBadge": "Apple Silicon et Intel",
  "docs.install.macStep1":
    "Téléchargez {file}, qui contient `Edgepad.app`. Déplacez-le dans Applications et ouvrez-le.",
  "docs.install.macStep2":
    "Il n'est pas notarié, donc macOS le refuse au début : choisissez **Ouvrir quand même** dans Réglages Système > Confidentialité et sécurité.",
  "docs.install.macStep3":
    "Il vit dans la barre des menus. Autorisez le Bluetooth lorsqu'on vous le demande, puis choisissez **Autoriser Edgepad à contrôler ce Mac…** dans son menu pour ouvrir le volet de contrôle de la saisie (Accessibilité, nommé Device Control et Data Access à partir de macOS 27). Sans cela, macOS ignore silencieusement chaque déplacement du pointeur et chaque frappe de touche que l'application envoie.",
  "docs.install.macStep4":
    "**Démarrer à l'ouverture de session** dans le même menu le maintient en marche. Si la saisie ne fait toujours rien après avoir accordé l'autorisation, quittez Edgepad depuis la barre des menus et rouvrez-le.",
  "docs.install.macAfterUpdateLabel": "Après une mise à jour",
  "docs.install.macAfterUpdateNote":
    "La signature est ad hoc, donc macOS traite chaque nouvelle version comme une application différente et l'autorisation de saisie doit être accordée de nouveau après une mise à jour.",
  "docs.install.macTestingNote":
    "L'application Mac a été compilée et testée unitairement en CI mais n'a pas encore été exécutée sur un vrai Mac, et elle n'a pas de manette virtuelle. Elle affiche la Lecture en cours et la position pour Music et Spotify. Elle propose des connexions Wi-Fi ; l'USB n'y est pas pris en charge. Le README liste ce qui diffère.",
  "docs.install.linuxBadge": "Linux 64 bits avec BlueZ",
  "docs.install.linuxStep1": "Téléchargez {file} et vérifiez-le à l'aide de {sums}.",
  "docs.install.linuxStep1WithArm":
    "Téléchargez {file} (ou, sur une machine ARM, {armFile}) et vérifiez-le à l'aide de {sums}.",
  "docs.install.linuxStep2":
    "Décompressez-le et exécutez le programme d'installation en tant que root (commandes ci-dessous).",
  "docs.install.linuxStep3":
    "Déconnectez-vous et reconnectez-vous une fois pour que votre session accède à `/dev/uinput`, puis lancez Edgepad depuis le lanceur ou exécutez `edgepad`.",
  "docs.install.linuxCodeTitle": "Installer sous Linux",
  "docs.install.linuxCodeCaption":
    "Ensuite, déconnectez-vous et reconnectez-vous une fois. sudo ./install.sh /opt/edgepad installe sous un autre préfixe, et sudo ./install.sh --uninstall la supprime.",
  "docs.install.linuxInstallerLabel": "Ce que fait le programme d'installation",
  "docs.install.linuxInstallerP1":
    "`install.sh` ne fait que copier des fichiers et charger un module ; il ne télécharge rien. Il place `edgepad` dans `/usr/local/bin`, l'entrée du lanceur et l'icône sous `/usr/local/share`, une règle udev dans `/etc/udev/rules.d` et `uinput` dans `/etc/modules-load.d`, puis exécute `modprobe uinput`. `--uninstall` retire tout et laisse vos paramètres dans `~/.config/edgepad`.",
  "docs.install.linuxInstallerP2":
    "L'application est un fichier unique autonome, donc .NET n'a pas besoin d'être installé. Elle a besoin de BlueZ pour le Bluetooth, de `wpctl` (PipeWire) ou `pactl` pour la règle de volume, de systemd-logind pour Verrouiller et la luminosité, et de `xdg-open` pour les macros qui ouvrent un fichier, un dossier ou une adresse web, ainsi que pour Ouvrir le journal et Documentation. `wl-copy` sous Wayland ou `xclip` sous X11 est facultatif, pour saisir du texte qui n'est pas de l'ASCII simple. GNOME a besoin de l'extension AppIndicator pour afficher l'icône de la zone de notification.",
  "docs.install.linuxTestingNote":
    "Sous Wayland, Annoter s'exécute via XWayland et le compositeur peut ignorer sa demande de rester au premier plan, donc son fonctionnement n'est pas garanti : le téléphone n'affiche une tuile Annoter que lorsqu'elle peut fonctionner. Les raccourcis pour la Vue des tâches, l'affichage du bureau, la recherche, les notifications et le changement de bureau diffèrent selon le bureau ; les tableaux GNOME et KDE ont été écrits de mémoire et ne sont pas vérifiés, et sur tout autre bureau ces actions ne font rien. `docs/LINUX.md` dans le dépôt liste tout ce qui n'a pas été vu fonctionner.",
  "docs.install.phoneVersionBadge": "Android 10 ou version ultérieure",
  "docs.install.phoneStep1":
    "Téléchargez {file} sur le téléphone et ouvrez-le. Si le navigateur avertit que ce type de fichier peut nuire à votre appareil, appuyez sur **Télécharger quand même**.",
  "docs.install.phoneStep2":
    "Si Android indique que le navigateur (ou Fichiers) n'est pas autorisé à installer des applis, appuyez sur **Paramètres** et autorisez-le à installer des applis inconnues, puis revenez en arrière. Si Play Protect demande, choisissez **Installer quand même**. Les invites exactes varient selon la version d'Android et le fabricant.",
  "docs.install.phoneStep3":
    "Au premier lancement, accordez l'autorisation **Appareils à proximité**. Edgepad l'utilise pour voir les ordinateurs déjà associés en Bluetooth et, si vous activez les connexions Wi-Fi et USB, pour trouver les ordinateurs sur votre réseau.",
  "docs.install.phoneStep4":
    "Les versions ultérieures s'installent par-dessus celle-ci et conservent vos paramètres. Le téléphone affiche une notification et propose **Plus tard** et **Ignorer cette version** ; **Paramètres > À propos et mises à jour** et la ligne **Mise à jour disponible** de l'ordinateur vous l'indiquent aussi. Mettez à jour les deux moitiés ensemble.",
  "docs.install.pairingHeading": "Association et première connexion",
  "docs.install.pairingStep1":
    "Pour le Bluetooth, associez une fois le téléphone à l'ordinateur dans les paramètres de l'ordinateur : Windows **Paramètres > Bluetooth et appareils**, macOS **Réglages Système > Bluetooth**, ou les paramètres Bluetooth de votre bureau Linux. Confirmez le code des deux côtés lorsque le système l'affiche. Edgepad n'ajoute rien à cette étape. Le Wi-Fi et l'USB utilisent à la place leur propre code d'association à usage unique (voir ci-dessous).",
  "docs.install.pairingStep2":
    "Laissez Edgepad tourner dans la zone de notification de l'ordinateur, ou sur un Mac dans la barre des menus. Il doit déjà être en cours d'exécution avant que le téléphone tente de se connecter : il n'y a ni découverte ni nouvelle tentative du côté de l'ordinateur.",
  "docs.install.pairingStep3":
    "Ouvrez Edgepad sur le téléphone et appuyez sur l'ordinateur. La première fois, l'ordinateur demande **Approuver NAME ?** (NAME est le téléphone) ; choisissez **Approuver**. Chaque téléphone associé est interrogé une fois, et chacun de ceux que vous approuvez est enregistré. Pour oublier des téléphones, ouvrez **Sécurité…** dans le menu de la zone de notification ou de la barre des menus : il liste les téléphones approuvés, chacun avec **Oublier**, et propose **Oublier tout…**. Un seul téléphone pilote l'ordinateur à la fois : un téléphone approuvé qui se connecte prend la place de celui qui est connecté, et le téléphone qu'il remplace est refusé pendant 30 secondes avant de pouvoir se reconnecter avec Réessayer.",
  "docs.install.pairingStep4":
    "Le téléphone se souvient de l'ordinateur et se reconnecte à l'ouverture de l'application. Si la connexion tombe après un échange initial terminé, le téléphone réessaie jusqu'à dix fois, à deux secondes d'intervalle, et le signale ; un bouton **Arrêter** y met fin plus tôt. Une déconnexion volontaire ne réessaie pas. Le téléphone reste connecté à chaque ordinateur auquel vous vous connectez et vous choisissez celui que vous pilotez ; avec Rester connecté en arrière-plan activé, une notification maintient la connexion et continue de réessayer avec « Reconnexion à NAME… » pendant qu'Edgepad est réduit. Partager le presse-papiers est désactivé au départ et Rester connecté en arrière-plan est activé ; les deux sont affichés au premier lancement.",
  "docs.install.wifiHeading": "Connexions Wi-Fi et USB",
  "docs.install.wifiIntro":
    "Facultatif : ces connexions restent désactivées tant que vous ne les activez pas. Le Wi-Fi et l'USB ont été essayés avec un téléphone Android et un ordinateur portable Windows, pas avec un Mac ni un portable Linux ; attendez-vous-y à des imperfections.",
  "docs.install.wifiStep1":
    "Sur l'ordinateur, activez **Connexions Wi-Fi et USB** dans le menu de la zone de notification (sur un Mac, **Connexions Wi-Fi** ; l'USB n'y est pas pris en charge). Au premier lancement, l'ordinateur demande **Laisser les téléphones trouver cet ordinateur ?** : choisissez **Autoriser**.",
  "docs.install.wifiStep2":
    "Sous Windows, autorisez l'invite du pare-feu, ou choisissez une fois **Autoriser via le Pare-feu Windows…** dans le menu. Edgepad écoute sur le port 47321.",
  "docs.install.wifiStep3":
    "Pour le Wi-Fi, placez les deux sur le même réseau. Pour l'USB, branchez le câble et activez **Partage de connexion par USB** sur le téléphone. Ouvrez ensuite Edgepad sur le téléphone, choisissez l'ordinateur sous Appareils et autorisez **Appareils à proximité** si on vous le demande. Si l'ordinateur n'est pas listé, utilisez **Ajouter par adresse** et saisissez son adresse (`192.168.1.20`, ou avec un port si ce n'est pas 47321).",
  "docs.install.wifiStep4":
    "Le téléphone affiche un code d'association à six chiffres. Saisissez-le dans la fenêtre d'association de l'ordinateur (« Saisissez le code d'association affiché sur le téléphone : ») avant qu'il n'expire. Sous Windows, la fenêtre a une case par chiffre, et un collage les remplit toutes. Appuyez ensuite sur **Oui, associé** sur le téléphone si l'ordinateur a indiqué que le code correspondait. L'ordinateur est ensuite enregistré.",
  "docs.install.wifiStep5":
    "Ou ignorez le code : choisissez **Associer un téléphone** sur l'ordinateur, qui affiche un QR code pendant deux minutes, et scannez-le depuis **Appareils › Scanner le QR** du téléphone. Chaque QR code ne permet qu'une association.",
} satisfies Record<keyof typeof en, string>;

export default install;
