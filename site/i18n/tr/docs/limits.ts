import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "Başvuru",
  "docs.limits.title": "Bilinen sınırlar",
  "docs.limits.lede":
    "Ne yapılmadığı, neyin doğrulanmadığı ve hangi bilinçli ödünlerin verildiği burada yer alır. Rahatsız edici olduğu için hiçbir şey gizlenmez.",
  "docs.limits.kindNotBuilt": "yapılmadı",
  "docs.limits.kindUnverified": "doğrulanmadı",
  "docs.limits.kindAccepted": "kabul edildi",
  "docs.limits.rttTitle": "Gidiş dönüş süreleri tek bir cihaz çiftinde ölçüldü",
  "docs.limits.rttBody":
    "24 Aralık 2026’da bir Android 13 telefon ile bir Windows bilgisayar arasında uygulamanın kendi göstergesi USB üzerinden yaklaşık 7 ms, Wi-Fi üzerinden 11 ms ve Bluetooth üzerinden 33 ms gösterdi. Bu, bir mesajın gidip gelme süresidir; dokunuştan işaretçinin hareketine kadar geçen süre değildir ve diğer cihazlarda farklılık gösterir.",
  "docs.limits.feelTitle": "His sabitleri ilk tahminlerdir",
  "docs.limits.feelBody":
    "TrackpadRecognizer’da işaretçi kazancı, dp başına kaydırma birimi, yakınlaştırma ve geçiş adım boyutları; Dial’da dp başına temel birim, adım başına birim ve dokunsal çentik boyutu; ControlSurface’de kadran boyutları ve dokunma derinlikleri; PadAxis’te çubuk ölü bölgesi. Bunlar ölçülmek yerine hisse göre ayarlanmıştır; bu nedenle hassasiyet ayarlarını zevkinize göre değiştirmeniz gerekebilir.",
  "docs.limits.shapesTitle": "Hiçbir gerçek çizgi şekil eşiklerine göre puanlanmadı",
  "docs.limits.shapesBody":
    "Shapes içindeki MIN_SCORE ve MIN_MARGIN sabitleri, ne kadar yakınlığın yeterli olduğuna ve tetiklenmeden önce en iyi eşleşmenin ikincisini ne kadar farkla geçmesi gerektiğine karar verir. Buradaki diğer tüm his sabitleri gibi ikisi de ölçülmemiş tahminlerdir ve şekiller çok kolay veya yeterince kolay tetiklenmiyorsa ayarlamaya değer iki sayı bunlardır.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus arşivlenmiştir ve bakımı yapılmamaktadır",
  "docs.limits.vigemArchivedBody":
    "Sanal oyun kumandası, yazarının Kasım 2023’te arşivlediği üçüncü taraf imzalı bir çekirdek sürücüsüdür; güncelleme almaz. İmzalı kalmaya devam eder ve bugün kurulup çalışır; Edgepad bunu değiştiremez. Edgepad bu sürücüyü ne dağıtır ne kurar, onsuz da çalışır ve oyun kumandası ekranında iki moddan hangisinde olduğunu söyler. Sürücüyü kabul etmeyi bırakan bir Windows sürümü oyun kumandasını da devre dışı bırakıp klavye modunu bırakacaktır.",
  "docs.limits.vigemReconnectTitle":
    "Oturum ortasında kurulan bir ViGEmBus yeniden bağlanana kadar fark edilmez",
  "docs.limits.vigemReconnectBody":
    "Oyun kumandası ekranı her açıldığında telefon PAD_ATTACH gönderdiği ve eksik bir sürücüyü yeniden denemek her basışta bir yoklama ve günlük satırı oluşturacağı için sürücü bağlantı başına bir kez aranır ve yanıt saklanır. Bunun bedeli, zaten takip ettiğiniz bir kurulumdan sonra bir kez yeniden bağlanmaktır.",
  "docs.limits.layout2xTitle":
    "2.x ile kaydedilen bir oyun kumandası düzeni taşınmaz, reddedilir",
  "docs.limits.layout2xBody":
    "2.x düzeninde taşınabilecek bir oyun kumandası ataması yoktur, dolayısıyla taşımak yanıltıcı olurdu; yerini artık gerçek bir oyun kumandası olan ilk yerleşik düzen alır. Sürüklenen konumlar bir kez kaybolur. Eski tek düzen anahtarı güncellemede yine bir kez okunur; böylece zaten 3.0 kodlamasındaki bir düzenleme silinmek yerine kitaplığın ilk girdisi olur.",
  "docs.limits.overlayTitle": "Katman modu yapılmadı",
  "docs.limits.overlayBody":
    "Ön plan hizmetiyle canlı tutulan ve ekranda ne varsa onun üzerinde yalnızca kadranları çizen bir mod planlanmıştır ancak henüz yoktur. Katman modunda Android’in kendi hareketlerinden hiçbir şey geri alınamaz; bu nedenle köşe sürüklemeleri asistan hareketi veya bildirim gölgesi tarafından çalınabilir.",
  "docs.limits.backlightTitle": "Klavye arka ışığı kadranı yok",
  "docs.limits.backlightBody":
    "Bu özellik istendi. Windows’un bilgisayar klavyesi arka ışığı için genel bir API’si yoktur: üreticinin kendi sürücüsü ve yardımcı programından geçer. Windows Dynamic Lighting yalnızca uyumlu RGB cihazları kapsar ve belirli bir bilgisayarın klavyesinin bunlardan biri olup olmadığı kontrol edilmemiştir. Tahmin yürütmek yerine açık bırakılmıştır.",
  "docs.limits.backGestureTitle": "Android’in geri hareketi kenarın bir kısmını alır",
  "docs.limits.backGestureBody":
    "Her kadran için geri hareketi dışlaması istenir, ancak Android dikey kenar başına en fazla 200dp’ye izin verir ve alt kenar hiç ayrılabilir değildir. Bazı düzenlerde hareketle gezinme açıkken bir kadranın bölümleri geri hareketine yenilir. Tam ekran modu bunu hafifletebilir; test edilmemiştir.",
  "docs.limits.seekingTitle": "Sarma işlemi oynatıcıya bağlıdır",
  "docs.limits.seekingBody":
    "Medya konumu Windows’un sistem medya taşıma kontrollerinden okunur ve sarma işlemi, oynatıcının izin vermediği yerlerde düşürülen TryChangePlaybackPositionAsync yöntemiyle yapılır. Tarayıcılar siteye göre değişir.",
  "docs.limits.backgroundTabTitle":
    "Arka plandaki tarayıcı sekmesi tarayıcının adını korur",
  "docs.limits.backgroundTabBody":
    "Pencereye yalnızca öndeki sekme başlık verir; bu nedenle arka plan sekmesinde oynayan bir yayın tarayıcı olarak bildirilir. Paketlenmiş bir uygulama ise kendi kimliğiyle eşleştirilir.",
  "docs.limits.elevatedTitle": "SendInput yükseltilmiş pencerelere ulaşamaz",
  "docs.limits.elevatedBody":
    "Yükseltilmiş bir pencere, bir UAC istemi veya güvenli masaüstü dışarıdan gönderilen girişi sessizce reddeder. Bu, Windows’un onları koruma şeklidir. Reddedilen istekler sayılır ve oturum başına bir kez günlüğe yazılır.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe kod imzalı değildir",
  "docs.limits.unsignedExeBody":
    "SmartScreen her indirmede uyarı gösterir. Küçük bir kitle için kabul edilebilirdir; ancak trafik yönlendirildiğinde en büyük vazgeçme noktasıdır.",
  "docs.limits.macAdHocTitle":
    "Mac uygulaması geçici (ad hoc) imzalıdır ve noter onaylı değildir",
  "docs.limits.macAdHocBody":
    "Projenin Apple Developer ID’si yoktur; bu nedenle macOS ilk açılışta siz Yine de Aç seçeneğini seçene kadar uygulamayı reddeder ve her yeni sürümü farklı bir uygulama olarak görür, dolayısıyla her güncellemeden sonra giriş kontrolü izninin yeniden verilmesi gerekir. Zip dosyasını SHA256SUMS.txt dosyasına göre doğrulayın.",
  "docs.limits.macHardwareTitle": "Mac uygulaması gerçek bir Mac’te çalıştırılmadı",
  "docs.limits.macHardwareBody":
    "CI’da derlendi ve birim testlerinden geçti. Bluetooth, giriş gönderme, ses veya ekrana dokunan hiçbir şey donanımda denenmedi ve henüz şimdi çalıyor bilgisi, düzey göstergesi veya sanal oyun kumandası yok.",
  "docs.limits.linuxHardwareTitle":
    "Linux uygulaması bir Linux bilgisayarda çalışırken görülmemiştir",
  "docs.limits.linuxHardwareBody":
    "CI’da derlenir ve birim testlerinden geçer. BlueZ, uinput, ses sunucusu, bildirim alanı veya çizim katmanına dokunan hiçbir şey bir Linux bilgisayarda çalışırken görülmemiştir. Görev görünümü, masaüstünü göster, arama, bildirimler ve masaüstü değiştirme kısayolları GNOME ve KDE için masaüstü başına seçilmiştir ve bellekten yazılmıştır; ikisi de olmayan bir masaüstü bunları düşürür. Wayland’de birleştirici katmanın her zaman üstte isteğini yok sayabileceğinden çizim elden geldiğince çalışır. Doğrulanmamış tüm öğeler docs/LINUX.md dosyasında listelenir.",
  "docs.limits.artifactSizesTitle": "Yapıt boyutları",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe, sıkıştırılmamış yaklaşık 143 MB’tan sıkıştırılmış tek dosya olarak yaklaşık 58,5 MB’a düşmüştür. Edgepad.apk, R8 kapalıyken çoğunlukla Kotlin standart kütüphanesi olmak üzere yaklaşık 2,3 MB’tır. Hata değil, takip konusudur.",
  "docs.limits.notGoalsTitle": "Amaçlanmayanlar",
  "docs.limits.notGoalsBody":
    "Hesap yok, sunucu yok, telemetri yok ve web dağıtımı yok: Edgepad, GitHub Releases üzerinden yerel uygulamalar olarak dağıtılır ve barındırılacak bir şey yoktur. Varsayılan Bluetooth bağlantısı başka bir odaya veya internete ulaşmaz ve buna yönelik de değildir; isteğe bağlı Wi-Fi bağlantısı yerel ağda kalır.",
} satisfies Record<keyof typeof en, string>;

export default limits;
