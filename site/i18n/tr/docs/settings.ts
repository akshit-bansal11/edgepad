import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Buradan başlayın",
  "docs.settings.title": "Ayarlar",
  "docs.settings.lede":
    "Tüm ayarlar tek bir SharedPreferences dosyasında tutulur. Kadran konumları ve hareket haritası enum adlarıyla saklanır; bu nedenle bir eylemi yeniden numaralandırmak asla bir köşeyi sessizce yeniden atamaz.",
  "docs.settings.intro":
    "Telefonda aramalı tek bir Ayarlar ekranı vardır ve tüm ayarlar oradadır. Dokunmatik yüzeydeki ve Kontroller’deki dişli onu açar; başka bir ekrandaki dişli, varsa o ekranın kendi sayfasını açar. Grupları Bağlantı, Dokunmatik yüzey ve kadranlar, Ekranlar ve araçlar, Görünüm ve his ve Yardım’dır. Katmanlar’ın kendi satırı vardır; Görünüm ve his altında ilk sıradadır.",
  "docs.settings.cardSurfaceTitle": "Dokunmatik yüzey ve kadranlar",
  "docs.settings.cardSurfaceBody":
    "Hareketler (sabit tutulan tek parmağın yaptığı, üç ve dört parmak haritası, Şekiller, imleç ve kaydırma hızı, doğal kaydırma), Kadranlar (Köşeler ve Bölünmüş köşeler, Kadran hissi, Kadranları gizle, Yüzen kadranlar) ve Uygulama profilleri.",
  "docs.settings.cardControlsTitle": "Ekranlar ve araçlar",
  "docs.settings.cardControlsBody":
    "Kontroller (simge boyutu, etiketler, sayfa başına kutucuk), Klavye, oyun kumandasının düzen düzenleyicisi, Makrolar (sayfada kaç tane, simge ve etiketler, dizüstü uygulamalarından ekleme), Ekran yakalama ve çizim ve Sunum.",
  "docs.settings.cardSystemTitle": "Bağlantı, Görünüm ve his, Yardım",
  "docs.settings.cardSystemBody":
    "Bağlantı, dizüstülerinizi ve Paylaşım’ı (pano, bildirimler, kamera, dizüstünden denetim, kare hızı) içerir. Görünüm ve his; Katmanlar’ı, görünümü (tema, yön, dil, arka plan) ve erişilebilirliği içerir. Yardım; kılavuzu, Geliştirici modunu ve güncellemelerle Edgepad hakkında’yı içerir.",
  "docs.settings.themeP":
    "Android 12 ve sonrasında tema, sistemin uygulama başına gece moduyla `UiModeManager.setApplicationNightMode` üzerinden uygulanır; Edgepad ayrıca Sistem, Koyu veya Açık seçiminizi hatırlar. Medya parçalarının konumları yüzeyin genişlik ve yüksekliğinin kesirleri olarak saklanır, böylece dikey düzen yatayda biçimini korur.",
  "docs.settings.orientationP":
    "Yön ayarı serbest döndürme değil, bir anahtardır (dikey veya yatay). 4.0.0’dan beri ne seçili olursa olsun yatay açılan klavye, oyun kumandası ve oyun kumandası düzenleyicisi dışında her ekrana uygulanır. 3.0.0’dan o zamana kadar yalnızca kumanda alanı ve onun yerini tutan iki tuval (medya düzeni düzenleyicisi ve şekil tuvali) için geçerliydi; diğer tüm ekranlar telefonu izliyordu.",
  "docs.settings.devicesHeading": "Cihazlar ve bağlantı",
  "docs.settings.devicesP1":
    "Kayıtlı bilgisayarlar Edgepad açıldığında bağlanır. Bağlantıyı kesmek, bilgisayara yeniden dokunana kadar bunu durdurur; kayıtlı bilgisayar yoksa bağlanmak için bir bilgisayara dokunun. Aynı anda birden fazla bilgisayara bağlanabilirsiniz. Etkin olan, kontrollerin yönettiği bilgisayardır; geçiş yapmak için **Etkin yap** seçeneğine dokunun. Kontrolleri açmak için önce bir bilgisayara bağlanın.",
  "docs.settings.devicesP2":
    "**Otomatik yeniden bağlan**, Edgepad açıldığında kayıtlı bilgisayarlara bağlanır ve bağlantı koptuğunda yeniden dener. **Arka planda bağlı kal**, Edgepad küçültüldüğünde bağlantıyı kesme seçeneği içeren bir bildirimle bilgisayarlarınızı bağlı tutar; uygulamadan çıktığınızda bilgisayarlar bağlı kalır ve bağlantıyı o bildirimden kesersiniz. Varsayılan olarak açıktır. Kapalıyken uygulamadan çıktıktan kısa bir süre sonra bağlantı kesilir ve dosya aktarımları başarısız olabilir.",
  "docs.settings.devicesP3":
    "Bir bilgisayar yanıt vermeyi bıraktığında telefon ulaşamadığını söyler, tüm kontroller duraklatılır ve bastığınız hiçbir şey sıraya alınmaz. Kaçıncı yeniden denemede olduğunu gösterir. Vazgeçtikten sonra bilgisayarın uyanık ve Edgepad çalışıyor olduğundan emin olun veya Cihazlar ekranına gidin.",
  "docs.settings.devicesP4":
    "Telefonda bir Wi-Fi veya USB eşleştirme kodu görünüyorsa bunu o bilgisayardaki Edgepad’e yazın; orada bir pencere açılır, açılmazsa bilgisayarda Edgepad’in menüsünü açın. Bilgisayar kodun yanlış olduğunu söylerse **Eşleşmiyorlar** seçeneğine dokunun: yerine başka bir cihaz yanıt veriyor olabilir.",
  "docs.settings.devicesP5":
    "Telefon uygulamasını Ayarlar’dan güncellemek güncellemeyi indirir ve Edgepad’i yeniden başlatır; bu da bilgisayarlarınızın bağlantısını keser ve Android sizden onay isteyebilir. Bir ana sürüm için bilgisayardaki Edgepad’i de aynı sürüme güncelleyin. Android güncellemeyi engellerse Android ayarlarında Edgepad’in güncelleme yüklemesine izin verin, sonra tekrar deneyin.",
  "docs.settings.filesHeading": "Bilgisayarın dosyaları sakladığı yerler",
  "docs.settings.filesTitle": "Bilgisayar dosyaları",
  "docs.settings.filesCaption":
    "Günlük, bildirim alanı menüsünde Günlüğü aç altında da bulunur.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   güvenilen telefonların Bluetooth adresleri, her satırda bir tane
%LOCALAPPDATA%\\Edgepad\\edgepad.log         bağlantılar, reddedilen istekler, düşürülen çerçeveler
                                           ve Windows’un reddettiği giriş grupları
~/Library/Application Support/Edgepad/trusted-phone.txt   Mac’te aynı dosya
~/Library/Logs/Edgepad/edgepad.log                        Mac’te Günlük
~/.config/edgepad/trusted-phone.txt                       Linux’ta aynı dosya
~/.local/share/Edgepad/edgepad.log                        Linux’ta Günlük`,
} satisfies Record<keyof typeof en, string>;

export default settings;
