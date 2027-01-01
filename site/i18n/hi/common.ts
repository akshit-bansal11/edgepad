import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: आपका लैपटॉप, कमरे के दूसरे कोने से",
  "meta.description":
    "Edgepad किसी Android फ़ोन को Windows, Mac या Linux लैपटॉप के लिए टचपैड, मीडिया रिमोट और कंट्रोल पैनल में बदल देता है. यह सीधे ब्लूटूथ लिंक पर काम करता है और बीच में कुछ नहीं होता; वाई-फ़ाई और USB वैकल्पिक हैं. कोई अकाउंट नहीं, कोई सर्वर नहीं, कोई टेलीमेट्री नहीं. MIT लाइसेंस.",
  "meta.ogDescription":
    "Windows, Mac या Linux लैपटॉप के लिए फ़ोन को कंट्रोल स्क्रीन बनाएं, डिफ़ॉल्ट रूप से ब्लूटूथ पर, वाई-फ़ाई और USB वैकल्पिक. कोई अकाउंट नहीं, कोई सर्वर नहीं.",
  "meta.imageAlt":
    "Edgepad: Windows, Mac या Linux लैपटॉप के लिए टचपैड, मीडिया रिमोट और कंट्रोल पैनल के रूप में आपका फ़ोन. कोई अकाउंट नहीं, कोई सर्वर नहीं, कोई क्लाउड नहीं.",

  "header.skip": "मुख्य सामग्री पर जाएं",
  "header.docsBadge": "दस्तावेज़",
  "header.sections": "अनुभाग",
  "header.features": "यह क्या करता है",
  "header.how": "यह कैसे काम करता है",
  "header.get": "डाउनलोड करें",
  "header.home": "होम",
  "header.docs": "दस्तावेज़",
  "header.download": "डाउनलोड",
  "header.menu": "मेन्यू",
  "header.contents": "विषय-सूची",
  "header.thisPage": "इस पेज पर",
  "header.elsewhere": "अन्य लिंक",
  "header.documentation": "दस्तावेज़",

  "theme.system": "सिस्टम",
  "theme.light": "लाइट",
  "theme.dark": "डार्क",
  "theme.title": "रंग थीम: {current}",
  "theme.label": "रंग थीम: {current}. {next} पर स्विच करें.",

  "language.label": "भाषा",
  "link.newTab": "(नए टैब में खुलता है)",

  "footer.tagline":
    "MIT लाइसेंस प्राप्त. यह साइट उसी रिपॉज़िटरी से बनाई गई है जिसका यह दस्तावेज़ है.",
  "footer.documentation": "दस्तावेज़",
  "footer.changelog": "चेंजलॉग",
  "footer.protocol": "प्रोटोकॉल",
  "footer.top": "सबसे ऊपर जाएं",
  "footer.featured": "इन पर फ़ीचर्ड",
  "footer.signing": "कोड साइनिंग नीति",
} satisfies Record<keyof typeof en, string>;

export default common;
