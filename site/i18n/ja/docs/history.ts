import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "リファレンス",
  "docs.history.title": "バージョン履歴",
  "docs.history.lede":
    "すべての記録は{changelog}にあり、Keep a Changelogに従っています。バージョンはSemantic Versioningに従います。",
  "docs.history.noteLabel": "両方を同じリリースで",
  "docs.history.note":
    "2つのアプリはプロトコルのバージョンが違うと接続時に互いを拒否し、そう表示します。1.0.0から2.3.0はすべてバージョン3なので、どの組み合わせも動作し、新しい操作は同じ版の組だけが扱えます。3.0.0から3.5.0はバージョン4、4.0.0から4.2.1はバージョン5、すべての5.xはバージョン6、6.0.0はバージョン7で、互いに完全に拒否します。これは新しいフレーム型の代償です。",
} satisfies Record<keyof typeof en, string>;

export default history;
