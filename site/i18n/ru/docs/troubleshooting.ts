import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Начало работы",
  "docs.troubleshooting.title": "Устранение неполадок",
  "docs.troubleshooting.lede":
    "Телефон объясняет причину неудачного подключения. Найдите сообщение ниже; причина и решение указаны в той же строке.",
  "docs.troubleshooting.colSays": "Сообщение на телефоне",
  "docs.troubleshooting.colFix": "Что это значит и что делать",
  "docs.troubleshooting.hungUpSays":
    "Ноутбук разорвал соединение до установления связи.",
  "docs.troubleshooting.hungUpFix":
    "Посмотрите на ноутбук: нажмите «Доверять», если он спрашивает об этом телефоне, и обновите Edgepad на ноутбуке, если его версия старше телефонной. Если другой телефон только что перехватил управление ноутбуком, повторите попытку через 30 секунд.",
  "docs.troubleshooting.refusedSays": "Ноутбук отклонил подключение.",
  "docs.troubleshooting.refusedFix":
    "Проверьте, что Edgepad запущен на ноутбуке и что включены Bluetooth или «Подключения по Wi-Fi и USB». Если подключение по Bluetooth всё равно не работает, удалите сопряжение на обоих устройствах и сопрягите их снова.",
  "docs.troubleshooting.noAnswerSays":
    "Ноутбук принял подключение, но так и не ответил.",
  "docs.troubleshooting.noAnswerFix":
    "Убедитесь, что Edgepad работает на ноутбуке, и попробуйте снова.",
  "docs.troubleshooting.unrecognisedSays": "Ноутбук не узнал этот телефон.",
  "docs.troubleshooting.unrecognisedFix":
    "Нажмите «Сопрячь снова» на телефоне, чтобы выполнить сопряжение с новым кодом.",
  "docs.troubleshooting.unprovenSays":
    "Устройство представилось этим ноутбуком, но не смогло это подтвердить.",
  "docs.troubleshooting.unprovenFix": "Проверьте, что телефон подключён к нужной сети.",
  "docs.troubleshooting.pairingFailedSays": "Сопряжение не завершено.",
  "docs.troubleshooting.pairingFailedFix":
    "Код не был введён на ноутбуке вовремя или введён с ошибкой. Нажмите на ноутбук, чтобы повторить попытку с новым кодом.",
  "docs.troubleshooting.pairingPausedSays":
    "Ноутбук выполняет сопряжение с другим телефоном либо сопряжение приостановлено.",
  "docs.troubleshooting.pairingPausedFix":
    "Оно приостанавливается после неверных кодов. Повторите попытку через несколько минут.",
  "docs.troubleshooting.tooManyPinsSays": "Слишком много неверных PIN-кодов.",
  "docs.troubleshooting.tooManyPinsFix":
    "Подождите указанное время; блокировка начинается с 30 секунд и увеличивается. Забытый PIN-код сбрасывается на ноутбуке в разделе «Безопасность…».",
  "docs.troubleshooting.unpairedSays": "Этот ноутбук больше не сопряжён с телефоном.",
  "docs.troubleshooting.unpairedFix":
    "Выполните сопряжение снова в настройках Bluetooth на телефоне.",
  "docs.troubleshooting.noLaptopsSays": "Ноутбуки не найдены.",
  "docs.troubleshooting.noLaptopsFix":
    "Откройте Edgepad на ноутбуке в той же сети Wi-Fi либо подключитесь по USB и включите «USB-модем». Или включите Bluetooth и выполните сопряжение.",
  "docs.troubleshooting.mismatchHeading": "Обе части должны быть из одного выпуска",
  "docs.troubleshooting.mismatchP":
    "Если версия на ноутбуке старше, телефон показывает: «Edgepad на LAPTOP старше этого приложения. Обновите Edgepad на ноутбуке.» Если старше телефон — «Это приложение старше Edgepad на LAPTOP. Обновите его в разделе Настройки > О приложении и обновлениях.» Меню ноутбука таким же образом указывает на устаревшую половину. Обе части должны относиться к одному выпуску.",
  "docs.troubleshooting.gamepadHeading": "Геймпад пишет «режим клавиатуры»",
  "docs.troubleshooting.gamepadP":
    "На ноутбуке нет виртуального контроллера, поэтому геймпад отправляет нажатия клавиш клавиатуры. В Windows установите ViGEmBus (см. раздел Windows выше); экран геймпада укажет, какая из трёх причин сработала. В приложениях для Mac и Linux виртуального контроллера нет.",
  "docs.troubleshooting.macInputHeading": "На Mac не работает ввод",
  "docs.troubleshooting.macInputP":
    "Выберите **Разрешить Edgepad управлять этим Mac…** в строке меню и включите Edgepad в открывшемся разделе. После каждого обновления macOS считает Edgepad новым приложением, поэтому выдайте разрешение заново, затем выйдите из Edgepad и откройте его снова.",
  "docs.troubleshooting.removeHeading": "Удаление Edgepad",
  "docs.troubleshooting.removeWindows":
    "**Windows:** выключите **Автозапуск с Windows**, выберите **Выйти из Edgepad**, затем удалите файл .exe. Настройки остаются в `%LOCALAPPDATA%\\Edgepad`, пока вы не удалите эту папку.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, установленная версия:** удалите Edgepad в разделе **Параметры > Приложения > Установленные приложения**. Настройки сохраняются.",
  "docs.troubleshooting.removeMac":
    "**Mac:** выключите **Запускать при входе**, нажмите Выйти из Edgepad в строке меню и удалите `Edgepad.app`.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** выполните `sudo ./install.sh --uninstall`. Настройки остаются в `~/.config/edgepad`.",
  "docs.troubleshooting.removePhone":
    "**Телефон:** удалите Edgepad как любое обычное приложение.",
  "docs.troubleshooting.forgetHeading": "Как забыть ноутбук или телефоны",
  "docs.troubleshooting.forgetP":
    "На телефоне кнопка **Забыть** для ноутбука удаляет его из списка и стирает код сопряжения; само сопряжение Bluetooth в Android остаётся, поэтому удалите его и в настройках Bluetooth. На ноутбуке окно **Безопасность…** показывает доверенные телефоны с кнопкой **Забыть** у каждого и кнопку **Забыть все…**.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
