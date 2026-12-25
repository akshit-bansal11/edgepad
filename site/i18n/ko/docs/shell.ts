import type en from "../../en/docs/shell";

/** The /docs frame: metadata, title block, contents, search and the small widgets. */
const shell = {
  "docs.shell.metaTitle": "Edgepad 문서",
  "docs.shell.metaDescription":
    "Edgepad 사용 설명서: Windows, Mac, Linux에 설치하기, 휴대전화 페어링, 조작 화면 사용, 설정, 문제 해결, 알려진 제한 사항.",
  "docs.shell.breadcrumb": "이동 경로",
  "docs.shell.crumbHome": "홈",
  "docs.shell.crumbDocs": "문서",
  "docs.shell.eyebrow": "문서",
  "docs.shell.title": "Edgepad가 하는 모든 것과 그 방법.",
  "docs.shell.intro":
    "설치하고, 페어링하고, 조작 화면을 사용하고, 문제가 생겼을 때 해결하는 방법을 다뤄요. 통신 프로토콜, 아키텍처, 품질 게이트를 찾고 있나요? 그 내용은 [개발자 문서](developers)에 있어요.",
  "docs.shell.onThisPage": "이 페이지의 내용",
  "docs.shell.groupStart": "시작하기",
  "docs.shell.groupReference": "참고",
  "docs.shell.navOverview": "Edgepad란",
  "docs.shell.navInstall": "다운로드 및 설치",
  "docs.shell.navUsing": "사용하기",
  "docs.shell.navSettings": "설정",
  "docs.shell.navTroubleshooting": "문제 해결",
  "docs.shell.navDecisions": "설계 결정",
  "docs.shell.navLimits": "알려진 제한",
  "docs.shell.navHistory": "버전 기록",
  "docs.shell.navCredits": "라이선스 및 크레딧",
  "docs.shell.note": "참고",
  "docs.shell.tableScroll": "표, 가로로 스크롤",
  "docs.shell.codeScroll": "{title}, 가로로 스크롤",
  "docs.shell.copy": "{label} 복사",
  "docs.shell.copied": "복사됨",
  "docs.shell.copyFailed": "복사하지 못했어요. 대신 텍스트를 선택하세요.",
  "docs.shell.search": "검색",
  "docs.shell.searchTitle": "문서 검색",
  "docs.shell.searchPlaceholder": "블루투스 페어링, 게임패드, 품질 게이트…",
  "docs.shell.searchIdle": "입력해서 문서를 검색하세요",
  "docs.shell.searchLoading": "불러오는 중",
  "docs.shell.searchUnavailable": "검색을 사용할 수 없어요",
  "docs.shell.searchNone": "“{query}”에 대한 결과가 없어요",
  "docs.shell.searchCount": "결과: {count}",
  "docs.shell.searchClose": "닫기",
} satisfies Record<keyof typeof en, string>;

export default shell;
