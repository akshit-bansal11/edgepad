import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Справочник",
  "docs.credits.title": "Лицензия и благодарности",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Значки приложения для телефона — собственные, нарисованные для него. Значки настольных приложений — из {lucide}, лицензия ISC; те немногие, что пришли из Feather, — MIT. Настольные приложения рисуют собственные контуры Lucide, и текст лицензии лежит внутри exe рядом со значками. APK также несёт его как `assets/licenses/Lucide-LICENSE.txt`, потому что нота в логотипе приложения по-прежнему из Lucide.",
  "docs.credits.typeface":
    "Гарнитура — {lato} авторства Łukasz Dziedzic, SIL Open Font License 1.1. Оба приложения включают её, и её лицензия лежит внутри APK как `assets/licenses/Lato-OFL.txt` и внутри exe рядом со шрифтами. Этот сайт также набирает код в {jetbrainsMono} под той же лицензией.",
  "docs.credits.logos":
    "Логотипы медиаплееров (Spotify, Netflix, YouTube и остальные) — товарные знаки их владельцев. Телефон показывает такой логотип только чтобы сказать, какое приложение играет на ноутбуке; это не означает одобрения или связи с кем-либо из них. Файлы SVG предоставлены сопровождающим и нарисованы как предоставлены.",
  "docs.credits.deps":
    "У приложения для Mac нет сторонних зависимостей. Приложение для ноутбука на Windows зависит от NAudio (для громкости, MIT), `System.Management` (для яркости через WMI) и {vigemClient} (клиент виртуального контроллера, MIT), и больше ни от чего. Приложение для телефона зависит от {androidSvg} (чтобы рисовать знак и логотипы, Apache 2.0) и от JUnit только для своих тестов.",
  "docs.credits.linux":
    "Приложение для Linux зависит от {avalonia}, Avalonia.Desktop и Avalonia.Themes.Fluent (все 12.2.1, для области уведомлений и окон, MIT) и Tmds.DBus.Protocol (0.95.2, для D-Bus, на котором говорит BlueZ, MIT). Avalonia, в свою очередь, приносит SkiaSharp (3.119.4) и HarfBuzzSharp (8.3.1.3) вместе с их нативными библиотеками для Linux, все MIT, а они входят в состав приложения; собственный THIRD-PARTY-NOTICES.txt этих пакетов перечисляет код, скомпилированный в нативные библиотеки (Skia, HarfBuzz, FreeType, libpng, zlib и другие), под их собственными лицензиями. Каждая лицензия была прочитана из собственного nuspec пакета.",
  "docs.credits.vigemBus":
    "Сам виртуальный контроллер — {vigemBus}, лицензия BSD 3-Clause, автор Benjamin Höglinger-Stelzer. Он устанавливается отдельно и не распространяется вместе с Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
