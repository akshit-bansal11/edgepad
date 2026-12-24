import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "Başvuru",
  "docs.decisions.title": "Tasarım kararları",
  "docs.decisions.lede":
    "Bunların her birinin düşünülmüş ve reddedilmiş gerçek bir alternatifi vardı. Gerekçe kuralla birlikte saklanır; çünkü gerekçesinden koparılan bir kural, onu okuyan bir sonraki kişi tarafından yeniden tartışmaya açılır.",
  "docs.decisions.rejected": "Reddedildi",
  "docs.decisions.transportQ": "Neden Bluetooth Classic RFCOMM?",
  "docs.decisions.transportA":
    "Sunucu ve keşif olmadan, zaten eşleştirilmiş iki cihaz arasında her iki uçta sıralı ve şifreli bir bayt akışı sağlar. Bluetooth aynı zamanda temel gereksinimdi. Wi-Fi ve USB bağlantıları 4.0.0’dan beri isteğe bağlı bir eklentidir.",
  "docs.decisions.transportR":
    "BLE GATT: Bir GATT sunucusu olarak Windows bağdaştırıcılar arasında güvenilmezdir ve sıralı bir akış istenirken GATT veri paketi biçimindedir. Wi-Fi veya LAN: ortak bir ağ ve keşif adımı gerektirdiği için varsayılan değil isteğe bağlı bir eklentidir.",
  "docs.decisions.csharpQ": "Bilgisayar tarafı için neden .NET üzerinde C#?",
  "docs.decisions.csharpA":
    "Windows Bluetooth (WinRT), SendInput, Core Audio ve WMI API’lerinin tümü .NET’te birinci sınıf desteklenir ve kendi kendine yeten tek dosyalık exe bilgisayarda hiçbir kurulum gerektirmez. Linux uygulaması da C# olduğu için protokol, güven ve dağıtım kodunu Windows uygulamasıyla paylaşır.",
  "docs.decisions.csharpR": "Seçenek olarak açık bırakılan Python.",
  "docs.decisions.trayQ": "Neden Windows hizmeti yerine bildirim alanı uygulaması?",
  "docs.decisions.trayA":
    "Hizmetler oturum 0’da çalışır ve ne masaüstüne giriş gönderebilir ne de kullanıcının ses oturumuna ulaşabilir. Edgepad, HKCU Run anahtarı üzerinden oturum açılışında başlayan kullanıcı bazlı bir bildirim alanı uygulamasıdır.",
  "docs.decisions.binaryQ":
    "Neden JSON satırları yerine ikili sabit boyutlu çerçeveler?",
  "docs.decisions.binaryA":
    "Gecikme öncelik hâline geldi; bu nedenle her çerçeve 1 baytlık bir tür ve uzunluğu o türe göre sabitlenmiş bir yükten oluşur. Bilinmeyen bir tür bağlantıyı kapatır.",
  "docs.decisions.semanticQ":
    "Telefon neden tuş vuruşları yerine anlamsal çerçeveler gönderir?",
  "docs.decisions.semanticA":
    "Telefon hareketleri tanır; her eylem kimliğinin ne yaptığını belirleyen tablo bilgisayara aittir. Bu, iki tarafın bağımsız olarak sürümlenebilmesini sağlar ve bilinmeyen bir kimliği yanlış çalıştırmak yerine düşürülebilecek bir şey hâline getirir.",
  "docs.decisions.fixturesQ": "Protokol tabloları neden düz metin dosyalarıdır?",
  "docs.decisions.fixturesA":
    "Her iki test paketi de çalışma zamanında protocol/frames.txt ve protocol/actions.txt dosyalarını okur; böylece tek bir dosya iki kod tabanındaki doğrulamaları yürütür ve tek taraflı bir kodlayıcı/çözücü değişikliği testi başarısız kılar. JVM birim testlerinde org.json hata fırlatan bir taslak olduğu için JSON yerine düz metin kullanılmıştır.",
  "docs.decisions.viewsQ": "Android’de neden Compose yerine platform görünümleri?",
  "docs.decisions.viewsA":
    "AGP 9 Kotlin’i kendi derler ve geçiş kılavuzu altında Compose derleyici eklentisinden hiç söz etmez. Ham MotionEvents ve arabelleksiz dağıtım için kumanda alanının her hâlükârda özel bir View olması gerekir. Sonuç olarak JUnit uygulamanın tek bağımlılığıdır.",
  "docs.decisions.trustQ": "Neden eşleştirme kodu yerine ilk kullanımda güven?",
  "docs.decisions.trustA":
    "Bluetooth eşleştirmesi zaten bilgisayarın kendi Bluetooth ayarlarında yapılmıştır ve her bağlantıda yeniden kod sormak, işletim sisteminin düzgün yaptığı bir adımın daha zayıf bir ikinci sürümü olurdu. Her telefon bir kez sorulur ve sahibi onayladığında adresine göre hatırlanır; Güvenlik… penceresi bunları her biri için Unut düğmesiyle listeler ve Tümünü unut… seçeneğini içerir. 4.0.0’dan beri sahibi, üzerine altı haneli bir PIN eklemek için Düzey 2 veya 3’ü seçebilir. Yalnızca bir milyon olasılık olduğundan tahmin etmeyi engelleyen şey kilitlemedir ve eşleştirme kapı olarak kalır.",
  "docs.decisions.dropQ": "Bilinmeyen kimlikler neden reddedilmek yerine düşürülür?",
  "docs.decisions.dropA":
    "Bozuk biçimli bir çerçeve (yanlış tür, uzunluk, sihirli bayt veya bayrak baytı) bağlantıyı kapatır. Bu tarafın bilmediği bir şeyi adlandıran düzgün biçimli bir çerçeve ise düşürülür ve sayılır. Bu, daha yeni bir telefonun daha eski bir bilgisayarla konuşmasını sağlar ve yeni kimliklerin protokol sürümünü artırmayı gerektirmemesinin nedenidir.",
  "docs.decisions.brightnessQ": "Parlaklık neden kendi iş parçacığında çalışır?",
  "docs.decisions.brightnessA":
    "Bir WMI çağrısı bir çerçeveden çok daha yavaştır. Parlaklık yazmalarını sıraya koymak, bir kadran sürüklemesini parmak ilerledikçe daha da geciktirirdi; bu nedenle iş parçacığı yalnızca en son değeri tutar.",
  "docs.decisions.releaseQ":
    "Bir oturum sona erdiğinde giriş gönderici neden her şeyi serbest bırakır?",
  "docs.decisions.releaseA":
    "Bir uygulama geçişi sırasında Alt gerçekten çerçeveler boyunca basılı tutulur. Hareketin ortasında kopan bir bağlantı, aksi hâlde bilgisayarda Alt tuşunu (veya bir fare düğmesini) basılı bırakırdı.",
  "docs.decisions.lockQ":
    "Kilitle neden Win+L göndermek yerine LockWorkStation çağırır?",
  "docs.decisions.lockA": "Windows, dışarıdan gönderilen bir Win+L tuşunu yok sayar.",
  "docs.decisions.placementQ": "Kadranlar neden köşelere sabitlenmiştir?",
  "docs.decisions.placementA":
    "Birkaç sürüm boyunca kadranlar kenar boyunca serbestçe yerleştirilebiliyordu. On bir türün dört adlandırılmış yer için yarışması bir ayarlar ekranının sunabileceği bir seçim olduğu, kenar boyunca keyfi bir konum ise uğraştırıcı olduğu için dört köşeye geri döndüler. Köşe yayı ekranın kendi yuvarlatmasını izler.",
  "docs.decisions.twofingerQ": "İki parmak hareketleri neden artık atanamaz?",
  "docs.decisions.twofingerA":
    "Kaydırmak için sürükleme, yakınlaştırmak için kıstırma ve sağ tıklamak için dokunma bir elin dokunmatik yüzeyden zaten beklediği hareketlerdir. Bunlara farklı yanıt veren bir telefon yapılandırılmış değil bozuk gibi görünür. Üç ve dört parmak atanabilir kalır.",
  "docs.decisions.vigemQ":
    "Oyun kumandası neden kendinizin kurduğu bir sürücüye ihtiyaç duyar?",
  "docs.decisions.vigemA":
    "Windows’ta bir kullanıcı modu programının oyun kumandası sunmasının bir yolu yoktur. XInput okuyan bir oyun veri yolundaki bir cihazı okur; bu nedenle bir tane üretmek bir çekirdek sürücüsü gerektirir ve ViGEmBus zaten var olan imzalı sürücüdür. Edgepad istemci kütüphanesine başvurur, sürücü varsa onunla konuşur ve yoksa (çoğu bilgisayardaki durum budur) klavye tuşları göndermeye döner; ayrıca sessizce başarısız olmak yerine hangi durumda olduğunu söyler.",
  "docs.decisions.vigemR":
    "Sürücüyü Edgepad ile dağıtmak veya kurmak: sessizce bir çekirdek sürücüsü kuran tek dosyalık bir exe başkasının bilgisayarına yapılacak bir şey değildir ve exe kod imzalı değildir. Kendi sürücümüzü yazmak: imzasız bir sürücü test imzalama modu gerektirir; sanal bir Hassas Dokunmatik Yüzeyin reddedilme nedeni de budur. Tuşlarla kalmak: sekiz pusula sektörüne nicemlenmiş bir çubuk analog olamaz ve yalnızca oyun kumandası okuyan bir oyun hiçbir şey görmez.",
  "docs.decisions.unistrokeQ":
    "Hiçbir şeyle eşleşmeyen bir şekil neden hiçbir şey yapmaz?",
  "docs.decisions.unistrokeA":
    "Eşleştirici bir çizgiyi çizdiğiniz her şekle göre puanlar ve tetiklenmeden önce hem yeterince yüksek bir puan hem de ikinci en iyiye karşı yeterince geniş bir fark gerektirir. İkisinden birinin altında hiçbir şey çalışmaz. Alternatifi, bir karalamanın en yakın atamayı tetiklemesidir ve bu hiç yanıt vermemekten kötüdür: yanlış makro çoktan bir şey açmıştır.",
  "docs.decisions.unistrokeR":
    "Her zaman en yakın eşleşmeyi çalıştırmak. Ayrıca uzun bir I ile yuvarlak bir O’yu aynı lekeye çeviren $1 eksen bazlı kutu sığdırma yöntemi ve ters dönmüş bir C bir C olmadığı için $1 döndürme normalleştirmesi.",
  "docs.decisions.layoutnamesQ":
    "Çakışan bir oyun kumandası düzen adı neden sonuna sayı alır?",
  "docs.decisions.layoutnamesA":
    "İkinci bir düzeni Elden Ring olarak kaydetmek size Elden Ring 2 verir. Üzerine yazmak geri alınamayan bir düzenlemeyi çöpe atardı ve reddetmek ise tam ekran bir tuval üzerindeki açılır pencerede bulunmayan bir hata gösterme alanı gerektirirdi. Yerleşik bir adla kaydetmek aynı adda ikinci bir satır eklemek yerine o düzeni gölgeler; böylece Edgepad’in kendi Xbox düzeni her zaman geri alınabilir ve asla başka bir ada taşınamaz.",
  "docs.decisions.monogramQ":
    "Çalan uygulama neden simgesi yerine monogram olarak gösterilir?",
  "docs.decisions.monogramA":
    "Bilgisayar uygulamanın adını TEXT türü 1 olarak gönderir ve telefon ilk harfini bir halka içinde çizer. Simge bit eşlemini göndermek RFCOMM üzerinden çok daha büyük çerçeveler anlamına gelir; ayrıca Win32 ve paketlenmiş uygulamalar simgelerini farklı yerlerde tutar. SVG olarak sağlanan oynatıcı logoları verildiği gibi çizilir.",
  "docs.decisions.themeQ": "Tema neden sistemin uygulama bazlı gece modunu kullanır?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode sistem tarafından hatırlanır; bu nedenle Edgepad bunun için kendi tercihini saklamaz. Yüzey beyaz üzerine siyah veya siyah üzerine beyazdır; üründe vurgu rengi yoktur.",
  "docs.decisions.singleinstanceQ":
    "Yeni bir bilgisayar kopyası eskisinden neden çıkmasını ister?",
  "docs.decisions.singleinstanceA":
    "Adlandırılmış bir mutex ve bir çıkış olayı: yeni kopya olayı ayarlar ve kilit için en fazla on saniye bekler; alamazsa nedenini açıklar. Diğer işlemi sonlandırmak fazla sert olduğu ve tutmak istediğiniz bir kopyayı da öldüreceği için reddedildi.",
  "docs.decisions.versionednamesQ": "Sürüm dosyaları neden sürümleriyle adlandırılır?",
  "docs.decisions.versionednamesA":
    "Aynı telefon veya bilgisayardaki birden fazla indirmenin ayırt edilebilmesi için: dördüncü bir Edgepad (3).apk yerine Edgepad-4.0.0.apk. Eylül 2026’ya kadar releases/latest/download/Edgepad.apk bağlantısının her zaman en yeni derlemeye gitmesi için sabit adları vardı, ancak bu bağlantıyı kullanan bir şey yoktu. CI yapıtları, süreleri dolduğu ve GitHub oturum açma gerektirdiği için dağıtım kanalı olarak reddedildi.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
