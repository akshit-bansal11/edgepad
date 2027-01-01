import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "Başvuru",
  "docs.credits.title": "Lisans ve teşekkürler",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "Telefon uygulamasının simgelerinin çoğu ISC lisanslı {lucide} simgelerine göre çizilmiştir, Feather’dan gelen kısımlar MIT lisanslıdır; geri kalanı Edgepad’in kendi simgeleridir. Masaüstü uygulamalarının simgeleri kısmen Lucide’in kendi yolları, kısmen Edgepad’in çizimleridir ve lisans metni exe dosyasının içinde simgelerin yanında yer alır. APK dosyası da bu metni `assets/licenses/Lucide-LICENSE.txt` olarak taşır.",
  "docs.credits.typeface":
    "Yazı tipi, Łukasz Dziedzic tarafından tasarlanan ve SIL Open Font License 1.1 lisansına sahip {lato} yazı tipidir. Her iki uygulama da bu yazı tipini içerir ve lisansı APK içinde `assets/licenses/Lato-OFL.txt` olarak, exe içinde ise yazı tiplerinin yanında yer alır. Bu site kodu aynı lisans altındaki {jetbrainsMono} yazı tipiyle gösterir.",
  "docs.credits.logos":
    "Medya oynatıcıların logoları (Spotify, Netflix, YouTube ve diğerleri) sahiplerinin ticari markalarıdır. Telefon bir logoyu yalnızca bilgisayarda hangi uygulamanın çaldığını göstermek için görüntüler; bu, bu markaların herhangi biri tarafından onaylandığı veya onlarla bağlantılı olduğu anlamına gelmez. SVG dosyaları geliştirici tarafından sağlanmıştır ve sağlandığı gibi çizilir.",
  "docs.credits.deps":
    "Mac uygulamasının üçüncü taraf bağımlılığı yoktur. Windows uygulaması NAudio (ses, MIT), `System.Management` (WMI parlaklığı), QRCoder (eşleştirme QR kodu, MIT) ve {vigemClient} (sanal kumanda istemcisi, MIT) kullanır. Telefon uygulaması {androidSvg} (marka ve logolar), AndroidX Transition ve CameraX ile ZXing (QR okuma) kullanır, hepsi Apache 2.0; JUnit yalnızca testlerdedir.",
  "docs.credits.linux":
    "Linux uygulaması {avalonia}, Avalonia.Desktop ve Avalonia.Themes.Fluent (tümü 12.2.1, bildirim alanı ve pencereler için, MIT) ile Tmds.DBus.Protocol (0.95.2, BlueZ’nin kullandığı D-Bus için, MIT) paketlerine bağımlıdır. Avalonia da beraberinde Linux yerel kütüphaneleriyle birlikte SkiaSharp (3.119.4) ve HarfBuzzSharp (8.3.1.3) paketlerini (tümü MIT) getirir ve bunlar uygulamaya dahil edilir; bu paketlerin kendi THIRD-PARTY-NOTICES.txt dosyası, yerel kütüphanelere derlenmiş kodları (Skia, HarfBuzz, FreeType, libpng, zlib ve diğerleri) kendi lisanslarıyla listeler. Her lisans ilgili paketin kendi nuspec dosyasından okunmuştur.",
  "docs.credits.vigemBus":
    "Sanal oyun kumandasının kendisi, Benjamin Höglinger-Stelzer tarafından geliştirilen BSD 3-Clause lisanslı {vigemBus} sürücüsüdür. Ayrı olarak kurulur ve Edgepad ile birlikte dağıtılmaz.",
  "docs.signing.title": "Kod imzalama politikası",
  "docs.signing.status":
    "Windows uygulamasının sürümleri henüz kod imzalı değil, bu yüzden Windows ilk çalıştırmada uyarır. Her sürümde, her indirmenin sağlama toplamını içeren `SHA256SUMS.txt` ve bu listenin Edgepad'in kendi güncelleme anahtarıyla atılmış imzası olan `SHA256SUMS.txt.sig` bulunur.",
  "docs.signing.applying":
    "Edgepad, ücretsiz sertifika için SignPath Foundation'a başvuruyor. Onaylandıktan sonra: ücretsiz kod imzalama [SignPath.io](signpathIo) tarafından sağlanır, sertifika [SignPath Foundation](signpath) tarafından verilir.",
  "docs.signing.scope":
    "Neler imzalanacak: GitHub Actions'ın Edgepad'in [herkese açık deposundan](repo) derlediği Windows dosyaları. Üçüncü taraf dosyaları bu sertifikayla imzalanmaz.",
  "docs.signing.roles":
    "Kod yazanlar, inceleyenler ve onaylayan: [akshit-bansal11](maintainer). Her imzalama elle onaylanır.",
  "docs.signing.privacy":
    "Gizlilik: [Edgepad neleri kullanıyor](data). Edgepad internete kendiliğinden yalnızca github.com'a en yeni sürümü sormak için (bunu kapatabilirsiniz) ve web adresi açan, kendi simgesi olmayan bir makro için sitenin simgesini almak için çıkar.",
  "docs.signing.report":
    "İmzalı bir dosyayla ilgili sorun bildirmek için GitHub'da bir [güvenlik bildirimi](advisory) açın. GitHub kullanamıyorsanız {email} adresine yazın.",
} satisfies Record<keyof typeof en, string>;

export default credits;
