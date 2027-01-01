import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "참고",
  "docs.credits.title": "라이선스 및 크레딧",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "휴대전화 앱의 아이콘 중 상당수는 {lucide}를 본떠 그렸으며 ISC 라이선스이고, Feather에서 온 부분은 MIT예요. 나머지는 Edgepad의 자체 아이콘이에요. 데스크톱 앱의 아이콘은 일부는 Lucide의 경로 그대로이고 일부는 Edgepad가 그렸으며, 라이선스 문구는 아이콘 옆에 exe 안에 함께 들어 있어요. APK에도 `assets/licenses/Lucide-LICENSE.txt`로 함께 들어 있어요.",
  "docs.credits.typeface":
    "서체는 Łukasz Dziedzic이 만든 {lato}이며 SIL Open Font License 1.1이에요. 두 앱 모두 이 서체를 포함하고 있으며, 라이선스는 APK 안에 `assets/licenses/Lato-OFL.txt`로, exe 안에는 폰트 옆에 함께 들어 있어요. 이 사이트의 코드도 같은 라이선스의 {jetbrainsMono}로 표시해요.",
  "docs.credits.logos":
    "미디어 플레이어의 로고(Spotify, Netflix, YouTube 등)는 각 소유자의 상표예요. 휴대전화는 노트북에서 어떤 앱이 재생 중인지 알려 주기 위해서만 로고를 표시하며, 이는 어느 쪽의 보증이나 제휴도 의미하지 않아요. SVG 파일은 관리자가 제공한 것이며 제공된 그대로 그려요.",
  "docs.credits.deps":
    "Mac 앱에는 외부 의존성이 없어요. Windows 앱은 NAudio(음량, MIT), `System.Management`(WMI 밝기), QRCoder(페어링 QR 코드, MIT), {vigemClient}(가상 컨트롤러 클라이언트, MIT)를 써요. 휴대전화 앱은 {androidSvg}(마크와 로고), AndroidX Transition과 CameraX, ZXing(QR 읽기)을 쓰며 모두 Apache 2.0이고, JUnit은 테스트에만 써요.",
  "docs.credits.linux":
    "Linux 앱은 {avalonia}, Avalonia.Desktop, Avalonia.Themes.Fluent(모두 12.2.1, 트레이와 창용, MIT)와 Tmds.DBus.Protocol(0.95.2, BlueZ가 사용하는 D-Bus용, MIT)에 의존해요. Avalonia는 다시 SkiaSharp(3.119.4)와 HarfBuzzSharp(8.3.1.3)를 Linux 네이티브 라이브러리와 함께 가져오며, 모두 MIT이고 앱에 함께 포함돼요. 이 패키지들의 THIRD-PARTY-NOTICES.txt에는 네이티브 라이브러리에 컴파일된 코드(Skia, HarfBuzz, FreeType, libpng, zlib 등)가 각자의 라이선스로 나열돼 있어요. 각 라이선스는 패키지 자체의 nuspec에서 확인했어요.",
  "docs.credits.vigemBus":
    "가상 컨트롤러 자체는 Benjamin Höglinger-Stelzer가 만든 {vigemBus}이며 BSD 3-Clause 라이선스예요. 별도로 설치하는 것이며 Edgepad와 함께 배포되지 않아요.",
  "docs.signing.title": "코드 서명 정책",
  "docs.signing.status":
    "Windows 앱 릴리스는 아직 코드 서명이 되어 있지 않아 처음 실행할 때 Windows가 경고합니다. 각 릴리스에는 다운로드 파일마다의 체크섬을 담은 `SHA256SUMS.txt`와, Edgepad 자체 업데이트 키로 그 목록에 서명한 `SHA256SUMS.txt.sig`가 들어 있습니다.",
  "docs.signing.applying":
    "Edgepad는 SignPath Foundation에 무료 인증서를 신청하고 있습니다. 승인 후: 무료 코드 서명은 [SignPath.io](signpathIo)가 제공하고, 인증서는 [SignPath Foundation](signpath)이 발급합니다.",
  "docs.signing.scope":
    "서명 대상: Edgepad의 [공개 저장소](repo)에서 GitHub Actions가 빌드한 Windows 파일. 타사 파일은 이 인증서로 서명하지 않습니다.",
  "docs.signing.roles":
    "커미터, 리뷰어, 승인자: [akshit-bansal11](maintainer). 모든 서명은 직접 승인합니다.",
  "docs.signing.privacy":
    "개인정보: [Edgepad가 사용하는 것](data). Edgepad가 스스로 인터넷에 접속하는 경우는 github.com에 최신 버전을 확인할 때(끌 수 있음)와, 웹 주소를 여는 매크로에 자체 아이콘이 없어 사이트 아이콘을 가져올 때뿐입니다.",
  "docs.signing.report":
    "서명된 파일의 문제를 알리려면 GitHub에서 [보안 권고](advisory)를 여세요. GitHub를 사용할 수 없으면 {email}(으)로 메일을 보내세요.",
} satisfies Record<keyof typeof en, string>;

export default credits;
