import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "Buradan başlayın",
  "docs.install.title": "İndirme ve kurulum",
  "docs.install.lede":
    "İki taraf da aynı sürümden gelir: {version}. Aşağıdaki bağlantılar doğrudan her dosyaya gider; [tüm indirmeler](allDownloads) GitHub sürüm sayfasındadır. Her zaman ikisini de aynı sürümden kurun: sürümleri farklı olduğunda iki taraf el sıkışma sırasında birbirini reddeder ve her biri hangisinin daha eski olduğunu söyler.",
  "docs.install.testingNoteLabel": "Test aşamasında",
  "docs.install.testingNoteP1":
    "**Mac ve Linux hâlâ test aşamasındadır. Lütfen kendi sorumluluğunuzda kullanın.**",
  "docs.install.testingNoteP2":
    "Gerçek bir bilgisayarda çalıştırılan sürüm Windows uygulamasıdır. Mac uygulaması CI’da derlendi ve birim testlerinden geçti; Linux uygulaması ise henüz gerçek bir Linux bilgisayarda çalışırken görülmedi. Pürüzlere hazırlıklı olun ve bulduklarınızı bildirin.",
  "docs.install.tabPhone": "Telefon",
  "docs.install.windowsVersionBadge": "Windows 10 sürüm 2004 veya üzeri",
  "docs.install.windowsArchBadge": "64 bit",
  "docs.install.windowsStep1":
    "{file} dosyasını indirin. Kendi kendine yeten tek bir dosyadır; başka bir şey kurmanız gerekmez ve bilgisayarda .NET olması gerekmez.",
  "docs.install.windowsStep1Setup":
    "{file} dosyasını indirip çalıştırın: Edgepad'i yönetici hakları ve .NET gerektirmeden hesabınıza kurar. Kurmadan kullanmak için bunun yerine {portable} dosyasını indirin: aynı uygulama, tek bir taşınabilir dosya.",
  "docs.install.windowsStep2":
    "Çalıştırın. Kod imzalı olmadığı için önce SmartScreen sorar: **Ek bilgi**, ardından **Yine de çalıştır** seçeneğini seçin.",
  "docs.install.windowsStep3":
    "Görev çubuğunun bildirim alanında çalışır. Menü üstten alta şu şekildedir: bir telefonun bağlı olup olmadığı, varsa **Güncelleme var**, dikkatinizi gerektiren herhangi bir şey için bir satır (örneğin **Windows Güvenlik Duvarı’ndan izin ver…**), ardından **Wi-Fi ve USB bağlantıları**, **Panoyu paylaş**, **Windows ile başlat**, **Makrolar…**, **Güvenlik…**, **Belgeler**, **Günlüğü aç** ve **Edgepad’den çık**. Ayrıca **Dosya gönder**, **Pano geçmişi**, **Entegrasyonlar…** ve girişin yükseltilmiş pencerelere ulaşmasını sağlayan **Yönetici olarak yeniden başlat** satırlarını da içerir.",
  "docs.install.windowsUpdateP":
    "Uygulama kendini yerinde günceller: sürümün imzalı dosya özeti listesini kontrol eder, ardından kendini değiştirir. Daha yeni bir {file} dosyasını elle çalıştırmak, çalışan kopyadan çıkmasını ister ve onun yerini alır. Aynı sürümü iki kez başlatmak “Edgepad zaten çalışıyor” mesajını gösterir ve ikinci kopya kapanır.",
  "docs.install.vigemNoteLabel": "İsteğe bağlı: oyun kumandası için ViGEmBus",
  "docs.install.vigemNoteP1":
    "Oyun kumandası bu sürücü olmadan da çalışır. Her kontrol bir klavye tuşuna atanabilir ve bilgisayarda oyun kumandası sürücüsü olmadığında (çoğu bilgisayardaki durum budur) gönderilen şey budur.",
  "docs.install.vigemNoteP2":
    "{vigemBus} sürücüsünü kurarsanız Edgepad bunun yerine Windows’a gerçek bir sanal Xbox oyun kumandası takar. Yalnızca oyun kumandası kabul eden oyunlar böylece telefondan oynanabilir ve bir çubuk dört tuş yerine gerçek bir çubuk olur: çubuklar ve tetikler tam analog aralığını taşır. Bu, üçüncü bir taraftan gelen imzalı bir çekirdek sürücüsüdür; Edgepad tarafından değil, sizin tarafınızdan kurulur.",
  "docs.install.vigemNoteP3":
    "Hangisini kullandığınızı tahmin etmek zorunda kalmazsınız. Bilgisayar oyun kumandası için gelen her isteği bir `PAD_STATUS` belirteciyle yanıtlar ve oyun kumandası ekranı sessizce çalışmamak yerine *klavye modu* yazdığını ve bunun üç nedenden hangisi olduğunu söyler. Edgepad çalışırken kurulan bir ViGEmBus sonraki yeniden bağlantıda fark edilir.",
  "docs.install.macVersionBadge": "macOS 13 veya üzeri",
  "docs.install.macArchBadge": "Apple Silicon ve Intel",
  "docs.install.macStep1":
    "`Edgepad.app` içeren {file} dosyasını indirin. Uygulamalar klasörüne taşıyın ve açın.",
  "docs.install.macStep2":
    "Noter onaylı olmadığı için macOS ilk başta uygulamayı reddeder: Sistem Ayarları > Gizlilik ve Güvenlik altında **Yine de Aç** seçeneğini seçin.",
  "docs.install.macStep3":
    "Menü çubuğunda çalışır. İstendiğinde Bluetooth’a izin verin, ardından giriş kontrolü bölmesini (Erişilebilirlik; macOS 27’den itibaren Cihaz Denetimi ve Veri Erişimi [Device Control and Data Access]) açmak için menüden **Edgepad’in bu Mac’i denetlemesine izin ver…** seçeneğini seçin. Bu izin olmadan macOS uygulamanın gönderdiği her işaretçi hareketini ve tuş basımını sessizce yok sayar.",
  "docs.install.macStep4":
    "Aynı menüdeki **Oturum açıldığında başlat** seçeneği uygulamanın çalışır kalmasını sağlar. İzni verdikten sonra giriş hâlâ çalışmıyorsa Edgepad’i menü çubuğundan kapatıp yeniden açın.",
  "docs.install.macAfterUpdateLabel": "Güncellemeden sonra",
  "docs.install.macAfterUpdateNote":
    "İmza geçici (ad hoc) olduğu için macOS her yeni sürümü farklı bir uygulama olarak görür ve güncellemeden sonra giriş izninin yeniden verilmesi gerekir.",
  "docs.install.macTestingNote":
    "Mac uygulaması CI’da derlendi ve birim testlerinden geçti, ancak henüz gerçek bir Mac’te çalıştırılmadı ve sanal oyun kumandası yok. Music ve Spotify için şimdi çalıyor bilgisini ve konumunu gösterir. Wi-Fi bağlantıları sunar; USB desteklenmez. Farklılıklar README dosyasında listelenir.",
  "docs.install.linuxBadge": "BlueZ’li 64 bit Linux",
  "docs.install.linuxStep1":
    "{file} dosyasını indirin ve {sums} dosyasına göre doğrulayın.",
  "docs.install.linuxStep1WithArm":
    "{file} dosyasını (veya ARM makinede {armFile} dosyasını) indirin ve {sums} dosyasına göre doğrulayın.",
  "docs.install.linuxStep2":
    "Dosyayı açın ve yükleyiciyi root olarak çalıştırın (komutlar aşağıda).",
  "docs.install.linuxStep3":
    "Oturumunuzun `/dev/uinput` erişimi alması için bir kez oturumu kapatıp yeniden açın, ardından başlatıcıdan Edgepad’i açın veya `edgepad` komutunu çalıştırın.",
  "docs.install.linuxCodeTitle": "Linux’ta kurulum",
  "docs.install.linuxCodeCaption":
    "Ardından bir kez oturumu kapatıp yeniden açın. sudo ./install.sh /opt/edgepad başka bir önek altına kurar, sudo ./install.sh --uninstall ise kaldırır.",
  "docs.install.linuxInstallerLabel": "Yükleyici ne yapar",
  "docs.install.linuxInstallerP1":
    "`install.sh` yalnızca dosyaları kopyalar ve bir modül yükler; hiçbir şey indirmez. `edgepad` dosyasını `/usr/local/bin` dizinine, başlatıcı girdisini ve simgeyi `/usr/local/share` altına, bir udev kuralını `/etc/udev/rules.d` dizinine ve `uinput` kaydını `/etc/modules-load.d` dizinine koyar, ardından `modprobe uinput` çalıştırır. `--uninstall` bunların tümünü kaldırır ve ayarlarınızı `~/.config/edgepad` içinde bırakır.",
  "docs.install.linuxInstallerP2":
    "Uygulama kendi kendine yeten tek bir dosyadır; bu yüzden .NET kurulu olması gerekmez. Bluetooth için BlueZ, ses kadranı için `wpctl` (PipeWire) veya `pactl`, Kilitle ve parlaklık için systemd-logind, dosya, klasör veya web adresi açan makrolar ile Günlüğü aç ve Belgeler için `xdg-open` gerektirir. Düz ASCII olmayan metinleri yazmak için Wayland’de `wl-copy` veya X11’de `xclip` isteğe bağlıdır. GNOME, bildirim alanı simgesini göstermek için AppIndicator uzantısına ihtiyaç duyar.",
  "docs.install.linuxTestingNote":
    "Wayland’de çizim XWayland altında çalışır ve birleştirici her zaman üstte isteğini yok sayabilir; bu nedenle elden geldiğince çalışır: telefon bir Çizim kutucuğunu yalnızca çalışabildiğinde gösterir. Görev görünümü, masaüstünü göster, arama, bildirimler ve masaüstü değiştirme kısayolları masaüstü ortamına göre değişir; GNOME ve KDE tabloları bellekten yazılmıştır ve doğrulanmamıştır, başka herhangi bir masaüstünde ise bu eylemler hiçbir şey yapmaz. Depodaki `docs/LINUX.md` dosyası çalışır durumda görülmemiş her şeyi listeler.",
  "docs.install.phoneVersionBadge": "Android 10 veya üzeri",
  "docs.install.phoneStep1":
    "Telefonda {file} dosyasını indirin ve açın. Tarayıcı bu tür dosyaların cihazınıza zarar verebileceği konusunda uyarırsa **Yine de indir** seçeneğine dokunun.",
  "docs.install.phoneStep2":
    "Android tarayıcının (veya Dosyalar uygulamasının) uygulama yükleyemeyeceğini söylerse **Ayarlar** seçeneğine dokunun ve bilinmeyen uygulamaları yüklemesine izin verin, sonra geri dönün. Play Protect sorarsa **Yine de yükle** seçeneğini seçin. İstemler Android sürümüne ve üreticiye göre değişir.",
  "docs.install.phoneStep3":
    "İlk çalıştırmada **Yakındaki cihazlar** iznine izin verin. Edgepad bu izni Bluetooth üzerinden zaten eşleştirilmiş bilgisayarları görmek ve Wi-Fi ve USB bağlantılarını açarsanız ağınızda bulunan bilgisayarları bulmak için kullanır.",
  "docs.install.phoneStep4":
    "Sonraki sürümler bu sürümün üzerine kurulur ve ayarlarınızı korur. Telefon bir bildirim gösterir ve **Sonra** ile **Bu sürümü atla** seçeneklerini sunar; **Ayarlar > Hakkında ve güncellemeler** ve bilgisayardaki **Güncelleme var** satırı da size haber verir. İki tarafı birlikte güncelleyin.",
  "docs.install.pairingHeading": "Eşleştirme ve ilk bağlantı",
  "docs.install.pairingStep1":
    "Bluetooth için telefonu bilgisayarla bir kez bilgisayarın kendi ayarlarında eşleştirin: Windows **Ayarlar > Bluetooth ve cihazlar**, macOS **Sistem Ayarları > Bluetooth** veya Linux masaüstünüzün Bluetooth ayarları. İşletim sistemi gösterdiğinde kodu her iki tarafta da onaylayın. Edgepad bu adıma hiçbir şey eklemez. Wi-Fi ve USB bunun yerine kendi tek kullanımlık eşleştirme kodunu kullanır (aşağıya bakın).",
  "docs.install.pairingStep2":
    "Edgepad’i bilgisayarın görev çubuğunun bildirim alanında veya Mac’te menü çubuğunda çalışır durumda tutun. Telefon bağlanmayı denemeden önce çalışıyor olmalıdır: bilgisayar tarafında keşif veya yeniden deneme yoktur.",
  "docs.install.pairingStep3":
    "Telefonda Edgepad’i açın ve bilgisayara dokunun. İlk seferde bilgisayar **NAME cihazına güvenilsin mi?** (NAME telefondur) diye sorar; orada **Güven** seçeneğini seçin. Eşleştirilmiş her telefon bir kez sorulur ve güvendiğiniz her telefon hatırlanır. Telefonları unutmak için bildirim alanı veya menü çubuğu menüsünde **Güvenlik…** penceresini açın: güvenilen telefonları her biri için **Unut** düğmesiyle listeler ve **Tümünü unut…** seçeneğini içerir. Bilgisayarı aynı anda bir telefon kontrol eder: bağlanan güvenilen bir telefon bağlı olanın yerini alır ve değiştirilen telefon Tekrar dene ile yeniden bağlanmadan önce 30 saniye reddedilir.",
  "docs.install.pairingStep4":
    "Telefon bilgisayarı hatırlar ve uygulama açıldığında yeniden bağlanır. Tamamlanmış bir el sıkışmadan sonra bağlantı koparsa telefon iki saniye arayla en fazla on kez yeniden dener ve bunu bildirir; **Denemeyi bırak** düğmesi bunu daha erken sonlandırır. Bilerek bağlantıyı kesmek yeniden denemeye yol açmaz. Telefon bağlandığınız her bilgisayara bağlı kalır ve hangisini kontrol edeceğinizi siz seçersiniz; Bağlı kal açıkken Edgepad küçültüldüğünde bir bildirim bağlantıyı tutar ve “NAME bilgisayarına yeniden bağlanılıyor…” mesajıyla yeniden denemeyi sürdürür. Panoyu paylaş kapalı, Bağlı kal ise açık başlar; ikisi de ilk çalıştırmada gösterilir.",
  "docs.install.wifiHeading": "Wi-Fi ve USB bağlantıları",
  "docs.install.wifiIntro":
    "İsteğe bağlıdır, siz açana kadar kapalıdır. Wi-Fi ve USB bir Android telefon ile bir Windows bilgisayarda denendi, Mac veya Linux bilgisayarda denenmedi; oralarda pürüzlere hazırlıklı olun.",
  "docs.install.wifiStep1":
    "Bilgisayarda bildirim alanı menüsünden **Wi-Fi ve USB bağlantıları** seçeneğini açın (Mac’te **Wi-Fi bağlantıları**; orada USB desteklenmez). İlk çalıştırmada bilgisayar **Telefonlar bu bilgisayarı bulabilsin mi?** diye sorar: **İzin ver** seçeneğini seçin.",
  "docs.install.wifiStep2":
    "Windows’ta güvenlik duvarı istemine izin verin veya menüden bir kez **Windows Güvenlik Duvarı’ndan izin ver…** seçeneğini seçin. Edgepad 47321 numaralı bağlantı noktasını dinler.",
  "docs.install.wifiStep3":
    "Wi-Fi için iki cihazı aynı ağa bağlayın. USB için kabloyu bağlayın ve telefonda **USB ile internet paylaşımı** seçeneğini açın. Ardından telefonda Edgepad’i açın, Cihazlar altından bilgisayarı seçin ve sorulursa **Yakındaki cihazlar** iznine izin verin. Bilgisayar listede yoksa **Adresle ekle** seçeneğini kullanın ve adresini yazın (`192.168.1.20` veya 47321 değilse bağlantı noktasıyla birlikte).",
  "docs.install.wifiStep4":
    "Telefon altı haneli bir eşleştirme kodu gösterir. Süresi dolmadan bilgisayarın eşleştirme penceresine (“Telefonda gösterilen eşleştirme kodunu yazın:”) yazın. Windows’ta pencerede her rakam için bir kutu vardır ve yapıştırma tüm kutuları doldurur. Bilgisayar kodun eşleştiğini söylerse telefonda **Evet, eşleştirildi** seçeneğine dokunun. Ondan sonra bilgisayar hatırlanır.",
  "docs.install.wifiStep5":
    "Ya da kodu atlayın: bilgisayarda iki dakika boyunca bir QR kodu gösteren **Telefon eşleştir** seçeneğini seçin ve bunu telefondaki **Cihazlar › QR tara** bölümünden tarayın. Her QR kodu bir kez eşleştirir.",
} satisfies Record<keyof typeof en, string>;

export default install;
