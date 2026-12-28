import type en from "../../en/docs/history";

/** The version history section on /docs. */
const history = {
  "docs.history.eyebrow": "참고",
  "docs.history.title": "버전 기록",
  "docs.history.lede":
    "전체 기록은 {changelog}에 있으며 Keep a Changelog 형식을 따라요. 버전은 Semantic Versioning을 따라요.",
  "docs.history.noteLabel": "두 앱 모두, 같은 릴리스",
  "docs.history.note":
    "두 앱은 프로토콜 버전이 다르면 핸드셰이크에서 서로를 거부하고 그렇게 알려 줘요. 1.0.0부터 2.3.0까지는 모두 버전 3이라 어느 둘이든 함께 작동하고, 새 컨트롤은 같은 짝만 알아요. 3.0.0~3.5.0은 버전 4, 4.0.0~4.2.1은 버전 5, 모든 5.x는 버전 6, 6.0.0은 버전 7이며 서로를 완전히 거부해요. 새 프레임 종류의 대가예요.",
} satisfies Record<keyof typeof en, string>;

export default history;
