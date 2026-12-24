import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "संदर्भ",
  "docs.history.title": "संस्करण इतिहास",
  "docs.history.lede":
    "पूरा रिकॉर्ड {changelog} में है, जो Keep a Changelog का पालन करता है. संस्करण Semantic Versioning का पालन करते हैं.",
  "docs.history.noteLabel": "दोनों हिस्से, एक ही रिलीज़",
  "docs.history.note":
    "जब दोनों ऐप्स के प्रोटोकॉल संस्करण अलग हों, तो हैंडशेक पर दोनों एक-दूसरे को मना कर देते हैं, और यह बता भी देते हैं. 1.0.0 से 2.3.0 तक सभी संस्करण 3 बोलते हैं, इसलिए इनमें से कोई भी दो आपस में चल जाते हैं, और नए कंट्रोल सिर्फ़ मिलती-जुलती जोड़ी को ही पता हैं. 3.0.0 से 3.5.0 तक संस्करण 4 बोलते हैं, 4.0.0 से 4.2.1 तक संस्करण 5 और हर 5.x रिलीज़ संस्करण 6 बोलती है; हर एक दूसरों को सीधे मना कर देता है, और नए फ़्रेम टाइप की यही कीमत है.",
} satisfies Record<keyof typeof en, string>;

export default history;
