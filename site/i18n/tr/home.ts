import type en from "../en/home";

/** The landing page, its demo video and its two figures. */
const home = {
  "hero.title": "Bilgisayarınız, odanın öbür ucundan.",
  "hero.download": "İndir",

  "demo.title": "Önceki bir sürümün üç dakikadan kısa turu.",
  "demo.captions": "İngilizce (görüntüdeki altyazılarla aynı)",
  "demo.fallback": "Demo videosunu indir",
  "demo.chaptersNav": "Demo bölümleri",
  "demo.chapters": "Bölümler",
  "demo.download": "Demoyu indir (MP4, 13 MB)",
  "demo.chapter.what": "Nedir",
  "demo.chapter.surface": "Kumanda alanı",
  "demo.chapter.type": "Yaz ve oynat",
  "demo.chapter.present": "Sunum ve ekran yakalama",
  "demo.chapter.move": "Öğeleri taşı",
  "demo.chapter.developers": "Geliştiriciler için",
  "demo.chapter.small": "Küçük ayrıntılar",
  "demo.chapter.straight": "Açık sözlülük",
  "demo.chapter.get": "Edinin",

  "setup.title": "Edgepad’in geliştirildiği masa.",
  "setup.lede":
    "Telefon klavyenin yuvasında duruyor; ses düzeyi, çalan parça, bilgisayar yükü, ağ hızı ve yapay zeka kullanım sınırları tek ekranda görünüyor.",
  "setup.deskAlt":
    "Monitör, bilgisayar, klavye ve farenin bulunduğu koyu renkli bir masa. Edgepad çalışan bir telefon klavyenin üstündeki yuvada duruyor.",
  "setup.phoneAlt":
    "Telefonun yakından görünümü: Edgepad’in köşe kadranları, saat, kullanım halkaları, ağ hızı, CPU ve bellek halkaları ile medya düğmeleri görünüyor.",
  "setup.screenAlt":
    "Aynı Edgepad ekranının ekran görüntüsü: köşelerde ses 35, yakınlaştırma, uygulama değiştirici ve sekmeler kadranları; ortada çalan bir şarkı.",

  "features.title": "Telefon ekranının tamamı kumanda alanıdır.",
  "features.lede":
    "Her dokunuş başladığı yere göre sınıflandırılır: bir köşe bölgesinin içindeyse dokunuş bitene kadar o kadrana aittir, bir medya öğesinin veya üst düğmenin üzerindeyse düğme basışıdır, diğer her yerde ise dokunmatik yüzeydir.",
  "features.more": "Diğer özellikler",
  "feature.dials.title": "Köşe kadranları",
  "feature.dials.body":
    "Ses, parlaklık, yakınlaştırma ve daha fazlasını değiştirmek için herhangi bir köşedeki kadran boyunca kaydırın. Saat yönü değeri artırır.",
  "feature.trackpad.title": "Dokunmatik yüzey",
  "feature.trackpad.body":
    "Köşeler arasındaki tüm alan işaretçiyi hareket ettirir. Tek parmak tıklar, iki parmak kaydırır ve sağ tıklar, üç ve dört parmak atadığınız işlemleri yapar.",
  "feature.media.title": "Medya",
  "feature.media.body":
    "Ne çaldığını ve hangi uygulamada olduğunu görün. Önceki, oynat/duraklat ve sonraki düğmeleri yerleştirdiğiniz yerde durur. Birden fazla oynatıcı açıksa geçiş yapmak için kartı kaydırın.",
  "feature.keyboard.title": "Klavye",
  "feature.keyboard.body":
    "Tam bir ekran klavyesi. Değiştirici tuşlara dokunun veya basılı tutun. Yatay açılır.",
  "feature.files.title": "Dosya gönder",
  "feature.files.body":
    "Bir dosyayı veya klasörü iki yönde taşıyın: Wi-Fi ve USB ile her boyutta, Bluetooth ile 2 GB’a kadar; Kontroller › Gönder, paylaşım menüsü ya da dizüstünün tepsisi ve “Gönder” ile. Çok dosya sırayla gider, kesilen aktarım sürer.",
  "feature.presenter.title": "Sunucu ve lazer işaretçi",
  "feature.presenter.body":
    "Telefondan, ses tuşlarıyla da sonraki ve önceki slayta geçin. Lazer alanı bilgisayarda kırmızı bir nokta çizer ve geride iz bırakmaz.",
  "feature.stats.title": "İstatistikler",
  "feature.stats.body":
    "Kontroller › İstatistikler, bilgisayarın veya bu telefonun işlemcisini, belleğini, disklerini ve pilini, ayrıca ağ hızını ve kendiniz başlattığınız bir hız testini gösterir. Bilgisayarın Entegrasyonlar penceresinde Sistem istatistikleri seçeneğini açın.",
  "feature.history.title": "Pano tarihçesi",
  "feature.history.body":
    "Bilgisayardan ve telefondan yapılan son kopyalamalar. Yeniden göndermek için birine dokunun. Windows’ta Win+Alt+V kısayoluyla açılan bir pano paneli de vardır.",
  "feature.overlays.title": "Katmanlar",
  "feature.overlays.body":
    "Saat, istatistik, ağ ve şimdi çalıyor dokunmatik yüzeyin arkasında durur ve asla dokunuş almaz; her biri 10 veya daha çok stilde. Ayarlar › Görünüm ve his › Katmanlar.",
  "feature.profiles.title": "Uygulama profilleri",
  "feature.profiles.body":
    "Kadranlar ve hareketler dizüstünde öndeki uygulamayla değişir. Otomatik profiller varsayılan olarak açıktır. Windows, Mac ve X11’li Linux.",
  "feature.airMouse.title": "Hava faresi",
  "feature.airMouse.body":
    "Bir parmağınız dokunmatik yüzeyde dururken işaretçiyi hareket ettirmek için telefonu eğin. Parmağınızı kaldırdığınızda durur.",
  "feature.floating.title": "Yüzen kadranlar",
  "feature.floating.body":
    "Kadranları telefondaki diğer uygulamaların üzerinde tutun. Android’in diğer uygulamaların üzerinde görüntüleme iznini ve Bağlı kal özelliğini gerektirir.",
  "feature.power.title": "Güç",
  "feature.power.body":
    "Kontroller penceresinden bilgisayarı kilitleyin, uyutun, hazırda bekletin, yeniden başlatın veya kapatın. Yeniden başlatma ve kapatma 60 saniye bekler; telefondan veya bilgisayardan iptal edebilirsiniz. Her bilgisayar yalnızca desteklediği seçenekleri gösterir.",
  "feature.tile.title": "Hızlı Ayarlar kutucuğu",
  "feature.tile.body":
    "Android’in hızlı ayarlarında bir kutucuk ve Bağlı kal bildiriminde oynat/duraklat ile ses düğmeleri.",
  "feature.update.title": "Yerinde güncelleme",
  "feature.update.body":
    "Telefonda Sonra ve Bu sürümü atla seçenekleri sunulur. Windows, Mac ve Linux uygulamaları ise kendilerini değiştirmeden önce imzalı bir dosya özeti listesini denetler.",
  "feature.notifications.title": "Dizüstü bildirimleri",
  "feature.notifications.body":
    "Windows veya Linux dizüstünün bildirimlerini telefonda, telefonunkileri dizüstünde gösterin. İkisi de siz açana kadar kapalıdır.",
  "feature.ai.title": "Geliştiriciler için: Geliştirici ekranı",
  "feature.ai.body":
    "İsteğe bağlıdır, bilgisayarın Entegrasyonlar penceresinde bağlanana kadar kapalıdır. Claude Code, Codex, Gemini CLI ve OpenCode oturumları için sınırları ve harcamaları görün, isteklerini telefondan onaylayın.",
  "feature.uses.title": "Edgepad’in kullandıkları",
  "feature.uses.body":
    "Uygulamaların istediği her izni, her ağ hedefini ve bunların ne için kullanıldığını listeleyen bir sayfa. Ayarlar › Hakkında ve güncellemeler.",
  "feature.gamepad.title": "Oyun kumandası",
  "feature.gamepad.body":
    "Odanın öbür ucundan oyun oynayın. Windows’ta ViGEmBus ile gerçek bir Xbox kumandasıdır; o olmadan klavye tuşları gönderir ve bunu belirtir.",
  "feature.bindings.title": "Sizin oyun kumandanız, sizin atamalarınız",
  "feature.bindings.body":
    "Her denetimi yerleştirin, boyutlandırın, etiketleyin ve atayın. Düzenler her oyun için ayrı saklanır.",
  "feature.shapes.title": "Şekiller",
  "feature.shapes.body":
    "Basılı tutun, ardından bir eylem veya makro çalıştırmak için bir şekil çizin. Hiçbir şeyle eşleşmeyen bir çizim hiçbir şey yapmaz.",
  "feature.macros.title": "Makrolar",
  "feature.macros.body":
    "Bir uygulama, belge, klasör veya web adresi açan, kısayol tuşuna basan, metin yazan ya da komut çalıştıran düğmeler. Bunları klasörlere ayırın veya bir klasörü tek dokunuşla içindeki tüm uygulamaları açan bir sahneye dönüştürün. Bunları bilgisayarda siz seçersiniz; telefon yalnızca basar.",
  "feature.annotate.title": "Çizim ve imza",
  "feature.annotate.body":
    "Telefonu kalem olarak kullanıp bilgisayar ekranına çizin, silin veya ekran görüntüsü üzerinde izi kaybolan bir lazer kalemle işaret edin. Ya da imza atıp saydam bir PNG olarak kaydedin.",
  "feature.capture.title": "Ekran yakalama",
  "feature.capture.body":
    "Bilgisayarın kendi kısayoluyla ekran görüntüsü alın veya kayıt başlatın ve telefondan sürükleyerek bölgeyi seçin.",
  "feature.clipboard.title": "Panoyu paylaş",
  "feature.clipboard.body":
    "Birinde kopyalayın, diğerinde yapıştırın: metin ve resimler. İlk çalıştırmada siz seçmedikçe kapalıdır.",
  "feature.laptops.title": "Birden çok bilgisayar",
  "feature.laptops.body":
    "Birden çok bilgisayara bağlı kalın ve Bilgisayar değiştir kadranıyla geçiş yapın.",
  "feature.connected.title": "Bağlı kal",
  "feature.connected.body":
    "Edgepad simge durumuna küçültüldüğünde bir bildirim bağlantıyı canlı tutar. Varsayılan olarak açıktır; Ayarlar’dan kapatabilirsiniz.",
  "feature.security.title": "Güvenlik düzeyleri ve PIN",
  "feature.security.body":
    "Bir telefona bir kez güvenin veya ayrıca PIN isteyin: her telefon için bir kez ya da her bağlantıda.",
  "feature.live.title": "Canlı durum",
  "feature.live.body":
    "Kadranlar bilgisayarın gerçek ses düzeyini, sessiz durumunu ve parlaklığını gösterir; bilgisayarda yapılan değişiklikleri izler.",

  "how.title": "İki program, tek bir birleşim, arada hiçbir şey yok.",
  "how.lede":
    "Alışılmış seçenekler, yalnızca medya tuşu gönderen bir kumanda uygulaması ya da sesi değiştirmek için hesap ve sunucu isteyen bir uzak masaüstü uygulamasıdır. Edgepad önce bir denetim yüzeyidir: ekran ve kamera görünümleri kendi iki cihazınız arasında çalışan eklerdir.",
  "how.pair.title": "Kulaklık gibi bir kez eşleştirin",
  "how.pair.body":
    "Telefonu bilgisayarın kendi Bluetooth ayarlarından eşleştirin ve kodu iki tarafta da onaylayın. Hesap yoktur. Wi-Fi ve USB isteğe bağlıdır, bilgisayarın menüsünden siz açana kadar kapalıdır ve tek kullanımlık bir eşleştirme kodu kullanır. Bilgisayar bir kez “AD güvenilsin mi?” diye sorar; bir telefonu daha sonra Güvenlik… bölümünden unutabilirsiniz.",
  "how.send.title": "Telefon dokunuşları gönderir, bilgisayar uygular",
  "how.send.body":
    "Telefon bir dokunuşu taşıma, tıklama veya kaydırma gibi küçük bir iletiye dönüştürür. Her iletinin ne yapacağına bilgisayar karar verir; böylece telefon bir eylem isteyebilir ama asla yeni bir eylem uyduramaz. Eşleşmiş bir telefon güvenilir bir giriş cihazıdır: yalnızca kendi telefonunuza güvenin.",
  "how.report.title": "Bilgisayar geri bildirim gönderir",
  "how.report.body":
    "Ses, parlaklık ve ne çaldığı geri gönderilir; böylece kadranlar bilgisayarla uyumlu kalır. Protokol ayrıntıları belgelerdedir.",
  "how.transport.title": "Aktarım",
  "how.transport.body":
    "Varsayılan olarak Bluetooth Classic RFCOMM: zaten eşleşmiş iki cihaz arasında sunucu ve keşif olmadan sıralı, şifreli bir bayt akışı. İsteğe bağlı Wi-Fi ve USB bağlantıları 47321 numaralı bağlantı noktasını dinler ve altı basamaklı bir kodla bir kez eşleşir. Çerçeveler 2 ila 258 bayttır ve toplu işlem başına tek bir yazmada gönderilir; biriken işaretçi hareketleri gönderilmeden önce tek bir harekette birleştirilir, böylece yavaş bir bağlantı gecikmek yerine yetişir.",
  "how.protocol": "Bayt bayt hat protokolü",

  "beam.phone": "Telefon",
  "beam.phoneDetail": "Dokunuşu tanır",
  "beam.link": "Bağlantı",
  "beam.linkDetail": "Bluetooth veya açıksa Wi-Fi ve USB",
  "beam.laptop": "Bilgisayar",
  "beam.laptopDetail": "Eylemi çalıştırır",
  "beam.caption":
    "Çerçeveler bilgisayara gider. Ses, sessiz durumu, parlaklık ve ne çaldığı geri döner.",

  "figure.label":
    "Telefonun denetim yüzeyi: dört köşenin her birinde bir kadran, üstte dört düğme, ortada medya parçaları ve kalan her yerde dokunmatik yüzey.",
  "figure.title": "Telefonun kumanda alanı",
  "figure.volume": "SES",
  "figure.brightness": "PARL",
  "figure.scrub": "SAR",
  "figure.zoom": "ZOOM",
  "figure.trackpad": "Dokunmatik yüzey",

  "limits.title": "Yapmayacakları.",
  "limits.lede":
    "Varsayılan Bluetooth bağlantısının kendi sınırları, arada sunucu olmamasının bedelidir. Rahatsız edici diye burada hiçbir şey gizlenmez.",
  "limits.link":
    "Varsayılan bağlantı Bluetooth’tur, bu nedenle iki uçta da olması gerekir ve başka bir odaya ya da internete ulaşmaz. Wi-Fi ve USB bağlantıları isteğe bağlıdır ve bir Android telefon ile bir Windows bilgisayarda denenmiştir; Mac veya Linux bilgisayarda denenmemiştir.",
  "limits.testing":
    "Mac ve Linux hâlâ test aşamasında. Kullanmak sizin sorumluluğunuzda. Android telefon ve Windows dizüstü uygulamaları gerçek cihazlarda kullanıldı; Mac ve Linux uygulamaları çoğunlukla CI’daki otomatik testlerle denetleniyor ve Linux arm64 derlemesi hiçbir cihazda çalıştırılmadı.",
  "limits.release":
    "Telefon ve dizüstü aynı sürümden olmalı. 6.x yarısı protokol 7 konuşur, eski yarıyı reddeder ve hangi tarafın güncelleneceğini söyler.",
  "limits.system":
    "Bazı özellikler sisteme bağlıdır: telefon dizüstü bildirimlerini yalnızca Windows ve Linux’tan gösterir, Android 9’da telefon sesini dizüstüne gönderemez, uygulama profilleri Windows, Mac ve X11’li Linux’ta çalışır, Win+Alt+V pano paneli Windows’tadır. Windows 10’da web kamerasını Zoom, Teams ve tarayıcılar görür, ancak Windows Kamera uygulaması görmez.",
  "limits.requirements":
    "Bilgisayar tarafı için Windows 10 sürüm 2004 veya üzeri (64 bit), macOS 13 veya üzeri ya da BlueZ içeren 64 bit bir Linux bilgisayar gerekir. Telefon tarafı için Android 9 veya üzeri gerekir.",
  "limits.unsigned":
    "Edgepad.exe kod imzalı değildir, bu yüzden ilk kez çalıştırdığınızda SmartScreen uyarı verir.",
  "limits.gamepad":
    "Oyun kumandasının sanal denetleyicisi, kendiniz kurduğunuz üçüncü taraf imzalı bir çekirdek sürücüsü olan ViGEmBus gerektirir. Geliştiricisi tarafından Kasım 2023’te arşivlenmiştir ve güncelleme almaz, ancak imzalıdır ve çalışmaya devam eder. O olmadan oyun kumandası bunun yerine klavye tuşları gönderir ve bilgisayar telefona hangi modda olduğunu bildirir.",
  "limits.elevated":
    "Görev Yöneticisi ve yönetici olarak çalışan her program, Edgepad de yönetici olarak çalıştırılmadıkça telefonu yoksayar. Kilit ekranına, UAC istemlerine ve Ctrl+Alt+Del ekranına hiç ulaşılamaz.",
  "limits.all": "Bilinen tüm sınırlar, etiketlenmiş olarak",

  "proof.title": "İki kullanıcının sözleri ve bir video.",
  "proof.video": "YouTube’da video",
  "proof.videoLanguage": "Portekizce",
  "proof.numbers": "Ölçülen değerler",
  "proof.response": "Gidiş dönüş yanıt süresi (ortanca ve aralık)",
  "proof.wifi": "Wi-Fi",
  "proof.bluetooth": "Bluetooth",
  "review.source": "Kaynak",

  "get.title": "Her iki uygulama da {version} sürümünden.",
  "get.lede":
    "Her zaman ikisini de aynı sürümden kurun: protokol sürümleri farklı olduğunda iki uygulama el sıkışma sırasında birbirini reddeder ve bunu bildirir. Bu sürüm protokol sürümü {protocol} ile haberleşir.",
  "get.laptop": "Bilgisayar",
  "get.laptopRequirement": "Windows 10 2004+",
  "get.laptopStep1":
    "İndirin. Tek bir bağımsız 64 bit dosya; bilgisayarda .NET gerekmez.",
  "get.laptopStep2":
    "Çalıştırın. SmartScreen önce şunu sorar: Ek bilgi, ardından Yine de çalıştır.",
  "get.laptopStep3":
    "Görev çubuğunun bildirim alanında çalışır. İsterseniz Wi-Fi ve USB bağlantıları seçeneğini oradan açın: Wi-Fi ve USB adımları kurulum kılavuzundadır.",
  "get.laptopStep4":
    "İsteğe bağlı: oyun kumandasının gerçek bir denetleyici gibi çalışmasını istiyorsanız ViGEmBus’ı kurun. Diğer her şey onsuz çalışır.",
  "get.phone": "Telefon",
  "get.phoneRequirement": "Android 9+",
  "get.phoneStep1":
    "İndirin ve açın. Tarayıcı veya Android uyarı verirse izin verin: Yine de indir, ardından yüklemeye izin vermek için Ayarlar, Play Protect sorarsa Yine de yükle.",
  "get.phoneStep2":
    "İlk açılışta Yakındaki cihazlara izin ver seçeneğini onaylayın. Bluetooth üzerinden zaten eşleşmiş bilgisayarları gösterir ve Wi-Fi ve USB seçeneğini açarsanız ağınızdaki bilgisayarları bulur.",
  "get.phoneStep3": "Uygulamayı açın, bilgisayara dokunun; kumanda alanı karşınızda.",
  "get.testingTitle":
    "Mac ve Linux sürümleri hâlâ test aşamasındadır. Lütfen kendi sorumluluğunuzda kullanın.",
  "get.testingBody":
    "Gerçek bir bilgisayarda çalıştırılan sürüm Windows uygulamasıdır. Mac uygulaması CI ortamında derlenmiş ve birim testlerinden geçirilmiştir, Linux uygulaması ise henüz bir Linux bilgisayarda çalışırken görülmemiştir. Pürüzlerle karşılaşmayı bekleyin ve bulduklarınızı bildirin. Mac’te bilgisayar uygulaması {mac} dosyasıdır; macOS ilk başta açmayı reddeder, bu yüzden Sistem Ayarları > Gizlilik ve Güvenlik altından Yine de Aç seçeneğini seçin. Linux’ta ise {linux}{arm} dosyasıdır ve sudo ./install.sh komutuyla kurulur.",
  "get.testingArm": "(veya ARM makinede {file})",
  "get.testingSteps": "Mac ve Linux kurulum adımları",
  "get.windows": "Windows için indir",
  "get.android": "Android için indir",
  "get.all": "Tüm indirmeler",
  "get.guide": "Tam kurulum kılavuzu",
  "get.free":
    "Ücretsizdir ve MIT lisanslıdır. Açılacak bir hesap, ulaşılacak bir sunucu ve geri gönderilen hiçbir veri yoktur: her iki uygulama da depodadır ve sürüm bu depodan GitHub Actions tarafından derlenir.",
  "hero.sub":
    "Edgepad, Android telefonu Windows, Mac veya Linux dizüstünüz için dokunmatik yüzeye, medya kumandasına ve denetim paneline dönüştürür.",
  "hero.demo": "Demoyu izle",
  "stage.hint": "Deneyin: telefonun üzerinde sürükleyin.",
  "figure.volumeRange": "Ses düzeyi",
  "how.facts":
    "İkisi bir kez eşleşir, sonra doğrudan bağlantıyla konuşur. Wi-Fi ve USB isteğe bağlıdır, yalnızca ekran ve kamera için gerekir; hesap, sunucu ve telemetri yoktur, MIT lisanslıdır.",
  "review.rating": "5 üzerinden {rating}",
  "feature.screen.title": "Dizüstü ekranı telefonda",
  "feature.screen.body":
    "Windows veya Mac dizüstünden ya da X11 üzerindeki Linux'tan, Wi-Fi veya USB ile izleyin ve dokunun. Kilitli dizüstü asla gösterilmez.",
  "feature.phoneScreen.title": "Telefon ekranı dizüstünde",
  "feature.phoneScreen.body":
    "Wi-Fi veya USB ile, Windows dizüstünde. Android her seferinde sorar ve siz açana kadar dizüstünden denetim kapalıdır.",
  "feature.webcam.title": "Webcam olarak telefon",
  "feature.webcam.body":
    "Wi-Fi veya USB ile, Windows 10 ve 11'de: Zoom, Meet, Teams veya OBS'de Edgepad Camera'yı seçin. Windows Kamera uygulaması onu yalnızca Windows 11'de gösterir.",
  "feature.laptopCamera.title": "Dizüstü kamerası telefonda",
  "feature.laptopCamera.body":
    "Bir Windows dizüstünün kamerasını Wi-Fi veya USB ile görün. Siz dizüstünde izin verene kadar kapalıdır.",
  "proof.conditions":
    "Android 13 ve Windows 11. Başka cihaz ve ağlarda sayılar farklı olur.",
  "proof.reconnect": "Dokunduktan sonra yeniden bağlanma",
  "proof.wifi5": "5 GHz Wi-Fi",
  "proof.wifi24": "2,4 GHz'de yaklaşık 11 ms ({range})",
  "proof.screenValue":
    "60'a ayarlıyken saniyede 60 görüntü (58–60); 120 Hz telefonda 120'ye ayarlıyken yaklaşık 100 (94–107)",
  "proof.webcamValue": "saniyede yaklaşık 30 görüntü, 2 sn içinde canlı",
  "proof.files": "5 GHz Wi-Fi üzerinden dosyalar",
  "proof.filesValue": "Telefona 14–17 MB/s, dizüstüne 15–16 MB/s",
  "proof.reconnectValue":
    "USB ve 2,4 GHz Wi-Fi'de 0,5 sn'nin altında, Bluetooth'ta yaklaşık 0,5 sn (0,31–0,56)",
  "proof.phoneApp": "Telefon uygulaması",
  "proof.phoneAppValue":
    "yaklaşık 0,22 sn'de açılır ve bağlıyken 51–65 MB bellek kullanır",
} satisfies Record<keyof typeof en, string>;

export default home;
