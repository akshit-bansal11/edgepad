import type en from "../../en/docs/troubleshooting";

/** The troubleshooting section on /docs. */
const troubleshooting = {
  "docs.troubleshooting.eyebrow": "시작하기",
  "docs.troubleshooting.title": "문제 해결",
  "docs.troubleshooting.lede":
    "휴대전화가 연결이 실패한 이유를 알려 줘요. 아래에서 해당 문구를 찾으면 같은 줄에 원인과 해결 방법이 있어요.",
  "docs.troubleshooting.colSays": "휴대전화에 표시되는 문구",
  "docs.troubleshooting.colFix": "뜻과 해결 방법",
  "docs.troubleshooting.hungUpSays": "노트북이 연결 확인 전에 연결을 끊었어요.",
  "docs.troubleshooting.hungUpFix":
    "노트북을 확인하세요. 이 휴대전화에 대해 묻는다면 ‘신뢰’로 답하고, 노트북의 Edgepad가 휴대전화 앱보다 오래됐다면 업데이트하세요. 방금 다른 휴대전화가 노트북을 넘겨받았다면 30초 뒤에 다시 시도하세요.",
  "docs.troubleshooting.refusedSays": "노트북이 연결을 받아들이지 않았어요.",
  "docs.troubleshooting.refusedFix":
    "노트북에서 Edgepad가 실행 중인지, 블루투스 또는 Wi-Fi 및 USB 연결이 켜져 있는지 확인하세요. 블루투스로 연결한 노트북이 계속 실패하면 휴대전화와 노트북 양쪽에서 페어링을 지운 다음 다시 페어링하세요.",
  "docs.troubleshooting.noAnswerSays":
    "노트북이 연결을 받아들이고도 응답하지 않았어요.",
  "docs.troubleshooting.noAnswerFix":
    "거기서 Edgepad가 실행 중인지 확인한 다음 다시 시도하세요.",
  "docs.troubleshooting.unrecognisedSays": "노트북이 이 휴대전화를 알아보지 못했어요.",
  "docs.troubleshooting.unrecognisedFix":
    "휴대전화에서 다시 페어링을 선택해 새 코드로 페어링하세요.",
  "docs.troubleshooting.unprovenSays":
    "어떤 기기가 이 노트북인 척 응답했지만 그것을 증명하지 못했어요.",
  "docs.troubleshooting.unprovenFix": "휴대전화가 올바른 네트워크에 있는지 확인하세요.",
  "docs.troubleshooting.pairingFailedSays": "페어링이 끝나지 않았어요.",
  "docs.troubleshooting.pairingFailedFix":
    "코드를 제때 또는 정확히 노트북에 입력하지 않았어요. 노트북을 탭해 새 코드로 다시 시도하세요.",
  "docs.troubleshooting.pairingPausedSays":
    "노트북이 다른 휴대전화와 페어링 중이거나 페어링을 잠시 멈췄어요.",
  "docs.troubleshooting.pairingPausedFix":
    "코드를 잘못 입력하면 잠시 멈춰요. 몇 분 뒤에 다시 시도하세요.",
  "docs.troubleshooting.tooManyPinsSays": "PIN을 너무 여러 번 잘못 입력했어요.",
  "docs.troubleshooting.tooManyPinsFix":
    "표시된 시간만큼 기다리세요. 잠금은 30초에서 시작해 점점 길어져요. PIN을 잊었다면 노트북의 ‘보안…’에서 초기화하세요.",
  "docs.troubleshooting.unpairedSays":
    "그 노트북은 이 휴대전화와 더 이상 페어링되어 있지 않아요.",
  "docs.troubleshooting.unpairedFix":
    "휴대전화의 Bluetooth 설정에서 다시 페어링하세요.",
  "docs.troubleshooting.noLaptopsSays": "노트북을 찾지 못했어요.",
  "docs.troubleshooting.noLaptopsFix":
    "노트북에서 Edgepad를 열고 같은 Wi-Fi에 있게 하거나, USB로 연결하고 USB 테더링을 켜세요. 또는 블루투스를 켜고 페어링하세요.",
  "docs.troubleshooting.mismatchHeading": "양쪽 모두 같은 릴리스여야 해요",
  "docs.troubleshooting.mismatchP":
    "노트북이 더 오래됐다면 휴대전화에 ‘LAPTOP의 Edgepad가 이 앱보다 오래됐어요. 노트북의 Edgepad를 업데이트하세요.’라고 표시돼요. 휴대전화가 더 오래됐다면 ‘이 앱이 LAPTOP의 Edgepad보다 오래됐어요. 설정 > 정보 및 업데이트에서 이 앱을 업데이트하세요.’라고 표시돼요. 노트북의 메뉴도 더 오래된 쪽을 같은 방식으로 알려 줘요. 양쪽은 반드시 같은 릴리스여야 해요.",
  "docs.troubleshooting.gamepadHeading": "게임패드에 키보드 모드라고 표시돼요",
  "docs.troubleshooting.gamepadP":
    "노트북에 가상 컨트롤러가 없어서 게임패드가 대신 키보드 키를 보내요. Windows에서는 ViGEmBus를 설치하세요(위의 Windows 참고). 게임패드 화면에 세 가지 이유 중 어느 것인지 표시돼요. Mac과 Linux 앱에는 가상 컨트롤러가 없어요.",
  "docs.troubleshooting.macInputHeading": "Mac에서 입력이 동작하지 않아요",
  "docs.troubleshooting.macInputP":
    "메뉴 막대 메뉴에서 **Edgepad가 이 Mac을 제어하도록 허용…**을 선택하고 열린 창에서 Edgepad를 켜세요. 업데이트할 때마다 macOS가 Edgepad를 새 앱으로 취급하므로 다시 허용한 다음 Edgepad를 종료하고 다시 여세요.",
  "docs.troubleshooting.removeHeading": "Edgepad 제거",
  "docs.troubleshooting.removeWindows":
    "**Windows:** **Windows 시작 시 실행**을 끄고 **Edgepad 종료**를 선택한 다음 .exe 파일을 삭제하세요. 설정은 그 폴더를 삭제할 때까지 `%LOCALAPPDATA%\\Edgepad`에 남아 있어요.",
  "docs.troubleshooting.removeWindowsSetup":
    "**Windows(설치한 경우):** **설정 > 앱 > 설치된 앱**에서 Edgepad를 제거하세요. 설정은 그대로 남아요.",
  "docs.troubleshooting.removeMac":
    "**Mac:** **로그인 시 시작**을 끄고 메뉴 막대에서 Edgepad를 종료한 다음 `Edgepad.app`을 삭제하세요.",
  "docs.troubleshooting.removeLinux":
    "**Linux:** `sudo ./install.sh --uninstall`. 설정은 `~/.config/edgepad`에 남아 있어요.",
  "docs.troubleshooting.removePhone": "**휴대전화:** 다른 앱처럼 Edgepad를 제거하세요.",
  "docs.troubleshooting.forgetHeading": "노트북 하나 또는 휴대전화 등록 해제",
  "docs.troubleshooting.forgetP":
    "휴대전화에서 노트북의 **등록 해제**를 누르면 그 노트북이 목록에서 사라지고 페어링 코드가 삭제돼요. Android 자체의 블루투스 페어링은 남으므로 Bluetooth 설정에서도 지우세요. 노트북에서는 **보안…**에 신뢰한 휴대전화가 나열되고 각 항목에 **등록 해제**가 있으며, **모두 등록 해제…**도 있어요.",
} satisfies Record<keyof typeof en, string>;

export default troubleshooting;
