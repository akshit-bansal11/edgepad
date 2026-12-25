import type en from "../../en/docs/limits";

/** The known limits section on /docs. */
const limits = {
  "docs.limits.eyebrow": "참고",
  "docs.limits.title": "알려진 한계",
  "docs.limits.lede":
    "만들지 않은 것, 확인하지 않은 것, 의도적으로 맞바꾼 것이에요. 불편하다는 이유로 숨긴 것은 없어요.",
  "docs.limits.kindNotBuilt": "만들지 않음",
  "docs.limits.kindUnverified": "확인하지 않음",
  "docs.limits.kindAccepted": "받아들임",
  "docs.limits.rttTitle": "응답 시간은 한 쌍의 기기에서만 측정했어요",
  "docs.limits.rttBody":
    "2026년 12월 24일에 앱 자체의 표시로 Android 13 휴대전화 한 대와 Windows 노트북 한 대 사이에서 USB를 통해 약 7 ms, Wi-Fi를 통해 11 ms, 블루투스로 33 ms가 나왔어요. 이는 메시지가 갔다가 돌아오는 시간이고, 터치한 순간부터 포인터가 움직일 때까지의 시간이 아니며, 다른 기기에서는 달라요.",
  "docs.limits.feelTitle": "조작감 상수는 처음 잡은 어림값이에요",
  "docs.limits.feelBody":
    "TrackpadRecognizer의 포인터 게인, dp당 스크롤 단위, 확대/축소와 전환의 단계 크기, Dial의 dp당 기본 단위, 단계당 단위, 햅틱 눈금 크기, ControlSurface의 눈금자 크기와 터치 판정 깊이, PadAxis의 스틱 데드 존이에요. 측정한 값이 아니라 감으로 맞춘 값이므로, 민감도 설정을 입맛에 맞게 조정하게 될 거예요.",
  "docs.limits.shapesTitle": "실제 획으로 도형 기준값을 채점해 본 적이 없어요",
  "docs.limits.shapesBody":
    "Shapes의 MIN_SCORE와 MIN_MARGIN은 얼마나 가까워야 충분한지, 가장 잘 맞는 것이 동작하기 전에 2위를 얼마나 앞서야 하는지를 정해요. 둘 다 여기 다른 조작감 상수처럼 측정하지 않은 어림값이며, 도형이 너무 쉽게 인식되거나 너무 어렵게 인식될 때 조정해 볼 만한 두 숫자예요.",
  "docs.limits.vigemArchivedTitle": "ViGEmBus는 보관 처리되어 관리되지 않아요",
  "docs.limits.vigemArchivedBody":
    "가상 컨트롤러는 제3자가 만든 서명된 커널 드라이버로, 만든 사람이 2023년 11월에 보관 처리했고 더 이상 업데이트되지 않아요. 지금도 서명이 유효하고 설치해서 동작하며, Edgepad 쪽에서 이것을 바꿀 수 있는 방법은 없어요. Edgepad는 이 드라이버를 함께 배포하지도, 설치하지도 않고, 없이도 동작하며, 게임패드 화면에 둘 중 어느 모드인지 표시해요. Windows 릴리스가 이 드라이버를 더 이상 받아들이지 않게 되면 컨트롤러도 함께 사라지고 키보드 모드만 남아요.",
  "docs.limits.vigemReconnectTitle":
    "세션 도중에 설치한 ViGEmBus는 다시 연결할 때까지 알아채지 않아요",
  "docs.limits.vigemReconnectBody":
    "드라이버는 연결마다 한 번만 찾고 그 결과를 저장해요. 게임패드 화면을 열 때마다 휴대전화가 PAD_ATTACH를 보내는데, 없는 드라이버를 계속 다시 시도하면 누를 때마다 확인과 로그 한 줄이 생기기 때문이에요. 대신 이미 지켜보고 있는 설치가 끝난 뒤 다시 연결을 한 번 해야 해요.",
  "docs.limits.layout2xTitle":
    "2.x에서 저장한 게임패드 레이아웃은 이전하지 않고 거부해요",
  "docs.limits.layout2xBody":
    "2.x 레이아웃에는 옮길 컨트롤러 할당이 없으므로 이전한다고 하는 것은 거짓말이에요. 대신 이제 진짜 컨트롤러가 된 첫 번째 기본 제공 레이아웃이 그 자리를 차지해요. 끌어서 놓은 위치는 그때 한 번 사라져요. 예전의 단일 레이아웃 키는 업데이트할 때 한 번 더 읽으므로, 이미 3.0 형식으로 저장된 배치는 그와 함께 버려지지 않고 보관함의 첫 항목이 돼요.",
  "docs.limits.overlayTitle": "오버레이 모드는 만들지 않았어요",
  "docs.limits.overlayBody":
    "화면에 떠 있는 것 위에 다이얼만 그리고 포그라운드 서비스로 유지하는 모드는 계획만 되어 있고 아직 없어요. 오버레이 모드에서는 Android 자체 제스처에서 되찾아 올 수 있는 것이 없으므로, 모서리 끌기가 어시스턴트 제스처나 알림 창에 빼앗길 수 있어요.",
  "docs.limits.backlightTitle": "키보드 백라이트 다이얼은 없어요",
  "docs.limits.backlightBody":
    "요청이 있었어요. Windows에는 노트북 키보드 백라이트를 위한 일반 API가 없고, 제조사 자체 드라이버와 유틸리티를 거쳐야 해요. Windows 동적 조명은 규격을 따르는 RGB 기기만 지원하며, 어느 노트북의 키보드가 그에 해당하는지는 확인하지 않았어요. 추측하지 않고 열어 둔 상태예요.",
  "docs.limits.backGestureTitle":
    "Android의 뒤로 가기 제스처가 가장자리 일부를 차지해요",
  "docs.limits.backGestureBody":
    "모든 다이얼에 대해 뒤로 가기 제스처 제외를 요청하지만, Android는 세로 가장자리마다 최대 200 dp까지만 허용하고 아래쪽은 아예 지정할 수 없어요. 일부 레이아웃에서는 제스처 탐색을 쓸 때 눈금자의 일부가 뒤로 가기 제스처에 밀려요. 몰입 모드가 이를 완화할 수 있지만 확인하지 않았어요.",
  "docs.limits.seekingTitle": "탐색은 플레이어에 따라 달라져요",
  "docs.limits.seekingBody":
    "미디어 위치는 Windows의 시스템 미디어 전송 컨트롤에서 읽고, 탐색에는 TryChangePlaybackPositionAsync를 쓰며, 플레이어가 허용하지 않는 곳에서는 이 요청이 버려져요. 브라우저는 사이트마다 달라요.",
  "docs.limits.backgroundTabTitle": "배경 브라우저 탭은 브라우저 이름으로 남아요",
  "docs.limits.backgroundTabBody":
    "창 제목은 앞에 있는 탭만 정하므로, 배경 탭에서 재생 중인 스트림은 브라우저로 보고돼요. 패키지 앱은 대신 자체 id로 구분해요.",
  "docs.limits.elevatedTitle": "SendInput은 관리자 권한으로 실행된 창에 닿지 못해요",
  "docs.limits.elevatedBody":
    "관리자 권한으로 실행된 창, UAC 프롬프트, 보안 데스크톱은 주입된 입력을 조용히 거부해요. Windows가 그것들을 보호하는 방식이에요. 거부는 세션마다 한 번 세어서 로그에 남겨요.",
  "docs.limits.unsignedExeTitle": "Edgepad.exe는 코드 서명이 되어 있지 않아요",
  "docs.limits.unsignedExeBody":
    "내려받을 때마다 SmartScreen 경고가 나와요. 작은 사용자층에는 받아들일 만하지만, 트래픽을 끌어온다면 가장 크게 이탈하는 지점이에요.",
  "docs.limits.macAdHocTitle": "Mac 앱은 애드혹 서명만 되어 있고 공증받지 않았어요",
  "docs.limits.macAdHocBody":
    "이 프로젝트에는 Apple Developer ID가 없어서, macOS는 처음 실행할 때 ‘그래도 열기’를 선택할 때까지 앱을 거부하고, 새 버전을 모두 다른 앱으로 취급하므로 업데이트할 때마다 입력 제어 권한을 다시 허용해야 해요. zip 파일은 SHA256SUMS.txt와 대조해서 확인하세요.",
  "docs.limits.macHardwareTitle": "Mac 앱은 실제 Mac에서 실행해 본 적이 없어요",
  "docs.limits.macHardwareBody":
    "CI에서 컴파일하고 단위 테스트를 했어요. 블루투스, 입력 주입, 오디오, 디스플레이에 닿는 부분은 실제 하드웨어에서 시험해 본 적이 없고, 아직 재생 중 표시, 수준 표시, 가상 컨트롤러가 없어요.",
  "docs.limits.linuxHardwareTitle":
    "Linux 앱은 Linux 노트북에서 동작하는 모습을 확인한 적이 없어요",
  "docs.limits.linuxHardwareBody":
    "CI에서 빌드하고 단위 테스트를 해요. BlueZ, uinput, 사운드 서버, 트레이, 필기 오버레이에 닿는 부분은 Linux 노트북에서 동작하는 모습을 본 적이 없어요. 작업 보기, 바탕 화면 보기, 검색, 알림, 데스크톱 전환에 쓰는 단축키는 GNOME과 KDE를 위해 데스크톱별로 골라 기억에 의존해 작성한 것이라, 둘 다 아닌 데스크톱에서는 그 단축키가 빠져요. Wayland에서는 컴포지터가 오버레이의 항상 위 요청을 무시할 수 있어서 필기는 최선을 다하는 수준이에요. 확인하지 않은 항목은 docs/LINUX.md에 모두 적혀 있어요.",
  "docs.limits.artifactSizesTitle": "아티팩트 크기",
  "docs.limits.artifactSizesBody":
    "Edgepad.exe는 압축된 단일 파일로 약 58.5 MB이며, 압축하지 않았을 때의 약 143 MB에서 줄었어요. Edgepad.apk는 R8을 끈 상태에서 약 2.3 MB이고, 대부분이 Kotlin 표준 라이브러리예요. 결함이 아니라 앞으로 더 다듬을 부분이에요.",
  "docs.limits.notGoalsTitle": "목표가 아닌 것",
  "docs.limits.notGoalsBody":
    "계정도, 서버도, 원격 측정도, 웹 배포도 없어요. Edgepad는 GitHub Releases에서 네이티브 앱으로 배포되며 호스팅할 것이 없어요. 기본 블루투스 연결은 다른 방이나 인터넷까지 닿지 않고, 그럴 생각도 없어요. 선택 사항인 Wi-Fi 연결은 로컬 네트워크에 머물러요.",
} satisfies Record<keyof typeof en, string>;

export default limits;
