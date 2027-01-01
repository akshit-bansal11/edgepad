import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: seu notebook, do outro lado da sala",
  "meta.description":
    "O Edgepad transforma um celular Android em touchpad, controle de mídia e painel de controle para um notebook Windows, Mac ou Linux, por uma conexão Bluetooth direta e sem intermediários, com Wi-Fi e USB opcionais. Sem conta, sem servidor, sem telemetria. MIT.",
  "meta.ogDescription":
    "Celular como superfície de controle para um notebook Windows, Mac ou Linux, por Bluetooth por padrão, com Wi-Fi e USB opcionais. Sem conta, sem servidor.",
  "meta.imageAlt":
    "Edgepad: seu celular como touchpad, controle de mídia e painel de controle para um notebook Windows, Mac ou Linux. Sem conta, sem servidor, sem nuvem.",

  "header.skip": "Pular para o conteúdo",
  "header.docsBadge": "Docs",
  "header.sections": "Seções",
  "header.features": "O que faz",
  "header.how": "Como funciona",
  "header.get": "Baixar",
  "header.home": "Início",
  "header.docs": "Documentação",
  "header.download": "Download",
  "header.menu": "Menu",
  "header.contents": "Conteúdo",
  "header.thisPage": "Nesta página",
  "header.elsewhere": "Outros links",
  "header.documentation": "Documentação",

  "theme.system": "Sistema",
  "theme.light": "Claro",
  "theme.dark": "Escuro",
  "theme.title": "Tema de cores: {current}",
  "theme.label": "Tema de cores: {current}. Mudar para {next}.",

  "language.label": "Idioma",
  "link.newTab": "(abre em uma nova aba)",

  "footer.tagline":
    "Licença MIT. Este site é gerado a partir do repositório que ele documenta.",
  "footer.documentation": "Documentação",
  "footer.changelog": "Registro de alterações",
  "footer.protocol": "Protocolo",
  "footer.top": "Voltar ao topo",
  "footer.featured": "Em destaque em",
  "footer.signing": "Política de assinatura de código",
} satisfies Record<keyof typeof en, string>;

export default common;
