import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Documentação do Edgepad",
  "docs.shell.metaDescription":
    "O guia do usuário do Edgepad: instale no Windows, Mac ou Linux, faça o pareamento do seu celular, use a superfície de controle, configurações, solução de problemas e limites conhecidos.",
  "docs.shell.breadcrumb": "Trilha de navegação",
  "docs.shell.crumbHome": "Início",
  "docs.shell.crumbDocs": "Documentação",
  "docs.shell.eyebrow": "Documentação",
  "docs.shell.title": "Tudo o que o Edgepad faz, e como.",
  "docs.shell.intro":
    "Instale, faça o pareamento, use a superfície de controle e resolva o que der errado. Procurando o protocolo de comunicação, a arquitetura ou o portão de qualidade? Isso está na [documentação para desenvolvedores](developers).",
  "docs.shell.onThisPage": "Nesta página",
  "docs.shell.groupStart": "Comece por aqui",
  "docs.shell.groupReference": "Referência",
  "docs.shell.navOverview": "O que é o Edgepad",
  "docs.shell.navInstall": "Baixar e instalar",
  "docs.shell.navUsing": "Como usar",
  "docs.shell.navSettings": "Configurações",
  "docs.shell.navTroubleshooting": "Solução de problemas",
  "docs.shell.navDecisions": "Decisões de design",
  "docs.shell.navLimits": "Limites conhecidos",
  "docs.shell.navHistory": "Histórico de versões",
  "docs.shell.navCredits": "Licença e créditos",
  "docs.shell.note": "Nota",
  "docs.shell.tableScroll": "Tabela, rola para o lado",
  "docs.shell.codeScroll": "{title}, rola para o lado",
  "docs.shell.copy": "Copiar {label}",
  "docs.shell.copied": "Copiado",
  "docs.shell.copyFailed": "Falha ao copiar. Selecione o texto.",
  "docs.shell.search": "Buscar",
  "docs.shell.searchTitle": "Buscar na documentação",
  "docs.shell.searchPlaceholder": "Pareamento Bluetooth, gamepad, portão de qualidade…",
  "docs.shell.searchIdle": "Digite para buscar na documentação",
  "docs.shell.searchLoading": "Carregando",
  "docs.shell.searchUnavailable": "A busca não está disponível",
  "docs.shell.searchNone": "Nenhum resultado para “{query}”",
  "docs.shell.searchCount": "Resultados: {count}",
  "docs.shell.searchClose": "Fechar",
} satisfies Record<keyof typeof en, string>;

export default shell;
