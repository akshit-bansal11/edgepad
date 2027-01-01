import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Справочник",
  "docs.credits.title": "Лицензия и благодарности",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Многие значки приложения для телефона нарисованы по образцу {lucide}, лицензия ISC, части из Feather — MIT; остальные — собственные значки Edgepad. Значки настольных приложений частично повторяют контуры Lucide, а частично нарисованы Edgepad, и текст лицензии лежит внутри exe рядом со значками. APK также несёт его как `assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "Гарнитура — {lato} авторства Łukasz Dziedzic, SIL Open Font License 1.1. Оба приложения включают её, и её лицензия лежит внутри APK как `assets/licenses/Lato-OFL.txt` и внутри exe рядом со шрифтами. Этот сайт также набирает код в {jetbrainsMono} под той же лицензией.",
  "docs.credits.logos":
    "Логотипы медиаплееров (Spotify, Netflix, YouTube и остальные) — товарные знаки их владельцев. Телефон показывает такой логотип только чтобы сказать, какое приложение играет на ноутбуке; это не означает одобрения или связи с кем-либо из них. Файлы SVG предоставлены сопровождающим и нарисованы как предоставлены.",
  "docs.credits.deps":
    "У приложения для Mac нет сторонних зависимостей. Приложение для Windows использует NAudio (громкость, MIT), `System.Management` (яркость через WMI), QRCoder (QR-код сопряжения, MIT) и {vigemClient} (клиент виртуального контроллера, MIT). Приложение для телефона использует {androidSvg} (знак и логотипы), AndroidX Transition и CameraX, ZXing (чтение QR-кодов), всё под Apache 2.0, и JUnit только в тестах.",
  "docs.credits.linux":
    "Приложение для Linux зависит от {avalonia}, Avalonia.Desktop и Avalonia.Themes.Fluent (все 12.2.1, для области уведомлений и окон, MIT) и Tmds.DBus.Protocol (0.95.2, для D-Bus, на котором говорит BlueZ, MIT). Avalonia, в свою очередь, приносит SkiaSharp (3.119.4) и HarfBuzzSharp (8.3.1.3) вместе с их нативными библиотеками для Linux, все MIT, а они входят в состав приложения; собственный THIRD-PARTY-NOTICES.txt этих пакетов перечисляет код, скомпилированный в нативные библиотеки (Skia, HarfBuzz, FreeType, libpng, zlib и другие), под их собственными лицензиями. Каждая лицензия была прочитана из собственного nuspec пакета.",
  "docs.credits.vigemBus":
    "Сам виртуальный контроллер — {vigemBus}, лицензия BSD 3-Clause, автор Benjamin Höglinger-Stelzer. Он устанавливается отдельно и не распространяется вместе с Edgepad.",
  "docs.signing.title": "Политика подписи кода",
  "docs.signing.status":
    "Выпуски приложения для Windows пока не подписаны, поэтому Windows предупреждает при первом запуске. В каждом выпуске есть `SHA256SUMS.txt` с контрольной суммой каждого файла для загрузки и `SHA256SUMS.txt.sig` — подпись этого списка собственным ключом обновлений Edgepad.",
  "docs.signing.applying":
    "Edgepad подаёт заявку в SignPath Foundation на бесплатный сертификат. После одобрения: бесплатную подпись кода предоставляет [SignPath.io](signpathIo), сертификат — [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "Что будет подписываться: файлы для Windows, которые GitHub Actions собирает из [публичного репозитория](repo) Edgepad. Сторонние файлы этим сертификатом не подписываются.",
  "docs.signing.roles":
    "Авторы и рецензенты кода, а также утверждающий: [akshit-bansal11](maintainer). Каждая подпись утверждается вручную.",
  "docs.signing.privacy":
    "Конфиденциальность: [что использует Edgepad](data). Сам по себе Edgepad выходит в интернет только чтобы спросить у github.com о новой версии (это можно отключить) и чтобы получить значок сайта для макроса, который открывает веб-адрес и не имеет своего значка.",
  "docs.signing.report":
    "Чтобы сообщить о проблеме с подписанным файлом, создайте [уведомление о безопасности](advisory) на GitHub. Если вы не можете пользоваться GitHub, напишите на {email}.",
} satisfies Record<keyof typeof en, string>;

export default credits;
