import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "リファレンス",
  "docs.history.title": "バージョン履歴",
  "docs.history.lede":
    "すべての記録は{changelog}にあり、Keep a Changelogに従っています。バージョンはSemantic Versioningに従います。",
  "docs.history.noteLabel": "両方を同じリリースで",
  "docs.history.note":
    "2つのアプリは、プロトコルのバージョンが異なるとハンドシェイクで互いを拒否し、その旨を伝えます。1.0.0～2.3.0はすべてバージョン3で通信するため、どの2つでも相互に動作し、新しいコントロールを知っているのはバージョンの一致する組み合わせだけです。3.0.0～3.5.0はバージョン4、4.0.0～4.2.1はバージョン5、5.xのすべてのリリースはバージョン6で通信し、それぞれ他のものを完全に拒否します。新しいフレームタイプを増やすには、それだけの代償がかかります。",
} satisfies Record<keyof typeof en, string>;

export default history;
