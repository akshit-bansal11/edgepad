import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "مرجع",
  "docs.credits.title": "الرخصة والاعتمادات",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "أيقونات تطبيق الهاتف خاصة بـEdgepad، رُسمت من أجله. وأيقونات تطبيقات سطح المكتب هي {lucide}، برخصة ISC؛ والقليل منها جاء من Feather تحت رخصة MIT. وترسم تطبيقات سطح المكتب مسارات Lucide نفسها، ويأتي نص الرخصة داخل ملف exe بجانب الأيقونات. ويحمله ملف APK أيضًا كـ`assets/licenses/Lucide-LICENSE.txt`، لأن النوتة الموسيقية في شعار التطبيق لا تزال من Lucide.",
  "docs.credits.typeface":
    "الخط هو {lato}، من تصميم Łukasz Dziedzic، برخصة SIL Open Font License 1.1. ويضمّنه التطبيقان كلاهما، وتأتي رخصته داخل ملف APK كـ`assets/licenses/Lato-OFL.txt` وداخل ملف exe بجانب الخطوط. ويعرض هذا الموقع الشيفرة أيضًا بخط {jetbrainsMono}، تحت الرخصة نفسها.",
  "docs.credits.logos":
    "شعارات مشغلات الوسائط (Spotify وNetflix وYouTube وغيرها) علامات تجارية لأصحابها. ولا يعرض الهاتف شعارًا منها إلا لبيان التطبيق الذي يعمل على اللابتوب؛ وهذا لا يعني أي تأييد من أي منها أو أي ارتباط به. وقد وفّر المشرف ملفات SVG ورُسمت كما وردت.",
  "docs.credits.deps":
    "لا يعتمد تطبيق Mac على أي حزم خارجية. يعتمد تطبيق اللابتوب على Windows على NAudio (لمستوى الصوت، MIT)، و`System.Management` (للسطوع عبر WMI)، و{vigemClient} (عميل ذراع التحكم الافتراضي، MIT)، ولا شيء غير ذلك. ويعتمد تطبيق الهاتف على {androidSvg} (لرسم العلامة والشعارات، Apache 2.0)، وعلى JUnit لاختباراته فقط.",
  "docs.credits.linux":
    "يعتمد تطبيق Linux على {avalonia} وAvalonia.Desktop وAvalonia.Themes.Fluent (كلها 12.2.1، لمنطقة الإعلام والنوافذ، MIT)، وعلى Tmds.DBus.Protocol (0.95.2، من أجل D-Bus الذي يتحدث به BlueZ، MIT). ويجلب Avalonia بدوره SkiaSharp (3.119.4) وHarfBuzzSharp (8.3.1.3) مع مكتباتهما الأصلية على Linux، جميعها برخصة MIT، مضمّنة في التطبيق؛ ويسرد ملف THIRD-PARTY-NOTICES.txt الخاص بتلك الحزم الشيفرة المترجمة في المكتبات الأصلية (Skia وHarfBuzz وFreeType وlibpng وzlib وغيرها) برخصها الخاصة. وقُرئت كل رخصة من ملف nuspec الخاص بالحزمة نفسها.",
  "docs.credits.vigemBus":
    "ذراع التحكم الافتراضي نفسه هو {vigemBus}، برخصة BSD 3-Clause، من عمل Benjamin Höglinger-Stelzer. وهو تثبيت منفصل ولا يُوزَّع مع Edgepad.",
} satisfies Record<keyof typeof en, string>;

export default credits;
