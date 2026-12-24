import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Başvuru",
  "docs.credits.title": "Lisans ve teşekkürler",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Telefon uygulamasının simgeleri Edgepad’in kendi için çizilmiş simgeleridir. Masaüstü uygulamalarının simgeleri ISC lisanslı {lucide} simgeleridir; Feather’dan alınan birkaç simge ise MIT lisanslıdır. Masaüstü uygulamaları Lucide’in kendi yollarını çizer ve lisans metni exe dosyasının içinde simgelerin yanında yer alır. Uygulama logosundaki müzik notası hâlâ Lucide’e ait olduğu için APK dosyası da bu metni `assets/licenses/Lucide-LICENSE.txt` olarak taşır.",
  "docs.credits.typeface":
    "Yazı tipi, Łukasz Dziedzic tarafından tasarlanan ve SIL Open Font License 1.1 lisansına sahip {lato} yazı tipidir. Her iki uygulama da bu yazı tipini içerir ve lisansı APK içinde `assets/licenses/Lato-OFL.txt` olarak, exe içinde ise yazı tiplerinin yanında yer alır. Bu site kodu aynı lisans altındaki {jetbrainsMono} yazı tipiyle gösterir.",
  "docs.credits.logos":
    "Medya oynatıcıların logoları (Spotify, Netflix, YouTube ve diğerleri) sahiplerinin ticari markalarıdır. Telefon bir logoyu yalnızca bilgisayarda hangi uygulamanın çaldığını göstermek için görüntüler; bu, bu markaların herhangi biri tarafından onaylandığı veya onlarla bağlantılı olduğu anlamına gelmez. SVG dosyaları geliştirici tarafından sağlanmıştır ve sağlandığı gibi çizilir.",
  "docs.credits.deps":
    "Mac uygulamasının üçüncü taraf bağımlılığı yoktur. Windows bilgisayar uygulaması yalnızca NAudio (ses için, MIT), `System.Management` (WMI parlaklık için) ve {vigemClient} (sanal oyun kumandası istemcisi, MIT) paketlerine bağımlıdır. Telefon uygulaması ise {androidSvg} (işareti ve logoları çizmek için, Apache 2.0) paketine ve yalnızca testleri için JUnit’e bağımlıdır.",
  "docs.credits.linux":
    "Linux uygulaması {avalonia}, Avalonia.Desktop ve Avalonia.Themes.Fluent (tümü 12.2.1, bildirim alanı ve pencereler için, MIT) ile Tmds.DBus.Protocol (0.95.2, BlueZ’nin kullandığı D-Bus için, MIT) paketlerine bağımlıdır. Avalonia da beraberinde Linux yerel kütüphaneleriyle birlikte SkiaSharp (3.119.4) ve HarfBuzzSharp (8.3.1.3) paketlerini (tümü MIT) getirir ve bunlar uygulamaya dahil edilir; bu paketlerin kendi THIRD-PARTY-NOTICES.txt dosyası, yerel kütüphanelere derlenmiş kodları (Skia, HarfBuzz, FreeType, libpng, zlib ve diğerleri) kendi lisanslarıyla listeler. Her lisans ilgili paketin kendi nuspec dosyasından okunmuştur.",
  "docs.credits.vigemBus":
    "Sanal oyun kumandasının kendisi, Benjamin Höglinger-Stelzer tarafından geliştirilen BSD 3-Clause lisanslı {vigemBus} sürücüsüdür. Ayrı olarak kurulur ve Edgepad ile birlikte dağıtılmaz.",
} satisfies Record<keyof typeof en, string>;

export default credits;
