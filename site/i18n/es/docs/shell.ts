import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Documentación de Edgepad",
  "docs.shell.metaDescription":
    "La guía del usuario de Edgepad: instala en Windows, Mac o Linux, vincula tu teléfono, usa la superficie de control, la configuración, la solución de problemas y los límites conocidos.",
  "docs.shell.breadcrumb": "Migas de pan",
  "docs.shell.crumbHome": "Inicio",
  "docs.shell.crumbDocs": "Documentación",
  "docs.shell.eyebrow": "Documentación",
  "docs.shell.title": "Todo lo que hace Edgepad, y cómo.",
  "docs.shell.intro":
    "Instala, vincula, usa la superficie de control y arregla lo que salga mal. ¿Buscas el protocolo de comunicación, la arquitectura o la puerta de calidad? Eso está en la [documentación para desarrolladores](developers).",
  "docs.shell.onThisPage": "En esta página",
  "docs.shell.groupStart": "Empieza aquí",
  "docs.shell.groupReference": "Referencia",
  "docs.shell.navOverview": "Qué es Edgepad",
  "docs.shell.navInstall": "Descarga e instalación",
  "docs.shell.navUsing": "Cómo se usa",
  "docs.shell.navSettings": "Configuración",
  "docs.shell.navTroubleshooting": "Solución de problemas",
  "docs.shell.navDecisions": "Decisiones de diseño",
  "docs.shell.navLimits": "Límites conocidos",
  "docs.shell.navHistory": "Historial de versiones",
  "docs.shell.navCredits": "Licencia y créditos",
  "docs.shell.note": "Nota",
  "docs.shell.tableScroll": "Tabla, se desplaza en horizontal",
  "docs.shell.codeScroll": "{title}, se desplaza en horizontal",
  "docs.shell.copy": "Copiar {label}",
  "docs.shell.copied": "Copiado",
  "docs.shell.copyFailed": "No se pudo copiar. Selecciona el texto en su lugar.",
  "docs.shell.search": "Buscar",
  "docs.shell.searchTitle": "Buscar en la documentación",
  "docs.shell.searchPlaceholder":
    "Vinculación por Bluetooth, gamepad, puerta de calidad…",
  "docs.shell.searchIdle": "Escribe para buscar en la documentación",
  "docs.shell.searchLoading": "Cargando",
  "docs.shell.searchUnavailable": "La búsqueda no está disponible",
  "docs.shell.searchNone": "No hay resultados para «{query}»",
  "docs.shell.searchCount": "Resultados: {count}",
  "docs.shell.searchClose": "Cerrar",
} satisfies Record<keyof typeof en, string>;

export default shell;
