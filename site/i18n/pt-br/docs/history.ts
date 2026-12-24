import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Referência",
  "docs.history.title": "Histórico de versões",
  "docs.history.lede":
    "O registro completo está em {changelog}, que segue o Keep a Changelog. As versões seguem o Semantic Versioning.",
  "docs.history.noteLabel": "As duas metades, na mesma versão",
  "docs.history.note":
    "Os dois apps se recusam na verificação inicial quando as versões de protocolo diferem, e dizem isso. Da 1.0.0 à 2.3.0 todos falam a versão 3, então quaisquer dois deles funcionam juntos, e só o par correspondente conhece os controles mais novos. Da 3.0.0 à 3.5.0 falam a versão 4, da 4.0.0 à 4.2.1 falam a versão 5 e todas as versões 5.x falam a versão 6; cada um recusa os outros de imediato, que é o preço de um novo tipo de quadro.",
} satisfies Record<keyof typeof en, string>;

export default history;
