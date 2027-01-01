import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "Seu notebook, do outro lado da sala.",
  "hero.download": "Download",

  "demo.title": "Um passeio por uma versão anterior, em menos de três minutos.",
  "demo.captions": "Inglês (igual às legendas na imagem)",
  "demo.fallback": "Baixar o vídeo de demonstração",
  "demo.chaptersNav": "Capítulos da demonstração",
  "demo.chapters": "Capítulos",
  "demo.download": "Baixar a demonstração (MP4, 13 MB)",
  "demo.chapter.what": "O que é",
  "demo.chapter.surface": "A superfície",
  "demo.chapter.type": "Digitar e tocar",
  "demo.chapter.present": "Apresentar e capturar",
  "demo.chapter.move": "Mover coisas",
  "demo.chapter.developers": "Para desenvolvedores",
  "demo.chapter.small": "Detalhes",
  "demo.chapter.straight": "Papo reto",
  "demo.chapter.get": "Baixar",

  "setup.title": "A mesa onde o Edgepad é construído.",
  "setup.lede":
    "O celular fica apoiado no encaixe do teclado com o volume, a faixa tocando, a carga do notebook, a velocidade da rede e os limites de uso de IA em uma só tela.",
  "setup.deskAlt":
    "Uma mesa escura com monitor, notebook, teclado e mouse. Um celular rodando o Edgepad está apoiado no encaixe acima do teclado.",
  "setup.phoneAlt":
    "O celular de perto, mostrando as réguas de canto do Edgepad, relógio, anéis de uso, velocidade da rede, anéis de CPU e memória e botões de mídia.",
  "setup.screenAlt":
    "Captura da mesma tela do Edgepad: volume 35, réguas de zoom, apps e abas nos cantos e uma música tocando no centro.",

  "features.title": "A tela inteira do celular é a superfície de controle.",
  "features.lede":
    "Um toque é classificado onde começa: dentro da área de um canto, pertence àquela régua do início ao fim; em um elemento de mídia ou botão superior, é um toque de botão; em qualquer outro lugar, é o touchpad.",
  "features.more": "Mais recursos",
  "feature.dials.title": "Réguas de canto",
  "feature.dials.body":
    "Deslize ao longo de uma régua em qualquer canto para ajustar volume, brilho, zoom e mais. No sentido horário, aumenta.",
  "feature.trackpad.title": "Touchpad",
  "feature.trackpad.body":
    "Tudo entre os cantos move o ponteiro. Um dedo clica, dois rolam e dão clique direito, três e quatro fazem o que você definir.",
  "feature.media.title": "Mídia",
  "feature.media.body":
    "Veja o que está tocando e onde está. Anterior, tocar/pausar e próxima ficam onde você colocar. Com mais de um player aberto, deslize o cartão para alternar.",
  "feature.keyboard.title": "Teclado",
  "feature.keyboard.body":
    "Um teclado completo na tela. Segure ou toque nas teclas modificadoras. Ele abre em paisagem.",
  "feature.files.title": "Enviar arquivos",
  "feature.files.body":
    "Mova um arquivo ou uma pasta nos dois sentidos, de qualquer tamanho por Wi-Fi e USB e até 2 GB por Bluetooth, em Controles › Enviar, no menu de compartilhar, ou na bandeja e em «Enviar para» do notebook. Vários arquivos vão um após o outro, e uma transferência interrompida continua.",
  "feature.presenter.title": "Apresentador e ponteiro laser",
  "feature.presenter.body":
    "Avance e volte slides pelo celular, inclusive com as teclas de volume. A área de laser desenha um ponto vermelho no notebook sem deixar rastro.",
  "feature.stats.title": "Estatísticas",
  "feature.stats.body":
    "Controles › Estatísticas mostra o processador, a memória, os discos e a bateria de um notebook ou deste celular, além da velocidade da rede e de um teste de velocidade iniciado por você. Ative Estatísticas do sistema na janela Integrações do notebook.",
  "feature.history.title": "Histórico da área de transferência",
  "feature.history.body":
    "As últimas cópias do notebook e do celular. Toque em uma para enviar de novo. O Windows também tem um painel de área de transferência em Win+Alt+V.",
  "feature.overlays.title": "Sobreposições",
  "feature.overlays.body":
    "Relógio, estatísticas, rede e tocando agora ficam atrás do touchpad e nunca recebem um toque, cada um em 10 estilos ou mais. Configurações › Aparência e sensação › Sobreposições.",
  "feature.profiles.title": "Perfis de apps",
  "feature.profiles.body":
    "Réguas e gestos mudam com o app em primeiro plano no notebook. Os perfis automáticos vêm ligados. Windows, Mac e Linux com X11.",
  "feature.airMouse.title": "Mouse aéreo",
  "feature.airMouse.body":
    "Incline o celular para mover o ponteiro enquanto um dedo repousa no touchpad. Ele para quando o dedo sai da tela.",
  "feature.floating.title": "Dials flutuantes",
  "feature.floating.body":
    "Mantenha as réguas sobre outros apps no celular. Precisa da permissão do Android para exibir sobre outros apps e de Permanecer conectado.",
  "feature.power.title": "Energia",
  "feature.power.body":
    "Bloqueie, suspenda, hiberne, reinicie ou desligue o notebook pelo popup Controles. Reiniciar e desligar aguardam 60 segundos, e você pode cancelar no celular ou no notebook. Cada notebook mostra apenas o que consegue fazer.",
  "feature.tile.title": "Bloco nas Configurações rápidas",
  "feature.tile.body":
    "Um bloco nas Configurações rápidas do Android e botões de tocar/pausar e volume na notificação de Permanecer conectado.",
  "feature.update.title": "Atualização no próprio app",
  "feature.update.body":
    "O celular oferece Depois e Pular esta versão. Windows, Mac e Linux verificam uma lista assinada de hashes dos arquivos antes de se substituírem.",
  "feature.notifications.title": "Notificações do notebook",
  "feature.notifications.body":
    "Mostre no celular os avisos de um notebook Windows ou Linux, e no notebook os do celular. Os dois ficam desligados até você ligar.",
  "feature.ai.title": "Para desenvolvedores: tela de desenvolvedor",
  "feature.ai.body":
    "Opcional, desativada até conectar na janela Integrações do notebook. Veja limites e gastos de sessões do Claude Code, Codex, Gemini CLI e OpenCode e aprove pedidos pelo celular.",
  "feature.uses.title": "O que o Edgepad usa",
  "feature.uses.body":
    "Uma página que lista todas as permissões que os apps pedem, todos os destinos de rede e para que cada um serve. Configurações › Sobre e atualizações.",
  "feature.gamepad.title": "Gamepad",
  "feature.gamepad.body":
    "Jogue do outro lado da sala. Com o ViGEmBus no Windows, ele funciona como um controle Xbox real; sem ele, envia teclas do teclado e avisa isso.",
  "feature.bindings.title": "Seu gamepad, suas atribuições",
  "feature.bindings.body":
    "Posicione, redimensione, rotule e atribua cada controle. Os layouts são salvos um por jogo.",
  "feature.shapes.title": "Formas",
  "feature.shapes.body":
    "Pressione e segure, depois desenhe uma forma para executar uma ação ou uma macro. Um traço que não corresponde a nada não faz nada.",
  "feature.macros.title": "Macros",
  "feature.macros.body":
    "Botões que abrem um app, um documento, uma pasta ou um endereço da web, pressionam um atalho, digitam texto ou executam um comando. Agrupe-os em pastas ou transforme uma pasta em uma cena que abre todos os apps dela com um toque. Você escolhe tudo no notebook; o celular só aperta.",
  "feature.annotate.title": "Anotar e assinar",
  "feature.annotate.body":
    "Desenhe na tela do notebook usando o celular como caneta, apague ou aponte com uma caneta laser temporária sobre uma imagem da tela. Ou assine e salve um PNG transparente.",
  "feature.capture.title": "Capturar",
  "feature.capture.body":
    "Faça uma captura de tela ou inicie uma gravação com o próprio atalho do notebook e arraste a região pelo celular.",
  "feature.clipboard.title": "Compartilhar área de transferência",
  "feature.clipboard.body":
    "Copie em um, cole no outro: textos e imagens. Desativado até você escolher na primeira execução.",
  "feature.laptops.title": "Vários notebooks",
  "feature.laptops.body":
    "Mantenha conexão com mais de um notebook e alterne com a régua Trocar de notebook.",
  "feature.connected.title": "Permanecer conectado",
  "feature.connected.body":
    "Uma notificação mantém a conexão enquanto o Edgepad está minimizado. Ativado por padrão; desative em Configurações.",
  "feature.security.title": "Níveis de segurança e PIN",
  "feature.security.body":
    "Confie em um celular uma vez ou peça também um PIN: uma vez por celular ou a cada conexão.",
  "feature.live.title": "Estado em tempo real",
  "feature.live.body":
    "As réguas mostram o volume, o mudo e o brilho reais do notebook e acompanham as alterações feitas nele.",

  "how.title": "Dois programas, uma única junção, nada no meio.",
  "how.lede":
    "As alternativas comuns são um app de controle que só envia teclas de mídia ou um app de área de trabalho remota que pede conta e servidor para mudar o volume. O Edgepad é antes de tudo uma superfície de controle: ver tela e câmera são extras que rodam entre os seus dois aparelhos.",
  "how.pair.title": "Pareie uma vez, como um fone de ouvido",
  "how.pair.body":
    "Pareie o celular nas configurações de Bluetooth do próprio notebook e confirme o código nos dois lados. Não há conta. Wi-Fi e USB são opcionais, ficam desativados até você ativar no menu do notebook e usam um código de pareamento de uso único. O notebook pergunta “Confiar em NOME?” uma vez; você pode esquecer um celular depois em “Segurança…”.",
  "how.send.title": "O celular envia toques, o notebook age",
  "how.send.body":
    "O celular transforma cada toque em uma pequena mensagem, como mover, clicar ou rolar. O notebook decide o que cada mensagem faz, então o celular pode pedir uma ação, mas nunca inventar uma. Um celular pareado é um dispositivo de entrada confiável: confie apenas nos seus.",
  "how.report.title": "O notebook responde de volta",
  "how.report.body":
    "Volume, brilho e o que está tocando voltam para o celular, mantendo as réguas sincronizadas com o notebook. Os detalhes do protocolo estão na documentação.",
  "how.transport.title": "O transporte",
  "how.transport.body":
    "Bluetooth Classic RFCOMM por padrão: um fluxo de bytes ordenado e criptografado entre dois dispositivos já pareados, sem servidor e sem descoberta. As conexões opcionais por Wi-Fi e USB escutam na porta 47321 e pareiam uma vez com um código de seis dígitos. Os quadros têm de 2 a 258 bytes e saem em uma única escrita por lote; um acúmulo de movimentos do ponteiro é condensado em um só antes do envio, para que uma conexão lenta alcance o ritmo em vez de atrasar.",
  "how.protocol": "O protocolo na rede, byte a byte",

  "beam.phone": "Celular",
  "beam.phoneDetail": "Reconhece o toque",
  "beam.link": "Conexão",
  "beam.linkDetail": "Bluetooth, ou Wi-Fi e USB quando ativos",
  "beam.laptop": "Notebook",
  "beam.laptopDetail": "Executa a ação",
  "beam.caption":
    "Os quadros vão para o notebook. Volume, mudo, brilho e o que está tocando voltam.",

  "figure.label":
    "A superfície de controle do celular: uma régua em cada um dos quatro cantos, quatro botões no alto, as peças de mídia no meio e o touchpad em todo o resto.",
  "figure.title": "A superfície de controle do celular",
  "figure.volume": "VOL",
  "figure.brightness": "BRILHO",
  "figure.scrub": "AVANÇO",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Touchpad",

  "limits.title": "O que ele não faz.",
  "limits.lede":
    "Os limites da própria conexão Bluetooth padrão são o preço de não ter nenhum servidor no meio. Nada aqui é escondido por ser inconveniente.",
  "limits.link":
    "A conexão padrão é Bluetooth, então os dois lados precisam dele, e ele não alcança outro cômodo nem a internet. As conexões por Wi-Fi e USB são opcionais, testadas com um celular Android e um notebook Windows, não com um Mac nem um notebook Linux.",
  "limits.testing":
    "Mac e Linux ainda estão em teste. Use por sua conta e risco. Os apps do celular Android e do notebook Windows foram usados em aparelhos reais; os de Mac e Linux são conferidos principalmente por testes automáticos em CI, e a versão Linux arm64 nunca rodou em um aparelho.",
  "limits.release":
    "Celular e notebook precisam ser da mesma versão. Uma metade 6.x fala o protocolo 7, recusa uma metade mais antiga e diz qual lado atualizar.",
  "limits.system":
    "Alguns recursos dependem do sistema: o celular mostra avisos do notebook apenas de Windows e Linux, no Android 9 o celular não consegue enviar o som para o notebook, os perfis por app funcionam no Windows, Mac e Linux com X11, e o painel da área de transferência Win+Alt+V é do Windows. No Windows 10, a webcam é uma câmera que o Zoom, o Teams e os navegadores veem, mas o app Câmera do Windows não.",
  "limits.requirements":
    "A parte do notebook precisa do Windows 10 versão 2004 ou posterior (64 bits), macOS 13 ou posterior, ou um notebook Linux 64 bits com BlueZ. A parte do celular precisa do Android 9 ou posterior.",
  "limits.unsigned":
    "O Edgepad.exe não tem assinatura de código, então o SmartScreen avisa na primeira vez que você o executa.",
  "limits.gamepad":
    "O controle virtual do gamepad precisa do ViGEmBus, um driver de kernel assinado de terceiros que você instala por conta própria. Ele foi arquivado pelo autor em novembro de 2023 e não recebe atualizações, embora continue assinado e funcionando. Sem ele, o gamepad envia teclas do teclado e o notebook informa ao celular em qual dos dois modos está.",
  "limits.elevated":
    "O Gerenciador de Tarefas e qualquer programa executado como administrador ignoram o celular, a menos que o Edgepad também rode como administrador. A tela de bloqueio, os avisos do UAC e Ctrl+Alt+Del não podem ser controlados.",
  "limits.all": "Todos os limites conhecidos, listados",

  "proof.title": "As palavras de dois usuários e um vídeo.",
  "proof.video": "Vídeo no YouTube",
  "proof.videoLanguage": "Em português",
  "proof.numbers": "Números medidos",
  "proof.response": "Tempo de resposta de ida e volta (mediana e faixa)",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "Bluetooth",
  "review.source": "Fonte",

  "get.title": "As duas metades, da versão {version}.",
  "get.lede":
    "Instale sempre as duas da mesma versão: elas se recusam na verificação inicial quando as versões do protocolo são diferentes, e avisam o motivo. Esta versão usa o protocolo versão {protocol}.",
  "get.laptop": "Notebook",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1":
    "Baixe o arquivo. Um único executável independente de 64 bits; o notebook não precisa do .NET.",
  "get.laptopStep2":
    "Execute-o. O SmartScreen pergunta antes: “Mais informações” e depois “Executar assim mesmo”.",
  "get.laptopStep3":
    "Ele fica na bandeja do sistema. Ative as Conexões Wi-Fi e USB lá se quiser usá-las: os passos de Wi-Fi e USB estão no guia de instalação.",
  "get.laptopStep4":
    "Opcional: instale o ViGEmBus se quiser que o gamepad atue como um controle real. Todo o resto funciona sem ele.",
  "get.phone": "Celular",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "Baixe e abra o arquivo. Se o navegador ou o Android avisar, permita: “Fazer o download mesmo assim”, depois “Configurações” para permitir a instalação e “Instalar assim mesmo” se o Play Protect perguntar.",
  "get.phoneStep2":
    "Permita “Dispositivos por perto” na primeira execução. Ele mostra os notebooks já pareados por Bluetooth e, se você ativar Wi-Fi e USB, encontra notebooks na sua rede.",
  "get.phoneStep3": "Abra, toque no notebook e a superfície já aparece.",
  "get.testingTitle": "Mac e Linux ainda estão em testes. Use por sua conta e risco.",
  "get.testingBody":
    "O app do Windows é o único que já foi executado em um notebook real. O app do Mac foi compilado e passou nos testes unitários no CI, e o app do Linux ainda não foi visto funcionando em um notebook Linux. Espere arestas por aparar e relate o que encontrar. No Mac, a parte do notebook é {mac}; o macOS recusa o app no início, então escolha “Abrir Mesmo Assim” em Ajustes do Sistema > Privacidade e Segurança. No Linux é {linux}{arm}, instalado com sudo ./install.sh.",
  "get.testingArm": "(ou {file} em uma máquina ARM)",
  "get.testingSteps": "Passos de instalação para Mac e Linux",
  "get.windows": "Baixar para Windows",
  "get.android": "Baixar para Android",
  "get.all": "Todos os downloads",
  "get.guide": "Guia completo de instalação",
  "get.free":
    "Gratuito e com licença MIT. Não há conta para criar, servidor para acessar nem nada enviado de volta: as duas metades estão no repositório, e a versão é compilada a partir dele pelo GitHub Actions.",
  "hero.sub":
    "O Edgepad transforma um celular Android em touchpad, controle de mídia e painel de controle para o seu notebook Windows, Mac ou Linux.",
  "hero.demo": "Ver a demonstração",
  "stage.hint": "Experimente: arraste no celular.",
  "figure.volumeRange": "Volume",
  "how.facts":
    "Os dois se pareiam uma vez e depois conversam por uma conexão direta. Wi-Fi e USB são opcionais e só necessários para telas e câmeras; sem conta, sem servidor e sem telemetria, sob a licença MIT.",
  "review.rating": "{rating} de 5",
  "feature.screen.title": "A tela do notebook no celular",
  "feature.screen.body":
    "Veja e toque por Wi-Fi ou USB, de um notebook Windows ou Mac, ou Linux no X11. Um notebook bloqueado nunca é mostrado.",
  "feature.phoneScreen.title": "A tela do celular no notebook",
  "feature.phoneScreen.body":
    "Por Wi-Fi ou USB, em um notebook Windows. O Android pergunta toda vez, e o controle pelo notebook fica desligado até você ligar.",
  "feature.webcam.title": "O celular como webcam",
  "feature.webcam.body":
    "Por Wi-Fi ou USB, no Windows 10 e 11: escolha Edgepad Camera no Zoom, Meet, Teams ou OBS. O app Câmera do Windows só a mostra no Windows 11.",
  "feature.laptopCamera.title": "A câmera do notebook no celular",
  "feature.laptopCamera.body":
    "Veja a câmera de um notebook Windows por Wi-Fi ou USB. Desligada até você permitir no notebook.",
  "proof.conditions":
    "Android 13 e Windows 11. Outros aparelhos e redes dão outros números.",
  "proof.reconnect": "Reconexão após um toque",
  "proof.wifi5": "Wi-Fi em 5 GHz",
  "proof.wifi24": "cerca de 11 ms em 2,4 GHz ({range})",
  "proof.screenValue":
    "60 imagens por segundo quando ajustado para 60 (58–60); cerca de 100 quando ajustado para 120 em um celular de 120 Hz (94–107)",
  "proof.webcamValue": "cerca de 30 imagens por segundo, ao vivo em até 2 s",
  "proof.files": "Arquivos por Wi-Fi de 5 GHz",
  "proof.filesValue": "14–17 MB/s para o celular, 15–16 MB/s para o notebook",
  "proof.reconnectValue":
    "menos de 0,5 s por USB e Wi-Fi de 2,4 GHz, cerca de 0,5 s por Bluetooth (0,31–0,56)",
  "proof.phoneApp": "O app do celular",
  "proof.phoneAppValue":
    "abre em cerca de 0,22 s e usa 51–65 MB de memória enquanto conectado",
} satisfies Record<keyof typeof en, string>;

export default home;
