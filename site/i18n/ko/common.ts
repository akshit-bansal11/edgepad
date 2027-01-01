import type en from "../en/common";

/** Metadata, header, footer and language menu. */
const common = {
  "meta.title": "Edgepad: 멀리서도 내 노트북을 손끝으로",
  "meta.description":
    "Edgepad는 중간 서버 없이 직접 블루투스로 연결해 Android 휴대전화를 Windows, Mac, Linux 노트북의 트랙패드, 미디어 리모컨, 컨트롤 패널로 바꿔 줘요. Wi-Fi와 USB 연결도 선택해 쓸 수 있어요. 계정, 서버, 원격 측정이 모두 없는 MIT 라이선스 앱이에요.",
  "meta.ogDescription":
    "휴대전화를 Windows, Mac, Linux 노트북의 조작 화면으로 써 보세요. 기본은 블루투스이고 Wi-Fi와 USB는 선택 사항이에요. 계정도 서버도 없어요.",
  "meta.imageAlt":
    "Edgepad: 휴대전화를 Windows, Mac, Linux 노트북의 트랙패드, 미디어 리모컨, 컨트롤 패널로. 계정, 서버, 클라우드 없이 동작해요.",

  "header.skip": "본문으로 건너뛰기",
  "header.docsBadge": "문서",
  "header.sections": "섹션",
  "header.features": "기능",
  "header.how": "작동 방식",
  "header.get": "다운로드",
  "header.home": "홈",
  "header.docs": "문서",
  "header.download": "다운로드",
  "header.menu": "메뉴",
  "header.contents": "목차",
  "header.thisPage": "이 페이지",
  "header.elsewhere": "관련 링크",
  "header.documentation": "문서",

  "theme.system": "시스템",
  "theme.light": "라이트",
  "theme.dark": "다크",
  "theme.title": "색상 테마: {current}",
  "theme.label": "색상 테마: {current}. {next} 테마로 전환해요.",

  "language.label": "언어",
  "link.newTab": "(새 탭에서 열림)",

  "footer.tagline":
    "MIT 라이선스. 이 사이트는 문서화 대상 저장소에서 직접 생성되었어요.",
  "footer.documentation": "문서",
  "footer.changelog": "변경 기록",
  "footer.protocol": "프로토콜",
  "footer.top": "맨 위로",
  "footer.featured": "소개된 곳",
  "footer.signing": "코드 서명 정책",
} satisfies Record<keyof typeof en, string>;

export default common;
