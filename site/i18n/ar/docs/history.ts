import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "مرجع",
  "docs.history.title": "سجل الإصدارات",
  "docs.history.lede":
    "السجل الكامل في {changelog}، وهو يتبع Keep a Changelog. وتتبع الإصدارات Semantic Versioning.",
  "docs.history.noteLabel": "النصفان معًا، من الإصدار نفسه",
  "docs.history.note":
    "يرفض التطبيقان بعضهما عند المصافحة إذا اختلف إصدارا البروتوكول، ويذكران ذلك. الإصدارات من 1.0.0 إلى 2.3.0 كلها تتحدث الإصدار 3، فيتوافق أي اثنين منها ولا يعرف العناصر الأحدث إلا الزوج المتطابق. ومن 3.0.0 إلى 3.5.0 الإصدار 4، ومن 4.0.0 إلى 4.2.1 الإصدار 5، وكل 5.x الإصدار 6، و6.0.0 الإصدار 7؛ وكل منها يرفض الأخرى تمامًا، وهذا ثمن نوع إطار جديد.",
} satisfies Record<keyof typeof en, string>;

export default history;
