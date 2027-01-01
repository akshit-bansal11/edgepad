import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "تطبيق Edgepad: لابتوبك، وأنت في الطرف الآخر من الغرفة",
  "meta.description":
    "يحوّل Edgepad هاتف Android إلى لوحة لمس وجهاز تحكم عن بُعد للوسائط ولوحة تحكم للابتوب بنظام Windows أو Mac أو Linux، عبر اتصال بلوتوث مباشر من دون وسيط، مع خيارَي Wi-Fi وUSB. بلا حساب، وبلا خادم، وبلا تتبّع. مرخّص بموجب MIT.",
  "meta.ogDescription":
    "هاتفك سطح تحكم للابتوب بنظام Windows أو Mac أو Linux، عبر بلوتوث افتراضيًا، مع خيارَي Wi-Fi وUSB. بلا حساب، وبلا خادم.",
  "meta.imageAlt":
    "تطبيق Edgepad: هاتفك لوحة لمس وجهاز تحكم عن بُعد للوسائط ولوحة تحكم للابتوب بنظام Windows أو Mac أو Linux. بلا حساب، وبلا خادم، وبلا سحابة.",

  "header.skip": "التخطي إلى المحتوى",
  "header.docsBadge": "الوثائق",
  "header.sections": "الأقسام",
  "header.features": "ما يفعله",
  "header.how": "كيف يعمل",
  "header.get": "الحصول عليه",
  "header.home": "الرئيسية",
  "header.docs": "الوثائق",
  "header.download": "تنزيل",
  "header.menu": "القائمة",
  "header.contents": "المحتويات",
  "header.thisPage": "هذه الصفحة",
  "header.elsewhere": "روابط أخرى",
  "header.documentation": "الوثائق",

  "theme.system": "النظام",
  "theme.light": "فاتح",
  "theme.dark": "داكن",
  "theme.title": "سمة الألوان: {current}",
  "theme.label": "سمة الألوان: {current}. التبديل إلى {next}.",

  "language.label": "اللغة",
  "link.newTab": "(يفتح في علامة تبويب جديدة)",

  "footer.tagline": "مرخّص بموجب MIT. يُنشأ هذا الموقع من المستودع الذي يوثّقه.",
  "footer.documentation": "الوثائق",
  "footer.changelog": "سجل التغييرات",
  "footer.protocol": "البروتوكول",
  "footer.top": "العودة إلى الأعلى",
  "footer.featured": "ذُكر في",
  "footer.signing": "سياسة توقيع الشيفرة",
} satisfies Record<keyof typeof en, string>;

export default common;
