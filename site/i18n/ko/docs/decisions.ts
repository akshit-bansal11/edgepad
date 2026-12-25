import type en from "../../en/docs/decisions";

/** The design decisions section on /docs. */
const decisions = {
  "docs.decisions.eyebrow": "참고",
  "docs.decisions.title": "설계 결정",
  "docs.decisions.lede":
    "여기 적힌 것들은 모두 실제로 검토했다가 거부한 대안이 있었어요. 이유는 규칙과 함께 남겨 두는데, 이유가 빠진 규칙은 다음에 읽는 사람이 다시 문제 삼기 때문이에요.",
  "docs.decisions.rejected": "거부한 대안",
  "docs.decisions.transportQ": "Bluetooth Classic RFCOMM을 쓴 이유는 무엇인가요?",
  "docs.decisions.transportA":
    "이미 페어링된 두 기기 사이에서 양쪽 모두에 순서가 보장되고 암호화된 바이트 스트림을 제공하며, 서버도 검색 단계도 필요 없어요. 블루투스가 요구 사항이기도 했어요. Wi-Fi 및 USB 연결은 4.0.0부터 추가로 고를 수 있는 선택 사항이에요.",
  "docs.decisions.transportR":
    "BLE GATT: Windows가 GATT 서버로 동작하는 것은 어댑터에 따라 불안정하고, GATT는 순서가 보장된 스트림이 필요한 곳에 맞지 않는 데이터그램 형태예요. Wi-Fi 또는 LAN: 같은 네트워크와 검색 단계가 필요하므로 기본값이 아니라 선택 사항이에요.",
  "docs.decisions.csharpQ": "노트북 쪽에는 왜 .NET의 C#을 쓰나요?",
  "docs.decisions.csharpA":
    "Windows의 블루투스(WinRT), SendInput, Core Audio, WMI API는 모두 .NET에서 일급으로 지원되고, 자체 포함 단일 파일 exe는 노트북에 아무것도 설치할 필요가 없어요. Linux 앱도 C#이라 프로토콜, 신뢰, 디스패치 코드를 Windows 앱과 공유해요.",
  "docs.decisions.csharpR": "선택지로 열어 두었던 Python.",
  "docs.decisions.trayQ": "Windows 서비스 대신 알림 영역 앱을 쓰는 이유는 무엇인가요?",
  "docs.decisions.trayA":
    "서비스는 세션 0에서 실행되어 데스크톱에 입력을 주입할 수도, 사용자의 오디오 세션에 접근할 수도 없어요. Edgepad는 HKCU Run 키로 로그인할 때 시작하는 사용자별 알림 영역 앱이에요.",
  "docs.decisions.binaryQ":
    "JSON 줄 대신 크기가 고정된 바이너리 프레임을 쓰는 이유는 무엇인가요?",
  "docs.decisions.binaryA":
    "지연 시간이 우선순위가 되었기 때문에, 프레임 하나는 1바이트 타입과 그 타입이 길이를 정하는 페이로드로 이루어져요. 알 수 없는 타입은 연결을 끊어요.",
  "docs.decisions.semanticQ":
    "휴대전화가 키 입력 대신 동작을 뜻하는 프레임을 보내는 이유는 무엇인가요?",
  "docs.decisions.semanticA":
    "휴대전화는 제스처를 인식하고, 동작 id마다 무엇을 하는지는 노트북이 표로 관리해요. 그래서 두 쪽을 따로 버전 관리할 수 있고, 모르는 id는 잘못 실행할 대상이 아니라 버릴 대상이 돼요.",
  "docs.decisions.fixturesQ":
    "프로토콜 표를 일반 텍스트 파일로 두는 이유는 무엇인가요?",
  "docs.decisions.fixturesA":
    "두 테스트 모음 모두 실행할 때 protocol/frames.txt와 protocol/actions.txt를 읽으므로, 파일 하나가 두 코드베이스의 검증을 이끌고 한쪽만 바꾼 코덱 변경은 테스트 실패로 이어져요. JSON 대신 일반 텍스트를 쓰는 것은 org.json이 JVM 단위 테스트에서 예외를 던지는 스텁이기 때문이에요.",
  "docs.decisions.viewsQ":
    "Android에서 Compose 대신 플랫폼 View를 쓰는 이유는 무엇인가요?",
  "docs.decisions.viewsA":
    "AGP 9는 Kotlin을 직접 컴파일하고, 그 마이그레이션 가이드에는 그 아래에서 Compose 컴파일러 플러그인을 어떻게 하는지가 나오지 않아요. 어느 쪽이든 조작 화면은 원시 MotionEvent와 버퍼링 없는 디스패치를 위해 커스텀 View여야 해요. 그 결과 앱의 유일한 의존성이 JUnit이에요.",
  "docs.decisions.trustQ":
    "페어링 코드 대신 처음 연결할 때 신뢰하는 방식을 쓰는 이유는 무엇인가요?",
  "docs.decisions.trustA":
    "블루투스 페어링은 이미 노트북 자체의 Bluetooth 설정에서 이루어졌고, 연결할 때마다 코드를 다시 묻는 것은 운영 체제가 제대로 해 둔 단계를 더 약하게 한 번 더 하는 일이에요. 휴대전화는 한 번만 물어보고, 소유자가 허용하면 주소로 기억해요. ‘보안…’ 창에 그 목록이 나오고 각 항목에 ‘등록 해제’가 있으며 ‘모두 등록 해제…’도 있어요. 4.0.0부터는 소유자가 수준 2나 3을 골라 여섯 자리 PIN을 덧붙일 수 있어요. 값은 백만 개뿐이라 추측을 막는 것은 잠금이고, 페어링이 계속 관문이에요.",
  "docs.decisions.dropQ": "알 수 없는 id를 거부하지 않고 버리는 이유는 무엇인가요?",
  "docs.decisions.dropA":
    "형식이 잘못된 프레임(타입, 길이, 매직 또는 플래그 바이트가 잘못된 경우)은 연결을 끊어요. 형식은 맞지만 이쪽에서 모르는 것을 가리키는 프레임은 버리고 세어 둬요. 덕분에 새 휴대전화가 오래된 노트북과 통신할 수 있고, 새 id가 프로토콜 버전을 올리지 않아도 되는 이유도 여기에 있어요.",
  "docs.decisions.brightnessQ": "밝기 처리는 왜 자체 스레드에서 실행하나요?",
  "docs.decisions.brightnessA":
    "WMI 호출은 프레임 하나보다 훨씬 느려요. 밝기 쓰기를 대기열에 쌓으면 다이얼을 더 오래 끌수록 손가락과의 간격이 더 벌어지므로, 작업 스레드는 최신 값만 남겨요.",
  "docs.decisions.releaseQ":
    "세션이 끝나면 입력 주입기가 모든 것을 놓아 주는 이유는 무엇인가요?",
  "docs.decisions.releaseA":
    "앱을 전환하는 동안 Alt는 실제로 프레임을 넘나들며 눌린 상태로 유지돼요. 그렇지 않으면 제스처 도중에 연결이 끊겼을 때 노트북에 Alt(또는 마우스 버튼)가 눌린 채로 남아요.",
  "docs.decisions.lockQ":
    "잠금이 Win+L을 보내지 않고 LockWorkStation을 호출하는 이유는 무엇인가요?",
  "docs.decisions.lockA": "Windows는 주입한 Win+L을 무시해요.",
  "docs.decisions.placementQ": "다이얼을 모서리에 고정한 이유는 무엇인가요?",
  "docs.decisions.placementA":
    "다이얼은 여러 릴리스 동안 가장자리에 자유롭게 놓을 수 있었어요. 지금은 다시 네 모서리에 있는데, 열한 가지 종류가 이름 붙은 네 자리를 두고 겨루는 것은 설정 화면이 제시할 수 있는 선택이지만 가장자리 어딘가의 임의 위치는 다루기 번거로운 일이기 때문이에요. 모서리의 곡선은 디스플레이 자체의 둥근 정도를 따라요.",
  "docs.decisions.twofingerQ": "두 손가락 제스처는 왜 더 이상 할당할 수 없나요?",
  "docs.decisions.twofingerA":
    "끌어서 스크롤, 집어서 확대/축소, 탭해서 오른쪽 클릭은 손이 트랙패드에 이미 기대하는 동작이에요. 이 동작에 다르게 반응하는 휴대전화는 설정된 것이 아니라 고장 난 것으로 보여요. 세 손가락과 네 손가락은 계속 할당할 수 있어요.",
  "docs.decisions.vigemQ":
    "게임패드에 직접 설치해야 하는 드라이버가 필요한 이유는 무엇인가요?",
  "docs.decisions.vigemA":
    "Windows에서는 사용자 모드 프로그램이 컨트롤러를 표시할 방법이 없어요. XInput을 읽는 게임은 버스 위의 기기를 읽으므로 기기를 만들어 내려면 커널 드라이버가 필요하고, ViGEmBus는 이미 존재하는 서명된 드라이버예요. Edgepad는 그 클라이언트 라이브러리를 참조하고, 드라이버가 있으면 드라이버와 통신하며, 없으면 키보드 키를 보내는 쪽으로 물러나요. 대부분의 노트북이 그 상태이고, 패드가 조용히 실패하게 두지 않고 노트북이 어느 상태인지 말해 줘요.",
  "docs.decisions.vigemR":
    "Edgepad가 드라이버를 함께 배포하거나 설치하는 것: 조용히 커널 드라이버를 설치하는 자체 포함 exe는 남의 노트북에 할 일이 아니고, 그 exe는 코드 서명이 되어 있지 않아요. 직접 작성하는 것: 서명되지 않은 드라이버는 테스트 서명 모드가 필요하며, 가상 정밀 터치패드를 거부한 이유도 같아요. 키 입력으로 남는 것: 여덟 방위로 나눈 스틱은 아날로그일 수 없고, 컨트롤러만 읽는 게임은 아무것도 보지 못해요.",
  "docs.decisions.unistrokeQ":
    "아무것도 맞지 않는 도형이 아무것도 하지 않는 이유는 무엇인가요?",
  "docs.decisions.unistrokeA":
    "인식기는 그린 획을 직접 그린 모든 도형과 비교해 점수를 매기고, 점수가 충분히 높으면서 2위와의 차이도 충분히 벌어져야 동작해요. 둘 중 하나라도 모자라면 아무것도 실행하지 않아요. 대안은 아무렇게나 휘갈긴 획에도 가장 가까운 할당이 실행되는 것인데, 이는 답이 없는 것보다 나빠요. 잘못된 매크로는 이미 무언가를 열어 버렸기 때문이에요.",
  "docs.decisions.unistrokeR":
    "가장 가까운 일치를 항상 실행하는 방식. 또 $1의 축별 박스 맞춤(길쭉한 I와 둥근 O가 같은 덩어리가 돼요)과 $1의 회전 정규화(뒤집힌 C는 C가 아니니까요)도 거부했어요.",
  "docs.decisions.layoutnamesQ":
    "이름이 겹치는 게임패드 레이아웃에는 왜 번호가 붙나요?",
  "docs.decisions.layoutnamesA":
    "레이아웃을 Elden Ring으로 한 번 더 저장하면 Elden Ring 2가 돼요. 덮어쓰면 되돌릴 수 없는 배치를 버리는 셈이고, 거부하려면 오류를 표시할 곳이 필요한데 전체 화면 캔버스 위의 팝업에는 그런 곳이 없어요. 기본 제공 이름으로 저장하면 같은 이름의 줄이 하나 더 생기는 대신 그 레이아웃이 가려지므로, Edgepad 자체의 Xbox는 언제나 되찾을 수 있고 이름을 바꿔 없앨 수도 없어요.",
  "docs.decisions.monogramQ":
    "재생 중인 앱을 아이콘 대신 모노그램으로 표시하는 이유는 무엇인가요?",
  "docs.decisions.monogramA":
    "노트북은 앱 이름을 TEXT 종류 1로 보내고, 휴대전화는 그 첫 글자를 고리 안에 그려요. 아이콘 비트맵을 보내면 RFCOMM으로 오가는 프레임이 훨씬 커지고, Win32 앱과 패키지 앱은 아이콘을 서로 다른 곳에 보관해요. SVG로 제공된 플레이어 로고는 받은 그대로 그려요.",
  "docs.decisions.themeQ": "테마가 시스템의 앱별 야간 모드를 쓰는 이유는 무엇인가요?",
  "docs.decisions.themeA":
    "UiModeManager.setApplicationNightMode는 시스템이 기억하므로 Edgepad는 테마에 대한 자체 설정을 저장하지 않아요. 조작 화면은 흰 바탕에 검정이거나 검정 바탕에 흰색이며, 이 제품에는 강조 색이 없어요.",
  "docs.decisions.singleinstanceQ":
    "새 노트북 복사본이 기존 복사본에 종료를 요청하는 이유는 무엇인가요?",
  "docs.decisions.singleinstanceA":
    "이름 있는 뮤텍스와 종료 이벤트를 써요. 새로 실행한 복사본이 이벤트를 설정하고 최대 10초 동안 잠금을 기다리며, 얻지 못하면 그 이유를 알려 줘요. 다른 프로세스를 죽이는 방법은 지나치게 거칠어서 거부했고, 남겨 두려던 복사본까지 죽이게 돼요.",
  "docs.decisions.versionednamesQ":
    "릴리스 파일 이름에 버전을 붙이는 이유는 무엇인가요?",
  "docs.decisions.versionednamesA":
    "휴대전화나 노트북 하나에 여러 개를 내려받아도 구분되도록 하기 위해서예요. 네 번째 Edgepad (3).apk가 아니라 Edgepad-4.0.0.apk가 돼요. 2026년 9월까지는 이름이 고정되어 있어서 releases/latest/download/Edgepad.apk가 항상 최신 빌드를 가리켰지만, 그 링크를 쓰는 곳이 없었어요. CI 아티팩트는 만료되고 GitHub 로그인이 필요해서 배포 경로로 거부했어요.",
} satisfies Record<keyof typeof en, string>;

export default decisions;
