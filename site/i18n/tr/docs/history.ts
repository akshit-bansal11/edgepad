import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "Başvuru",
  "docs.history.title": "Sürüm geçmişi",
  "docs.history.lede":
    "Tam kayıt, Keep a Changelog biçimini izleyen {changelog} dosyasındadır. Sürümler Semantic Versioning kurallarını izler.",
  "docs.history.noteLabel": "İki taraf da aynı sürüm olmalı",
  "docs.history.note":
    "İki uygulama, protokol sürümleri farklıysa el sıkışmada birbirini reddeder ve bunu söyler. 1.0.0’dan 2.3.0’a hepsi sürüm 3 konuşur; herhangi ikisi birlikte çalışır, yeni denetimleri yalnızca eş çift bilir. 3.0.0–3.5.0 sürüm 4, 4.0.0–4.2.1 sürüm 5, her 5.x sürüm 6, 6.0.0 ise sürüm 7 konuşur; her biri diğerlerini tümden reddeder, yeni bir çerçeve türünün bedeli budur.",
} satisfies Record<keyof typeof en, string>;

export default history;
