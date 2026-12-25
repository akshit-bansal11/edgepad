import type en from "../../en/docs/credits";

/** The licence and credits section on /docs. */
const credits = {
  "docs.credits.eyebrow": "참고",
  "docs.credits.title": "라이선스 및 크레딧",
  "docs.credits.lede": "MIT.",
  "docs.credits.icons":
    "휴대전화 앱의 아이콘은 Edgepad가 직접 그린 자체 아이콘이에요. 데스크톱 앱의 아이콘은 {lucide}이며 ISC 라이선스이고, Feather에서 가져온 몇 개는 MIT예요. 데스크톱 앱은 Lucide의 경로를 그대로 그리고, 라이선스 문구는 아이콘 옆에 exe 안에 함께 들어 있어요. APK에도 `assets/licenses/Lucide-LICENSE.txt`로 함께 들어 있는데, 앱 로고의 음표가 아직 Lucide의 것이기 때문이에요.",
  "docs.credits.typeface":
    "서체는 Łukasz Dziedzic이 만든 {lato}이며 SIL Open Font License 1.1이에요. 두 앱 모두 이 서체를 포함하고 있으며, 라이선스는 APK 안에 `assets/licenses/Lato-OFL.txt`로, exe 안에는 폰트 옆에 함께 들어 있어요. 이 사이트의 코드도 같은 라이선스의 {jetbrainsMono}로 표시해요.",
  "docs.credits.logos":
    "미디어 플레이어의 로고(Spotify, Netflix, YouTube 등)는 각 소유자의 상표예요. 휴대전화는 노트북에서 어떤 앱이 재생 중인지 알려 주기 위해서만 로고를 표시하며, 이는 어느 쪽의 보증이나 제휴도 의미하지 않아요. SVG 파일은 관리자가 제공한 것이며 제공된 그대로 그려요.",
  "docs.credits.deps":
    "Mac 앱에는 제3자 의존성이 없어요. Windows 노트북 앱은 NAudio(볼륨용, MIT), `System.Management`(WMI 밝기용), {vigemClient}(가상 컨트롤러 클라이언트, MIT)에만 의존하고 그 밖에는 없어요. 휴대전화 앱은 {androidSvg}(마크와 로고를 그리는 데 사용, Apache 2.0)에 의존하고, JUnit은 테스트에만 사용해요.",
  "docs.credits.linux":
    "Linux 앱은 {avalonia}, Avalonia.Desktop, Avalonia.Themes.Fluent(모두 12.2.1, 트레이와 창용, MIT)와 Tmds.DBus.Protocol(0.95.2, BlueZ가 사용하는 D-Bus용, MIT)에 의존해요. Avalonia는 다시 SkiaSharp(3.119.4)와 HarfBuzzSharp(8.3.1.3)를 Linux 네이티브 라이브러리와 함께 가져오며, 모두 MIT이고 앱에 함께 포함돼요. 이 패키지들의 THIRD-PARTY-NOTICES.txt에는 네이티브 라이브러리에 컴파일된 코드(Skia, HarfBuzz, FreeType, libpng, zlib 등)가 각자의 라이선스로 나열돼 있어요. 각 라이선스는 패키지 자체의 nuspec에서 확인했어요.",
  "docs.credits.vigemBus":
    "가상 컨트롤러 자체는 Benjamin Höglinger-Stelzer가 만든 {vigemBus}이며 BSD 3-Clause 라이선스예요. 별도로 설치하는 것이며 Edgepad와 함께 배포되지 않아요.",
} satisfies Record<keyof typeof en, string>;

export default credits;
