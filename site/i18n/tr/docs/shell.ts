import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Edgepad belgeleri",
  "docs.shell.metaDescription":
    "Edgepad kullanıcı kılavuzu: Windows, Mac veya Linux’ta kurulum, telefon eşleştirme, kumanda alanı kullanımı, ayarlar, sorun giderme ve bilinen sınırlar.",
  "docs.shell.breadcrumb": "İçerik yolu",
  "docs.shell.crumbHome": "Ana sayfa",
  "docs.shell.crumbDocs": "Belgeler",
  "docs.shell.eyebrow": "Belgeler",
  "docs.shell.title": "Edgepad’in yaptığı her şey ve nasıl yapıldığı.",
  "docs.shell.intro":
    "Kurun, eşleştirin, kumanda alanını kullanın ve sorunları giderin. İletişim protokolünü, mimariyi veya kalite kapısını mı arıyorsunuz? Bunlar [geliştirici belgeleri](developers) bölümündedir.",
  "docs.shell.onThisPage": "Bu sayfada",
  "docs.shell.groupStart": "Buradan başlayın",
  "docs.shell.groupReference": "Başvuru",
  "docs.shell.navOverview": "Edgepad nedir",
  "docs.shell.navInstall": "İndirme ve kurulum",
  "docs.shell.navUsing": "Kullanım",
  "docs.shell.navSettings": "Ayarlar",
  "docs.shell.navTroubleshooting": "Sorun giderme",
  "docs.shell.navDecisions": "Tasarım kararları",
  "docs.shell.navLimits": "Bilinen sınırlar",
  "docs.shell.navHistory": "Sürüm geçmişi",
  "docs.shell.navCredits": "Lisans ve teşekkürler",
  "docs.shell.note": "Not",
  "docs.shell.tableScroll": "Tablo, yatay kaydırılır",
  "docs.shell.codeScroll": "{title}, yatay kaydırılır",
  "docs.shell.copy": "Kopyala: {label}",
  "docs.shell.copied": "Kopyalandı",
  "docs.shell.copyFailed": "Kopyalanamadı. Bunun yerine metni seçin.",
  "docs.shell.search": "Ara",
  "docs.shell.searchTitle": "Belgelerde ara",
  "docs.shell.searchPlaceholder":
    "Bluetooth eşleştirme, oyun kumandası, kalite kapısı…",
  "docs.shell.searchIdle": "Belgelerde aramak için yazın",
  "docs.shell.searchLoading": "Yükleniyor",
  "docs.shell.searchUnavailable": "Arama kullanılamıyor",
  "docs.shell.searchNone": "“{query}” için sonuç yok",
  "docs.shell.searchCount": "Sonuç sayısı: {count}",
  "docs.shell.searchClose": "Kapat",
} satisfies Record<keyof typeof en, string>;

export default shell;
