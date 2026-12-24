import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "संदर्भ",
  "docs.credits.title": "लाइसेंस और क्रेडिट",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "फ़ोन ऐप के आइकन Edgepad के अपने हैं, उसी के लिए बनाए गए. डेस्कटॉप ऐप्स के आइकन {lucide} के हैं, ISC लाइसेंस; जो कुछ Feather से आए हैं वे MIT हैं. डेस्कटॉप ऐप्स Lucide के अपने पाथ बनाते हैं, और लाइसेंस का टेक्स्ट exe के अंदर आइकन के बगल में आता है. APK भी इसे `assets/licenses/Lucide-LICENSE.txt` के रूप में साथ रखता है, क्योंकि ऐप लोगो का संगीत का नोट अब भी Lucide का ही है.",
  "docs.credits.typeface":
    "टाइपफ़ेस {lato} है, Łukasz Dziedzic का, SIL Open Font License 1.1. दोनों ऐप इसे बंडल करते हैं, और इसका लाइसेंस APK के अंदर `assets/licenses/Lato-OFL.txt` के रूप में और exe के अंदर फ़ॉन्ट के बगल में आता है. यह साइट भी कोड {jetbrainsMono} में सेट करती है, उसी लाइसेंस के तहत.",
  "docs.credits.logos":
    "मीडिया प्लेयर के लोगो (Spotify, Netflix, YouTube और बाकी) अपने-अपने मालिकों के ट्रेडमार्क हैं. फ़ोन उन्हें सिर्फ़ यह बताने के लिए दिखाता है कि लैपटॉप पर कौन-सा ऐप चल रहा है; इससे किसी का समर्थन या किसी से जुड़ाव नहीं जताया जाता. SVG फ़ाइलें मेंटेनर ने दी थीं और जैसी दी गई थीं वैसी ही बनाई गई हैं.",
  "docs.credits.deps":
    "Mac ऐप पर किसी तीसरे पक्ष की निर्भरता नहीं है. Windows लैपटॉप ऐप NAudio (वॉल्यूम के लिए, MIT), `System.Management` (WMI ब्राइटनेस के लिए) और {vigemClient} (वर्चुअल कंट्रोलर का क्लाइंट, MIT) पर निर्भर करता है, और किसी और चीज़ पर नहीं. फ़ोन ऐप {androidSvg} (मार्क और लोगो बनाने के लिए, Apache 2.0) पर निर्भर करता है, और JUnit पर सिर्फ़ अपने टेस्ट के लिए.",
  "docs.credits.linux":
    "Linux ऐप {avalonia}, Avalonia.Desktop और Avalonia.Themes.Fluent (सभी 12.2.1, ट्रे और विंडो के लिए, MIT) और Tmds.DBus.Protocol (0.95.2, D-Bus के लिए, जिसे BlueZ बोलता है, MIT) पर निर्भर करता है. Avalonia आगे अपने साथ SkiaSharp (3.119.4) और HarfBuzzSharp (8.3.1.3) उनकी Linux नेटिव लाइब्रेरीज़ के साथ लाता है, सभी MIT, जो ऐप में बंडल हो जाती हैं; उन पैकेजों की अपनी THIRD-PARTY-NOTICES.txt उस कोड की सूची देती है जो नेटिव लाइब्रेरीज़ में कंपाइल हुआ है (Skia, HarfBuzz, FreeType, libpng, zlib और अन्य), अपने-अपने लाइसेंस के तहत. हर लाइसेंस पैकेज की अपनी nuspec से पढ़ा गया.",
  "docs.credits.vigemBus":
    "वर्चुअल कंट्रोलर खुद {vigemBus} है, BSD 3-Clause लाइसेंस, Benjamin Höglinger-Stelzer का. यह अलग इंस्टॉल है और Edgepad के साथ डिस्ट्रिब्यूट नहीं होता.",
} satisfies Record<keyof typeof en, string>;

export default credits;
