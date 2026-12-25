import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Documentation d'Edgepad",
  "docs.shell.metaDescription":
    "Le guide d'utilisation d'Edgepad : installer sous Windows, Mac ou Linux, associer votre téléphone, utiliser l'écran principal, les paramètres, le dépannage et les limites connues.",
  "docs.shell.breadcrumb": "Fil d'Ariane",
  "docs.shell.crumbHome": "Accueil",
  "docs.shell.crumbDocs": "Documentation",
  "docs.shell.eyebrow": "Documentation",
  "docs.shell.title": "Tout ce que fait Edgepad, et comment.",
  "docs.shell.intro":
    "Installez, associez, utilisez l'écran principal et corrigez ce qui ne va pas. Vous cherchez le protocole filaire, l'architecture ou la porte de qualité ? C'est la [documentation pour les développeurs](developers).",
  "docs.shell.onThisPage": "Sur cette page",
  "docs.shell.groupStart": "Commencez ici",
  "docs.shell.groupReference": "Référence",
  "docs.shell.navOverview": "Ce qu'est Edgepad",
  "docs.shell.navInstall": "Télécharger et installer",
  "docs.shell.navUsing": "Utilisation",
  "docs.shell.navSettings": "Paramètres",
  "docs.shell.navTroubleshooting": "Dépannage",
  "docs.shell.navDecisions": "Décisions de conception",
  "docs.shell.navLimits": "Limites connues",
  "docs.shell.navHistory": "Historique des versions",
  "docs.shell.navCredits": "Licence et crédits",
  "docs.shell.note": "Note",
  "docs.shell.tableScroll": "Tableau, défilement latéral",
  "docs.shell.codeScroll": "{title}, défilement latéral",
  "docs.shell.copy": "Copier {label}",
  "docs.shell.copied": "Copié",
  "docs.shell.copyFailed": "La copie a échoué. Sélectionnez plutôt le texte.",
  "docs.shell.search": "Rechercher",
  "docs.shell.searchTitle": "Rechercher dans la documentation",
  "docs.shell.searchPlaceholder": "Association Bluetooth, manette, porte de qualité…",
  "docs.shell.searchIdle": "Saisissez un texte pour chercher dans la documentation",
  "docs.shell.searchLoading": "Chargement",
  "docs.shell.searchUnavailable": "La recherche n'est pas disponible",
  "docs.shell.searchNone": "Aucun résultat pour « {query} »",
  "docs.shell.searchCount": "Résultats : {count}",
  "docs.shell.searchClose": "Fermer",
} satisfies Record<keyof typeof en, string>;

export default shell;
