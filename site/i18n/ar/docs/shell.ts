import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "وثائق Edgepad",
  "docs.shell.metaDescription":
    "دليل استخدام Edgepad: التثبيت على Windows أو Mac أو Linux، وإقران الهاتف، واستخدام سطح التحكم، والإعدادات، وحل المشكلات، والحدود المعروفة.",
  "docs.shell.breadcrumb": "مسار التنقل",
  "docs.shell.crumbHome": "الرئيسية",
  "docs.shell.crumbDocs": "الوثائق",
  "docs.shell.eyebrow": "التوثيق",
  "docs.shell.title": "كل ما يفعله Edgepad، وكيف.",
  "docs.shell.intro":
    "ثبّت، واقترن، واستخدم سطح التحكم، وأصلح ما يفسد. البحث عن بروتوكول الاتصال أو البنية أو بوابة الجودة؟ ذلك في [وثائق المطوّرين](developers).",
  "docs.shell.onThisPage": "في هذه الصفحة",
  "docs.shell.groupStart": "ابدأ من هنا",
  "docs.shell.groupReference": "المرجع",
  "docs.shell.navOverview": "ما هو Edgepad",
  "docs.shell.navInstall": "التنزيل والتثبيت",
  "docs.shell.navUsing": "الاستخدام",
  "docs.shell.navSettings": "الإعدادات",
  "docs.shell.navTroubleshooting": "حل المشكلات",
  "docs.shell.navDecisions": "قرارات التصميم",
  "docs.shell.navLimits": "الحدود المعروفة",
  "docs.shell.navHistory": "سجل الإصدارات",
  "docs.shell.navCredits": "الرخصة والاعتمادات",
  "docs.shell.note": "ملاحظة",
  "docs.shell.tableScroll": "جدول، يُمرَّر أفقيًا",
  "docs.shell.codeScroll": "يمكن التمرير أفقيًا في {title}",
  "docs.shell.copy": "نسخ {label}",
  "docs.shell.copied": "تم النسخ",
  "docs.shell.copyFailed": "فشل النسخ. حدّد النص بدلًا من ذلك.",
  "docs.shell.search": "بحث",
  "docs.shell.searchTitle": "البحث في الوثائق",
  "docs.shell.searchPlaceholder": "إقران بلوتوث، ذراع الألعاب، بوابة الجودة…",
  "docs.shell.searchIdle": "اكتب للبحث في الوثائق",
  "docs.shell.searchLoading": "جارٍ التحميل",
  "docs.shell.searchUnavailable": "البحث غير متاح",
  "docs.shell.searchNone": "لا توجد نتائج عن «{query}»",
  "docs.shell.searchCount": "النتائج: {count}",
  "docs.shell.searchClose": "إغلاق",
} satisfies Record<keyof typeof en, string>;

export default shell;
