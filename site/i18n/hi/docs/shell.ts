import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Edgepad डॉक्युमेंटेशन",
  "docs.shell.metaDescription":
    "Edgepad का यूज़र गाइड: Windows, Mac या Linux पर इंस्टॉल करें, अपना फ़ोन पेयर करें, कंट्रोल स्क्रीन इस्तेमाल करें, सेटिंग्स, ट्रबलशूटिंग और जानी-मानी सीमाएं.",
  "docs.shell.breadcrumb": "ब्रेडक्रम्ब",
  "docs.shell.crumbHome": "होम",
  "docs.shell.crumbDocs": "डॉक्स",
  "docs.shell.eyebrow": "डॉक्युमेंटेशन",
  "docs.shell.title": "Edgepad जो कुछ करता है, वह सब, और कैसे.",
  "docs.shell.intro":
    "इंस्टॉल करें, पेयर करें, कंट्रोल स्क्रीन इस्तेमाल करें और जो गड़बड़ हो उसे ठीक करें. वायर प्रोटोकॉल, आर्किटेक्चर या क्वालिटी गेट ढूंढ रहे हैं? वह [डेवलपर डॉक्युमेंटेशन](developers) में है.",
  "docs.shell.onThisPage": "इस पेज पर",
  "docs.shell.groupStart": "यहां से शुरू करें",
  "docs.shell.groupReference": "संदर्भ",
  "docs.shell.navOverview": "Edgepad क्या है",
  "docs.shell.navInstall": "डाउनलोड और इंस्टॉल",
  "docs.shell.navUsing": "इसे इस्तेमाल करना",
  "docs.shell.navSettings": "सेटिंग्स",
  "docs.shell.navTroubleshooting": "ट्रबलशूटिंग",
  "docs.shell.navDecisions": "डिज़ाइन फ़ैसले",
  "docs.shell.navLimits": "जानी-मानी सीमाएं",
  "docs.shell.navHistory": "संस्करण इतिहास",
  "docs.shell.navCredits": "लाइसेंस और क्रेडिट",
  "docs.shell.note": "नोट",
  "docs.shell.tableScroll": "टेबल, बगल की ओर स्क्रॉल होता है",
  "docs.shell.codeScroll": "{title}, बगल की ओर स्क्रॉल होता है",
  "docs.shell.copy": "{label} कॉपी करें",
  "docs.shell.copied": "कॉपी हो गया",
  "docs.shell.copyFailed": "कॉपी नहीं हो सका. इसके बजाय टेक्स्ट चुन लें.",
  "docs.shell.search": "खोजें",
  "docs.shell.searchTitle": "डॉक्स में खोजें",
  "docs.shell.searchPlaceholder": "ब्लूटूथ पेयरिंग, गेमपैड, क्वालिटी गेट…",
  "docs.shell.searchIdle": "डॉक्स में खोजने के लिए टाइप करें",
  "docs.shell.searchLoading": "लोड हो रहा है",
  "docs.shell.searchUnavailable": "खोज उपलब्ध नहीं है",
  "docs.shell.searchNone": "“{query}” के लिए कोई नतीजा नहीं",
  "docs.shell.searchCount": "नतीजे: {count}",
  "docs.shell.searchClose": "बंद करें",
} satisfies Record<keyof typeof en, string>;

export default shell;
