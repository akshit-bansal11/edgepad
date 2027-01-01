<h1 align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="../../assets/brand/edgepad/edgepad-wordmark-dark.svg"><img src="../../assets/brand/edgepad/edgepad-wordmark-light.svg" width="360" alt="Edgepad"></picture></h1>

<p align="center">Transforme um celular Android em touchpad, controle de mídia e painel de controle para um notebook Windows, Mac ou Linux, por Bluetooth, ou por Wi-Fi ou USB se você preferir.</p>

<p align="center">
<a href="https://github.com/akshit-bansal11/edgepad/actions/workflows/ci.yml"><img src="https://github.com/akshit-bansal11/edgepad/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
<a href="https://github.com/akshit-bansal11/edgepad/releases/latest"><img src="https://img.shields.io/github/v/release/akshit-bansal11/edgepad" alt="Versão mais recente"></a>
<a href="https://github.com/akshit-bansal11/edgepad/releases"><img src="https://img.shields.io/github/downloads/akshit-bansal11/edgepad/total" alt="Total de downloads"></a>
<a href="https://github.com/akshit-bansal11/edgepad/stargazers"><img src="https://img.shields.io/github/stars/akshit-bansal11/edgepad?style=flat" alt="Estrelas"></a>
<a href="../../LICENSE"><img src="https://img.shields.io/github/license/akshit-bansal11/edgepad" alt="Licença"></a>
<a href="https://github.com/akshit-bansal11/edgepad/commits/main"><img src="https://img.shields.io/github/last-commit/akshit-bansal11/edgepad" alt="Último commit"></a>
<img src="https://img.shields.io/badge/platforms-Android%20%C2%B7%20Windows%20%C2%B7%20macOS%20%C2%B7%20Linux-informational" alt="Plataformas: Android, Windows, macOS, Linux">
<a href="https://getedgepad.com/docs"><img src="https://img.shields.io/badge/docs-getedgepad.com-black" alt="Documentação"></a>
<a href="https://discord.gg/3TmAEYzX5"><img src="https://img.shields.io/badge/Discord-Join%20our%20server-5865F2?logo=discord&logoColor=white" alt="Entre no nosso Discord"></a>
</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.ar.md">العربية</a> · <a href="README.de.md">Deutsch</a> · <a href="README.es.md">Español</a> · <a href="README.fr.md">Français</a> · <a href="README.hi.md">हिन्दी</a> · <a href="README.it.md">Italiano</a> · <a href="README.ja.md">日本語</a> · <a href="README.ko.md">한국어</a> · <a href="README.nl.md">Nederlands</a> · <a href="README.pl.md">Polski</a> · <a href="README.pt-BR.md">Português (Brasil)</a> · <a href="README.ru.md">Русский</a> · <a href="README.tr.md">Türkçe</a> · <a href="README.zh-CN.md">简体中文</a></p>

<p align="center">Traduzido com ajuda de IA. O README em inglês é o mais atualizado, e correções são bem-vindas: veja <a href="../../CONTRIBUTING.md">CONTRIBUTING.md</a>.</p>

<p align="center"><a href="https://getedgepad.com/#demo"><img src="../../assets/demo-poster.jpg" width="880" alt="Demonstração do Edgepad: um celular como touchpad, réguas e controles para um notebook. Assista no site."></a></p>

## Por que o Edgepad

Ele foi feito para quando o notebook está do outro lado do cômodo em vez de na sua frente: ligado na TV, apoiado em uma mesa onde você não está sentado ou longe do alcance do receptor do mouse. As alternativas são um app de controle remoto que só manda teclas de mídia ou um app de acesso remoto que pede conta e passagem pela rede só para mudar o volume. O Edgepad não é nenhum dos dois: ele pode mostrar a tela do notebook no celular quando você pede, e todo o resto funciona sem isso. O celular e o notebook se pareiam uma vez, como um fone de ouvido, e depois conversam diretamente: sem conta, sem serviço intermediário e, por Bluetooth, sem Wi-Fi nenhum. A limitação é a do próprio Bluetooth: os dois lados precisam ter Bluetooth, e o alcance é curto. As conexões por Wi-Fi e USB são opcionais, ficam desativadas até você ligar e usam um código de uso único. Telas e câmeras precisam de uma delas.

