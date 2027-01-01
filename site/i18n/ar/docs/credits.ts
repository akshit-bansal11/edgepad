import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "مرجع",
  "docs.credits.title": "الرخصة والاعتمادات",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "كثير من أيقونات تطبيق الهاتف مرسوم على غرار {lucide}، برخصة ISC، وأجزاء من Feather تحت رخصة MIT؛ والباقي خاص بـEdgepad. أما أيقونات تطبيقات سطح المكتب فبعضها مسارات Lucide نفسها وبعضها من رسم Edgepad، ويأتي نص الرخصة داخل ملف exe بجانب الأيقونات. ويحمله ملف APK أيضًا كـ`assets/licenses/Lucide-LICENSE.txt`.",
  "docs.credits.typeface":
    "الخط هو {lato}، من تصميم Łukasz Dziedzic، برخصة SIL Open Font License 1.1. ويضمّنه التطبيقان كلاهما، وتأتي رخصته داخل ملف APK كـ`assets/licenses/Lato-OFL.txt` وداخل ملف exe بجانب الخطوط. ويعرض هذا الموقع الشيفرة أيضًا بخط {jetbrainsMono}، تحت الرخصة نفسها.",
  "docs.credits.logos":
    "شعارات مشغلات الوسائط (Spotify وNetflix وYouTube وغيرها) علامات تجارية لأصحابها. ولا يعرض الهاتف شعارًا منها إلا لبيان التطبيق الذي يعمل على اللابتوب؛ وهذا لا يعني أي تأييد من أي منها أو أي ارتباط به. وقد وفّر المشرف ملفات SVG ورُسمت كما وردت.",
  "docs.credits.deps":
    "ليس لتطبيق Mac أي اعتماد خارجي. يعتمد تطبيق Windows على NAudio (الصوت، MIT) و`System.Management` (سطوع WMI) وQRCoder (رمز QR للاقتران، MIT) و{vigemClient} (عميل الذراع الافتراضية، MIT). ويعتمد تطبيق الهاتف على {androidSvg} (للعلامة والشعارات) وAndroidX Transition وCameraX وZXing (قراءة رموز QR)، وكلها Apache 2.0، وعلى JUnit للاختبارات فقط.",
  "docs.credits.linux":
    "يعتمد تطبيق Linux على {avalonia} وAvalonia.Desktop وAvalonia.Themes.Fluent (كلها 12.2.1، لمنطقة الإعلام والنوافذ، MIT)، وعلى Tmds.DBus.Protocol (0.95.2، من أجل D-Bus الذي يتحدث به BlueZ، MIT). ويجلب Avalonia بدوره SkiaSharp (3.119.4) وHarfBuzzSharp (8.3.1.3) مع مكتباتهما الأصلية على Linux، جميعها برخصة MIT، مضمّنة في التطبيق؛ ويسرد ملف THIRD-PARTY-NOTICES.txt الخاص بتلك الحزم الشيفرة المترجمة في المكتبات الأصلية (Skia وHarfBuzz وFreeType وlibpng وzlib وغيرها) برخصها الخاصة. وقُرئت كل رخصة من ملف nuspec الخاص بالحزمة نفسها.",
  "docs.credits.vigemBus":
    "ذراع التحكم الافتراضي نفسه هو {vigemBus}، برخصة BSD 3-Clause، من عمل Benjamin Höglinger-Stelzer. وهو تثبيت منفصل ولا يُوزَّع مع Edgepad.",
  "docs.signing.title": "سياسة توقيع الشيفرة",
  "docs.signing.status":
    "إصدارات تطبيق Windows غير موقّعة رقميًا بعد، لذلك يحذّر Windows عند أول تشغيل. يتضمن كل إصدار `SHA256SUMS.txt` بالمجموع الاختباري لكل ملف منزَّل، و`SHA256SUMS.txt.sig`، وهو توقيع لتلك القائمة بمفتاح التحديث الخاص بـ Edgepad.",
  "docs.signing.applying":
    "يتقدّم Edgepad بطلب إلى SignPath Foundation للحصول على شهادة مجانية. بعد الموافقة: توقيع شيفرة مجاني مقدَّم من [SignPath.io](signpathIo)، والشهادة من [SignPath Foundation](signpath).",
  "docs.signing.scope":
    "ما سيُوقَّع: ملفات Windows التي تبنيها GitHub Actions من [المستودع العام](repo) لـ Edgepad. لا تُوقَّع ملفات الأطراف الأخرى بهذه الشهادة.",
  "docs.signing.roles":
    "المساهمون بالشيفرة والمراجعون ومن يوافق: [akshit-bansal11](maintainer). تتم الموافقة على كل توقيع يدويًا.",
  "docs.signing.privacy":
    "الخصوصية: [ما يستخدمه Edgepad](data). من تلقاء نفسه لا يتصل Edgepad بالإنترنت إلا ليسأل github.com عن أحدث إصدار، ويمكنك إيقاف ذلك، وليجلب أيقونة موقع لماكرو يفتح عنوان ويب وليست له أيقونة خاصة.",
  "docs.signing.report":
    "للإبلاغ عن مشكلة في ملف موقَّع، افتح [تنبيهًا أمنيًا](advisory) على GitHub. إذا تعذّر عليك استخدام GitHub، فراسل {email}.",
} satisfies Record<keyof typeof en, string>;

export default credits;
