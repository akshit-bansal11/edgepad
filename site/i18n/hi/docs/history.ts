import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "संदर्भ",
  "docs.history.title": "संस्करण इतिहास",
  "docs.history.lede":
    "पूरा रिकॉर्ड {changelog} में है, जो Keep a Changelog का पालन करता है. संस्करण Semantic Versioning का पालन करते हैं.",
  "docs.history.noteLabel": "दोनों हिस्से, एक ही रिलीज़",
  "docs.history.note":
    "प्रोटोकॉल वर्शन अलग हों तो दोनों ऐप हैंडशेक पर एक-दूसरे को मना करते हैं और यह बताते हैं। 1.0.0 से 2.3.0 तक सब वर्शन 3 बोलते हैं, इसलिए कोई भी दो साथ चलते हैं और नए कंट्रोल सिर्फ़ मेल वाली जोड़ी जानती है। 3.0.0 से 3.5.0 वर्शन 4, 4.0.0 से 4.2.1 वर्शन 5, हर 5.x वर्शन 6 और 6.0.0 वर्शन 7 बोलता है; हर एक बाकियों को सीधे मना करता है, नए फ़्रेम प्रकार की यही कीमत है।",
} satisfies Record<keyof typeof en, string>;

export default history;
