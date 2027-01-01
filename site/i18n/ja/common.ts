import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad：離れた場所から、ノートPCを操作",
  "meta.description":
    "Edgepadは、AndroidスマホをWindows・Mac・LinuxノートPC向けのトラックパッド、メディアリモコン、操作パネルに変えるアプリです。仲介なしの直接Bluetooth接続を基本とし、必要に応じてWi-FiやUSBでも接続できます。アカウント不要、サーバー不要、テレメトリなし。MITライセンス。",
  "meta.ogDescription":
    "Windows・Mac・LinuxノートPC向けの操作画面になるスマホアプリ。既定はBluetooth接続、必要に応じてWi-FiやUSBにも対応。アカウントもサーバーも不要です。",
  "meta.imageAlt":
    "Edgepad：スマホをWindows・Mac・LinuxノートPCのトラックパッド、メディアリモコン、操作パネルに。アカウント不要、サーバー不要、クラウド不要。",

  "header.skip": "本文へ移動",
  "header.docsBadge": "ドキュメント",
  "header.sections": "セクション",
  "header.features": "できること",
  "header.how": "仕組み",
  "header.get": "入手する",
  "header.home": "ホーム",
  "header.docs": "ドキュメント",
  "header.download": "ダウンロード",
  "header.menu": "メニュー",
  "header.contents": "目次",
  "header.thisPage": "このページ",
  "header.elsewhere": "その他",
  "header.documentation": "ドキュメント",

  "theme.system": "システム",
  "theme.light": "ライト",
  "theme.dark": "ダーク",
  "theme.title": "カラーテーマ：{current}",
  "theme.label": "カラーテーマ：{current}。{next}に切り替えます。",

  "language.label": "言語",
  "link.newTab": "（新しいタブで開きます）",

  "footer.tagline":
    "MITライセンス。このサイトは、ドキュメント対象のリポジトリから生成されています。",
  "footer.documentation": "ドキュメント",
  "footer.changelog": "変更履歴",
  "footer.protocol": "プロトコル",
  "footer.top": "先頭へ戻る",
  "footer.featured": "掲載実績",
  "footer.signing": "コード署名ポリシー",
} satisfies Record<keyof typeof en, string>;

export default common;
