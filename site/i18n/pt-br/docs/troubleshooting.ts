import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Comece aqui",
  "docs.troubleshooting.title": "Solução de problemas",
  "docs.troubleshooting.lede":
    "O celular informa por que uma conexão falhou. Encontre a mensagem abaixo; a causa e a solução estão na mesma linha.",
  "docs.troubleshooting.colSays": "O celular diz",
  "docs.troubleshooting.colFix": "O que significa e o que fazer",
  "docs.troubleshooting.hungUpSays":
    "O notebook desligou antes da verificação inicial.",
  "docs.troubleshooting.hungUpFix":
    "Olhe para o notebook: responda Confiar se ele perguntar sobre este celular e atualize o Edgepad lá se estiver mais antigo que o app do celular. Se outro celular acabou de assumir o notebook, tente novamente em 30 segundos.",
  "docs.troubleshooting.refusedSays": "O notebook não aceitou a conexão.",
  "docs.troubleshooting.refusedFix":
    "Verifique se o Edgepad está em execução no notebook e se o Bluetooth ou as Conexões Wi-Fi e USB estão ativados. Se um notebook Bluetooth continuar falhando, remova o pareamento tanto no celular quanto no notebook e pareie novamente.",
  "docs.troubleshooting.noAnswerSays":
    "O notebook aceitou a conexão e nunca respondeu.",
  "docs.troubleshooting.noAnswerFix":
    "Verifique se o Edgepad está em execução lá e tente de novo.",
  "docs.troubleshooting.unrecognisedSays": "O notebook não reconheceu este celular.",
  "docs.troubleshooting.unrecognisedFix":
    "Escolha Parear de novo no celular para parear com um novo código.",
  "docs.troubleshooting.unprovenSays":
    "Um dispositivo respondeu como este notebook, mas não conseguiu provar.",
  "docs.troubleshooting.unprovenFix": "Verifique se o celular está na rede certa.",
  "docs.troubleshooting.pairingFailedSays": "O pareamento não terminou.",
  "docs.troubleshooting.pairingFailedFix":
    "O código não foi digitado no notebook a tempo ou foi digitado errado. Toque no notebook para tentar novamente com um novo código.",
  "docs.troubleshooting.pairingPausedSays":
    "O notebook está pareando outro celular ou pausou o pareamento.",
  "docs.troubleshooting.pairingPausedFix":
    "Ele faz uma pausa após códigos errados. Tente de novo em alguns minutos.",
  "docs.troubleshooting.tooManyPinsSays": "Muitos PINs errados.",
  "docs.troubleshooting.tooManyPinsFix":
    "Aguarde o tempo exibido; o bloqueio começa em 30 segundos e vai aumentando. Um PIN esquecido é redefinido no notebook, em Segurança….",
  "docs.troubleshooting.unpairedSays":
    "Esse notebook não está mais pareado com este celular.",
  "docs.troubleshooting.unpairedFix":
    "Pareie novamente nas Configurações de Bluetooth do celular.",
  "docs.troubleshooting.noLaptopsSays": "Nenhum notebook encontrado.",
  "docs.troubleshooting.noLaptopsFix":
    "Abra o Edgepad no notebook, no mesmo Wi-Fi, ou conecte por USB e ative o Tethering USB. Ou ligue o Bluetooth e faça o pareamento.",
  "docs.troubleshooting.mismatchHeading": "As duas metades na mesma versão",
  "docs.troubleshooting.mismatchP":
    "Se o notebook for mais antigo, o celular diz “O Edgepad em NOTEBOOK é mais antigo que este app. Atualize o Edgepad no notebook.” Se o celular for mais antigo, diz “Este app é mais antigo que o Edgepad em NOTEBOOK. Atualize este app em Configurações > Sobre e atualizações.” O menu do notebook aponta a metade mais antiga da mesma forma. Ambas as metades precisam vir da mesma versão.",
  "docs.troubleshooting.gamepadHeading": "O gamepad diz Modo teclado",
  "docs.troubleshooting.gamepadP":
    "O notebook não tem um gamepad virtual, então o gamepad envia teclas do teclado. No Windows, instale o ViGEmBus (veja Windows acima); a tela do gamepad diz qual dos três motivos ocorreu. Os apps de Mac e Linux não têm gamepad virtual.",
  "docs.troubleshooting.macInputHeading": "A entrada não faz nada em um Mac",
  "docs.troubleshooting.macInputP":
    "Escolha **Permitir que o Edgepad controle este Mac…** no menu da barra de menus e ative o Edgepad no painel que se abre. Após cada atualização, o macOS trata o Edgepad como um novo app; conceda a permissão novamente, depois saia e abra o Edgepad de novo.",
  "docs.troubleshooting.removeHeading": "Remover o Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows:** desative **Iniciar com o Windows**, escolha **Sair do Edgepad** e exclua o .exe. As configurações ficam em `%LOCALAPPDATA%\\Edgepad` até você excluir essa pasta.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, instalado:** desinstale o Edgepad em **Configurações > Aplicativos > Aplicativos instalados**. Suas configurações são mantidas.",
  "docs.troubleshooting.removeMac":
    "**Mac:** desative **Iniciar ao fazer login**, saia do Edgepad pela barra de menus e exclua `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. As configurações ficam em `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Celular:** desinstale o Edgepad como qualquer outro app.",
  "docs.troubleshooting.forgetHeading": "Esquecer um notebook ou celulares",
  "docs.troubleshooting.forgetP":
    "No celular, **Esquecer** em um notebook o remove da lista e apaga seu código de pareamento; o pareamento Bluetooth do próprio Android continua lá, então remova-o também nas configurações de Bluetooth. No notebook, **Segurança…** lista os celulares confiáveis, cada um com **Esquecer**, e tem **Esquecer tudo…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
