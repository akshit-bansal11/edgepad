import type en from "../../en/docs/using";

/** The "Using it" section on /docs. */
const using = {
  "docs.using.eyebrow": "시작하기",
  "docs.using.title": "사용하기",
  "docs.using.lede":
    "휴대전화 화면 전체가 조작 화면이에요. 터치는 시작한 위치에서 판별돼요. 모서리 영역 안에서 시작하면 끝까지 그 다이얼에 속하고, 미디어 요소나 위쪽 가운데 버튼에서 시작하면 버튼 누름이며, 그 밖의 곳에서는 트랙패드예요.",
  "docs.using.surfaceHeading": "조작 화면",
  "docs.using.colWhere": "위치",
  "docs.using.colTouch": "터치",
  "docs.using.colLaptopDoes": "노트북에서 하는 일",
  "docs.using.surfaceCornerWhere": "모서리 눈금자",
  "docs.using.surfaceCornerSlideTouch": "밀기",
  "docs.using.surfaceCornerSlideLaptop":
    "그 다이얼을 돌려요. 시계 방향으로 돌리면 올라가요.",
  "docs.using.surfaceCornerTapTouch": "탭",
  "docs.using.surfaceCornerTapLaptop":
    "다이얼의 동작: 음소거, 재생/일시정지, 작업 보기, 확대/축소 초기화.",
  "docs.using.surfaceOneFingerWhere": "그 밖의 곳, 한 손가락",
  "docs.using.surfaceOneFingerTouch": "이동 / 탭 / 가만히 있다가 이동",
  "docs.using.surfaceOneFingerLaptop": "포인터 / 왼쪽 클릭 / 끌기.",
  "docs.using.surfaceTwoWhere": "두 손가락",
  "docs.using.surfaceTwoDragTouch": "끌기",
  "docs.using.surfaceTwoDragLaptop": "스크롤, 두 축 모두.",
  "docs.using.surfaceTwoPinchTouch": "핀치",
  "docs.using.surfaceTwoPinchLaptop": "확대/축소(Ctrl+휠).",
  "docs.using.surfaceTwoTapTouch": "탭",
  "docs.using.surfaceTwoTapLaptop": "오른쪽 클릭.",
  "docs.using.surfaceMultiWhere": "세 손가락 또는 네 손가락",
  "docs.using.surfaceMultiTouch": "탭, 위쪽, 아래쪽, 왼쪽, 오른쪽 쓸기",
  "docs.using.surfaceMultiLaptop": "설정에서 지정한 대로예요. 모두 열 자리예요.",
  "docs.using.surfaceShapeWhere": "그 밖의 곳, 두 손가락",
  "docs.using.surfaceShapeTouch": "진동이 올 때까지 가만히 있다가 그리기",
  "docs.using.surfaceShapeLaptop":
    "그린 도형에 할당된 동작이나 매크로예요. 알아보지 못한 획은 아무것도 하지 않아요.",
  "docs.using.surfaceTopWhere": "위쪽 가운데",
  "docs.using.surfaceTopTouch": "네 버튼 중 하나를 탭",
  "docs.using.surfaceTopLaptop":
    "왼쪽부터 컨트롤(키보드, 게임패드, 매크로, 필기, 캡처), 텍스트 입력, 설정, 잠금이에요. 잠금은 휴대전화에만 적용돼요.",
  "docs.using.surfaceBackWhere": "뒤로",
  "docs.using.surfaceBackLaptop": "조작 화면을 벗어나요. 연결은 유지돼요.",
  "docs.using.twoFingerNoteLabel": "한 손가락과 두 손가락은 고정",
  "docs.using.twoFingerNote":
    "한 손가락: 이동, 탭하면 클릭, 가만히 있다가 움직이면 끌기예요. 두 손가락: 끌면 스크롤, 핀치하면 확대/축소, 탭하면 오른쪽 클릭이에요. 2.0.0부터는 이 동작을 할당할 수 없어요. 손이 트랙패드에 이미 기대하는 동작이고, 다르게 반응하는 휴대전화는 설정된 것이 아니라 고장 난 것으로 보이기 때문이에요. 세 손가락과 네 손가락은 계속 할당할 수 있어요.",
  "docs.using.gesturesHeading": "기본 세 손가락 및 네 손가락 제스처",
  "docs.using.gesturesIntro":
    "일부러 Windows 기본값과 다르게 정했어요. 모두 **설정 > 제스처**에서 바꿀 수 있어요.",
  "docs.using.colFingers": "손가락",
  "docs.using.colGesture": "제스처",
  "docs.using.fingersThree": "세 개",
  "docs.using.fingersFour": "네 개",
  "docs.using.gestureLeftRight": "왼쪽 / 오른쪽",
  "docs.using.gestureUp": "위쪽",
  "docs.using.gestureDown": "아래쪽",
  "docs.using.gestureTap": "탭",
  "docs.using.gestureThreeLeftRight": "이전 / 다음 가상 데스크톱",
  "docs.using.gestureThreeUp": "작업 보기",
  "docs.using.gestureThreeDown": "바탕 화면 표시",
  "docs.using.gestureThreeTap": "검색",
  "docs.using.gestureFourLeftRight":
    "앱 전환을 하나씩 넘겨요. 손가락을 대고 있는 동안 Alt는 계속 눌린 상태로 유지돼요",
  "docs.using.gestureFourTap": "알림",
  "docs.using.dialsHeading": "모서리 다이얼",
  "docs.using.dialsP1":
    "다이얼은 화면 가장자리를 따라 누워 있는 눈금자이고, 디스플레이 자체의 곡률을 따라 모서리를 돌아가며 휘어 있어요. 손가락으로 눈금자를 고정된 표시 아래로 밀어 움직이고, 어디서나 시계 방향으로 돌리면 손잡이를 돌리듯 값이 올라가요. 살짝 밀어 넘기면 준비 상태가 되고, 길게 누를 필요는 없어요. 준비 상태에서는 눈금이 길어지고, 지나가는 홈마다 햅틱이 한 번 울려요. 밀지 않고 탭하면 대신 다이얼의 동작이 실행돼요.",
  "docs.using.dialsP2":
    "열한 가지가 네 자리를 두고 경쟁해요: 음량, 밝기, 재생 위치, 확대, 앱 전환, 주사율, 스크롤, 가로 스크롤, 데스크톱, 브라우저 탭, 기기 다이얼. 모서리를 비워 둘 수도 있어요. **설정 > 모서리**에서 **분할 모서리**를 켜면 각 모서리가 맞닿은 두 변에 다이얼을 하나씩 가져 모두 여덟 자리예요. 원래 다이얼은 옆 변에 남고, 어느 자리에든 어떤 다이얼이든 넣을 수 있으며, 끄면 네 개가 그대로 돌아와요. 다이얼은 `STATE` 프레임으로 노트북의 실제 값을 보여 주고, 끌면 절대값 `SET` 프레임을 보내요.",
  "docs.using.focusHeading": "패드 집중과 잠금",
  "docs.using.focusP1":
    "위쪽 버튼 네 개 중 마지막이 잠금이에요. 한 번 탭하면 다이얼과 미디어가 숨고 트랙패드만 남아요. 두 번 탭 시간 안에 한 번 더 탭하면 대신 트랙패드가 잠기고 다이얼과 미디어가 돌아와서, 주머니나 손바닥 아래에서도 다이얼만 반응해요. 그다음 탭은 전체 화면을 되돌려요. 잠긴 패드는 버튼을 진하게 그려요. 터치를 말없이 삼키는 화면은 고장처럼 보이기 때문이에요.",
  "docs.using.focusP2":
    "이 모드는 화면에만 있어요. 저장되지도, 설정으로 제공되지도 않는데, 조용히 잠긴 채로 다시 켜진 휴대전화는 고장 난 것으로 보이기 때문이에요.",
  "docs.using.shapesHeading": "도형",
  "docs.using.shapesP1":
    "선이 실선이 될 때까지 트랙패드에 두 손가락을 가만히 두고(햅틱이 켜져 있으면 톡 느껴져요), 하나를 떼고 다른 하나로 그려요. **설정 > 도형**에서 도형을 그리고 실행할 것을 정해요. 손을 떼면 그린 획을 내 도형과 비교해 맞는 것을 실행해요: 노트북 동작, 매크로, 패드의 집중이나 잠금. 어느 것에도 맞지 않으면 아무것도 하지 않아요. 그러지 않으면 낙서에 가장 가까운 지정이 실행돼요.",
  "docs.using.shapesP2":
    "도형 모드는 끄는 중에는 준비되지 않고, 두 번째 손가락이 닿는 순간 멈춰서 스크롤, 핀치, 세 손가락 및 네 손가락 쓸기는 그대로예요. 도형을 하나도 그리지 않은 휴대전화는 도형이 생기기 전과 똑같이 동작해요.",
  "docs.using.shapesP3":
    "이미 있는 도형과 너무 비슷하거나 구분하기에 너무 작은 새 도형은 거부돼요. 더 뚜렷하거나 더 큰 도형을 그리세요. 도형을 지우면 그 도형을 그려도 원래 할당된 것이 더 이상 실행되지 않아요.",
  "docs.using.macrosHeading": "매크로 버튼",
  "docs.using.macrosP1":
    "매크로는 최대 1,000개이고, 이름은 노트북의 알림 영역이나 메뉴 막대 메뉴에서, Linux에서는 텍스트 파일에서 정해요. 5.5 이상인 휴대전화는 매크로를 한 페이지씩 불러와요. 더 오래된 휴대전화는 처음 15개를 받아요. 프레임 하나로 이름을 보낼 수 있는 개수인데, 이름 열다섯 개에 각각 16바이트, 구분자 열네 개를 더하면 `TEXT` 프레임이 나르는 255바이트 중 254바이트예요. 휴대전화가 연결된 동안 Windows나 Mac 편집기에서 저장한 매크로는 곧바로 나타나요. 노트북이 목록을 보내기 전까지 화면은 비어 있어요. 노트북의 알림 영역(Mac에서는 메뉴 막대)에 있는 Edgepad의 ‘매크로…’ 메뉴에서 매크로를 추가하면, 목록을 보내는 즉시 나타나요.",
  "docs.using.macrosP2":
    "화면에는 한 번에 최대 15개의 매크로가 보이고, **설정 > 매크로**의 **화면당 매크로 수**로 정해요(기본 15). 노트북의 나머지 매크로(최대 1000개)는 옆으로 밀어서 보는 다음 페이지에 있고, 모든 페이지의 격자는 같으며 아래 점이 현재 페이지를 알려 줘요. 검색 상자로 이름을 찾아요. 매크로는 컨트롤에 있어요. 5.5 이전 노트북에서는 처음 15개만 보여요.",
  "docs.using.macrosP3":
    "버튼을 길게 누르면 들려서, 같은 페이지 안에서 새 자리로 끌 때 다른 버튼들이 비켜 줘요. 놓으면 그 자리에 자리를 잡아요. 탭하면 여전히 실행되고, 따로 편집 모드는 없으며, TalkBack은 각 버튼에 앞으로 이동과 뒤로 이동을 제공해요. 순서는 휴대전화에 저장되고, 버튼은 어디에 놓이든 같은 매크로를 실행해요. 버튼은 누름과 포커스 피드백을 그대로 둔 채 배경 위에 바로 놓이고, 버튼이 덜 찬 마지막 줄은 그 가운데 아래에 놓여요.",
  "docs.using.macrosP4":
    "매크로 설정은 Windows, Linux, Mac에서 노트북의 앱 목록을 보여 줘 고를 수 있게 해서, 휴대전화에서 매크로를 추가할 수 있어요. 앱을 고르면 그 앱을 노트북에서 여는 매크로가 만들어져요. Windows에서 목록에 없는 앱은 먼저 노트북의 시작 메뉴에 추가해야 해요. 그다음 목록을 새로 고치세요. 이미 매크로인 앱은 추가된 것으로 표시되고, 매크로가 가득 찬 노트북은 다른 것을 추가하려면 하나를 지우라고 알려 줘요.",
  "docs.using.clipboardHeading": "클립보드 공유",
  "docs.using.clipboardP1":
    "노트북에서 복사한 텍스트와 이미지는 곧바로 휴대전화에 도착해요. Android는 Edgepad가 화면에 있을 때만 클립보드를 읽을 수 있어서, 휴대전화에서 복사한 것을 보내려면 복사한 뒤 Edgepad로 돌아오면 그때 전송돼요. Edgepad의 알림을 탭해도 똑같아요. Edgepad로 돌아오지 않고 휴대전화에서 복사해 노트북에 붙여 넣는 것은 동작할 수 없어요.",
  "docs.using.clipboardP2":
    "Android 10부터는 화면에 있는 앱만 클립보드를 읽을 수 있어서, 다른 앱에서 복사한 내용은 Edgepad로 다시 전환할 때 노트북에 전달돼요. 공유 시트의 **Edgepad로 공유** 옵션은 텍스트나 이미지를 제어 중인 노트북으로 곧바로 보내요.",
  "docs.using.clipboardP3":
    "큰 사진은 크기를 줄여서 보내고, 비밀번호 관리자에서 복사한 내용은 절대 보내지 않아요. 제어 중인 노트북만 공유하고, 휴대전화와 노트북에 각각 스위치가 있어요.",
  "docs.using.securityHeading": "보안 수준과 PIN",
  "docs.using.securityP1":
    "노트북의 알림 영역이나 메뉴 막대 메뉴에서 **보안…** 아래에 설정하고, 휴대전화에서는 절대 설정하지 않아요. 기본값인 수준 1은 ‘NAME 신뢰할까요?’ 질문만 있고 그 밖에는 없어요. 수준 2는 처음 연결할 때 각 휴대전화에 6자리 PIN도 물어보고, 수준 3은 연결할 때마다 물어봐요.",
  "docs.using.securityP2":
    "휴대전화는 자체 키패드로 물어봐서 어떤 키보드 앱도 숫자를 보지 못해요. PIN은 저장하지 않고, 그 화면은 캡처할 수 없어요. 틀리면 남은 시도 횟수를 보여 주고, 다섯 번 틀리면 노트북이 그 휴대전화를 30초 동안 거부하며, 다섯 번 더 틀릴 때마다 두 배로 늘어 최대 한 시간이에요. 카운터는 메모리에 보관되어 노트북 앱을 종료하면 초기화되고, PIN이나 수준을 바꾸면 모든 휴대전화가 PIN을 다시 입력해야 해요.",
  "docs.using.securityP3":
    "잊어버린 PIN은 노트북에서만 초기화할 수 있어요. PIN 초기화 및 휴대전화 등록 해제…를 쓰면 PIN이 사라지고 수준 1로 돌아가며 신뢰한 휴대전화를 모두 잊어서, 각 휴대전화에 ‘NAME 신뢰할까요?’를 다시 물어봐요. 6자리 PIN은 경우의 수가 백만 개뿐이라, 추측을 막는 것은 잠금이에요. 노트북의 설정 파일을 복사할 수 있는 사람은 막지 못하고, 노트북은 PIN의 솔트 해시만 저장해요.",
  "docs.using.controlsHeading": "컨트롤, 필기, 서명, 캡처",
  "docs.using.controlsP1":
    "화면의 **컨트롤**은 편집 연필이 있는 ‘컨트롤’ 창을 열어요. 윗줄은 컨트롤, 입력, 잠금, 설정이에요. 타일이 창을 채워요: 키보드, 게임패드, 매크로, 필기, 캡처, 클립보드, 발표, 보내기, 미러링, 카메라, 디스플레이로 사용, 통계, 그리고 개발자 모드를 켜고 도구를 연결하면 개발자. 노트북은 할 수 있는 것만 보여 줘서, 지원하지 않으면 필기 타일이나 캡처 타일이 없어요. 타일 아래 칩 줄에는 다이얼 숨기기, 미디어 숨기기, 유휴 시 화면 끄기, 에어 마우스, 플로팅 다이얼이 있어요. 전원 타일에는 잠금, 절전, 최대 절전, 다시 시작, 종료가 있어요. 편집 칩은 모든 타일을 보여 줘요. 탭하면 숨기거나 표시하고, 길게 눌러 끌면 옮겨요. 키보드, 게임패드, 캡처에서 뒤로 가면 컨트롤로 돌아와요.",
  "docs.using.controlsP2":
    "필기는 노트북의 주 디스플레이에 그리며, 휴대전화는 절대 좌표 펜이 돼요. 터치한 곳이 노트북의 같은 자리에 찍히고, 터치로만 동작해요. 펜, 형광펜, 선, 화살표, 사각형, 타원이 있고, 여덟 가지 색이나 직접 고른 색으로, 정한 굵기와 불투명도로 쓸 수 있으며, 실행 취소와 지우기가 있어요. 서명 스위치를 켜면 같은 패드가 서명 패드가 돼요. 노트북에는 아무것도 표시되지 않고 펜만 제공되며, 서명 저장은 투명 PNG를 클립보드에 복사하고 사진 폴더 안의 `Edgepad` 폴더에 `signature-yyyyMMdd-HHmmss.png`로 저장하는데, 이전 파일을 덮어쓰지 않아요. 지우기는 노트북 화면의 모든 획을 지우고 되돌릴 수 없어요. 서명으로 바꾸면 지금까지 그린 것이 버려지고 노트북은 새 페이지를 시작해요. 되돌리면 저장하지 않은 서명이 버려져요. 필기는 Windows, Mac, Linux에서 동작하고, Linux에서는 최선을 다해 처리하는 수준이에요.",
  "docs.using.controlsP3":
    "캡처는 노트북 자체의 스크린샷이나 녹화 단축키를 눌러요. 영역은 한 모서리를 가리키고 영역을 탭한 다음, 버튼 아래 트랙패드에서 반대쪽 모서리까지 끌면 돼요. 길게 누를 필요는 없어요. 그 끌기 전까지 Windows와 Mac에서는 탭이 아무것도 보내지 않고, Windows에서는 녹화도 같은 방식으로 시작해요. 저장 위치를 휴대전화로 두면 노트북이 방금 캡처한 것을 휴대전화로 보내는데, 실제 노트북에서는 확인되지 않았어요.",
  "docs.using.colLaptop": "노트북",
  "docs.using.colRegion": "영역",
  "docs.using.colWholeScreen": "전체 화면",
  "docs.using.colRecording": "녹화",
  "docs.using.captureWindowsRegion": "Win+Shift+S",
  "docs.using.captureWindowsScreen": "PrtScn",
  "docs.using.captureWindowsRecord": "Win+Shift+R (최신 캡처 도구 필요, 확인되지 않음)",
  "docs.using.captureMacRegion": "Cmd+Shift+4",
  "docs.using.captureMacScreen": "Cmd+Shift+3",
  "docs.using.captureMacRecord": "Cmd+Shift+5",
  "docs.using.captureLinuxRegion": "Print",
  "docs.using.captureLinuxScreen": "Print",
  "docs.using.captureLinuxRecord":
    "GNOME에서는 Ctrl+Shift+Alt+R, KDE에서는 Meta+Alt+R (확인되지 않음)",
  "docs.using.screensP1":
    "**미러링**은 노트북 화면을 휴대전화에 보여 줘요. **카메라**는 Windows 노트북의 카메라를 보여 주고 사진과 녹화를 할 수 있어요. 사진과 녹화(소리 없음)는 휴대전화의 Pictures/Edgepad와 Movies/Edgepad에 저장돼요. **디스플레이로 사용**은 Wi-Fi나 USB로 휴대전화를 Windows 노트북의 두 번째 화면으로 만들어요. 확장과 휴대전화만은 Windows 전용이고 Edgepad 디스플레이 드라이버가 필요해요. 이 드라이버는 아직 모든 노트북에 있지 않아요. 서명되지 않아서 어떤 릴리스에도 들어 있지 않아요. 복제는 드라이버 없이 동작해요.",
  "docs.using.screensP2":
    "Windows 노트북에서는 트레이 메뉴의 **Show phone screen**과 **Show phone camera**로 휴대전화가 창에 열려요. 휴대전화 화면 위의 막대에는 뒤로, 홈, 최근 앱, 알림, 휴대전화 음량과 밝기, 스크린샷, 전체 화면, 그리고 휴대전화가 소리를 제공하는 동안에는 스피커 버튼이 있어요. 카메라에는 사진, 녹화, 전체 화면이 있어요. 뒤로부터 밝기까지는 휴대전화의 **노트북에서 조작**이 필요하고, 밝기는 Android의 시스템 설정 수정 권한도 필요해요. 휴대전화가 알림으로 요청해요. F11로 전체 화면을 켜고 끄며, 전체 화면에서는 마우스가 위쪽 끝에 닿으면 막대가 돌아와요. 노트북에서 조작이 꺼져 있으면 Escape로도 전체 화면을 나가고, 켜져 있으면 Escape는 휴대전화의 뒤로예요. 스크린샷과 사진은 노트북의 Pictures\\Edgepad에, 녹화(소리 없음)는 Videos\\Edgepad에 저장돼요.",

  "docs.using.sendFileHeading": "파일 보내기",
  "docs.using.sendFileP1":
    "파일은 양방향으로 옮기며, Wi-Fi와 USB는 크기 제한이 없고 Bluetooth는 2GB까지예요. 폴더는 하위 폴더까지 함께 가요. 휴대전화에서는 **컨트롤 > 보내기**를 고르거나 Android 공유를 써요. 노트북에서는 알림 영역이나 메뉴 막대 메뉴의 **보내기**를 써요. Windows는 탐색기의 ‘보내기’, Mac은 ‘다음으로 열기’와 아이콘에 끌어 놓기, Linux는 `edgepad --send`와 ‘휴대전화로 보내기’ 항목도 있어요. 여러 파일은 차례로 가요. 카드에 이름, 진행, 속도가 보이고 그다음 결과가 나오며 실패한 것은 ‘다시 시도’할 수 있어요. 이름을 안전하게 바꾸고 SHA-256을 확인하며, 끊긴 전송은 이어지고, 방향마다 한 번에 한 파일씩 옮겨요. Wi-Fi나 USB에서는 이미 연결된 휴대전화에만 붙을 수 있는 두 번째 소켓을 써요.",
  "docs.using.presenterHeading": "프레젠터 및 레이저 포인터",
  "docs.using.presenterP1":
    "**컨트롤 > 발표**에는 다음과 이전 슬라이드가 있고, 화면이 열려 있는 동안 음량 키로도 넘겨요. 레이저 패드는 항상 보여요. 레이저 포인터는 노트북(Windows, Mac, Linux)에 빛나는 밝은 빨간 점을 그리며, 아무것도 남지 않고 연결이 끊기면 점을 지워요. **설정 > 발표**에는 레이저 크기(5단계)와 250ms에 걸쳐 가늘어지는 꼬리인 ‘궤적 표시’가 있어요.",
  "docs.using.historyStatsHeading": "클립보드 기록과 통계",
  "docs.using.historyStatsP1":
    "**컨트롤 > 클립보드**에는 노트북과 휴대전화에서 마지막으로 복사한 항목이 어디서 왔는지, 얼마나 지났는지와 함께 나열돼요. 하나를 탭하면 다시 보내요. 목록이 비어 있으면 ‘아직 복사한 것이 없습니다’라고 표시돼요. Windows에서는 **Win+Alt+V**(또는 알림 영역의 클립보드 기록)를 누르면 최근 복사본 패널이 최신 항목부터 열려요. 클릭하거나 Enter를 누르면 작업하던 앱에 붙여 넣고, Ctrl+Enter는 휴대전화로 보내며, Esc는 닫아요. 텍스트만 25개까지 메모리에 보관하고, 클립보드 공유가 켜져 있는 동안에만 동작해요.",
  "docs.using.historyStatsP2":
    "**컨트롤 > 통계**는 한 페이지이고, 노트북들과 이 휴대전화를 고르는 기기 드롭다운이 있어요. 기기 정보, 프로세서, 그래픽, 메모리, 디스크, 배터리, 다운로드 및 업로드 속도를 보여 줘요. 속도 옆의 속도 테스트는 탭할 때만 다운로드 25 MB, 업로드 10 MB로 제한해 속도 테스트를 실행하고, 결과를 속도 아래에 보여 줘요. 노트북의 연동 창에서 시스템 통계를 켜세요. 노트북이 줄 수 없는 값은 대시로 표시되고, 어느 페이지에도 Wi-Fi 이름은 표시되지 않아요.",
  "docs.using.overlaysHeading": "오버레이, 에어 마우스 등",
  "docs.using.overlaysP1":
    "**오버레이**(시계, 통계, 네트워크, 재생 중, 미디어 버튼, 연결 후 AI 사용량)는 트랙패드 뒤에 놓여 터치를 가로채지 않아요: **설정 > 모양과 느낌 > 오버레이**. 배치 화면에서 두 번 탭하면 크기, 스타일(총 64가지), 보이는 부분을 정해요. **에어 마우스**는 손가락을 트랙패드에 둔 채 휴대전화를 기울이면 어떤 쥐기에서도 포인터가 움직이고, 손가락을 떼면 멈춰요. **플로팅 다이얼**은 다른 앱 위에 다이얼을 그리며 Android의 다른 앱 위에 표시 권한과 ‘연결 유지’가 필요해요. **앱 프로필**은 노트북 앞쪽 앱에 따라 다이얼과 제스처를 바꿔요. 자동 프로필은 기본으로 켜져 있고 Windows, Mac, X11 Linux에서 작동해요. **자동** 프로필은 앱 종류(미디어, 타임라인, 브라우저)를 따르며 직접 만든 프로필이 우선해요. 노트북은 종류만 보내고 창 제목은 보내지 않아요. 컨트롤에는 아이콘 크기, 라벨, 페이지당 개수 설정이 따로 있어요. **빠른 설정 타일**과 연결 알림의 재생/일시정지·음량 버튼은 휴대전화에 있어요. **노트북 알림**은 양쪽에서 켜기 전까지 꺼져 있고 Windows와 Linux 노트북에서 와요.",
  "docs.using.aiHeading": "개발자용: 개발자 화면",
  "docs.using.aiP1":
    "개발자 모드를 켜고 노트북의 Edgepad에서 AI 도구를 연결하기 전까지는 꺼져 있어요. 그곳에 Claude Code, Codex, Gemini CLI, OpenCode의 번호 단계가 있어요. 그러면 컨트롤에 개발자 타일이 나타나요. 화면에는 사용 한도(Claude Code와 Codex), 오늘·7일·30일 지출, 열린 세션별 컨텍스트 사용량이 보여요. 승인 요청은 어느 화면에서든 위에 뜨는 시트로 답하며, 30초 안에 답이 없거나 실패하면 질문은 터미널에 남아요.",
  "docs.using.dataHeading": "Edgepad가 사용하는 것",
  "docs.using.dataP1":
    "앱이 요청하는 모든 권한과 모든 네트워크 대상, 그리고 각각의 용도를 나열한 페이지예요. 휴대전화는 처음 열 때와 **설정 > 정보 및 업데이트**에서 이 페이지로 연결되고, 같은 내용이 `docs/DATA-AND-PERMISSIONS.md`에 있어요. 5.5.0의 새로운 점: 휴대전화 알림은 양쪽 모두 스위치가 켜져 있을 때만 노트북에 도착하고, 실시간으로 표시되며, 저장되거나 기록되지 않고, Android의 알림 접근을 사용해요. 노트북의 하드웨어 주소는 Wi-Fi 또는 USB에서만, 노트북의 깨우기 옵션이 켜져 있는 동안에만 휴대전화로 가고, 노트북을 등록 해제하면 삭제돼요. 자동 잠금은 켜기 또는 끄기 값 하나를 보내요. 음성 입력은 휴대전화 자체의 인식기를 사용하며, 인식기가 오디오를 제공자에게 보낼 수 있어요. Edgepad에는 마이크 권한이 없어요. 블루투스 키보드 모드는 근처 기기 (검색 허용)를 요청하고, 입력한 내용은 페어링한 기기로만 가요. 스토어 빌드에는 업데이터와 두 가지 설치 권한이 없어요. 6.0.0의 새 기능: Windows 노트북에서 휴대전화 화면을 보여 주는 창의 클릭과 입력은 “노트북에서 조작”이 켜져 있을 때만 휴대전화에 전달되고, 절대 기록되지 않아요. **노트북에서 조작**은 Android의 접근성 스위치도 필요하며, 켜기 전까지는 꺼져 있습니다. 노트북에 휴대전화 화면이 표시되는 동안에만 탭하고 스크롤하고 입력합니다. Android 10~12에서는 창 내용을 읽을 수 있게 되지만 입력 중인 텍스트 칸만 읽으며, 비밀번호 칸에는 입력할 수 없습니다. Android 13부터는 창 내용을 읽지 않습니다.",
} satisfies Record<keyof typeof en, string>;

export default using;
