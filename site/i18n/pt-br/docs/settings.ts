import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Comece aqui",
  "docs.settings.title": "Configurações",
  "docs.settings.lede":
    "Um único arquivo SharedPreferences guarda tudo isso. As posições das réguas e o mapa de gestos são salvos pelo nome do enum, de modo que renumerar uma ação nunca remapeia um canto silenciosamente.",
  "docs.settings.intro":
    "O celular tem uma só tela de Configurações com busca, e reúne todas as configurações. A engrenagem do touchpad e dos Controles a abre; a de outra tela abre a página própria dessa tela, se houver. Os grupos são Conexão, Touchpad e réguas, Telas e ferramentas, Aparência e sensação, e Ajuda. Sobreposições tem linha própria, a primeira em Aparência e sensação.",
  "docs.settings.cardSurfaceTitle": "Touchpad e réguas",
  "docs.settings.cardSurfaceBody":
    "Gestos (o que um dedo parado faz, o mapa de três e quatro dedos, Formas, velocidade do ponteiro e da rolagem, rolagem natural), Réguas (Cantos e Cantos divididos, Sensação das réguas, Esconder réguas, Réguas flutuantes) e Perfis por app.",
  "docs.settings.cardControlsTitle": "Telas e ferramentas",
  "docs.settings.cardControlsBody":
    "Controles (tamanho de ícone, rótulos, blocos por página), Teclado, o editor de layout do gamepad, Macros (quantas por página, ícones e rótulos, adicionar dos apps do notebook), Capturar e anotar, e Apresentador.",
  "docs.settings.cardSystemTitle": "Conexão, Aparência e sensação, Ajuda",
  "docs.settings.cardSystemBody":
    "Conexão reúne seus notebooks e o Compartilhamento (área de transferência, avisos, câmera, controle pelo notebook, taxa de quadros). Aparência e sensação reúne Sobreposições, aparência (tema, orientação, idioma, fundo) e acessibilidade. Ajuda reúne o guia, o Modo desenvolvedor e Sobre o Edgepad, com as atualizações.",
  "docs.settings.themeP":
    "No Android 12 ou mais novo o tema é aplicado pelo modo noturno por app do próprio sistema, com `UiModeManager.setApplicationNightMode`; o Edgepad também lembra se você escolheu Sistema, Escuro ou Claro. As posições das peças de mídia são guardadas como frações da largura e da altura da superfície, então um layout feito em retrato mantém a forma em paisagem.",
  "docs.settings.orientationP":
    "A orientação é uma alternância (retrato ou paisagem), não rotação livre. Desde a 4.0.0 vale para todas as telas, exceto teclado, gamepad e editor do gamepad, que ficam em paisagem independentemente da escolha. Da 3.0.0 até então, valia apenas para a superfície de controle e as duas telas que a representam: o editor de layout de mídia e a tela de formas; todas as outras telas acompanhavam o celular.",
  "docs.settings.devicesHeading": "Dispositivos e conexão",
  "docs.settings.devicesP1":
    "Notebooks lembrados se conectam quando o Edgepad abre. Desconectar interrompe isso até você tocar no notebook novamente; sem nada lembrado, toque em um notebook para conectar. Você pode conectar vários notebooks ao mesmo tempo. O ativo é o notebook que os controles estão comandando; toque em **Tornar ativo** para alternar. Para abrir os controles, conecte-se a um notebook primeiro.",
  "docs.settings.devicesP2":
    "**Reconectar automaticamente** conecta notebooks lembrados quando o Edgepad abre e tenta de novo quando uma conexão cai. **Manter conectado em segundo plano** mantém seus notebooks conectados enquanto o Edgepad está minimizado, com uma notificação para desconectar; os notebooks continuam conectados ao sair do app e você desconecta por essa notificação. Vem ativado por padrão. Desativado, eles se desconectam logo após sair do app e transferências de arquivo podem falhar.",
  "docs.settings.devicesP3":
    "Quando um notebook para de responder, o celular avisa que está fora de alcance, todos os controles ficam pausados e nada que você pressiona entra na fila. Ele mostra em qual tentativa de reconexão está. Depois que desistir, verifique se o notebook está ligado e com o Edgepad em execução, ou vá para Dispositivos.",
  "docs.settings.devicesP4":
    "Quando um código de pareamento Wi-Fi ou USB aparecer no celular, digite-o no Edgepad naquele notebook; uma janela se abre lá e, se não abrir, abra o menu do Edgepad no notebook. Se o notebook disser que o código está errado, toque em **Eles não coincidem**: outro dispositivo pode estar respondendo no lugar dele.",
  "docs.settings.devicesP5":
    "Atualizar o app do celular em Configurações baixa a atualização e reinicia o Edgepad, desconectando seus notebooks; o Android pode pedir confirmação. Em uma versão principal, atualize também o Edgepad no notebook para a mesma versão. Se o Android bloquear a atualização, permita que o Edgepad instale atualizações nas configurações do Android e tente novamente.",
  "docs.settings.filesHeading": "Onde o notebook guarda as coisas",
  "docs.settings.filesTitle": "Arquivos do notebook",
  "docs.settings.filesCaption":
    "O registro também está no menu da bandeja, em Abrir registro.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   endereços Bluetooth dos celulares confiáveis, um por linha
%LOCALAPPDATA%\\Edgepad\\edgepad.log         conexões, recusas, quadros descartados
                                           e lotes de entrada recusados pelo Windows
~/Library/Application Support/Edgepad/trusted-phone.txt   o mesmo, em um Mac
~/Library/Logs/Edgepad/edgepad.log                        o registro, em um Mac
~/.config/edgepad/trusted-phone.txt                       o mesmo, no Linux
~/.local/share/Edgepad/edgepad.log                        o registro, no Linux`,
} satisfies Record<keyof typeof en, string>;

export default settings;
