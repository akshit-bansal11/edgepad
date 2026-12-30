import type en from "../../en/docs/overview";

/** The "What Edgepad is" section on /docs. */
const overview = {
  "docs.overview.eyebrow": "Comece por aqui",
  "docs.overview.title": "O que é o Edgepad",
  "docs.overview.lede":
    "O Edgepad transforma um celular Android em touchpad, controle remoto de mídia e painel de controle para um notebook Windows, Mac ou Linux, por um vínculo Bluetooth direto, sem nada no meio. As Conexões Wi-Fi e USB são opcionais.",
  "docs.overview.p1":
    "Ele serve para quando o notebook está do outro lado da sala em vez de sob as suas mãos: ligado na televisão, ancorado em uma mesa onde você não está sentado, parado em algum lugar onde o receptor do mouse não alcança.",
  "docs.overview.p2":
    "As alternativas comuns são um app de controle que só envia teclas de mídia ou um app de área de trabalho remota que pede conta e servidor para mudar o volume. O Edgepad é antes de tudo uma superfície de controle. Celular e notebook são pareados uma vez, como um fone, e depois conversam diretamente: sem conta e sem serviço no meio que possa ficar lento ou cair.",
  "docs.overview.p3":
    "O custo do vínculo padrão é o do próprio Bluetooth. As duas pontas precisam dele, e ele não alcança outro cômodo nem a internet. As Conexões Wi-Fi e USB são opcionais, desligadas até você ativá-las no menu do notebook, e foram testadas com um celular Android e um notebook Windows, não com um Mac nem um notebook Linux.",
  "docs.overview.featuresHeading": "O que ele faz",
  "docs.overview.featureCornerRulersTitle": "Réguas dos cantos",
  "docs.overview.featureCornerRulersBody":
    "Cada canto traz uma régua desenhada que acompanha a curva. Deslize ao longo dela, no sentido horário para aumentar. Volume, Brilho, Avanço da mídia, Zoom, Alternar apps, Taxa de atualização, Rolagem, Áreas de trabalho, Abas do navegador ou a régua Dispositivos; as Configurações da superfície escolhem o que cada canto faz, o comprimento das réguas e a altura. Cantos divididos dá a cada canto duas réguas, oito no total.",
  "docs.overview.featureTrackpadTitle": "Touchpad",
  "docs.overview.featureTrackpadBody":
    "Tudo entre os cantos move o ponteiro do notebook. Um dedo move e clica, dois rolam e ampliam com o gesto de pinça, três e quatro dedos fazem o que você atribuir a eles.",
  "docs.overview.featureMediaTitle": "Mídia",
  "docs.overview.featureMediaBody":
    "A faixa, o app que a reproduz e onde ela está, com anterior, reproduzir/pausar e próxima. Arraste as três partes para qualquer lugar da superfície. Com mais de um player aberto no notebook, deslize o cartão para o lado até o próximo; setas nas laterais mostram onde outro espera. Arraste o ponto na linha de progresso para avançar.",
  "docs.overview.featureKeyboardTitle": "Teclado",
  "docs.overview.featureKeyboardBody":
    "Um teclado completo na tela cujas teclas modificadoras funcionam seguradas ou tocadas. Ele abre em paisagem, e o tamanho do texto dele é uma configuração.",
  "docs.overview.featureGamepadTitle": "Gamepad",
  "docs.overview.featureGamepadBody":
    "Um gamepad virtual Xbox de verdade no notebook, com analógicos e gatilhos, onde o driver ViGEmBus está instalado; o mesmo gamepad passa a enviar teclas onde ele não está. Cada controle é seu para posicionar, atribuir, dimensionar e rotular, e os layouts são guardados um por jogo.",
  "docs.overview.featureShapesTitle": "Formas",
  "docs.overview.featureShapesBody":
    "Segure dois dedos parados no touchpad até a linha ficar contínua, depois levante um e desenhe com o outro. O traço é comparado com as formas desenhadas em Configurações, e a que ele corresponder executa uma ação do notebook, uma macro ou o foco ou o bloqueio do próprio touchpad.",
  "docs.overview.featureMacrosTitle": "Botões de macro",
  "docs.overview.featureMacrosBody":
    "Até 1.000 macros que o notebook define no menu da bandeja ou da barra de menus (um arquivo de texto no Linux; um celular anterior à 5.5 mostra as 15 primeiras): abrir um app, um documento, uma pasta ou uma URL, apertar um atalho gravado, digitar um texto ou rodar um comando. O celular envia o número da posição, nunca o que ela executa. Até 12 pastas no celular, e uma pasta pode ser uma cena: um toque abre ou traz à frente todos os apps dela e pode fechar antes os das outras cenas. Aparecem até 15 por vez e o resto fica em páginas para deslizar. Segure um botão para arrastá-lo à ordem desejada, ou adicione um pelo celular escolhendo entre os apps do notebook.",
  "docs.overview.featureControlsTitle": "Controles",
  "docs.overview.featureControlsBody":
    "Um botão na superfície abre uma janela de blocos: teclado, gamepad, macros, anotar, captura, área de transferência, Apresentador, Enviar, Espelhar, Câmera, Usar como tela e Estatísticas, e Desenvolvedor quando o Modo desenvolvedor está ligado e há uma ferramenta conectada. A linha de cima é Controles, Digitar, Bloqueio e Configurações. Um notebook mostra só o que sabe fazer, e Editar, abaixo dos blocos, esconde, mostra e arrasta.",
  "docs.overview.featureClipboardTitle": "Compartilhar área de transferência",
  "docs.overview.featureClipboardBody":
    "Textos e imagens copiados no notebook chegam ao celular na hora. O Android só deixa o Edgepad ler a área de transferência enquanto ele está na tela, então para enviar uma cópia do celular, volte ao Edgepad depois de copiar.",
  "docs.overview.featureMultiLaptopTitle": "Vários notebooks",
  "docs.overview.featureMultiLaptopBody":
    "O celular fica conectado a cada notebook que você conectar, e você escolhe qual controlar em Configurações › Dispositivos e conexão ou pela régua Trocar de notebook. Manter conectado mantém o vínculo em uma notificação enquanto o Edgepad está minimizado.",
  "docs.overview.featureAnnotateTitle": "Anotar e assinar",
  "docs.overview.featureAnnotateBody":
    "Controles > Anotar transforma o celular em uma caneta absoluta para a tela do notebook: uma caneta, um marcador, uma linha, uma seta, um retângulo e uma elipse em oito cores, uma borracha que Desfazer reverte, e uma caneta laser cuja linha brilhante some um segundo depois que você levanta. O celular pode mostrar uma imagem estática da tela do notebook sob a área de desenho. Assinar usa o mesmo bloco como assinatura, salvo como um PNG transparente.",
  "docs.overview.featureCaptureTitle": "Capturar",
  "docs.overview.featureCaptureBody":
    "Botões para uma região, a tela inteira e uma gravação acionam o atalho de captura de tela do próprio notebook. Para uma região, aponte para um canto, toque em Região e arraste no touchpad abaixo dos botões até o canto oposto. Não é preciso segurar.",
  "docs.overview.featureSecurityTitle": "Níveis de segurança e um PIN",
  "docs.overview.featureSecurityBody":
    "O nível 2 também pede um PIN de seis dígitos a cada celular na primeira vez, o nível 3 a cada conexão, no teclado do próprio celular. Ele é definido no notebook, e cinco respostas erradas bloqueiam um celular por 30 segundos, depois por mais tempo.",
  "docs.overview.featureLiveStateTitle": "Estado ao vivo",
  "docs.overview.featureLiveStateBody":
    "As réguas mostram o volume, o mudo, o brilho e a posição de reprodução reais do notebook, e acompanham as mudanças feitas no próprio notebook.",
  "docs.overview.featureSendFilesTitle": "Enviar arquivos",
  "docs.overview.featureSendFilesBody":
    "Mova um arquivo ou uma pasta nos dois sentidos, de qualquer tamanho por Wi-Fi e USB e até 2 GB por Bluetooth. No celular: Controles > Enviar, ou Compartilhar. No notebook: o item de envio na bandeja ou na barra de menus, «Enviar para» no Windows, «Abrir com» ou soltar sobre o ícone no Mac, edgepad --send no Linux. Vários arquivos vão um após o outro com um cartão de progresso e «Tentar de novo» para os que falharem. O SHA-256 é conferido e uma transferência interrompida continua.",
  "docs.overview.featureUpdateTitle": "Atualização no local",
  "docs.overview.featureUpdateBody":
    "Windows, Mac e Linux conferem uma lista assinada de hashes de arquivos antes de se substituírem. O celular oferece Depois e Ignorar esta versão. Instale as duas metades da mesma versão.",
  "docs.overview.featurePresenterTitle": "Apresentador e ponteiro laser",
  "docs.overview.featurePresenterBody":
    "Controles > Apresentador tem Próximo slide e Slide anterior, e as teclas de volume passam os slides enquanto ele está aberto. O bloco laser desenha um ponto vermelho no notebook e não deixa nada para trás. Configurações > Apresentador define o tamanho do laser e Mostrar rastro.",
  "docs.overview.featureClipboardHistoryTitle": "Histórico da área de transferência",
  "docs.overview.featureClipboardHistoryBody":
    "Controles > Área de transferência lista as últimas cópias do notebook e do celular, cada uma com a origem e há quanto tempo. Toque em uma para enviá-la de novo. No Windows, Win+Alt+V abre um painel de cópias recentes, do qual um clique ou Enter cola.",
  "docs.overview.featureStatsTitle": "Estatísticas",
  "docs.overview.featureStatsBody":
    "Controles > Estatísticas é uma página com uma lista suspensa de dispositivos. Ela mostra processador, placa de vídeo, memória, discos, bateria e velocidades de download e upload. Testar velocidade, ao lado delas, roda um teste de velocidade só quando você toca nele. Ative Estatísticas do sistema na janela Integrações do notebook.",
  "docs.overview.featureOverlaysTitle": "Sobreposições",
  "docs.overview.featureOverlaysBody":
    "Relógio, estatísticas, rede, tocando agora, botões de mídia e uso de IA ficam sobre o touchpad como um fundo que nunca recebe toque. Cada um tem 10 estilos ou mais, um tamanho e partes que podem ser escondidas. Ligue em Configurações > Aparência e sensação > Sobreposições.",
  "docs.overview.featureAppProfilesTitle": "Perfis de apps",
  "docs.overview.featureAppProfilesBody":
    "Réguas e gestos mudam com o app em primeiro plano no notebook. Os perfis automáticos vêm ligados. Windows, Mac e Linux com X11.",
  "docs.overview.featureAirMouseTitle": "Mouse aéreo",
  "docs.overview.featureAirMouseBody":
    "Incline o celular para mover o ponteiro enquanto um dedo fica apoiado no touchpad. Ele para no momento em que o dedo sai.",
  "docs.overview.featureFloatingDialsTitle": "Dials flutuantes",
  "docs.overview.featureFloatingDialsBody":
    "Réguas sobre outros apps, usando a permissão de desenhar sobre outros apps do Android e o Manter conectado.",
  "docs.overview.featurePowerTitle": "Energia",
  "docs.overview.featurePowerBody":
    "Bloqueie, suspenda, hiberne, reinicie ou desligue o notebook pelo pop-up Controles. Reiniciar e desligar esperam 60 segundos, e você pode cancelar no celular ou no notebook. Cada notebook mostra só o que consegue fazer.",
  "docs.overview.featureQuickSettingsTitle": "Bloco das Configurações rápidas",
  "docs.overview.featureQuickSettingsBody":
    "Um bloco nas Configurações rápidas do Android, e botões de reproduzir/pausar e de volume na notificação do Manter conectado.",
  "docs.overview.featureLaptopNotificationsTitle": "Notificações do notebook",
  "docs.overview.featureLaptopNotificationsBody":
    "Mostre no celular os avisos de um notebook Windows ou Linux, e no notebook os do celular. Os dois ficam desligados até você ligar.",
  "docs.overview.featureAiTitle": "Para desenvolvedores: tela de desenvolvedor",
  "docs.overview.featureAiBody":
    "Opcional, e desligado até ser conectado na janela Integrações do notebook. A tela de desenvolvedor mostra limites de uso (Claude Code e Codex), gastos e sessões abertas do Claude Code, do Codex, do Gemini CLI e do OpenCode, e permite responder a um pedido de aprovação pelo celular.",
  "docs.overview.featureDataTitle": "O que o Edgepad usa",
  "docs.overview.featureDataBody":
    "Uma página que lista todas as permissões que os apps pedem e todos os destinos de rede, com a finalidade de cada um. Abra-a em Configurações > Sobre e atualizações no celular.",
  "docs.overview.speedNoteLabel": "Sobre a velocidade",
  "docs.overview.speedNote":
    "A latência é a prioridade de design depois da correção, e o app traz uma leitura de tempo de resposta ao vivo montada a partir de `PING`/`PONG`, para que o número real possa ser medido em hardware real. Em um celular Android e um notebook Windows, ela leu cerca de 7 ms por USB, 11 ms por Wi-Fi e 33 ms por Bluetooth, ida e volta.",
} satisfies Record<keyof typeof en, string>;

export default overview;
