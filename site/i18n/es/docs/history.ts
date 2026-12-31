import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referencia",
  "docs.history.title": "Historial de versiones",
  "docs.history.lede":
    "El registro completo está en {changelog}, que sigue Keep a Changelog. Las versiones siguen Semantic Versioning.",
  "docs.history.noteLabel": "Las dos mitades, en la misma versión",
  "docs.history.note":
    "Las dos apps se rechazan en el saludo inicial cuando sus versiones de protocolo difieren, y lo dicen. De 1.0.0 a 2.3.0 todas hablan la versión 3, así que dos cualesquiera se entienden y solo la pareja igual conoce los controles nuevos. De 3.0.0 a 3.5.0 hablan la versión 4, de 4.0.0 a 4.2.1 la 5, toda versión 5.x la 6 y 6.0.0 la 7; cada una rechaza de plano a las demás, que es lo que cuesta un tipo de trama nuevo.",
} satisfies Record<keyof typeof en, string>;

export default history;
