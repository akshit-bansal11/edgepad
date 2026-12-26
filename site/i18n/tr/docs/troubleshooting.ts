import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "Buradan başlayın",
  "docs.troubleshooting.title": "Sorun giderme",
  "docs.troubleshooting.lede":
    "Telefon bir bağlantının neden başarısız olduğunu söyler. Mesajını aşağıda bulun; nedeni ve çözümü aynı satırdadır.",
  "docs.troubleshooting.colSays": "Telefondaki mesaj",
  "docs.troubleshooting.colFix": "Ne anlama gelir ve ne yapmalısınız",
  "docs.troubleshooting.hungUpSays":
    "Bilgisayar el sıkışmadan önce bağlantıyı kapattı.",
  "docs.troubleshooting.hungUpFix":
    "Bilgisayara bakın: Bu telefon hakkında güven sorusu soruyorsa Güven yanıtını verin ve bilgisayar uygulaması telefondakinden eskiyse güncelleyin. Bilgisayarı az önce başka bir telefon devraldıysa 30 saniye sonra tekrar deneyin.",
  "docs.troubleshooting.refusedSays": "Bilgisayar bağlantıyı kabul etmedi.",
  "docs.troubleshooting.refusedFix":
    "Bilgisayarda Edgepad’in çalıştığını ve Bluetooth’unun veya Wi-Fi ve USB bağlantılarının açık olduğunu kontrol edin. Bluetooth ile bağlı bir bilgisayar hâlâ başarısız oluyorsa eşleştirmeyi hem telefonda hem bilgisayarda kaldırıp yeniden eşleştirin.",
  "docs.troubleshooting.noAnswerSays":
    "Bilgisayar bağlantıyı kabul etti ama hiç yanıt vermedi.",
  "docs.troubleshooting.noAnswerFix":
    "Edgepad’in orada çalıştığını kontrol edin, ardından tekrar deneyin.",
  "docs.troubleshooting.unrecognisedSays": "Bilgisayar Bu telefonu tanımadı.",
  "docs.troubleshooting.unrecognisedFix":
    "Yeni bir kodla eşleştirmek için telefonda Yeniden eşleştir seçeneğini seçin.",
  "docs.troubleshooting.unprovenSays":
    "Bir cihaz bu bilgisayar olarak yanıt verdi ancak bunu kanıtlayamadı.",
  "docs.troubleshooting.unprovenFix": "Telefonun doğru ağda olduğunu kontrol edin.",
  "docs.troubleshooting.pairingFailedSays": "Eşleştirme tamamlanmadı.",
  "docs.troubleshooting.pairingFailedFix":
    "Kod bilgisayara zamanında veya doğru yazılmadı. Yeni bir kodla tekrar denemek için bilgisayara dokunun.",
  "docs.troubleshooting.pairingPausedSays":
    "Bilgisayar başka bir telefonu eşleştiriyor veya eşleştirmeyi duraklattı.",
  "docs.troubleshooting.pairingPausedFix":
    "Yanlış kodlardan sonra duraklar. Birkaç dakika sonra tekrar deneyin.",
  "docs.troubleshooting.tooManyPinsSays": "Çok fazla yanlış PIN girildi.",
  "docs.troubleshooting.tooManyPinsFix":
    "Gösterilen süreyi bekleyin; kilitleme 30 saniyeden başlar ve artar. Unutulan bir PIN bilgisayarda Güvenlik… içinde sıfırlanır.",
  "docs.troubleshooting.unpairedSays":
    "Bu bilgisayar artık Bu telefon ile eşleştirilmiş değil.",
  "docs.troubleshooting.unpairedFix":
    "Telefonun Bluetooth ayarlarında yeniden eşleştirin.",
  "docs.troubleshooting.noLaptopsSays": "Bilgisayar bulunamadı.",
  "docs.troubleshooting.noLaptopsFix":
    "Edgepad’i bilgisayarda aynı Wi-Fi ağında açın veya USB ile bağlayıp USB ile internet paylaşımı seçeneğini açın. Ya da Bluetooth’u açıp eşleştirin.",
  "docs.troubleshooting.mismatchHeading": "İki taraf da aynı sürümden",
  "docs.troubleshooting.mismatchP":
    "Bilgisayar daha eskiyse telefon “LAPTOP bilgisayarındaki Edgepad bu uygulamadan daha eski. Bilgisayardaki Edgepad’i güncelleyin.” der. Telefon daha eskiyse “Bu uygulama, LAPTOP bilgisayarındaki Edgepad’den daha eski. Bu uygulamayı Ayarlar > Hakkında ve güncellemeler bölümünden güncelleyin.” der. Bilgisayarın menüsü daha eski tarafı aynı şekilde adlandırır. İki taraf da aynı sürümden gelmelidir.",
  "docs.troubleshooting.gamepadHeading": "Oyun kumandası klavye modu yazıyor",
  "docs.troubleshooting.gamepadP":
    "Bilgisayarda sanal oyun kumandası yoktur, bu nedenle bunun yerine klavye tuşları gönderir. Windows’ta ViGEmBus’ı kurun (yukarıdaki Windows bölümüne bakın); oyun kumandası ekranı bunun üç nedenden hangisi olduğunu söyler. Mac ve Linux uygulamalarında sanal oyun kumandası yoktur.",
  "docs.troubleshooting.macInputHeading": "Mac’te giriş hiçbir şey yapmıyor",
  "docs.troubleshooting.macInputP":
    "Menü çubuğu menüsünden **Edgepad’in bu Mac’i denetlemesine izin ver…** seçeneğini seçin ve açılan bölmede Edgepad’i etkinleştirin. Her güncellemeden sonra macOS, Edgepad’i yeni bir uygulama olarak gördüğü için izni yeniden verin, ardından Edgepad’den çıkıp yeniden açın.",
  "docs.troubleshooting.removeHeading": "Edgepad’i kaldırma",
  "docs.troubleshooting.removeWindows":
    "**Windows:** **Windows ile başlat** seçeneğini kapatın, **Edgepad’den çık** seçeneğini seçin, ardından .exe dosyasını silin. Ayarlar siz klasörü silene kadar `%LOCALAPPDATA%\\Edgepad` içinde kalır.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows, kurulu sürüm:** Edgepad'i **Ayarlar > Uygulamalar > Yüklü uygulamalar** bölümünden kaldırın. Ayarlarınız korunur.",
  "docs.troubleshooting.removeMac":
    "**Mac:** **Oturum açıldığında başlat** seçeneğini kapatın, Edgepad’i menü çubuğundan kapatın ve `Edgepad.app` dosyasını silin.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. Ayarlar `~/.config/edgepad` içinde kalır.",
  "docs.troubleshooting.removePhone":
    "**Telefon:** Edgepad’i diğer uygulamalar gibi kaldırın.",
  "docs.troubleshooting.forgetHeading": "Bir bilgisayarı veya telefonları unutma",
  "docs.troubleshooting.forgetP":
    "Telefonda bir bilgisayar için **Unut** seçeneğini kullanmak onu listeden kaldırır ve eşleştirme kodunu siler; Android’in kendi Bluetooth eşleştirmesi kalır, bu nedenle onu Bluetooth ayarlarından da kaldırın. Bilgisayarda **Güvenlik…**, güvenilen telefonları her biri için **Unut** düğmesiyle listeler ve **Tümünü unut…** seçeneğini içerir.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