> [!WARNING]
> **Mac e Linux ainda estão em testes. Use por sua conta e risco.** O app do Windows é o que já foi rodado em um notebook de verdade; o app do Mac foi compilado e passou nos testes unitários no CI, e o app do Linux ainda não foi visto funcionando em um notebook Linux. Espere pequenos problemas e relate o que encontrar.

## Recursos

- **A superfície de controle:** Réguas de canto · Touchpad e gestos · Mídia · Estado em tempo real
- **Controles:** Teclado e Digitar texto · Gamepad · Macros · Anotar e assinar · Capturar
- **Compartilhamento:** Área de transferência compartilhada · Histórico da área de transferência · Compartilhar > Edgepad · Enviar arquivos · Atualização no próprio app
- **Apresentação e mobilidade:** Apresentador e ponteiro laser · Air mouse · Réguas flutuantes · Perfis de apps · Dois gamepads
- **Telas e câmeras:** Tela do notebook no celular · Tela do celular no notebook · Celular como webcam · Câmera do notebook no celular
- **No celular:** Estatísticas · Sobreposições do touchpad · Energia · Bloco nas Configurações rápidas · Notificações do notebook
- **Para desenvolvedores (opcional, desativado até conectar):** Tela de desenvolvedor
- **E mais:** 15 idiomas · O que o Edgepad usa · Níveis de segurança · Claro ou escuro, retrato ou paisagem

<details>
<summary><b>Todos os recursos</b></summary>

**A superfície de controle**

- **Réguas de canto.** Cada canto traz uma régua que acompanha a borda da tela: volume, brilho, avanço da mídia, zoom, alternar apps, taxa de atualização, rolagem, áreas de trabalho virtuais, abas do navegador ou a régua Dispositivos. Com cantos divididos, cada canto ganha duas réguas.
- **Touchpad e gestos.** Um dedo move o ponteiro e clica, dois rolam e dão zoom com pinça, três e quatro dedos executam as ações que você escolher. Segure um dedo parado para arrastar; segure dois dedos parados e desenhe uma forma para rodar uma ação ou uma macro.
- **Mídia.** A faixa, o app que está tocando e o ponto atual da reprodução, com anterior, tocar/pausar e próxima.
- **Estado em tempo real.** As réguas mostram o volume, o mudo, o brilho e a posição de reprodução reais do notebook.

**Controles**

- **Teclado e Digitar texto.** Um teclado completo na tela e um campo Digitar texto (pelo teclado ou direto por um botão na superfície) que envia texto digitado, ditado ou colado para o notebook.
- **Gamepad.** Um gamepad virtual do Xbox com analógicos e gatilhos onde houver driver, ou teclas onde não houver; você monta layouts e salva um por jogo.
- **Macros.** Botões que abrem um programa, arquivo, pasta ou endereço da web no notebook.
- **Anotar e assinar.** O celular funciona como uma caneta absoluta na tela do notebook ou como bloco de assinatura.
- **Capturar.** Captura de região, tela inteira e gravação de tela, com opção de salvar no celular.

**Telas e câmeras** (por Wi-Fi ou USB)

- **A tela do notebook no celular.** Veja e toque, de um notebook Windows ou Mac, ou Linux em X11. Um notebook bloqueado nunca é mostrado.
- **A tela do celular em um notebook Windows.** O Android pergunta toda vez. O controle pelo notebook fica desativado até você ligar.
- **O celular como webcam** (Windows 10 e 11). Escolha Edgepad Camera no Zoom, Meet, Teams ou OBS. O app Câmera do Windows só a mostra no Windows 11.
- **A câmera do notebook Windows no celular.** Desativada até você permitir no notebook.

**Compartilhamento**

