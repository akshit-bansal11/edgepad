import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Referência",
  "docs.decisions.title": "Decisões de design",
  "docs.decisions.lede":
    "Cada uma dessas escolhas teve uma alternativa real que foi considerada e rejeitada. O motivo fica junto da regra, porque uma regra sem sua justificativa acaba sendo rediscutida pela próxima pessoa que a lê.",
  "docs.decisions.rejected": "Rejeitado",
  "docs.decisions.transportQ": "Por que Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Ele fornece um fluxo de bytes ordenado e criptografado nas duas pontas entre dois dispositivos já pareados, sem servidor e sem descoberta. Bluetooth também era o requisito. As Conexões Wi-Fi e USB são um extra opcional desde a 4.0.0.",
  "docs.decisions.transportR":
    "BLE GATT: o Windows como servidor GATT não é confiável em vários adaptadores, e o GATT tem formato de datagrama quando se precisa de um fluxo ordenado. Wi-Fi ou LAN: exige rede compartilhada e etapa de descoberta, por isso é um extra opcional em vez do padrão.",
  "docs.decisions.csharpQ": "Por que C# no .NET para a metade do notebook?",
  "docs.decisions.csharpA":
    "As APIs do Windows para Bluetooth (WinRT), SendInput, Core Audio e WMI são todas de primeira classe no .NET, e um executável único autocontido não precisa de nada instalado no notebook. O app de Linux também é em C#, compartilhando o código de protocolo, confiança e envio com o do Windows.",
  "docs.decisions.csharpR": "Python, que havia ficado em aberto como opção.",
  "docs.decisions.trayQ": "Por que um app de bandeja em vez de um serviço do Windows?",
  "docs.decisions.trayA":
    "Serviços rodam na sessão 0 e não conseguem injetar entrada na área de trabalho nem acessar a sessão de áudio do usuário. O Edgepad é um app de bandeja por usuário que inicia ao fazer login pela chave HKCU Run.",
  "docs.decisions.binaryQ":
    "Por que quadros binários de tamanho fixo em vez de linhas JSON?",
  "docs.decisions.binaryA":
    "A latência passou a ser prioridade, então cada quadro tem um tipo de 1 byte mais uma carga útil cujo tamanho é fixado por esse tipo. Um tipo desconhecido fecha a conexão.",
  "docs.decisions.semanticQ":
    "Por que o celular envia quadros semânticos em vez de teclas?",
  "docs.decisions.semanticA":
    "O celular reconhece gestos; o notebook é dono da tabela do que cada ID de ação faz. Isso mantém as duas metades com versões independentes e transforma um ID desconhecido em algo a descartar, não em algo executado errado.",
  "docs.decisions.fixturesQ":
    "Por que as tabelas de protocolo são arquivos de texto simples?",
  "docs.decisions.fixturesA":
    "Ambas as suítes de testes leem protocol/frames.txt e protocol/actions.txt em tempo de execução, então um único arquivo conduz as verificações em duas bases de código e uma alteração unilateral no codec quebra um teste. Texto simples em vez de JSON porque org.json é um stub que lança exceção em testes unitários da JVM.",
  "docs.decisions.viewsQ": "Por que views de plataforma no Android em vez de Compose?",
  "docs.decisions.viewsA":
    "O AGP 9 compila Kotlin sozinho e seu guia de migração não fala nada sobre o plugin do compilador Compose nesse caso. A superfície de controle precisa ser uma View personalizada de qualquer jeito, para receber MotionEvents brutos e envio sem buffer. O resultado é que JUnit é a única dependência do app.",
  "docs.decisions.trustQ":
    "Por que confiar no primeiro uso em vez de um código de pareamento?",
  "docs.decisions.trustA":
    "O pareamento Bluetooth já ocorreu nas Configurações de Bluetooth do próprio notebook, e pedir outro código a cada conexão seria uma segunda versão mais fraca de uma etapa que o sistema já fez direito. Cada celular é perguntado uma vez e lembrado pelo endereço quando o dono aceita; a janela Segurança… lista todos eles, cada um com Esquecer, e traz Esquecer tudo…. Desde a 4.0.0 o dono pode escolher o nível 2 ou 3 para adicionar um PIN de seis dígitos. São apenas um milhão de valores, então o que impede adivinhação é o bloqueio temporário, e o pareamento continua sendo a barreira principal.",
  "docs.decisions.dropQ":
    "Por que IDs desconhecidos são descartados em vez de recusados?",
  "docs.decisions.dropA":
    "Um quadro malformado (tipo, tamanho, magic ou byte de flag inválido) fecha a conexão. Um quadro bem formado que nomeia algo que este lado não conhece é descartado e contado. Isso permite que um celular mais novo fale com um notebook mais antigo e evita que novos IDs forcem uma atualização de protocolo.",
  "docs.decisions.brightnessQ": "Por que o brilho roda em sua própria thread?",
  "docs.decisions.brightnessA":
    "Uma chamada WMI é bem mais lenta que um quadro. Enfileirar alterações de brilho faria o arraste da régua ficar cada vez mais atrasado em relação ao dedo, então o processo guarda apenas o valor mais recente.",
  "docs.decisions.releaseQ": "Por que o injetor solta tudo quando uma sessão termina?",
  "docs.decisions.releaseA":
    "Alt fica realmente pressionado entre quadros durante a alternância de apps. Uma conexão que caísse no meio do gesto deixaria Alt (ou um botão do mouse) preso no notebook.",
  "docs.decisions.lockQ":
    "Por que Bloquear chama LockWorkStation em vez de enviar Win+L?",
  "docs.decisions.lockA": "O Windows ignora um Win+L injetado.",
  "docs.decisions.placementQ": "Por que as réguas ficam fixas nos cantos?",
  "docs.decisions.placementA":
    "As réguas puderam ser posicionadas livremente pela borda por várias versões. Voltaram para os quatro cantos porque onze tipos disputando quatro lugares nomeados é uma escolha que uma tela de configurações consegue apresentar, enquanto uma posição arbitrária na borda vira ajuste chato. O arco do canto acompanha o próprio arredondamento da tela.",
  "docs.decisions.twofingerQ":
    "Por que gestos de dois dedos não podem mais ser atribuídos?",
  "docs.decisions.twofingerA":
    "Arrastar para rolar, pinça para dar zoom e tocar para clique direito são o que a mão já espera de um touchpad. Um celular que responde diferente parece quebrado em vez de configurado. Três e quatro dedos continuam configuráveis.",
  "docs.decisions.vigemQ":
    "Por que o gamepad precisa de um driver que você mesmo instala?",
  "docs.decisions.vigemA":
    "O Windows não oferece forma de um programa em modo de usuário apresentar um gamepad. Um jogo que lê XInput lê um dispositivo no barramento, então gerar um exige um driver de kernel, e o ViGEmBus é o driver assinado que já existe. O Edgepad referencia sua biblioteca cliente, conversa com o driver se ele estiver presente e recorre a teclas do teclado se não estiver — que é o estado da maioria dos notebooks — e avisa em qual estado está em vez de deixar o gamepad falhar em silêncio.",
  "docs.decisions.vigemR":
    "Incluir ou instalar o driver pelo Edgepad: um executável autocontido que instala um driver de kernel silenciosamente não é algo a se fazer no notebook de alguém, e o executável não tem assinatura de código. Escrever o nosso: um driver sem assinatura exige modo de assinatura de teste, o mesmo motivo pelo qual um Precision Touchpad virtual foi rejeitado. Ficar apenas em teclas: um analógico quantizado em oito direções não pode ser analógico, e um jogo que só lê gamepads não vê nada.",
  "docs.decisions.unistrokeQ":
    "Por que uma forma que não corresponde a nada não faz nada?",
  "docs.decisions.unistrokeA":
    "O algoritmo compara o traço com cada forma que você desenhou e exige tanto uma pontuação boa o bastante quanto uma margem ampla sobre a segunda colocada antes de disparar. Abaixo de qualquer uma delas, nada é executado. A alternativa seria disparar a atribuição mais próxima em um rabisco, o que é pior que não responder: uma macro errada já abriu algo.",
  "docs.decisions.unistrokeR":
    "Executar sempre a correspondência mais próxima. Também o ajuste por eixo da caixa do $1, que transforma um I alto e um O redondo na mesma forma, e a normalização de rotação do $1, porque um C virado ao contrário não é um C.",
  "docs.decisions.layoutnamesQ":
    "Por que um nome repetido de layout de gamepad ganha um número?",
  "docs.decisions.layoutnamesA":
    "Salvar um segundo layout como Elden Ring gera Elden Ring 2. Sobrescrever descartaria um arranjo irrecuperável, e recusar exigiria algum lugar para exibir um erro que um popup sobre uma tela cheia não tem. Salvar com um nome embutido oculta temporariamente esse layout em vez de criar uma segunda linha com o mesmo nome, assim o Xbox do próprio Edgepad sempre pode ser recuperado e nunca pode ser renomeado.",
  "docs.decisions.monogramQ":
    "Por que o app em reprodução é um monograma em vez do ícone?",
  "docs.decisions.monogramA":
    "O notebook envia o nome do app como TEXT tipo 1 e o celular desenha a primeira letra em um círculo. Enviar o bitmap do ícone significaria quadros muito maiores via RFCOMM, e apps Win32 e empacotados guardam seus ícones em lugares diferentes. Logotipos de reprodutores fornecidos como SVG são desenhados exatamente como enviados.",
  "docs.decisions.themeQ": "Por que o tema usa o modo noturno por app do sistema?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode é lembrado pelo sistema, então o Edgepad não armazena nenhuma preferência própria para isso. A superfície é preto no branco ou branco no preto; não há cor de destaque no produto.",
  "docs.decisions.singleinstanceQ":
    "Por que uma nova cópia no notebook pede para a antiga sair?",
  "docs.decisions.singleinstanceA":
    "Um mutex nomeado mais um evento de saída: a nova cópia aciona o evento, espera até dez segundos pelo bloqueio e explica o motivo se não conseguir. Encerrar o outro processo à força foi rejeitado por ser agressivo demais e também mataria uma cópia que você queria manter.",
  "docs.decisions.versionednamesQ":
    "Por que os arquivos das versões levam o número da versão no nome?",
  "docs.decisions.versionednamesA":
    "Para que vários downloads no mesmo celular ou notebook possam ser diferenciados: Edgepad-4.0.0.apk, não um quarto Edgepad (3).apk. Até setembro de 2026 tinham nomes estáveis para que releases/latest/download/Edgepad.apk sempre apontasse para a versão mais nova, mas nada usava esse link. Artefatos de CI foram rejeitados como canal de distribuição porque expiram e exigem login no GitHub.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
