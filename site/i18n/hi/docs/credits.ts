import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "संदर्भ",
  "docs.credits.title": "लाइसेंस और क्रेडिट",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "फ़ोन ऐप के कई आइकन {lucide} को देखकर बनाए गए हैं, ISC लाइसेंस, कुछ हिस्से Feather से MIT के तहत; बाकी Edgepad के अपने हैं. डेस्कटॉप ऐप्स के आइकन में कुछ Lucide के अपने पाथ हैं और कुछ Edgepad ने बनाए हैं, और लाइसेंस का टेक्स्ट exe के अंदर आइकन के बगल में आता है. APK भी इसे `assets/licenses/Lucide-LICENSE.txt` के रूप में साथ रखता है.",
  "docs.credits.typeface":
    "टाइपफ़ेस {lato} है, Łukasz Dziedzic का, SIL Open Font License 1.1. दोनों ऐप इसे बंडल करते हैं, और इसका लाइसेंस APK के अंदर `assets/licenses/Lato-OFL.txt` के रूप में और exe के अंदर फ़ॉन्ट के बगल में आता है. यह साइट भी कोड {jetbrainsMono} में सेट करती है, उसी लाइसेंस के तहत.",
  "docs.credits.logos":
    "मीडिया प्लेयर के लोगो (Spotify, Netflix, YouTube और बाकी) अपने-अपने मालिकों के ट्रेडमार्क हैं. फ़ोन उन्हें सिर्फ़ यह बताने के लिए दिखाता है कि लैपटॉप पर कौन-सा ऐप चल रहा है; इससे किसी का समर्थन या किसी से जुड़ाव नहीं जताया जाता. SVG फ़ाइलें मेंटेनर ने दी थीं और जैसी दी गई थीं वैसी ही बनाई गई हैं.",
  "docs.credits.deps":
    "Mac ऐप की कोई बाहरी निर्भरता नहीं है। Windows ऐप NAudio (आवाज़, MIT), `System.Management` (WMI चमक), QRCoder (पेयरिंग QR कोड, MIT) और {vigemClient} (वर्चुअल कंट्रोलर क्लाइंट, MIT) पर निर्भर है। फ़ोन ऐप {androidSvg} (चिह्न और लोगो), AndroidX Transition और CameraX, और ZXing (QR पढ़ना) पर निर्भर है, सब Apache 2.0, और JUnit सिर्फ़ टेस्ट के लिए।",
  "docs.credits.linux":
    "Linux ऐप {avalonia}, Avalonia.Desktop और Avalonia.Themes.Fluent (सभी 12.2.1, ट्रे और विंडो के लिए, MIT) और Tmds.DBus.Protocol (0.95.2, D-Bus के लिए, जिसे BlueZ बोलता है, MIT) पर निर्भर करता है. Avalonia आगे अपने साथ SkiaSharp (3.119.4) और HarfBuzzSharp (8.3.1.3) उनकी Linux नेटिव लाइब्रेरीज़ के साथ लाता है, सभी MIT, जो ऐप में बंडल हो जाती हैं; उन पैकेजों की अपनी THIRD-PARTY-NOTICES.txt उस कोड की सूची देती है जो नेटिव लाइब्रेरीज़ में कंपाइल हुआ है (Skia, HarfBuzz, FreeType, libpng, zlib और अन्य), अपने-अपने लाइसेंस के तहत. हर लाइसेंस पैकेज की अपनी nuspec से पढ़ा गया.",
  "docs.credits.vigemBus":
    "वर्चुअल कंट्रोलर खुद {vigemBus} है, BSD 3-Clause लाइसेंस, Benjamin Höglinger-Stelzer का. यह अलग इंस्टॉल है और Edgepad के साथ डिस्ट्रिब्यूट नहीं होता.",
  "docs.signing.title": "कोड साइनिंग नीति",
  "docs.signing.status":
    "Windows ऐप की रिलीज़ अभी कोड साइन नहीं हैं, इसलिए Windows पहली बार चलाने पर चेतावनी देता है। हर रिलीज़ में `SHA256SUMS.txt` होता है, जिसमें हर डाउनलोड का चेकसम है, और `SHA256SUMS.txt.sig`, जो Edgepad की अपनी अपडेट कुंजी से बना उस सूची का हस्ताक्षर है।",
  "docs.signing.applying":
    "Edgepad मुफ़्त प्रमाणपत्र के लिए SignPath Foundation में आवेदन कर रहा है। मंज़ूरी के बाद: मुफ़्त कोड साइनिंग [SignPath.io](signpathIo) की ओर से, प्रमाणपत्र [SignPath Foundation](signpath) का।",
  "docs.signing.scope":
    "क्या साइन होगा: Windows की वे फ़ाइलें जिन्हें GitHub Actions, Edgepad की [सार्वजनिक रिपॉज़िटरी](repo) से बनाता है। तीसरे पक्ष की फ़ाइलें इस प्रमाणपत्र से साइन नहीं होतीं।",
  "docs.signing.roles":
    "कमिट करने वाले, समीक्षक और मंज़ूरी देने वाले: [akshit-bansal11](maintainer)। हर साइनिंग को हाथ से मंज़ूरी दी जाती है।",
  "docs.signing.privacy":
    "निजता: [Edgepad क्या इस्तेमाल करता है](data)। अपने आप Edgepad इंटरनेट पर सिर्फ़ github.com से नया वर्शन पूछने जाता है, जिसे आप बंद कर सकते हैं, और ऐसे मैक्रो के लिए साइट का आइकन लाने, जो कोई वेब पता खोलता है और जिसका अपना आइकन नहीं है।",
  "docs.signing.report":
    "साइन की हुई फ़ाइल में समस्या बताने के लिए GitHub पर [सुरक्षा एडवाइज़री](advisory) खोलें। अगर आप GitHub इस्तेमाल नहीं कर सकते, तो {email} पर ईमेल करें।",
} satisfies Record<keyof typeof en, string>;

export default credits;
