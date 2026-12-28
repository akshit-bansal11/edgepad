import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Comece aqui",
  "docs.settings.title": "Configurações",
  "docs.settings.lede":
    "Um único arquivo SharedPreferences guarda tudo isso. As posições das réguas e o mapa de gestos são salvos pelo nome do enum, de modo que renumerar uma ação nunca remapeia um canto silenciosamente.",
  "docs.settings.intro":
    "Cada tela tem suas próprias configurações atrás da própria engrenagem, e os ajustes de cada recurso ficam só lá. Desde a 4.0.0 a antiga central única de configurações foi dividida assim. A tela Configurações do celular está organizada em seções, nesta ordem: Superfície, Teclado, Gamepad, Macros, Apresentador, Capturar e Anotar, Área de transferência e arquivos, Desenvolvedor, Dispositivos e conexão, Aparência do app, Idioma, Ajuda e Sobre e atualizações. Capturar e Anotar também guarda cor, espessura e opacidade da caneta.",
  "docs.settings.cardSurfaceTitle": "Configurações da superfície",
  "docs.settings.cardSurfaceBody":
    "Na engrenagem da superfície: Touchpad (velocidade do ponteiro e da rolagem, Rolagem natural, mapa de três e quatro dedos e dicas na tela, desativadas por padrão), Formas (desenhar, atribuir e excluir), Segurar com um dedo, Réguas (Cantos e Cantos divididos, Perfis de apps, Ajuste das réguas — sensibilidade de deslize, compartilhada ou por tipo de régua, comprimento e altura, respostas táteis e encaixe em números redondos, com prévia ao vivo —, Ocultar réguas e Dials flutuantes) e Exibição (Sobreposições e Fundo: cor de controle, cor, gradiente ou imagem atrás da superfície e grade, pontos ou quadriculado sobre ela).",
  "docs.settings.cardControlsTitle": "Teclado, gamepad e macros",
  "docs.settings.cardControlsBody":
    "Cada um tem sua própria engrenagem e reúne tudo sobre o próprio controle: o tamanho do texto do teclado, a tela e a biblioteca de layouts do gamepad, quantas macros aparecem por página, se o botão de macro mostra só o ícone ou ícone e rótulo, e como adicionar uma macro a partir dos apps do notebook.",
  "docs.settings.cardSystemTitle": "Configurações do sistema",
  "docs.settings.cardSystemBody":
    "Na engrenagem da tela Dispositivos ou na última linha de Configurações da superfície, apenas o que vale para tudo: notebook, tema, retrato ou paisagem, Manter conectado, Idioma (15 idiomas no Android 13 e posterior), o guia e atualizações. O guia abre na primeira execução e novamente por aqui.",
  "docs.settings.themeP":
    "O tema é o próprio modo noturno por app do sistema, definido por `UiModeManager.setApplicationNightMode`, então o Edgepad não armazena nenhuma preferência própria para isso. As posições dos elementos de mídia são salvas como frações da largura e da altura da superfície, para que um layout feito em retrato mantenha o formato em paisagem.",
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
