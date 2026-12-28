import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "Buradan başlayın",
  "docs.settings.title": "Ayarlar",
  "docs.settings.lede":
    "Tüm ayarlar tek bir SharedPreferences dosyasında tutulur. Kadran konumları ve hareket haritası enum adlarıyla saklanır; bu nedenle bir eylemi yeniden numaralandırmak asla bir köşeyi sessizce yeniden atamaz.",
  "docs.settings.intro":
    "Her ekranın kendi dişli simgesi arkasında kendi ayarları vardır ve bir özelliğin ayarları yalnızca orada bulunur. 4.0.0’dan beri eski tekil ayar merkezi bu şekilde ayrılmıştır. Telefonun Ayarlar ekranı şu sırayla bölümlere ayrılır: Kumanda alanı, Klavye, Oyun kumandası, Makrolar, Sunum kumandası, Ekran yakalama ve Çizim, Pano ve dosyalar, Geliştirici, Cihazlar ve bağlantı, Uygulama görünümü, Dil, Yardım ile Hakkında ve güncellemeler. Ekran yakalama ve Çizim ayrıca kalem rengini, kalınlığını ve opaklığını da içerir.",
  "docs.settings.cardSurfaceTitle": "Kumanda alanı ayarları",
  "docs.settings.cardSurfaceBody":
    "Kumanda alanının dişli simgesinden açılır: Dokunmatik yüzey (işaretçi ve kaydırma hızı, doğal kaydırma, üç ve dört parmak haritası ve varsayılan olarak kapalı olan ekran ipuçları), Şekiller (çizin, atayın, silin), Tek parmakla basılı tutma, Kadranlar (Köşeler ve Köşeleri böl, Uygulama profilleri, Kadran hissi (kaydırma hassasiyeti, ortak veya kadran türüne özel, kadran uzunluğu ve yüksekliği, dokunsal titreşimler, yuvarlak sayılara yapışma, canlı önizlemeyle), Kadranları gizle ve Yüzen kadranlar) ve Ekran (Katmanlar ve Arka plan: kontrol rengi, kumanda alanının arkasında renk, gradyan veya görüntü ve üzerinde ızgara, nokta veya dama deseni).",
  "docs.settings.cardControlsTitle": "Klavye, oyun kumandası ve makrolar",
  "docs.settings.cardControlsBody":
    "Her birinin kendi dişli simgesi vardır ve kendi kontrolüyle ilgili her şeyi barındırır: klavyenin metin boyutu, oyun kumandasının tuvali ve düzen kitaplığı, bir sayfada kaç makro görüneceği, bir makro düğmesinin yalnızca simgesini mi yoksa simgesiyle etiketini mi göstereceği ve bilgisayarın uygulamalarından makro ekleme.",
  "docs.settings.cardSystemTitle": "Sistem ayarları",
  "docs.settings.cardSystemBody":
    "Cihazlar ekranının dişli simgesinden veya Kumanda alanı ayarlarının son satırından açılır ve yalnızca her yerde geçerli olan ayarları içerir: bilgisayar, tema, dikey veya yatay yön, Arka planda bağlı kal, Dil (Android 13 ve üzerinde 15 dil), kılavuz ve güncellemeler. Kılavuz ilk çalıştırmada ve yeniden buradan açılır.",
  "docs.settings.themeP":
    "Tema, `UiModeManager.setApplicationNightMode` üzerinden ayarlanan sistemin kendi uygulama bazlı gece modudur; dolayısıyla Edgepad bunun için kendi tercihini saklamaz. Medya parçası konumları kumanda alanının genişlik ve yüksekliğinin kesirleri olarak saklanır; böylece dikeyde yapılan bir düzen yatayda şeklini korur.",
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
