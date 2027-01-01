import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: tu laptop, desde el otro lado de la sala",
  "meta.description":
    "Edgepad convierte un teléfono Android en un panel táctil, un control multimedia y un panel de control para una laptop con Windows, Mac o Linux, por una conexión directa por Bluetooth sin nada en medio, con Wi-Fi y USB opcionales. Sin cuenta, sin servidor, sin telemetría. MIT.",
  "meta.ogDescription":
    "Un teléfono como superficie de control para una laptop con Windows, Mac o Linux, por Bluetooth por defecto, con Wi-Fi y USB opcionales. Sin cuenta, sin servidor.",
  "meta.imageAlt":
    "Edgepad: tu teléfono como panel táctil, control multimedia y panel de control para una laptop con Windows, Mac o Linux. Sin cuenta, sin servidor, sin nube.",

  "header.skip": "Ir al contenido",
  "header.docsBadge": "Docs",
  "header.sections": "Secciones",
  "header.features": "Qué hace",
  "header.how": "Cómo funciona",
  "header.get": "Descárgalo",
  "header.home": "Inicio",
  "header.docs": "Docs",
  "header.download": "Descargar",
  "header.menu": "Menú",
  "header.contents": "Contenido",
  "header.thisPage": "En esta página",
  "header.elsewhere": "Otros enlaces",
  "header.documentation": "Documentación",

  "theme.system": "Sistema",
  "theme.light": "Claro",
  "theme.dark": "Oscuro",
  "theme.title": "Tema de color: {current}",
  "theme.label": "Tema de color: {current}. Cambiar a {next}.",

  "language.label": "Idioma",
  "link.newTab": "(se abre en una pestaña nueva)",

  "footer.tagline":
    "Bajo licencia MIT. Este sitio se genera a partir del repositorio que documenta.",
  "footer.documentation": "Documentación",
  "footer.changelog": "Historial de cambios",
  "footer.protocol": "Protocolo",
  "footer.top": "Volver arriba",
  "footer.featured": "Destacado en",
  "footer.signing": "Política de firma de código",
} satisfies Record<keyof typeof en, string>;

export default common;
