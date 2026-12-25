import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "참고",
  "docs.history.title": "버전 기록",
  "docs.history.lede":
    "전체 기록은 {changelog}에 있으며 Keep a Changelog 형식을 따라요. 버전은 Semantic Versioning을 따라요.",
  "docs.history.noteLabel": "두 앱 모두, 같은 릴리스",
  "docs.history.note":
    "두 앱은 프로토콜 버전이 다르면 연결 확인 단계에서 서로를 거부하고 그 사실을 알려 줘요. 1.0.0부터 2.3.0까지는 모두 버전 3을 사용하므로 그중 어느 두 개든 서로 연동되고, 새 컨트롤은 짝이 맞는 조합만 알아요. 3.0.0부터 3.5.0까지는 버전 4를, 4.0.0부터 4.2.1까지는 버전 5를, 모든 5.x 릴리스는 버전 6을 사용하며 서로를 완전히 거부해요. 새로운 프레임 유형을 도입하면 치르는 대가가 바로 이것이에요.",
} satisfies Record<keyof typeof en, string>;

export default history;
