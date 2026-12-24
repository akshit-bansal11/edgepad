import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Edgepadのドキュメント",
  "docs.shell.metaDescription":
    "Edgepadのユーザーガイドです。Windows、Mac、Linuxへのインストール、スマホのペアリング、操作画面の使い方、設定、トラブルシューティング、既知の制限を扱います。",
  "docs.shell.breadcrumb": "パンくずリスト",
  "docs.shell.crumbHome": "ホーム",
  "docs.shell.crumbDocs": "ドキュメント",
  "docs.shell.eyebrow": "ドキュメント",
  "docs.shell.title": "Edgepadのすべての機能と、その使い方。",
  "docs.shell.intro":
    "インストール、ペアリング、操作画面の使い方、トラブルの解決をまとめています。通信プロトコル、アーキテクチャ、品質ゲートをお探しですか。[開発者向けドキュメント](developers)をご覧ください。",
  "docs.shell.onThisPage": "このページの内容",
  "docs.shell.groupStart": "はじめに",
  "docs.shell.groupReference": "リファレンス",
  "docs.shell.navOverview": "Edgepadとは",
  "docs.shell.navInstall": "ダウンロードとインストール",
  "docs.shell.navUsing": "使い方",
  "docs.shell.navSettings": "設定",
  "docs.shell.navTroubleshooting": "トラブルシューティング",
  "docs.shell.navDecisions": "設計上の判断",
  "docs.shell.navLimits": "既知の制限",
  "docs.shell.navHistory": "バージョン履歴",
  "docs.shell.navCredits": "ライセンスとクレジット",
  "docs.shell.note": "注記",
  "docs.shell.tableScroll": "表、横にスクロールします",
  "docs.shell.codeScroll": "{title}、横にスクロールします",
  "docs.shell.copy": "{label}をコピー",
  "docs.shell.copied": "コピーしました",
  "docs.shell.copyFailed":
    "コピーできませんでした。代わりにテキストを選択してください。",
  "docs.shell.search": "検索",
  "docs.shell.searchTitle": "ドキュメントを検索",
  "docs.shell.searchPlaceholder": "Bluetoothのペアリング、ゲームパッド、品質ゲート…",
  "docs.shell.searchIdle": "入力してドキュメントを検索",
  "docs.shell.searchLoading": "読み込み中",
  "docs.shell.searchUnavailable": "検索を利用できません",
  "docs.shell.searchNone": "「{query}」の結果はありません",
  "docs.shell.searchCount": "結果：{count}件",
  "docs.shell.searchClose": "閉じる",
} satisfies Record<keyof typeof en, string>;

export default shell;
