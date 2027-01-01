import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: bilgisayarınız, odanın öbür ucundan",
  "meta.description":
    "Edgepad; Android telefonunuzu arada hiçbir şey olmadan doğrudan Bluetooth bağlantısı üzerinden, isteğe bağlı Wi-Fi ve USB ile Windows, Mac veya Linux bilgisayarınız için dokunmatik yüzeye, medya kumandasına ve kontrol paneline dönüştürür. Hesap yok, sunucu yok, telemetri yok. MIT.",
  "meta.ogDescription":
    "Windows, Mac veya Linux bilgisayarınız için varsayılan olarak Bluetooth üzerinden, isteğe bağlı Wi-Fi ve USB ile kumanda alanı olarak çalışan telefon. Hesap yok, sunucu yok.",
  "meta.imageAlt":
    "Edgepad: Windows, Mac veya Linux bilgisayarınız için dokunmatik yüzey, medya kumandası ve kontrol paneli olarak telefonunuz. Hesap yok, sunucu yok, bulut yok.",

  "header.skip": "İçeriğe geç",
  "header.docsBadge": "Belgeler",
  "header.sections": "Bölümler",
  "header.features": "Neler yapar",
  "header.how": "Nasıl çalışır",
  "header.get": "Edinin",
  "header.home": "Ana sayfa",
  "header.docs": "Belgeler",
  "header.download": "İndir",
  "header.menu": "Menü",
  "header.contents": "İçindekiler",
  "header.thisPage": "Bu sayfa",
  "header.elsewhere": "Diğer bağlantılar",
  "header.documentation": "Belgeler",

  "theme.system": "Sistem",
  "theme.light": "Açık",
  "theme.dark": "Koyu",
  "theme.title": "Renk teması: {current}",
  "theme.label": "Renk teması: {current}. Sonraki: {next}.",

  "language.label": "Dil",
  "link.newTab": "(yeni sekmede açılır)",

  "footer.tagline": "MIT lisanslıdır. Bu site, belgelediği depodan oluşturulur.",
  "footer.documentation": "Belgeler",
  "footer.changelog": "Değişiklik günlüğü",
  "footer.protocol": "Protokol",
  "footer.top": "Başa dön",
  "footer.featured": "Öne çıkarıldığı yerler",
  "footer.signing": "Kod imzalama politikası",
} satisfies Record<keyof typeof en, string>;

export default common;