- **Área de transferência compartilhada.** Textos e imagens copiados no notebook chegam ao celular; o que você copia no celular é enviado quando você volta para o Edgepad.
- **Histórico da área de transferência.** Controles > Área de transferência lista as últimas cópias do notebook e do celular; toque em uma para enviar de novo. No Windows, Win+Alt+V abre o mesmo histórico em um painel.
- **Compartilhar > Edgepad.** Envie um texto ou uma imagem de qualquer app do Android, depois de uma tela de confirmação que mostra o nome do notebook.
- **Enviar arquivos.** Envie um ou vários arquivos, ou uma pasta inteira, em qualquer direção: Controles > Enviar um arquivo no celular, ou o item na bandeja ou na barra de menus no notebook. Sem limite de tamanho por Wi-Fi e USB, 2 GB por Bluetooth. Conferido por SHA-256, e transferências interrompidas são retomadas.
- **Atualização no próprio app.** Os apps do celular e do notebook se atualizam a partir de uma versão assinada. Veja [docs/UPDATES.md](../UPDATES.md).

**Apresentação e mobilidade**

- **Apresentador e ponteiro laser.** Próximo slide e slide anterior, teclas de volume passando os slides e um ponto laser desenhado no notebook que não deixa rastro.
- **Air mouse.** Incline o celular para mover o ponteiro enquanto um dedo repousa no touchpad.
- **Réguas flutuantes.** As réguas sobre outros apps, usando a permissão do Android para exibir sobre outros apps.
- **Perfis de apps.** Réguas e gestos mudam conforme o app em foco no notebook. Ativado por padrão. Windows, Mac e Linux em X11.
- **Dois gamepads** (Windows e Linux). Um segundo celular confiável vira um segundo gamepad e nada mais. Desativado por padrão.

**No celular**

- **Estatísticas.** Controles > Estatísticas mostra uma página para cada notebook e para o celular, com um botão Testar velocidade ao lado das velocidades de rede.
- **Sobreposições do touchpad.** Relógio, sistema e rede desenhados atrás do touchpad.
- **Energia.** Bloqueie, suspenda, hiberne, reinicie ou desligue o notebook pelo popup Controles. Reiniciar e desligar aguardam 60 segundos, com opção de cancelar no celular ou no notebook. Cada notebook mostra apenas o que consegue fazer.
- **Bloco nas Configurações rápidas** e botões de tocar/pausar e volume na notificação de conexão ativa.
- **Notificações do notebook.** De um notebook com Windows ou Linux. Desativado por padrão.

**Para desenvolvedores (opcional, desativado até conectar)**

