import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referencia",
  "docs.history.title": "Historial de versiones",
  "docs.history.lede":
    "El registro completo está en {changelog}, que sigue Keep a Changelog. Las versiones siguen Semantic Versioning.",
  "docs.history.noteLabel": "Las dos mitades, en la misma versión",
  "docs.history.note":
    "Las dos apps se rechazan entre sí en el saludo inicial cuando sus versiones de protocolo difieren, y lo dicen. De la 1.0.0 a la 2.3.0 todas hablan la versión 3, así que dos cualesquiera de ellas se entienden, y solo la pareja que coincide conoce los controles más nuevos. De la 3.0.0 a la 3.5.0 hablan la versión 4, de la 4.0.0 a la 4.2.1 hablan la versión 5 y todas las versiones 5.x hablan la versión 6; cada grupo rechaza a los otros de plano, que es lo que cuesta un nuevo tipo de trama.",
} satisfies Record<keyof typeof en, string>;

export default history;
