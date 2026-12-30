import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "시작하기",
  "docs.settings.title": "설정",
  "docs.settings.lede":
    "모든 설정은 SharedPreferences 파일 하나에 들어 있어요. 다이얼 위치와 제스처 맵은 enum 이름으로 저장되므로, 동작 번호를 바꿔도 모서리 할당이 조용히 바뀌는 일은 없어요.",
  "docs.settings.intro":
    "휴대전화의 설정 화면은 검색이 있는 하나뿐이고, 모든 설정이 여기에 있어요. 트랙패드와 컨트롤의 톱니바퀴는 이 화면을 열고, 다른 화면의 톱니바퀴는 전용 페이지가 있으면 그 페이지를 열어요. 그룹은 연결, 트랙패드와 다이얼, 화면과 도구, 모양과 느낌, 도움말이에요. 오버레이는 별도의 줄이 있고 모양과 느낌의 맨 위에 있어요.",
  "docs.settings.cardSurfaceTitle": "트랙패드와 다이얼",
  "docs.settings.cardSurfaceBody":
    "제스처(한 손가락을 가만히 두었을 때의 동작, 세·네 손가락 지정, 도형, 포인터와 스크롤 속도, 자연 스크롤), 다이얼(모서리와 분할 모서리, 다이얼 감각, 다이얼 숨기기, 플로팅 다이얼), 앱 프로필.",
  "docs.settings.cardControlsTitle": "화면과 도구",
  "docs.settings.cardControlsBody":
    "컨트롤(아이콘 크기, 라벨, 페이지당 개수), 키보드, 게임패드 배치 편집기, 매크로(페이지당 수, 아이콘과 라벨, 노트북 앱에서 추가), 캡처와 필기, 발표.",
  "docs.settings.cardSystemTitle": "연결, 모양과 느낌, 도움말",
  "docs.settings.cardSystemBody":
    "연결에는 노트북과 공유(클립보드, 알림, 카메라, 노트북에서 제어, 프레임 속도)가 있어요. 모양과 느낌에는 오버레이, 화면 모양(테마, 방향, 언어, 배경), 접근성이 있어요. 도움말에는 가이드, 개발자 모드, 업데이트가 있는 Edgepad 정보가 있어요.",
  "docs.settings.themeP":
    "Android 12 이상에서는 `UiModeManager.setApplicationNightMode`로 설정하는 시스템의 앱별 야간 모드로 테마를 적용해요. Edgepad는 시스템, 어두움, 밝음 중 무엇을 골랐는지도 기억해요. 미디어 조각의 위치는 화면 너비와 높이의 비율로 저장해서 세로로 만든 배치가 가로에서도 모양을 유지해요.",
  "docs.settings.orientationP":
    "방향은 자유 회전이 아니라 세로 또는 가로를 고르는 전환이에요. 4.0.0부터는 키보드, 게임패드, 게임패드 편집기를 뺀 모든 화면에 적용되고, 이 셋은 설정과 관계없이 항상 가로예요. 3.0.0부터 그때까지는 조작 화면과 그 역할을 대신하는 두 캔버스, 즉 미디어 레이아웃 편집기와 도형 캔버스에만 적용됐고, 다른 화면은 모두 휴대전화를 따랐어요.",
  "docs.settings.devicesHeading": "기기 및 연결",
  "docs.settings.devicesP1":
    "저장된 노트북은 Edgepad를 열면 연결돼요. 연결 해제를 누르면 다시 그 노트북을 탭할 때까지 연결되지 않고, 저장된 노트북이 없으면 연결할 노트북을 탭하면 돼요. 노트북 여러 대를 동시에 연결할 수 있어요. 제어 중인 노트북이 컨트롤이 조작하는 노트북이고, 바꾸려면 **제어하기**를 탭하세요. 컨트롤을 열려면 먼저 노트북에 연결하세요.",
  "docs.settings.devicesP2":
    "**자동으로 다시 연결**은 Edgepad를 열 때 저장된 노트북에 연결하고, 연결이 끊기면 다시 시도해요. **백그라운드에서 연결 유지**는 Edgepad가 최소화된 동안에도 노트북 연결을 유지하고, 연결을 해제할 수 있는 알림을 띄워요. 앱을 나가도 노트북 연결이 유지되며, 그 알림에서 연결을 해제해요. 기본으로 켜져 있어요. 끄면 앱을 나간 뒤 곧 연결이 끊기고 파일 전송이 실패할 수 있어요.",
  "docs.settings.devicesP3":
    "노트북이 응답을 멈추면 휴대전화는 닿을 수 없는 상태라고 알리고, 모든 컨트롤이 일시 정지되며 누른 것은 무엇도 대기열에 쌓이지 않아요. 지금 몇 번째 재시도인지도 보여 줘요. 재시도를 포기하면 노트북이 켜져 있고 Edgepad가 실행 중인지 확인하거나 기기 화면으로 이동하세요.",
  "docs.settings.devicesP4":
    "휴대전화에 Wi-Fi 또는 USB 페어링 코드가 표시되면 그 노트북의 Edgepad에 입력하세요. 노트북에 창이 열리고, 열리지 않으면 노트북에서 Edgepad 메뉴를 여세요. 노트북이 코드가 틀렸다고 했다면 **일치하지 않아요**를 탭하세요. 다른 기기가 대신 응답하고 있을 수 있어요.",
  "docs.settings.devicesP5":
    "설정에서 휴대전화 앱을 업데이트하면 업데이트를 내려받고 Edgepad를 다시 시작하는데, 이때 노트북 연결이 끊어져요. Android가 확인을 요청할 수 있어요. 주요 릴리스라면 노트북의 Edgepad도 같은 릴리스로 업데이트하세요. Android가 업데이트를 막으면 Android 설정에서 Edgepad의 업데이트 설치를 허용한 다음 다시 시도하세요.",
  "docs.settings.filesHeading": "노트북이 파일을 두는 곳",
  "docs.settings.filesTitle": "노트북 파일",
  "docs.settings.filesCaption":
    "로그는 알림 영역 메뉴의 ‘로그 열기’에서도 볼 수 있어요.",
  "docs.settings.filesCode": `%LOCALAPPDATA%\\Edgepad\\trusted-phone.txt   신뢰한 휴대전화의 블루투스 주소, 줄마다 하나
%LOCALAPPDATA%\\Edgepad\\edgepad.log         연결, 거부, 누락된 프레임,
                                           그리고 Windows가 거부한 입력 묶음
~/Library/Application Support/Edgepad/trusted-phone.txt   Mac에서 같은 파일
~/Library/Logs/Edgepad/edgepad.log                        Mac에서의 로그
~/.config/edgepad/trusted-phone.txt                       Linux에서 같은 파일
~/.local/share/Edgepad/edgepad.log                        Linux에서의 로그`,
} satisfies Record<keyof typeof en, string>;

export default settings;