- **Tela de desenvolvedor.** Limites, gastos e sessões do Claude Code, Codex, Gemini CLI e OpenCode, com aprovações respondidas pelo celular. Veja [Recursos opcionais](#recursos-opcionais).

**E mais**

- **15 idiomas** no celular e no app do Windows; os apps do Mac e do Linux seguem o idioma do sistema em 14 idiomas.
- **O que o Edgepad usa.** Uma página que lista todas as permissões e todos os destinos de rede, acessível na primeira abertura do celular e em Configurações > Sobre e atualizações.
- **Níveis de segurança.** Confie no celular uma vez, ou adicione um PIN de seis dígitos uma vez por celular ou a cada conexão.
- **Claro ou escuro, retrato ou paisagem,** e um guia de primeiro uso.

Os detalhes de cada recurso estão no [guia do usuário](../USER-GUIDE.md).

</details>

<details>
<summary><b>Setup do desenvolvedor</b></summary>

A mesa onde o Edgepad é desenvolvido. O celular fica apoiado no encaixe do teclado com o volume, a faixa tocando, a carga do notebook, a velocidade da rede e os limites de uso de IA em uma só tela.

<p align="center">
<img src="../../site/public/setup-desk.jpg" width="100%" alt="Uma mesa escura com monitor, notebook, teclado e mouse. Um celular rodando o Edgepad está apoiado no encaixe acima do teclado.">
<img src="../../site/public/setup-phone.jpg" width="40%" alt="O celular de perto, mostrando as réguas de canto do Edgepad, relógio, anéis de uso, velocidade da rede, anéis de CPU e memória e botões de mídia.">
<img src="../../site/public/setup-screen.jpg" width="59%" alt="Captura da mesma tela do Edgepad: volume 35, réguas de zoom, apps e abas nos cantos e uma música tocando no centro.">
</p>

</details>

## Provas

**▶ [Canal WINchester: "MEU CELULAR AGORA CONTROLA TUDO NO MEU PC!"](https://www.youtube.com/watch?v=WMgWtFNndXM)** (YouTube, em português)

> For years I looked for a way to sync the clipboard between my phone and my laptop over Bluetooth, and never found one I was happy with — until Edgepad. It treats the Bluetooth link as a first-class part of the product, and the features built on top of it are inventive, genuinely useful, and put together in a way that feels coherent and looks good. It went far beyond what I expected.
>
> ★★★★★ 5/5 — [@HaujetZhao](https://github.com/HaujetZhao), a daily user ([source](https://github.com/akshit-bansal11/edgepad/issues/63#issuecomment-6854915197))

> Thanks, this is a good app. My laptop keyboard died and this is now the only way I can use my PC, so I'm in it every day. I was going to make my own app for copying between my phone and PC. Luckily I don't have to. You are way better than Unified Remote.
>
> — Nitesh ([@nitesh28688](https://github.com/nitesh28688)), a daily user

Medido em 24 de dezembro de 2026 com um Samsung Galaxy M42 5G (Android 13) e um notebook com Windows 11, versão de teste 5.6.1, telefone no Wi-Fi de 2,4 GHz.

| | USB | Wi-Fi | Bluetooth |
| --- | --- | --- | --- |
| Tempo de resposta de ida e volta, mediana (faixa) | 7 ms (6-7) | ~11 ms (5-27) | 33 ms (29-44) |
| Reconexão após um toque | menos de 0,5 s | menos de 0,5 s | cerca de 0,5 s |

O app do telefone abre em cerca de 0,22 s e usou 51-65 MB de memória enquanto conectado. Um telefone e um notebook, então os seus números serão diferentes.

**Em destaque em:** [Aura++](https://auraplusplus.com/projects/edgepad) · [ScrollLaunch](https://www.scrolllaunch.com/products/edgepad?ref=badge)

## Instalação

Baixe os dois apps na [versão mais recente](https://github.com/akshit-bansal11/edgepad/releases/latest), em **Assets**. Cada arquivo leva o nome da sua versão. **Instale o app do celular e o app do notebook da mesma versão:** os dois se recusam na verificação inicial quando as versões do protocolo são diferentes, e avisam o motivo.

| Onde | Requisitos | Download | Observação |
| --- | --- | --- | --- |
| Celular | Android 10 ou posterior | `Edgepad-<version>.apk` | Permita instalar desta fonte. Versões futuras instalam por cima, e o próprio app pode baixá-las. |
| Notebook Windows | Windows 10 versão 2004 ou posterior, 64 bits | `Edgepad-<version>-setup.exe` | Instalador, sem direitos de administrador. `Edgepad-<version>.exe` é o mesmo aplicativo em um único arquivo portátil. Não tem assinatura de código, então o SmartScreen pergunta: **Mais informações** e depois **Executar assim mesmo**. |
| Notebook Mac | macOS 13 ou posterior | `Edgepad-<version>-mac.zip` | Apple Silicon e Intel. Assinatura ad hoc, sem notarização: **Abrir Mesmo Assim** em Ajustes do Sistema. Em testes. |
| Notebook Linux | 64 bits, BlueZ, systemd-logind | `Edgepad-<version>-linux-x64.tar.gz`, ou `-linux-arm64.tar.gz` em um notebook ARM | Execute `install.sh` como root e depois encerre e inicie sua sessão uma vez. Em testes; a versão arm64 ainda não foi executada em um aparelho. |

As versões também trazem `SHA256SUMS.txt`, e `gh attestation verify <file> --repo akshit-bansal11/edgepad` confirma que o arquivo foi gerado pelo workflow de release deste repositório. O GitHub documenta esse tipo de atestação como proveniência SLSA Build Level 2; o workflow de release verifica antes de publicar. Os passos completos de cada plataforma, o driver opcional de gamepad ViGEmBus e os requisitos do Linux estão no [guia do usuário](../USER-GUIDE.md#install).

## Política de assinatura de código

As versões para Windows ainda não são assinadas. O Edgepad está solicitando à SignPath Foundation um certificado gratuito.

[Política de assinatura de código](../CODE-SIGNING.md): o que será assinado, quem aprova e como relatar um problema.

## Início rápido

1. Instale o app do celular e um app do notebook da mesma versão (acima) e abra o app do notebook. Ele fica na bandeja do sistema ou, no Mac, na barra de menus.
2. Pareie o celular com o notebook uma vez nas configurações de Bluetooth do notebook e confirme o código nos dois lados.
3. Abra o Edgepad no celular e toque no notebook.
4. Na primeira vez, o notebook pergunta **Confiar neste celular?**. Escolha **Confiar** lá.
5. Use os cantos e o touchpad. O celular lembra do notebook e se reconecta quando o app abre.

Mais detalhes sobre conexão, Wi-Fi e USB, e o que fazer quando o notebook ignora o celular estão no [guia do usuário](../USER-GUIDE.md).

<details>
<summary><b>Como funciona</b></summary>

O celular reconhece gestos e envia pequenos quadros semânticos (mover o ponteiro, pressionar um botão, executar a ação 3, ajustar o controle 0 para 55). O notebook mantém a tabela do que cada ação faz, executa usando as APIs da própria plataforma e devolve o estado atualizado para que as réguas mostrem valores reais. A conexão padrão é Bluetooth Classic RFCOMM entre dois aparelhos já pareados; a conexão opcional por Wi-Fi ou USB é criptografada e começa com um código de pareamento de uso único.

```mermaid
flowchart LR
  subgraph Phone["Android phone app"]
    Surface["Control surface: gestures, dials, keyboard, gamepad"]
    Link["LaptopLink: reader and writer threads"]
    Surface --> Link
  end

  Link <-->|"Bluetooth RFCOMM, default"| Server
  Link <-.->|"Wi-Fi or USB, encrypted, after a one-time pairing code"| Server

  subgraph Laptop["Laptop app"]
    Server["Session: frame codec and dispatcher"]
    Server --> Parts["Input injection, media, volume and brightness, clipboard, macros, capture"]
    Core["Shared core, C#: protocol, handshake, trust and PIN, dispatcher, macros, strokes"]
  end

  Win["Windows app: WinForms tray, SendInput, Core Audio, ViGEmBus"] --> Core
  Lin["Linux app: Avalonia tray, BlueZ, uinput"] --> Core
  Mac["Mac app in Swift: AppKit menu bar, IOBluetooth, CGEvent, its own copy of the core"]
  Server -.- Win
  Server -.- Lin
  Server -.- Mac
```

Um primeiro pareamento e conexão por Bluetooth. A confiança vem antes do PIN, e a etapa do PIN só roda quando o nível de segurança do notebook exige.

```mermaid
sequenceDiagram
  actor Owner
  participant Phone as Phone app
  participant Laptop as Laptop app

  Owner->>Phone: Pair once in the laptop's Bluetooth settings
  Phone->>Laptop: Connect over RFCOMM, paired devices only
  Phone->>Laptop: HELLO with magic EDGP and protocol version
  Laptop->>Laptop: Version check and lock-out check
  alt version differs
    Laptop-->>Phone: HELLO_ACK with the laptop's version, then close
  else same version
    Laptop->>Owner: Trust this phone?
    Owner->>Laptop: Trust
    opt security level 2 first time, or level 3 every connection
      Laptop->>Phone: PIN_REQUEST with attempts left
      Phone->>Laptop: PIN_ANSWER with six digits
    end
    Laptop-->>Phone: HELLO_ACK
    Laptop-->>Phone: STATE snapshot: volume, microphone, brightness, media
  end
  Phone->>Laptop: MOVE, SCROLL, ACTION, KEY and other frames
  Laptop-->>Phone: STATE changes as they happen
```

Leia mais: [docs/ARCHITECTURE.md](../ARCHITECTURE.md) sobre os apps, suas threads e o modelo de confiança, [docs/PROTOCOL.md](../PROTOCOL.md) sobre o formato na rede e a [documentação online](https://getedgepad.com/docs).

</details>

<a id="recursos-opcionais"></a>

<details>
<summary><b>Recursos opcionais</b></summary>

O Edgepad faz tudo acima sem nada disso. Esses recursos ficam aqui se você quiser, e cada um começa desativado até você ligar. No app do notebook, abra o menu e escolha **Integrações…**. Nada é presumido como instalado.

- **Sobreposições do touchpad.** Relógio, números do sistema e rede (e uso de IA, depois que o Claude Code ou o Codex estiver conectado), desenhados atrás do touchpad. Mova tudo no editor de layout.
- **Estatísticas.** Processador, memória, discos e rede do notebook, em Controles > Estatísticas no celular. Ative Estatísticas do sistema na janela Integrações.

Para desenvolvedores, há também uma tela de desenvolvedor. Ela nunca aparece nos Controles do celular até você conectar uma ferramenta de IA no notebook, e você pode ocultar qualquer bloco dos Controles com **Editar**.

- **Ferramentas de IA.** Claude Code, Codex, Gemini CLI e OpenCode. Aprove pedidos pelo celular e veja as sessões. Limites de uso aparecem só para Claude Code e Codex. Precisa do Claude Code, Codex 0.159 ou mais recente, Gemini CLI ou OpenCode. Não precisa instalar mais nada: os hooks executam o próprio app do Edgepad, e o app lê os gastos do Claude nos próprios transcripts do Claude Code.

O que sai do notebook:

- O teste de velocidade, só quando você toca em Testar velocidade na página Estatísticas do celular.
- A verificação de atualizações: o app do notebook pergunta ao github.com qual é a versão mais nova ao iniciar e depois uma vez por dia, a menos que você desligue **Verificar atualizações diariamente**. A atualização que você escolher é baixada de lá.
- Para uma macro que abre um endereço web, o notebook busca na internet o ícone desse site.
- Nada mais. Não existe servidor nem telemetria. Cada destino está listado em [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md).

O que o notebook lê localmente:

- Transcripts do Claude Code, para contar tokens.
- Arquivos `sessions` do Codex, para estado, tokens e limites. O arquivo `auth.json` do Codex nunca é aberto.

Os valores em dólar são estimativas pelos preços de tabela da API, e as telas avisam isso. Um modelo sem preço publicado mostra “pelo menos”.

O Codex precisa confiar no plugin do Edgepad para que as aprovações funcionem. Isso é um passo dentro do Codex, não no Edgepad. Na CLI do Codex, digite `/hooks` e confie no Edgepad. No app desktop do Codex, vá em Settings > Hooks > Review hooks. A janela Integrações aguarda até o primeiro evento chegar.

Abra a janela Integrações pelo ícone na bandeja > **Integrações…** no Windows e no Linux, ou pelo ícone na barra de menus > **Integrações…** no macOS. O bloco IA só aparece nos Controles do celular depois que você conecta alguma ferramenta aqui.

Conectar o Claude Code:

1. Instale o Claude Code neste computador, se ainda não tiver: https://claude.com/claude-code
2. Clique em **Conectar**. O Edgepad adiciona o plugin dele ao Claude Code.
3. Reinicie as sessões abertas do Claude Code ou digite `/reload-plugins` nelas.
4. No celular, ative Configurações › Modo desenvolvedor e abra Controles › Desenvolvedor.

Conectar o Codex:

1. Instale o Codex neste computador, se ainda não tiver: https://developers.openai.com/codex
2. Clique em **Conectar**. O Edgepad adiciona o plugin dele ao Codex.
3. No Codex, digite `/hooks` e confie no Edgepad. No app do Codex: Settings > Hooks > Review hooks.
4. No celular, ative Configurações › Modo desenvolvedor e abra Controles › Desenvolvedor. Ele aparece assim que o Codex envia o primeiro evento.

Depois de uma atualização do Edgepad que altere os hooks do plugin, o Codex os ignora até você confiar neles de novo. O Edgepad mostra uma notificação quando isso acontece: digite `/hooks` no Codex e confie no Edgepad novamente.

Conectar o Gemini CLI:

1. Instale o Gemini CLI neste computador, se ainda não tiver.
2. Clique em **Conectar**. O Edgepad adiciona seus hooks às configurações do Gemini CLI.
3. Reinicie as sessões abertas do Gemini CLI.

Conectar o OpenCode:

1. Instale o OpenCode neste computador, se ainda não tiver.
2. Clique em **Conectar**. O Edgepad adiciona seu plugin à pasta de plugins do OpenCode.
3. Reinicie as sessões abertas do OpenCode.

Antes de desinstalar o Edgepad, clique em **Desconectar** para cada ferramenta de IA na janela Integrações. Senão, sobra uma entrada em cada ferramenta.

</details>

<details>
<summary><b>Desenvolvimento</b></summary>

Você precisa do JDK 17 e do Android SDK para o celular, do SDK do .NET fixado em `global.json` para Windows e Linux, de um Mac com Xcode para o app do Mac, do Node 26.15.1 ou posterior para o site e do PowerShell 7 para as verificações. Instale só o que a parte que você está alterando precisar. Um comando verifica tudo o que consegue rodar:

```powershell
pwsh scripts/check.ps1                  # formats in place, then checks everything
pwsh scripts/check.ps1 -Ci              # what CI runs: fails on unformatted code instead of fixing it
```

As versões são compiladas e publicadas pelo mantenedor; [CHANGELOG.md](../../CHANGELOG.md) lista o que mudou em cada uma.

</details>

## Documentação

- [docs/USER-GUIDE.md](../USER-GUIDE.md)
- [docs/ARCHITECTURE.md](../ARCHITECTURE.md)
- [docs/PROTOCOL.md](../PROTOCOL.md)
- [docs/DEVELOPING.md](../DEVELOPING.md)
- [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md)
- [getedgepad.com/docs](https://getedgepad.com/docs)

## Segurança

Somente um celular pareado com o notebook pode se conectar, e somente um celular para o qual você responde **Confiar** é aceito. Todo celular confiável tem controle no nível de teclado do notebook, a menos que esteja limitado a jogador 2 (só um gamepad), então confie apenas nos seus. Um PIN opcional, definido somente no notebook, adiciona um bloqueio contra tentativas repetidas. Não há servidor, conta nem telemetria. Cada permissão, fluxo de dados e host da internet está listado em [docs/DATA-AND-PERMISSIONS.md](../DATA-AND-PERMISSIONS.md). Os limites e restrições conhecidos estão em [SECURITY.md](../../SECURITY.md) (relate falhas em privado, como descrito lá); os níveis e o PIN são explicados no [guia do usuário](../USER-GUIDE.md#security-levels-and-the-pin).

## Como contribuir

- **Um bug, ou algo que o Edgepad deveria fazer:** [abra uma issue](https://github.com/akshit-bansal11/edgepad/issues/new/choose). Os modelos de relato de bug e sugestão de recurso pedem as informações necessárias para agir. Abra uma antes de começar algo maior que uma correção, para discutirmos o desenho antes de escrever código.
- **Uma falha de segurança:** relate em privado, como descrito em [SECURITY.md](../../SECURITY.md), e não em uma issue pública.
- **Comportamento inadequado:** todos aqui seguem o [código de conduta](../../CODE_OF_CONDUCT.md), que explica como relatar uma violação em privado.

A estrutura do repositório, as verificações de cada app, como rodar localmente e o que os testes cobrem estão em [docs/DEVELOPING.md](../DEVELOPING.md); como enviar uma alteração está em [CONTRIBUTING.md](../../CONTRIBUTING.md).

## Apoio

O Edgepad é gratuito e continua gratuito. Se ele é útil para você e quiser agradecer financeiramente, existem três caminhos:

- **[Ko-fi](https://ko-fi.com/akshit_bansal11)**, de qualquer lugar.
- **[PayPal](https://paypal.me/AkshitBansal141)**, de qualquer lugar.
- **UPI**, de qualquer app UPI na Índia: `artistbansal2004@okaxis`

Uma estrela, um relato de bug ou recomendar para alguém ajuda tanto quanto. Dúvidas, ideias e setups são bem-vindos no [servidor do Discord](https://discord.gg/3TmAEYzX5), e qualquer outro assunto em [support@getedgepad.com](mailto:support@getedgepad.com).

## Licença

[MIT](../../LICENSE).

## Créditos

- Obrigado a [@HaujetZhao](https://github.com/HaujetZhao) por pedir as traduções ([#63](https://github.com/akshit-bansal11/edgepad/issues/63)) e o campo Digitar texto na superfície de controle ([#65](https://github.com/akshit-bansal11/edgepad/issues/65)), ambos descritos com tanta clareza que foram diretos de implementar, e pela avaliação acima.

<details>
<summary><b>Licenças de terceiros e marcas</b></summary>

- Os ícones do app do celular são do próprio Edgepad, desenhados para ele (grade de 24 px, traço 1,5, pontas arredondadas). Os ícones dos apps desktop são do [Lucide](https://lucide.dev), ISC licence; os poucos que vieram do Feather são MIT. Os apps desktop desenham os próprios caminhos do Lucide, e o texto da licença vai dentro do exe junto com os ícones. O APK também o carrega em `assets/licenses/Lucide-LICENSE.txt`, porque a nota musical do logotipo do app ainda é do Lucide.
- A fonte é a [Lato](https://www.latofonts.com), de Łukasz Dziedzic, SIL Open Font License 1.1. Os dois apps a incluem, e a licença vai dentro do APK em `assets/licenses/Lato-OFL.txt` e dentro do exe junto com as fontes. O site também exibe código em [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), sob a mesma licença.
- Os logotipos dos players de mídia (Spotify, Netflix, YouTube e os demais, em `android/app/src/main/res/raw`) são marcas registradas de seus respectivos donos. O celular exibe um deles apenas para indicar qual app está tocando no notebook; isso não implica endosso nem afiliação com nenhum deles. Os arquivos SVG foram fornecidos pelo mantenedor e são exibidos como foram recebidos.
- O app do Windows usa [NAudio](https://github.com/naudio/NAudio) (MIT), `System.Management` e [Nefarius.ViGEm.Client](https://github.com/nefarius/ViGEm.NET) (MIT); o app do Linux usa [Avalonia](https://avaloniaui.net), Avalonia.Desktop e Avalonia.Themes.Fluent (12.2.1, MIT) e Tmds.DBus.Protocol (0.95.2, MIT), com cada licença lida do nuspec do pacote; o Avalonia também traz SkiaSharp (3.119.4) e HarfBuzzSharp (8.3.1.3) com seus pacotes `NativeAssets.Linux` (MIT), cujas bibliotecas nativas são empacotadas no app do Linux e compilam Skia, HarfBuzz, FreeType, libpng, zlib e outros códigos sob suas próprias licenças, listadas no `THIRD-PARTY-NOTICES.txt` desses pacotes; o app do celular usa [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (Apache 2.0), [ZXing](https://github.com/zxing/zxing) core e AndroidX CameraX e Transition (todos Apache 2.0); os apps de Windows e Linux desenham o QR code de pareamento com [QRCoder](https://github.com/codebude/QRCoder) (MIT). Os avisos de todos os pacotes empacotados em cada app desktop e do runtime .NET são gerados por `scripts/notices.sh` na compilação: embutidos no exe como `THIRD-PARTY-NOTICES.txt` e no pacote Linux em `licenses/`. O [ViGEmBus](https://github.com/nefarius/ViGEmBus) (BSD 3-Clause) é uma instalação separada e não é distribuído com o Edgepad.

</details>

<details>
<summary><b>Histórico de estrelas</b></summary>

[![Gráfico do histórico de estrelas](https://api.star-history.com/svg?repos=akshit-bansal11/edgepad&type=Date)](https://star-history.com/#akshit-bansal11/edgepad&Date)

</details>
