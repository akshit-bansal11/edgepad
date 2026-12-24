import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "مرجع",
  "docs.history.title": "سجل الإصدارات",
  "docs.history.lede":
    "السجل الكامل في {changelog}، وهو يتبع Keep a Changelog. وتتبع الإصدارات Semantic Versioning.",
  "docs.history.noteLabel": "النصفان معًا، من الإصدار نفسه",
  "docs.history.note":
    "يرفض التطبيقان أحدهما الآخر عند بدء الاتصال إذا اختلفت نسختا البروتوكول، ويعلنان ذلك. وكل الإصدارات من 1.0.0 إلى 2.3.0 تتحدث البروتوكول 3، فأي اثنين منها يتوافقان، ولا يعرف عناصر التحكم الأحدث إلا الزوجان المتطابقان في النسخة. وتتحدث الإصدارات من 3.0.0 إلى 3.5.0 البروتوكول 4، ومن 4.0.0 إلى 4.2.1 البروتوكول 5، وكل إصدار \u20665.x\u2069 البروتوكول 6؛ وكل مجموعة ترفض غيرها رفضًا تامًا، وهذا ما يكلّفه نوع إطار جديد.",
} satisfies Record<keyof typeof en, string>;

export default history;
