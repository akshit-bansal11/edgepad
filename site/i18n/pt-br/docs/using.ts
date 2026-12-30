import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "Comece aqui",
  "docs.using.title": "Como usar",
  "docs.using.lede":
    "A tela inteira do celular é a superfície de controle. Um toque é classificado onde começa: dentro da zona de um canto pertence àquela régua por toda a sua duração, em um elemento de mídia ou botão superior central é um toque de botão, e em qualquer outro lugar é o touchpad.",
  "docs.using.surfaceHeading": "A superfície de controle",
  "docs.using.colWhere": "Onde",
  "docs.using.colTouch": "Toque",
  "docs.using.colLaptopDoes": "O notebook faz",
  "docs.using.surfaceCornerWhere": "Uma régua de canto",
  "docs.using.surfaceCornerSlideTouch": "deslizar",
  "docs.using.surfaceCornerSlideLaptop": "Gira essa régua. Sentido horário aumenta.",
  "docs.using.surfaceCornerTapTouch": "toque",
  "docs.using.surfaceCornerTapLaptop":
    "A ação da régua: silenciar, reproduzir/pausar, Visão de Tarefas, redefinir zoom.",
  "docs.using.surfaceOneFingerWhere": "Qualquer outro lugar, um dedo",
  "docs.using.surfaceOneFingerTouch": "mover / tocar / segurar parado e mover",
  "docs.using.surfaceOneFingerLaptop": "Ponteiro / clique esquerdo / arrastar.",
  "docs.using.surfaceTwoWhere": "Dois dedos",
  "docs.using.surfaceTwoDragTouch": "arrastar",
  "docs.using.surfaceTwoDragLaptop": "Rolagem nos dois eixos.",
  "docs.using.surfaceTwoPinchTouch": "pinça",
  "docs.using.surfaceTwoPinchLaptop": "Zoom (Ctrl+roda do mouse).",
  "docs.using.surfaceTwoTapTouch": "toque",
  "docs.using.surfaceTwoTapLaptop": "Clique direito.",
  "docs.using.surfaceMultiWhere": "Três ou quatro dedos",
  "docs.using.surfaceMultiTouch": "toque, deslizar para cima, baixo, esquerda, direita",
  "docs.using.surfaceMultiLaptop":
    "O que estiver atribuído em Configurações. Dez espaços no total.",
  "docs.using.surfaceShapeWhere": "Qualquer outro lugar, dois dedos",
  "docs.using.surfaceShapeTouch": "segurar parado até vibrar e depois desenhar",
  "docs.using.surfaceShapeLaptop":
    "A ação ou macro atribuída à forma desenhada. Um traço não reconhecido não faz nada.",
  "docs.using.surfaceTopWhere": "Parte superior central",
  "docs.using.surfaceTopTouch": "tocar em um dos quatro botões",
  "docs.using.surfaceTopLaptop":
    "Da esquerda para a direita: Controles (teclado, gamepad, macros, anotar, captura), Digitar texto, Configurações e o bloqueio. O bloqueio fica no celular.",
  "docs.using.surfaceBackWhere": "Voltar",
  "docs.using.surfaceBackLaptop": "Sai da superfície. A conexão continua ativa.",
  "docs.using.twoFingerNoteLabel": "Um e dois dedos são fixos",
  "docs.using.twoFingerNote":
    "Um dedo: mover, tocar para clicar, segurar parado e mover para arrastar. Dois dedos: arrastar para rolar, pinça para dar zoom, tocar para clique direito. A partir da 2.0.0 esses gestos não podem mais ser reatribuídos: são o que a mão já espera de um touchpad, e um celular que responde diferente parece quebrado em vez de configurado. Três e quatro dedos continuam configuráveis.",
  "docs.using.gesturesHeading": "Gestos padrão de três e quatro dedos",
  "docs.using.gesturesIntro":
    "Diferentes dos padrões do Windows de propósito. Todos mudam em **Configurações > Gestos**.",
  "docs.using.colFingers": "Dedos",
  "docs.using.colGesture": "Gesto",
  "docs.using.fingersThree": "Três",
  "docs.using.fingersFour": "Quatro",
  "docs.using.gestureLeftRight": "esquerda / direita",
  "docs.using.gestureUp": "para cima",
  "docs.using.gestureDown": "para baixo",
  "docs.using.gestureTap": "toque",
  "docs.using.gestureThreeLeftRight": "Área de trabalho virtual anterior / próxima",
  "docs.using.gestureThreeUp": "Visão de Tarefas",
  "docs.using.gestureThreeDown": "Mostrar área de trabalho",
  "docs.using.gestureThreeTap": "Pesquisar",
  "docs.using.gestureFourLeftRight":
    "Percorrer o Alternar apps. Alt permanece pressionado enquanto os dedos estiverem na tela",
  "docs.using.gestureFourTap": "Notificações",
  "docs.using.dialsHeading": "As réguas de canto",
  "docs.using.dialsP1":
    "Uma régua corre ao longo da borda da tela, acompanhando a curva do canto conforme o próprio arredondamento do visor. O dedo desliza a régua sob um indicador fixo; no sentido horário o valor sobe em todas elas, como ao girar um botão. Deslizar além de um pequeno limite já a ativa; não há espera de toque longo. Os traços se alongam enquanto ela está ativa e um toque tátil dispara a cada marca que passa. Um toque sem deslizar executa a ação da régua.",
  "docs.using.dialsP2":
    "Onze tipos disputam quatro lugares: volume, brilho, posição da mídia, zoom, alternador de apps, taxa de atualização, rolagem, rolagem horizontal, áreas de trabalho, abas do navegador e a régua Dispositivos. Um canto também pode ficar vazio. Com **Cantos divididos** ligado em **Configurações > Cantos**, cada canto recebe uma régua em cada uma das duas bordas, oito lugares no total. A régua que já estava fica na borda lateral, qualquer lugar aceita qualquer régua, e ao desligar voltam as quatro réguas simples como eram. Uma régua mostra o valor real do notebook a partir de quadros `STATE`, e arrastar envia quadros `SET` absolutos.",
  "docs.using.focusHeading": "Focar e bloquear o touchpad",
  "docs.using.focusP1":
    "O último dos quatro botões do alto é o bloqueio. Um toque esconde as réguas e a mídia e deixa o touchpad. Um segundo toque dentro da janela de toque duplo bloqueia o touchpad e devolve as réguas e a mídia, para o celular ficar no bolso ou sob a palma e responder só às réguas. Qualquer toque depois devolve a superfície inteira. Um pad bloqueado mantém o botão desenhado em tinta cheia, porque uma superfície que engole toques em silêncio parece travamento.",
  "docs.using.focusP2":
    "O modo vive apenas na visualização: não é armazenado nem oferecido como configuração, pois um celular que voltasse silenciosamente bloqueado pareceria quebrado.",
  "docs.using.shapesHeading": "Formas",
  "docs.using.shapesP1":
    "Segure dois dedos parados no touchpad até a linha ficar contínua (você também sente um toque se a vibração estiver ligada), levante um e desenhe com o outro. Em **Configurações > Formas**, desenhe uma e dê a ela algo para rodar. Ao levantar, o traço é comparado com as formas que você desenhou e a que combinar roda: uma ação do notebook, uma macro, ou o foco ou bloqueio do próprio pad. Um traço que não combina com nada não faz nada, e é o certo: senão um rabisco dispararia o atalho mais próximo.",
  "docs.using.shapesP2":
    "O modo de formas não é ativado enquanto você arrasta e é cancelado no instante em que um segundo dedo toca a tela; assim, rolagem, pinça e gestos de três e quatro dedos ficam intactos. Um celular sem formas desenhadas se comporta exatamente como antes de existirem.",
  "docs.using.shapesP3":
    "Uma forma nova parecida demais com outra já salva, ou pequena demais para diferenciar, é recusada: desenhe uma mais distinta ou maior. Excluir uma forma faz com que desenhá-la deixe de executar a ação associada.",
  "docs.using.macrosHeading": "Botões de macro",
  "docs.using.macrosP1":
    "Até 1000 macros, nomeadas no menu da bandeja ou da barra de menus do notebook, ou no Linux em um arquivo de texto. Um celular na versão 5.5 ou posterior carrega uma página por vez. Um celular mais antigo recebe as primeiras 15, que é o que um único quadro consegue nomear: quinze nomes de dezesseis bytes com quatorze separadores dão 254 dos 255 bytes que um quadro `TEXT` carrega. Uma macro salva no editor do Windows ou do Mac com o celular conectado aparece na hora. Até o notebook enviar a lista, a tela fica vazia: adicione macros pelo menu “Macros…” do Edgepad na bandeja do notebook (na barra de menus no Mac) e elas aparecem assim que a lista for enviada.",
  "docs.using.macrosP2":
    "A tela mostra até 15 macros por vez, definido por **Macros na tela** em **Configurações > Macros** (15 por padrão). As outras macros do notebook, até 1000, continuam em outras páginas que você alcança deslizando para o lado; toda página tem a mesma grade, e pontos indicam a página. Uma caixa de busca acha a macro pelo nome. As macros ficam em Controles. Com um notebook anterior à 5.5, o celular mostra as 15 primeiras.",
  "docs.using.macrosP3":
    "Mantenha um botão pressionado para levantá-lo; os outros deslizam abrindo espaço enquanto você o arrasta para um novo lugar na mesma página; solte para fixar. Um toque continua executando a macro, não há modo de edição separado e o TalkBack oferece Mover para antes e Mover para depois em cada um. A ordem fica salva no celular e o botão continua executando a mesma macro onde quer que esteja. Os botões ficam direto sobre o fundo, mantendo o retorno de toque e foco, e uma última linha com menos botões fica centralizada abaixo das demais.",
  "docs.using.macrosP4":
    "As configurações de macro podem listar os apps do notebook para você escolher, no Windows, no Linux e no Mac, permitindo adicionar uma macro pelo celular. Escolher um app cria uma macro que o abre no notebook. No Windows, um app que não esteja na lista precisa primeiro ser adicionado ao Menu Iniciar no notebook; depois atualize a lista. Um app que já virou macro aparece como adicionado, e um notebook que já atingiu o limite de macros pede que você exclua uma antes de adicionar outra.",
  "docs.using.clipboardHeading": "Compartilhar área de transferência",
  "docs.using.clipboardP1":
    "Textos e imagens copiados no notebook chegam ao celular na hora. O Android só permite que o Edgepad leia a área de transferência enquanto está na tela; portanto, para enviar algo copiado no celular, volte ao Edgepad depois de copiar e o envio acontece na hora — tocar na notificação do Edgepad faz o mesmo. Copiar no celular e colar no notebook sem voltar ao Edgepad não tem como funcionar.",
  "docs.using.clipboardP2":
    "Desde o Android 10, apenas o app na tela pode ler a área de transferência, então algo copiado em outro app chega ao notebook quando você volta ao Edgepad. A opção **Compartilhar com o Edgepad** no menu de compartilhamento envia texto ou imagem direto para o notebook ativo.",
  "docs.using.clipboardP3":
    "Uma foto grande é enviada reduzida, e o que for copiado de um gerenciador de senhas nunca é enviado. Apenas o notebook que você está controlando compartilha, e tanto o celular quanto o notebook têm um botão para ligar ou desligar.",
  "docs.using.securityHeading": "Níveis de segurança e o PIN",
  "docs.using.securityP1":
    "Configurados no menu da bandeja ou da barra de menus do notebook em **Segurança…**, nunca pelo celular. O nível 1, padrão, é a pergunta “Confiar em NOME?” e nada mais. O nível 2 também pede a cada celular um PIN de seis dígitos na primeira conexão, e o nível 3 pede em toda conexão.",
  "docs.using.securityP2":
    "O celular pede o PIN em seu próprio teclado numérico, para que nenhum app de teclado veja os dígitos. Ele nunca armazena o PIN e a tela não pode ser capturada. Uma resposta errada mostra quantas tentativas restam; após cinco erros, o notebook recusa esse celular por 30 segundos, dobrando a cada cinco novos erros, até uma hora. Os contadores ficam na memória, então fechar o app do notebook os zera, e alterar o PIN ou o nível faz todos os celulares pedirem o PIN novamente.",
  "docs.using.securityP3":
    "Um PIN esquecido só pode ser redefinido no notebook, com Redefinir PIN e esquecer celulares…, que remove o PIN, volta ao nível 1 e esquece todos os celulares confiáveis, de modo que cada um volta a receber a pergunta “Confiar em NOME?”. Um PIN de seis dígitos tem apenas um milhão de combinações, então o que impede tentativas é o bloqueio temporário. Ele não protege contra quem possa copiar o arquivo de configurações do notebook, e o notebook armazena apenas um hash com salt do PIN.",
  "docs.using.controlsHeading": "Controles, anotar, assinar e capturar",
  "docs.using.controlsP1":
    "**Controles** na superfície abre uma janela chamada Controles, com o lápis de edição ao lado. A linha de cima é Controles, Digitar, Bloqueio e Configurações. Os blocos preenchem a janela: Teclado, Gamepad, Macros, Anotar, Captura, Área de transferência, Apresentador, Enviar, Espelhar, Câmera, Usar como tela e Estatísticas, e Desenvolvedor quando o Modo desenvolvedor está ligado e há uma ferramenta conectada. Um notebook mostra só o que sabe fazer: sem bloco Anotar se não oferecer, sem bloco Captura se não puder capturar. Abaixo dos blocos, uma linha de chips traz Esconder réguas, Esconder mídia, Escurecer quando ocioso, Air mouse e Réguas flutuantes. Um bloco Energia traz Bloquear, Suspender, Hibernar, Reiniciar e Desligar. O chip Editar mostra todos os blocos; toque em um para esconder ou mostrar, segure e arraste para mover. Voltar do teclado, do gamepad e da captura retorna a Controles.",
  "docs.using.controlsP2":
    "Anotar desenha na tela principal do notebook, usando o celular como caneta de posição absoluta: o toque cai no mesmo ponto no notebook e funciona apenas por toque. Há caneta, marca-texto, linha, seta, retângulo e elipse em oito cores ou qualquer cor que você escolher, na espessura e opacidade definidas, além de Desfazer e Limpar. A opção Assinar transforma a mesma área em assinatura: nada aparece no notebook, só a caneta é oferecida, e Salvar assinatura copia um PNG transparente para a área de transferência e o salva como `signature-yyyyMMdd-HHmmss.png` na pasta `Edgepad` dentro de Imagens, nunca sobrescrevendo um arquivo anterior. Limpar apaga todos os traços da tela do notebook e não pode ser desfeito. Mudar para Assinar descarta o desenho feito até então e o notebook começa uma página nova; voltar descarta uma assinatura não salva. Anotar funciona no Windows, no Mac e no Linux; no Linux é por melhor esforço.",
  "docs.using.controlsP3":
    "Capturar pressiona o atalho de captura de tela ou gravação do próprio notebook. Para uma região, aponte para um canto, toque em Região e depois arraste no touchpad abaixo dos botões até o canto oposto; não é preciso segurar. Até esse arraste, toques não enviam nada no Windows e no Mac, e no Windows Gravar começa do mesmo jeito. Com “Salvar em: Celular”, o notebook envia o que acabou de capturar para o celular (não verificado em notebooks reais).",
  "docs.using.colLaptop": "Notebook",
  "docs.using.colRegion": "Região",
  "docs.using.colWholeScreen": "Tela inteira",
  "docs.using.colRecording": "Gravação",
  "docs.using.captureWindowsRegion": "Win+Shift+S",
  "docs.using.captureWindowsScreen": "PrtScn",
  "docs.using.captureWindowsRecord":
    "Win+Shift+R (requer uma Ferramenta de Captura recente; não verificado)",
  "docs.using.captureMacRegion": "Cmd+Shift+4",
  "docs.using.captureMacScreen": "Cmd+Shift+3",
  "docs.using.captureMacRecord": "Cmd+Shift+5",
  "docs.using.captureLinuxRegion": "Print",
  "docs.using.captureLinuxScreen": "Print",
  "docs.using.captureLinuxRecord":
    "Ctrl+Shift+Alt+R no GNOME, Meta+Alt+R no KDE (não verificado)",
  "docs.using.screensP1":
    "**Espelhar** mostra a tela do notebook no celular. **Câmera** mostra a câmera do notebook com Windows, com Foto e Gravar; fotos e gravações (sem som) são salvas no celular em Pictures/Edgepad e Movies/Edgepad. **Usar como tela** transforma o celular em uma segunda tela de um notebook com Windows, por Wi-Fi ou USB. Estender e Só celular são só para Windows e precisam do driver de vídeo do Edgepad, que ainda não está em todos os notebooks: ele não é assinado, então nenhuma versão o inclui. Duplicar funciona sem ele.",
  "docs.using.screensP2":
    "Em um notebook com Windows, **Mostrar a tela do celular** e **Mostrar a câmera do telefone** no menu da bandeja abrem o celular em uma janela. Uma barra acima da tela do celular tem Voltar, Início, Apps recentes, Notificações, volume e brilho do celular, Captura de tela, tela cheia e, enquanto o celular oferece o som, o botão do alto-falante; para a câmera, ela tem Foto, Gravar e tela cheia. De Voltar até o brilho é preciso **Controle pelo notebook** no celular, e o brilho também precisa da permissão do Android para modificar as configurações do sistema, que o celular pede em uma notificação. F11 entra ou sai da tela cheia, onde a barra volta quando o mouse chega à borda superior. Sem Controle pelo notebook, Escape também sai da tela cheia; com ele, Escape é Voltar no celular. Capturas e fotos são salvas no notebook em Pictures\\Edgepad, gravações (sem som) em Videos\\Edgepad.",

  "docs.using.sendFileHeading": "Enviar arquivos",
  "docs.using.sendFileP1":
    "Um arquivo vai nos dois sentidos, sem limite de tamanho por Wi-Fi e USB e até 2 GB por Bluetooth. Uma pasta vai com as subpastas. No celular, escolha **Controles > Enviar** ou use o Compartilhar do Android. No notebook, use **Enviar** no menu da bandeja ou da barra de menus; o Windows também tem «Enviar para» do Explorador, o Mac tem «Abrir com» e soltar sobre o ícone, e o Linux tem `edgepad --send` e um item Enviar para o celular. Vários arquivos vão um após o outro. Um cartão mostra nome, progresso e velocidade, depois o resultado, com «Tentar de novo» para os que falharem. Os nomes são saneados, o SHA-256 é conferido, uma transferência interrompida continua e um arquivo se move por vez em cada sentido. Por Wi-Fi ou USB os dados usam um segundo socket que só se liga a um celular já conectado.",
  "docs.using.presenterHeading": "Apresentador e ponteiro laser",
  "docs.using.presenterP1":
    "**Controles > Apresentador** tem Próximo slide e Slide anterior, e as teclas de volume passam slides com a tela aberta. O pad do laser fica sempre visível. O apontador laser desenha um ponto vermelho vivo com brilho no notebook (Windows, Mac, Linux); nada fica, e o notebook apaga o ponto se o link cair. **Configurações > Apresentador** tem o tamanho do laser (cinco níveis) e Mostrar rastro, uma cauda que some em 250 ms.",
  "docs.using.historyStatsHeading": "Histórico da área de transferência e Estatísticas",
  "docs.using.historyStatsP1":
    "**Controles > Área de transferência** lista os últimos itens copiados no notebook e no celular, cada um com a origem e há quanto tempo foi copiado. Toque em um para enviá-lo novamente; uma lista vazia exibe Nada copiado ainda. No Windows, **Win+Alt+V** (ou “Histórico da área de transferência” na bandeja) abre um painel com as cópias recentes, da mais nova para a mais antiga: clicar ou pressionar Enter cola no app em que você estava, Ctrl+Enter envia ao celular e Esc fecha. Guarda apenas texto, até 25 itens, na memória e só enquanto Compartilhar área de transferência estiver ativado.",
  "docs.using.historyStatsP2":
    "**Controles > Estatísticas** é uma página única, com um menu suspenso para seus notebooks e Este celular. Ela mostra informações do dispositivo, processador, placa de vídeo, memória, discos, bateria e velocidades de download e upload. Testar velocidade, ao lado das velocidades, faz um teste limitado a 25 MB de download e 10 MB de upload, só quando você toca nele, e exibe o resultado abaixo. Ative Estatísticas do sistema na janela Integrações do notebook. Uma leitura que o notebook não conseguir fornecer aparece como um traço, e nenhuma página exibe o nome do Wi-Fi.",
  "docs.using.overlaysHeading": "Sobreposições, mouse aéreo e mais",
  "docs.using.overlaysP1":
    "As **Sobreposições** (relógio, estatísticas, rede, tocando agora, botões de mídia e, quando conectado, uso de IA) ficam atrás do touchpad e nunca recebem um toque: **Configurações > Aparência e sensação > Sobreposições**. No layout das sobreposições, toque duas vezes em uma para ver o tamanho, o estilo (64 no total) e as partes exibidas. O **Air mouse** move o ponteiro quando você inclina o celular com um dedo apoiado no touchpad, em qualquer pegada, e para quando o dedo sai. **Réguas flutuantes** desenha as réguas sobre outros apps e precisa da permissão do Android de sobrepor apps e de Manter conectado. Os **perfis por app** trocam réguas e gestos com o app em primeiro plano no notebook; os automáticos vêm ligados e funcionam no Windows, Mac e Linux com X11. Perfis **automáticos** seguem o tipo de app (mídia, linha do tempo ou navegador), e os seus perfis vencem. O notebook envia só o tipo, nunca o título de uma janela. Controles tem ajustes próprios de tamanho de ícone, rótulos e blocos por página. O **bloco das Configurações rápidas** e os botões de tocar/pausar e volume da notificação de conexão ficam no celular. Os **avisos do notebook** ficam desligados até os dois lados ligarem, e vêm de notebooks Windows e Linux.",
  "docs.using.aiHeading": "Para desenvolvedores: tela Desenvolvedor",
  "docs.using.aiP1":
    "Fica desligada até o Modo desenvolvedor estar ligado e você conectar uma ferramenta de IA no Edgepad no notebook, que tem passos numerados para Claude Code, Codex, Gemini CLI e OpenCode. Então o bloco Desenvolvedor aparece em Controles. A tela lista limites de uso (Claude Code e Codex), gasto de hoje, 7 e 30 dias, e o uso de contexto de cada sessão aberta. Pedidos de aprovação são respondidos em um painel sobre qualquer tela; sem resposta em 30 segundos, ou em qualquer falha, a pergunta fica no terminal.",
  "docs.using.dataHeading": "O que o Edgepad usa",
  "docs.using.dataP1":
    "Uma página que lista todas as permissões que os apps pedem e todos os destinos de rede, com a finalidade de cada um. O celular traz o link na primeira abertura e em **Configurações > Sobre e atualizações**; o mesmo conteúdo está em `docs/DATA-AND-PERMISSIONS.md`. Novidade na 5.5.0: as notificações do celular só chegam ao notebook quando ambos os lados ativam a opção, são exibidas ao vivo, nunca são armazenadas nem registradas e usam o Acesso a notificações do Android. O endereço de hardware do notebook só vai para o celular por Wi-Fi ou USB, apenas enquanto a opção de despertar do notebook está ativada, e é apagado quando você usa Esquecer no notebook. O bloqueio automático envia apenas um valor ligado ou desligado. A digitação por voz usa o reconhecedor do próprio celular, que pode enviar áudio ao seu provedor; o Edgepad não tem permissão de microfone. O modo teclado Bluetooth pede Dispositivos por perto (visível), e o que você digita vai apenas para o dispositivo pareado. A versão da loja não tem atualizador nem nenhuma das duas permissões de instalação. Novidade na 6.0.0: cliques e digitação na janela que mostra a tela do celular em um notebook Windows só chegam ao celular enquanto “Controle pelo notebook” está ativado, e nunca são registrados. **Controle pelo notebook** também precisa da chave de Acessibilidade do Android e fica desligado até você ligar. Ele toca, rola e digita somente enquanto o notebook mostra a tela do celular. No Android 10 a 12 ele pode ler o conteúdo das janelas, do qual lê só o campo de texto em que você está digitando, e lá não é possível digitar em campos de senha; a partir do Android 13 ele não lê o conteúdo das janelas.",
} satisfies Record<keyof typeof en, string>;

export default using;
