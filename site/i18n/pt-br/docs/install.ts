import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Comece por aqui",
  "docs.install.title": "Baixar e instalar",
  "docs.install.lede":
    "As duas metades vêm da mesma versão, {version}. Os links abaixo vão direto para cada arquivo; [todos os downloads](allDownloads) estão na página da versão no GitHub. Instale sempre as duas da mesma versão: as duas se recusam na verificação inicial quando as versões diferem, e cada uma diz qual delas é a mais antiga.",
  "docs.install.testingNoteLabel": "Em teste",
  "docs.install.testingNoteP1":
    "**O Mac e o Linux ainda estão em teste. Use por sua conta e risco.**",
  "docs.install.testingNoteP2":
    "O app para Windows é o que foi executado em um notebook de verdade. O app para Mac foi compilado e testado com testes unitários na CI, e o app para Linux ainda não foi visto funcionando em um notebook Linux. Espere imperfeições, e conte o que encontrar.",
  "docs.install.tabPhone": "Celular",
  "docs.install.windowsVersionBadge": "Windows 10 versão 2004 ou posterior",
  "docs.install.windowsArchBadge": "64 bits",
  "docs.install.windowsStep1":
    "Baixe {file}. É um único arquivo autossuficiente; nada mais precisa ser instalado, e o notebook não precisa do .NET.",
  "docs.install.windowsStep1Setup":
    "Baixe {file} e execute: ele instala o Edgepad na sua conta, sem direitos de administrador e sem precisar do .NET. Para usar sem instalar, baixe {portable}: o mesmo aplicativo em um único arquivo portátil.",
  "docs.install.windowsStep2":
    "Execute-o. Ele não tem assinatura de código, então o SmartScreen pergunta primeiro: escolha **Mais informações** e depois **Executar assim mesmo**.",
  "docs.install.windowsStep3":
    "Ele fica na bandeja do sistema. O menu, de cima para baixo: se um celular está conectado, **Atualização disponível** quando há uma, uma linha para qualquer coisa que precise da sua atenção (como **Permitir pelo Firewall do Windows…**), depois **Conexões Wi-Fi e USB**, **Compartilhar área de transferência**, **Iniciar com o Windows**, **Macros…**, **Segurança…**, **Documentação**, **Abrir registro** e **Sair do Edgepad**. Ele também tem **Enviar um arquivo**, **Histórico da área de transferência**, **Integrações…** e **Reiniciar como administrador**, que deixa a entrada alcançar janelas elevadas.",
  "docs.install.windowsUpdateP":
    "O app se atualiza no local: ele confere a lista assinada de hashes de arquivos da versão e depois se substitui. Executar à mão um {file} mais novo pede que a cópia em execução saia e toma o lugar dela. Iniciar a mesma versão duas vezes mostra “O Edgepad já está em execução” e a segunda cópia sai.",
  "docs.install.vigemNoteLabel": "Opcional: ViGEmBus, para o gamepad",
  "docs.install.vigemNoteP1":
    "O gamepad funciona sem ele. Cada controle pode ser atribuído a uma tecla do teclado, e é isso que o gamepad envia quando o notebook não tem um driver de gamepad, que é o estado da maioria dos notebooks.",
  "docs.install.vigemNoteP2":
    "Instale o {vigemBus} e o Edgepad conecta um gamepad Xbox virtual de verdade ao Windows. Jogos que só aceitavam um gamepad passam a poder ser jogados pelo celular, e um analógico é um analógico em vez de quatro teclas: os analógicos e os gatilhos levam toda a faixa analógica. É um driver de kernel assinado de terceiros, instalado por você e não pelo Edgepad.",
  "docs.install.vigemNoteP3":
    "Você nunca precisa adivinhar em qual dos dois está. O notebook responde a cada pedido do gamepad com um token `PAD_STATUS`, e a tela do gamepad diz *Modo teclado* e qual dos três motivos foi, em vez de ficar silenciosamente morta. Um ViGEmBus instalado com o Edgepad em execução é percebido na próxima reconexão.",
  "docs.install.macVersionBadge": "macOS 13 ou posterior",
  "docs.install.macArchBadge": "Apple Silicon e Intel",
  "docs.install.macStep1":
    "Baixe {file}, que contém o `Edgepad.app`. Mova-o para Aplicativos e abra.",
  "docs.install.macStep2":
    "Ele não é notarizado, então o macOS o recusa no começo: escolha **Abrir mesmo assim** em Ajustes do Sistema > Privacidade e Segurança.",
  "docs.install.macStep3":
    "Ele fica na barra de menus. Permita o Bluetooth quando for pedido, depois escolha **Permitir que o Edgepad controle este Mac…** no menu dele para abrir o painel de controle de entrada (Acessibilidade, chamado de Device Control e Data Access a partir do macOS 27). Sem isso, o macOS descarta silenciosamente cada movimento de ponteiro e cada tecla que o app envia.",
  "docs.install.macStep4":
    "**Abrir ao iniciar sessão** no mesmo menu o mantém em execução. Se a entrada ainda não fizer nada depois de você conceder a permissão, saia do Edgepad pela barra de menus e abra de novo.",
  "docs.install.macAfterUpdateLabel": "Depois de uma atualização",
  "docs.install.macAfterUpdateNote":
    "A assinatura é ad hoc, então o macOS trata cada nova versão como um app diferente e a permissão de entrada precisa ser concedida de novo depois de uma atualização.",
  "docs.install.macTestingNote":
    "O app para Mac foi compilado e testado com testes unitários na CI, mas ainda não foi executado em um Mac de verdade, e ele não tem gamepad virtual. Ele mostra o Tocando agora e a posição para o app Música e o Spotify. Ele oferece conexões Wi-Fi; USB não é suportado nele. O README lista o que é diferente.",
  "docs.install.linuxBadge": "Linux de 64 bits com BlueZ",
  "docs.install.linuxStep1": "Baixe {file} e confira com {sums}.",
  "docs.install.linuxStep1WithArm":
    "Baixe {file} (ou, em uma máquina ARM, {armFile}) e confira com {sums}.",
  "docs.install.linuxStep2":
    "Extraia e execute o instalador como root (comandos abaixo).",
  "docs.install.linuxStep3":
    "Saia da sessão e entre de novo uma vez para que sua sessão tenha acesso a `/dev/uinput`, depois inicie o Edgepad pelo lançador ou execute `edgepad`.",
  "docs.install.linuxCodeTitle": "Instalar no Linux",
  "docs.install.linuxCodeCaption":
    "Depois saia da sessão e entre de novo uma vez. sudo ./install.sh /opt/edgepad instala sob outro prefixo, e sudo ./install.sh --uninstall o remove.",
  "docs.install.linuxInstallerLabel": "O que o instalador faz",
  "docs.install.linuxInstallerP1":
    "O `install.sh` só copia arquivos e carrega um módulo; ele não baixa nada. Ele coloca o `edgepad` em `/usr/local/bin`, a entrada do lançador e o ícone em `/usr/local/share`, uma regra udev em `/etc/udev/rules.d` e o `uinput` em `/etc/modules-load.d`, e depois executa `modprobe uinput`. O `--uninstall` remove tudo isso e deixa suas configurações em `~/.config/edgepad`.",
  "docs.install.linuxInstallerP2":
    "O app é um único arquivo autossuficiente, então o .NET não precisa ser instalado. Ele precisa do BlueZ para o Bluetooth, de `wpctl` (PipeWire) ou `pactl` para a régua de volume, do systemd-logind para Bloquear e o brilho, e do `xdg-open` para macros que abrem um arquivo, uma pasta ou um endereço web e para Abrir registro e Documentação. O `wl-copy` no Wayland ou o `xclip` no X11 é opcional, para digitar texto que não seja ASCII puro. O GNOME precisa da extensão AppIndicator para mostrar o ícone na bandeja.",
  "docs.install.linuxTestingNote":
    "No Wayland, o Anotar roda sob o XWayland e o compositor pode ignorar o pedido dele de ficar sempre por cima, então não há garantia: o celular só mostra o bloco Anotar quando ele pode funcionar. Os atalhos para Visão de Tarefas, mostrar a área de trabalho, busca, notificações e trocar de área de trabalho variam conforme o ambiente; as tabelas do GNOME e do KDE foram escritas de memória e não foram verificadas, e em qualquer outro ambiente essas ações não fazem nada. O `docs/LINUX.md` no repositório lista tudo o que ainda não foi visto funcionando.",
  "docs.install.phoneVersionBadge": "Android 10 ou posterior",
  "docs.install.phoneStep1":
    "Baixe {file} no celular e abra. Se o navegador avisar que esse tipo de arquivo pode prejudicar seu dispositivo, toque em **Baixar mesmo assim**.",
  "docs.install.phoneStep2":
    "Se o Android disser que o navegador (ou o Files) não pode instalar apps, toque em **Configurações** e permita que ele instale apps desconhecidos, depois volte. Se o Play Protect perguntar, escolha **Instalar mesmo assim**. Os avisos exatos variam conforme a versão do Android e o fabricante.",
  "docs.install.phoneStep3":
    "Na primeira execução, permita a permissão **Dispositivos por perto**. O Edgepad a usa para ver os notebooks já pareados por Bluetooth e, se você ativar as Conexões Wi-Fi e USB, para encontrar notebooks na sua rede.",
  "docs.install.phoneStep4":
    "Versões posteriores se instalam por cima desta e mantêm suas configurações. O celular publica um aviso e oferece **Depois** e **Ignorar esta versão**; **Configurações > Sobre e atualizações** e a linha **Atualização disponível** do notebook também avisam. Atualize as duas metades juntas.",
  "docs.install.pairingHeading": "Pareamento e primeira conexão",
  "docs.install.pairingStep1":
    "Para o Bluetooth, pareie o celular com o notebook uma vez nas configurações do próprio notebook: no Windows, **Configurações > Bluetooth e dispositivos**; no macOS, **Ajustes do Sistema > Bluetooth**; ou nas configurações de Bluetooth do seu ambiente Linux. Confirme o código dos dois lados quando o sistema mostrar. O Edgepad não acrescenta nada a essa etapa. O Wi-Fi e o USB usam o próprio código de pareamento de uso único (veja abaixo).",
  "docs.install.pairingStep2":
    "Mantenha o Edgepad em execução na bandeja do notebook ou, em um Mac, na barra de menus. Ele já precisa estar em execução antes de o celular tentar se conectar: não há descoberta nem nova tentativa do lado do notebook.",
  "docs.install.pairingStep3":
    "Abra o Edgepad no celular e toque no notebook. Na primeira vez, o notebook pergunta **Confiar em NAME?** (NAME é o celular); escolha **Confiar** ali. Todo celular pareado é perguntado uma vez, e cada um em que você confia fica lembrado. Para esquecer celulares, abra **Segurança…** no menu da bandeja ou da barra de menus: ele lista os celulares confiáveis, cada um com **Esquecer**, e tem **Esquecer tudo…**. Um celular controla o notebook por vez: um celular confiável que se conecta assume o lugar do conectado, e o celular que ele substituiu fica recusado por 30 segundos antes de poder se reconectar com Tentar de novo.",
  "docs.install.pairingStep4":
    "O celular lembra o notebook e se reconecta quando o app abre. Se o vínculo cair depois de uma verificação inicial concluída, o celular tenta de novo até dez vezes, com dois segundos de intervalo, e avisa; um botão **Parar de tentar** encerra antes. Desconectar de propósito não tenta de novo. O celular fica conectado a cada notebook que você conectar, e você escolhe qual controla; com Manter conectado ativo, uma notificação segura o vínculo e continua tentando com “Reconectando a NAME…”, enquanto o Edgepad está minimizado. Compartilhar área de transferência começa desligado e Manter conectado começa ligado; os dois aparecem na primeira execução.",
  "docs.install.wifiHeading": "Conexões Wi-Fi e USB",
  "docs.install.wifiIntro":
    "Opcional, desligado até você ativar. O Wi-Fi e o USB foram testados com um celular Android e um notebook Windows, não com um Mac nem um notebook Linux, então espere imperfeições neles.",
  "docs.install.wifiStep1":
    "No notebook, ative **Conexões Wi-Fi e USB** no menu da bandeja (em um Mac, **Conexões Wi-Fi**; USB não é suportado nele). Na primeira execução o notebook pergunta **Deixar os celulares encontrarem este notebook?**: escolha **Permitir**.",
  "docs.install.wifiStep2":
    "No Windows, permita o aviso do firewall, ou escolha **Permitir pelo Firewall do Windows…** no menu uma vez. O Edgepad escuta na porta 47321.",
  "docs.install.wifiStep3":
    "Para o Wi-Fi, coloque os dois na mesma rede. Para o USB, conecte o cabo e ative o **Tethering USB** no celular. Depois abra o Edgepad no celular, escolha o notebook em Dispositivos e permita **Dispositivos por perto** se for pedido. Se o notebook não estiver na lista, use **Adicionar por endereço** e digite o endereço dele (`192.168.1.20`, ou com uma porta se não for 47321).",
  "docs.install.wifiStep4":
    "O celular mostra um código de pareamento de seis dígitos. Digite-o na janela de pareamento do notebook (“Digite o código de pareamento mostrado no celular:”) antes que ele expire. No Windows a janela tem uma caixa por dígito, e colar preenche todas. Depois toque em **Sim, pareado** no celular se o notebook disse que o código conferiu. Depois disso o notebook fica lembrado.",
  "docs.install.wifiStep5":
    "Ou pule o código: escolha **Parear um celular** no notebook, que mostra um código QR por dois minutos, e escaneie-o em **Dispositivos › Escanear QR** no celular. Cada código QR pareia uma vez.",
} satisfies Record<keyof typeof en, string>;

export default install;
