import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad : votre ordinateur, depuis l’autre bout de la pièce",
  "meta.description":
    "Edgepad transforme un téléphone Android en pavé tactile, télécommande multimédia et panneau de commande pour un ordinateur Windows, Mac ou Linux, via une connexion Bluetooth directe sans aucun intermédiaire, avec Wi-Fi et USB en option. Sans compte, sans serveur, sans télémétrie. Licence MIT.",
  "meta.ogDescription":
    "Un téléphone comme écran de commande pour un ordinateur Windows, Mac ou Linux, en Bluetooth par défaut, avec Wi-Fi et USB en option. Sans compte, sans serveur.",
  "meta.imageAlt":
    "Edgepad : votre téléphone comme pavé tactile, télécommande multimédia et panneau de commande pour un ordinateur Windows, Mac ou Linux. Sans compte, sans serveur, sans cloud.",

  "header.skip": "Aller au contenu",
  "header.docsBadge": "Docs",
  "header.sections": "Sections",
  "header.features": "Ce qu’il fait",
  "header.how": "Comment ça fonctionne",
  "header.get": "Télécharger",
  "header.home": "Accueil",
  "header.docs": "Docs",
  "header.download": "Téléchargement",
  "header.menu": "Menu",
  "header.contents": "Sommaire",
  "header.thisPage": "Sur cette page",
  "header.elsewhere": "Ailleurs",
  "header.documentation": "Documentation",

  "theme.system": "Système",
  "theme.light": "Clair",
  "theme.dark": "Sombre",
  "theme.title": "Thème : {current}",
  "theme.label": "Thème : {current}. Passer à {next}.",

  "language.label": "Langue",
  "link.newTab": "(s’ouvre dans un nouvel onglet)",

  "footer.tagline":
    "Sous licence MIT. Ce site est généré à partir du dépôt qu’il documente.",
  "footer.documentation": "Documentation",
  "footer.changelog": "Journal des modifications",
  "footer.protocol": "Protocole",
  "footer.top": "Haut de page",
  "footer.featured": "Présenté sur",
  "footer.signing": "Politique de signature du code",
} satisfies Record<keyof typeof en, string>;

export default common;
