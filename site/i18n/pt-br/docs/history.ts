import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referência",
  "docs.history.title": "Histórico de versões",
  "docs.history.lede":
    "O registro completo está em {changelog}, que segue o Keep a Changelog. As versões seguem o Semantic Versioning.",
  "docs.history.noteLabel": "As duas metades, na mesma versão",
  "docs.history.note":
    "Os dois apps se recusam no handshake quando as versões de protocolo diferem, e avisam. De 1.0.0 a 2.3.0 todos falam a versão 3, então quaisquer dois funcionam juntos e só o par igual conhece os controles novos. De 3.0.0 a 3.5.0 falam a 4, de 4.0.0 a 4.2.1 a 5, toda 5.x a 6 e a 6.0.0 a 7; cada uma recusa as outras de vez, que é o preço de um tipo de quadro novo.",
} satisfies Record<keyof typeof en, string>;

export default history;
