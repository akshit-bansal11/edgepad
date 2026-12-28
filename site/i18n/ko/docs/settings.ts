import type en from "../../en/docs/settings";

/** The settings section on /docs. */
const settings = {
  "docs.settings.eyebrow": "시작하기",
  "docs.settings.title": "설정",
  "docs.settings.lede":
    "모든 설정은 SharedPreferences 파일 하나에 들어 있어요. 다이얼 위치와 제스처 맵은 enum 이름으로 저장되므로, 동작 번호를 바꿔도 모서리 할당이 조용히 바뀌는 일은 없어요.",
  "docs.settings.intro":
    "각 화면에는 자기 톱니바퀴 뒤에 그 화면만의 설정이 있고, 기능의 설정은 오직 거기에만 있어요. 4.0.0부터 예전의 단일 설정 허브가 그렇게 나뉘었어요. 휴대전화의 설정 화면은 다음 순서로 구역이 나뉘어 있어요: 조작 화면, 키보드, 게임패드, 매크로, 프레젠터, 캡처 및 필기, 클립보드 및 파일, 개발자, 기기 및 연결, 앱 모양, 언어, 도움말, 정보 및 업데이트. 캡처 및 필기에는 펜 색상, 굵기, 불투명도도 있어요.",
  "docs.settings.cardSurfaceTitle": "조작 화면 설정",
  "docs.settings.cardSurfaceBody":
    "조작 화면의 톱니바퀴에는 트랙패드(포인터 및 스크롤 속도, 자연스러운 스크롤, 세 손가락 및 네 손가락 제스처 맵, 기본으로 꺼져 있는 화면 힌트), 도형(그려서 할당하고 삭제하기), 한 손가락 길게 누르기, 다이얼(모서리와 모서리 나누기, 앱 프로필, 다이얼 조작감(미는 감도, 모든 다이얼 공통 또는 다이얼 종류별, 다이얼 길이와 높이, 햅틱 눈금, 둥근 숫자에 맞추기, 실시간 미리보기 포함), 다이얼 숨기기와 플로팅 다이얼), 디스플레이(오버레이, 그리고 배경: 컨트롤 색상, 조작 화면 뒤의 색상, 그라데이션 또는 이미지, 그 위의 격자, 점 또는 체크무늬)가 있어요.",
  "docs.settings.cardControlsTitle": "키보드, 게임패드, 매크로",
  "docs.settings.cardControlsBody":
    "키보드, 게임패드, 매크로는 각자 자기 톱니바퀴가 있고, 자기 컨트롤에 관한 것은 모두 그 안에 있어요. 키보드의 텍스트 크기, 게임패드의 캔버스와 레이아웃 보관함, 한 페이지에 표시할 매크로 개수, 매크로 버튼에 아이콘만 표시할지 아이콘과 이름을 함께 표시할지, 노트북의 앱에서 매크로 추가하기까지요.",
  "docs.settings.cardSystemTitle": "시스템 설정",
  "docs.settings.cardSystemBody":
    "기기 화면의 톱니바퀴나 조작 화면 설정의 마지막 줄에서 열고, 모든 곳에 적용되는 것만 있어요. 노트북, 테마, 세로 또는 가로, 연결 유지, 언어(Android 13 이상에서 15개 언어), 가이드, 업데이트예요. 가이드는 처음 실행할 때 열리고, 여기에서도 다시 열 수 있어요.",
  "docs.settings.themeP":
    "테마는 시스템 자체의 앱별 야간 모드이며 `UiModeManager.setApplicationNightMode`로 설정하므로, Edgepad는 테마에 대한 자체 설정값을 저장하지 않아요. 미디어 조각의 위치는 조작 화면의 너비와 높이에 대한 비율로 저장돼서, 세로 화면에서 만든 레이아웃이 가로 화면에서도 모양을 유지해요.",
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
