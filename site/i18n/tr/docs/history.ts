import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Başvuru",
  "docs.history.title": "Sürüm geçmişi",
  "docs.history.lede":
    "Tam kayıt, Keep a Changelog biçimini izleyen {changelog} dosyasındadır. Sürümler Semantic Versioning kurallarını izler.",
  "docs.history.noteLabel": "İki taraf da aynı sürüm olmalı",
  "docs.history.note":
    "Protokol sürümleri farklı olduğunda iki uygulama el sıkışma sırasında birbirini reddeder ve bunu bildirir. 1.0.0’dan 2.3.0’a kadar tüm sürümler sürüm 3’ü konuşur; dolayısıyla bunlardan herhangi ikisi birlikte çalışır ve yalnızca eşleşen çift yeni kontrolleri tanır. 3.0.0’dan 3.5.0’a sürüm 4, 4.0.0’dan 4.2.1’e sürüm 5 ve tüm 5.x sürümleri sürüm 6 konuşur; her biri diğerlerini doğrudan reddeder. Yeni bir çerçeve türünün bedeli budur.",
} satisfies Record<keyof typeof en, string>;

export default history;
