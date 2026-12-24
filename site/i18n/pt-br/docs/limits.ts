import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Referência",
  "docs.limits.title": "Limites conhecidos",
  "docs.limits.lede":
    "O que não foi feito, o que não foi verificado e o que é uma escolha deliberada. Nada aqui é escondido por ser inconveniente.",
  "docs.limits.kindNotBuilt": "não implementado",
  "docs.limits.kindUnverified": "não verificado",
  "docs.limits.kindAccepted": "aceito",
  "docs.limits.rttTitle":
    "Tempos de resposta foram medidos em um único par de dispositivos",
  "docs.limits.rttBody":
    "Em 17 de dezembro de 2026, a própria leitura do app mostrou cerca de 8 ms por USB, 15 ms por Wi-Fi e 36 ms por Bluetooth, entre um celular Android 13 e um notebook Windows. Isso é uma mensagem ida e volta, não o tempo do toque até o ponteiro se mover, e outros dispositivos vão variar.",
  "docs.limits.feelTitle": "As constantes de sensação são chutes iniciais",
  "docs.limits.feelBody":
    "Ganho do ponteiro, unidades de rolagem por dp, passos de zoom e alternância em TrackpadRecognizer; unidades base por dp, unidades por passo e tamanho do toque tátil em Dial; tamanhos das réguas e profundidades de toque em ControlSurface; zona morta do analógico em PadAxis. Eles foram ajustados por sensação em vez de medidos, então espere ajustar a sensibilidade ao seu gosto.",
  "docs.limits.shapesTitle":
    "Nenhum traço real foi pontuado contra os limites das formas",
  "docs.limits.shapesBody":
    "MIN_SCORE e MIN_MARGIN em Shapes decidem o que é perto o suficiente e por quanto a melhor correspondência precisa superar a segunda antes de disparar. Ambos são chutes sem medição, como todas as outras constantes de sensação aqui, e são os dois números que vale ajustar se as formas dispararem fácil demais ou difícil demais.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus está arquivado e sem manutenção",
  "docs.limits.vigemArchivedBody":
    "O gamepad virtual é um driver de kernel assinado de terceiros arquivado pelo autor em novembro de 2023; ele não recebe atualizações. Continua assinado, instala e funciona hoje, e nada no Edgepad muda isso. O Edgepad não o inclui nem instala, funciona sem ele e mostra na tela do gamepad qual dos dois modos está ativo. Uma versão do Windows que deixar de aceitar o driver levaria o gamepad junto e deixaria apenas o Modo teclado.",
  "docs.limits.vigemReconnectTitle":
    "Um ViGEmBus instalado durante a sessão só é detectado ao reconectar",
  "docs.limits.vigemReconnectBody":
    "O driver é procurado uma vez por conexão e a resposta é guardada, porque o celular envia PAD_ATTACH sempre que a tela do gamepad abre e testar um driver ausente geraria uma verificação e uma linha de registro por toque. O custo é uma reconexão após uma instalação que você já está acompanhando.",
  "docs.limits.layout2xTitle":
    "Um layout de gamepad salvo na 2.x é recusado, não migrado",
  "docs.limits.layout2xBody":
    "Um layout 2.x não tem atribuições de gamepad para migrar, então migrar seria mentir; o primeiro layout embutido, agora um gamepad real, entra no lugar. As posições arrastadas são perdidas uma única vez. A chave antiga de layout único ainda é lida uma vez na atualização, então um arranjo já no formato 3.0 vira a primeira entrada da biblioteca em vez de ser descartado.",
  "docs.limits.overlayTitle": "O modo sobreposição não foi feito",
  "docs.limits.overlayBody":
    "Um modo que desenha apenas as réguas sobre o que estiver na tela, mantido ativo por um serviço em primeiro plano, está planejado e ainda não existe. No modo sobreposição nada pode ser retomado dos gestos do próprio Android, então arrastes nos cantos podem ser roubados pelo gesto do assistente ou pela barra de notificações.",
  "docs.limits.backlightTitle": "Sem régua de luz de fundo do teclado",
  "docs.limits.backlightBody":
    "Já foi pedido. O Windows não tem uma API geral para a luz de fundo do teclado de notebooks: isso passa pelo driver e utilitário de cada fabricante. A Iluminação Dinâmica do Windows cobre apenas dispositivos RGB compatíveis, e não foi verificado se o teclado de um dado notebook entra nessa lista. Deixado em aberto em vez de tentar adivinhar.",
  "docs.limits.backGestureTitle": "O gesto de voltar do Android toma parte da borda",
  "docs.limits.backGestureBody":
    "A exclusão do gesto de voltar é solicitada para cada régua, mas o Android respeita no máximo 200 dp por borda vertical e a borda inferior não pode ser reservada. Com alguns layouts, partes de uma régua vão perder para o gesto de voltar na navegação por gestos. O modo imersivo pode amenizar; não testado.",
  "docs.limits.seekingTitle": "Avançar na mídia depende do reprodutor",
  "docs.limits.seekingBody":
    "A posição da mídia é lida dos controles de transporte de mídia do sistema do Windows e o avanço usa TryChangePlaybackPositionAsync, que é ignorado onde o reprodutor não permite. Navegadores variam conforme o site.",
  "docs.limits.backgroundTabTitle":
    "Uma aba em segundo plano mantém o nome do navegador",
  "docs.limits.backgroundTabBody":
    "Apenas a aba ativa dá título à janela, então uma mídia tocando em uma aba em segundo plano é informada como o navegador. Um app empacotado é identificado pelo próprio ID.",
  "docs.limits.elevatedTitle": "SendInput não alcança janelas elevadas",
  "docs.limits.elevatedBody":
    "Uma janela elevada, um aviso de UAC ou a área de trabalho segura recusam em silêncio a entrada injetada. É o Windows protegendo esses espaços. As recusas são contadas e registradas uma vez por sessão.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe não tem assinatura de código",
  "docs.limits.unsignedExeBody":
    "O SmartScreen avisa em cada download. Aceitável para um público pequeno; é o maior ponto de desistência se algum dia o tráfego crescer.",
  "docs.limits.macAdHocTitle": "O app de Mac tem assinatura ad hoc e não é autenticado",
  "docs.limits.macAdHocBody":
    "O projeto não tem um Apple Developer ID, então o macOS recusa o app na primeira execução até você escolher Abrir Mesmo Assim, e trata cada nova versão como um app diferente, exigindo conceder de novo a permissão de controle de entrada após cada atualização. Confira o zip com SHA256SUMS.txt.",
  "docs.limits.macHardwareTitle": "O app de Mac não foi executado em um Mac real",
  "docs.limits.macHardwareBody":
    "Foi compilado e testado em testes unitários no CI. Nada que toque Bluetooth, injeção de entrada, áudio ou tela foi testado em hardware real, e ele ainda não tem Tocando agora, leitura de nível nem gamepad virtual.",
  "docs.limits.linuxHardwareTitle":
    "O app de Linux não foi visto funcionando em um notebook Linux",
  "docs.limits.linuxHardwareBody":
    "O app é compilado e passa em testes unitários no CI. Nada que toque BlueZ, uinput, servidor de som, bandeja ou sobreposição de anotação foi visto funcionando em um notebook Linux. Os atalhos por trás de Visão de Tarefas, mostrar área de trabalho, pesquisar, notificações e troca de áreas de trabalho são escolhidos para GNOME e KDE e foram escritos de memória; qualquer outro ambiente os descarta, e no Wayland anotar é por melhor esforço porque o compositor pode ignorar o pedido de manter a sobreposição sempre no topo. docs/LINUX.md lista todos os itens não verificados.",
  "docs.limits.artifactSizesTitle": "Tamanho dos arquivos",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe tem cerca de 58,5 MB como arquivo único compactado, ante cerca de 143 MB descompactado. Edgepad.apk tem cerca de 2,3 MB com R8 desligado, a maior parte da biblioteca padrão do Kotlin. São pontos para melhorar, não defeitos.",
  "docs.limits.notGoalsTitle": "Não são objetivos",
  "docs.limits.notGoalsBody":
    "Sem conta, sem servidor, sem telemetria e sem implantação web: o Edgepad é distribuído como apps nativos pelo GitHub Releases e não há nada para hospedar. A conexão Bluetooth padrão não alcança outro cômodo nem a internet, e nem pretende; a conexão Wi-Fi opcional fica na rede local.",
} satisfies Record<keyof typeof en, string>;

export default limits;
