import type en from "../../en/docs/install";

/** The "Download and install" section on /docs. */
const install = {
  "docs.install.eyebrow": "시작하기",
  "docs.install.title": "다운로드 및 설치",
  "docs.install.lede":
    "양쪽 모두 같은 릴리스({version})에서 나와요. 아래 링크는 각 파일로 곧바로 이어지고, [모든 다운로드](allDownloads)는 GitHub 릴리스 페이지에 있어요. 두 쪽은 항상 같은 릴리스로 설치하세요. 버전이 다르면 연결 확인 단계에서 서로를 거부하고, 어느 쪽이 더 오래된 버전인지 각자 알려 줘요.",
  "docs.install.testingNoteLabel": "시험 중",
  "docs.install.testingNoteP1":
    "**Mac과 Linux는 아직 시험 중이에요. 사용은 본인 책임으로 해 주세요.**",
  "docs.install.testingNoteP2":
    "실제 노트북에서 실행해 본 것은 Windows 앱뿐이에요. Mac 앱은 CI에서 컴파일과 단위 테스트를 거쳤고, Linux 앱은 아직 Linux 노트북에서 동작하는 것을 보지 못했어요. 거친 부분이 있을 테니 발견한 것은 알려 주세요.",
  "docs.install.tabPhone": "휴대전화",
  "docs.install.windowsVersionBadge": "Windows 10 버전 2004 이상",
  "docs.install.windowsArchBadge": "64비트",
  "docs.install.windowsStep1":
    "{file} 내려받으세요. 필요한 것이 모두 들어 있는 단일 파일이라 다른 것을 설치할 필요가 없고, 노트북에 .NET도 필요 없어요.",
  "docs.install.windowsStep1Setup":
    "{file}을(를) 내려받아 실행하면 관리자 권한과 .NET 없이 내 계정에 Edgepad가 설치돼요. 설치 없이 쓰려면 {portable}을(를) 내려받으세요. 같은 앱을 파일 하나로 담은 휴대용 버전이에요.",
  "docs.install.windowsStep2":
    "실행하세요. 코드 서명이 되어 있지 않아 SmartScreen이 먼저 물어봐요. **추가 정보**를 선택한 다음 **그래도 실행**을 선택하세요.",
  "docs.install.windowsStep3":
    "알림 영역에 상주해요. 메뉴는 위에서 아래로 이렇게 돼 있어요. 휴대전화 연결 여부, 업데이트가 있으면 **업데이트 가능**, 주의가 필요한 항목이 있으면 그 항목의 행(예: **Windows 방화벽을 통해 허용…**), 그다음 **Wi-Fi 및 USB 연결**, **클립보드 공유**, **Windows 시작 시 실행**, **매크로…**, **보안…**, **문서**, **로그 열기**, **Edgepad 종료** 순이에요. **파일 보내기**, **클립보드 기록**, **연동…**, **관리자 권한으로 다시 시작**도 있는데, 마지막 항목은 관리자 권한으로 열린 창에도 입력이 닿게 해 줘요.",
  "docs.install.windowsUpdateP":
    "앱은 제자리에서 스스로 업데이트해요. 릴리스에 서명된 파일 해시 목록을 확인한 다음 자기 자신을 바꿔 넣어요. 더 새로운 {file} 실행하면 실행 중이던 복사본에 종료를 요청하고 그 자리를 대신해요. 같은 버전을 두 번 시작하면 ‘Edgepad가 이미 실행 중입니다’가 표시되고 두 번째 복사본은 종료돼요.",
  "docs.install.vigemNoteLabel": "선택 사항: 게임패드용 ViGEmBus",
  "docs.install.vigemNoteP1":
    "게임패드는 이것이 없어도 동작해요. 모든 컨트롤에 키보드 키를 할당할 수 있고, 노트북에 컨트롤러 드라이버가 없을 때 게임패드가 보내는 것이 바로 그 키예요. 대부분의 노트북이 그런 상태예요.",
  "docs.install.vigemNoteP2":
    "Windows에 진짜 가상 Xbox 컨트롤러를 연결해 주려면 {vigemBus} 설치가 필요해요. 그러면 컨트롤러만 받아 주던 게임도 휴대전화로 플레이할 수 있고, 스틱은 키 네 개가 아니라 진짜 스틱이 돼요. 스틱과 트리거가 아날로그 범위를 그대로 전달하기 때문이에요. 제3자가 만든 서명된 커널 드라이버이며, Edgepad가 아니라 사용자가 직접 설치하는 거예요.",
  "docs.install.vigemNoteP3":
    "둘 중 어느 상태인지 추측할 필요가 없어요. 노트북은 컨트롤러 요청마다 `PAD_STATUS` 토큰으로 응답하고, 게임패드 화면은 조용히 죽어 있는 대신 *키보드 모드*와 세 가지 이유 중 무엇인지 알려 줘요. Edgepad가 실행 중일 때 설치한 ViGEmBus는 다음 다시 연결 때 인식돼요.",
  "docs.install.macVersionBadge": "macOS 13 이상",
  "docs.install.macArchBadge": "Apple Silicon 및 Intel",
  "docs.install.macStep1":
    "{file} 안에 `Edgepad.app`이 들어 있어요. 내려받은 다음 응용 프로그램 폴더로 옮기고 여세요.",
  "docs.install.macStep2":
    "공증되지 않았기 때문에 macOS가 처음에는 실행을 거부해요. 시스템 설정 > 개인정보 보호 및 보안에서 **확인 없이 열기**를 선택하세요.",
  "docs.install.macStep3":
    "메뉴 막대에 있어요. 블루투스를 요청받으면 허용한 다음, 메뉴에서 **Edgepad가 이 Mac을 제어하도록 허용…**을 선택해 입력 제어 화면(손쉬운 사용, macOS 27부터는 기기 제어 및 데이터 접근)을 여세요. 이 권한이 없으면 macOS가 앱이 보내는 포인터 이동과 키 입력을 모두 조용히 버려요.",
  "docs.install.macStep4":
    "같은 메뉴의 **로그인할 때 시작**을 켜 두면 계속 실행돼요. 권한을 허용한 뒤에도 입력이 동작하지 않으면 메뉴 막대에서 Edgepad를 종료했다가 다시 여세요.",
  "docs.install.macAfterUpdateLabel": "업데이트 후",
  "docs.install.macAfterUpdateNote":
    "서명이 임시 서명이라 macOS가 새 버전을 매번 다른 앱으로 취급하기 때문에, 업데이트할 때마다 입력 권한을 다시 허용해야 해요.",
  "docs.install.macTestingNote":
    "Mac 앱은 CI에서 컴파일과 단위 테스트를 거쳤지만 실제 Mac에서는 아직 실행해 보지 않았고, 가상 컨트롤러가 없어요. 음악 앱과 Spotify의 재생 중 항목과 재생 위치를 보여 줘요. Wi-Fi 연결은 제공하지만 USB는 지원하지 않아요. 무엇이 다른지는 README에 정리되어 있어요.",
  "docs.install.linuxBadge": "BlueZ가 있는 64비트 Linux",
  "docs.install.linuxStep1":
    "{file} 내려받은 다음 {sums}에 있는 값과 대조해 확인하세요.",
  "docs.install.linuxStep1WithArm":
    "{file}(ARM 기기에서는 {armFile}) 내려받은 다음 {sums}에 있는 값과 대조해 확인하세요.",
  "docs.install.linuxStep2":
    "압축을 풀고 root 권한으로 설치 프로그램을 실행하세요(명령어는 아래에 있어요).",
  "docs.install.linuxStep3":
    "세션이 `/dev/uinput`에 접근할 수 있도록 한 번 로그아웃했다가 다시 로그인한 다음, 런처에서 Edgepad를 시작하거나 `edgepad`를 실행하세요.",
  "docs.install.linuxCodeTitle": "Linux에 설치",
  "docs.install.linuxCodeCaption":
    "그다음 한 번 로그아웃했다가 다시 로그인하세요. sudo ./install.sh /opt/edgepad처럼 경로를 지정하면 다른 위치에 설치하고, sudo ./install.sh --uninstall을 실행하면 제거해요.",
  "docs.install.linuxInstallerLabel": "설치 프로그램이 하는 일",
  "docs.install.linuxInstallerP1":
    "`install.sh`는 파일을 복사하고 모듈 하나를 적재할 뿐, 아무것도 내려받지 않아요. `edgepad`를 `/usr/local/bin`에, 런처 항목과 아이콘을 `/usr/local/share` 아래에, udev 규칙을 `/etc/udev/rules.d`에, `uinput` 모듈을 `/etc/modules-load.d`에 넣은 다음 `modprobe uinput`을 실행해요. `--uninstall`은 이 모든 것을 제거하고 설정은 `~/.config/edgepad`에 그대로 남겨 둬요.",
  "docs.install.linuxInstallerP2":
    "앱은 필요한 것이 모두 들어 있는 단일 파일이라 .NET을 설치할 필요가 없어요. 블루투스에는 BlueZ가, 볼륨 다이얼에는 `wpctl`(PipeWire) 또는 `pactl`이, 잠금과 밝기에는 systemd-logind가, 파일이나 폴더, 웹 주소를 여는 매크로와 로그 열기, 문서에는 `xdg-open`이 필요해요. 일반 ASCII가 아닌 텍스트를 입력하려면 Wayland에서는 `wl-copy`를, X11에서는 `xclip`을 선택적으로 쓸 수 있어요. GNOME에서 알림 영역 아이콘을 표시하려면 AppIndicator 확장이 필요해요.",
  "docs.install.linuxTestingNote":
    "Wayland에서는 필기가 XWayland에서 실행되고 컴포지터가 항상 위에 표시해 달라는 요청을 무시할 수 있어서, 최선을 다해 처리하는 수준이에요. 휴대전화에는 필기가 실제로 동작할 때만 필기 타일이 나타나요. 작업 보기, 바탕 화면 보기, 검색, 알림, 데스크톱 전환의 바로 가기는 데스크톱마다 달라요. GNOME과 KDE 표는 기억을 더듬어 작성한 것이라 확인되지 않았고, 그 밖의 데스크톱에서는 이 동작들이 아무것도 하지 않아요. 저장소의 `docs/LINUX.md`에 아직 동작하는 것을 보지 못한 항목이 모두 정리되어 있어요.",
  "docs.install.phoneVersionBadge": "Android 10 이상",
  "docs.install.phoneStep1":
    "휴대전화에서 {file} 내려받아 여세요. 브라우저가 이런 종류의 파일이 기기에 해를 끼칠 수 있다고 경고하면 **그래도 다운로드**를 탭하세요.",
  "docs.install.phoneStep2":
    "Android가 브라우저(또는 Files)가 앱을 설치할 수 없다고 하면 **설정**을 탭해 출처를 알 수 없는 앱 설치를 허용한 다음 뒤로 가세요. Play Protect가 물으면 **그래도 설치**를 선택하세요. 정확한 안내 문구는 Android 버전과 제조사에 따라 달라요.",
  "docs.install.phoneStep3":
    "처음 실행할 때 **근처 기기** 권한을 허용하세요. Edgepad는 이 권한으로 블루투스로 이미 페어링된 노트북을 찾고, Wi-Fi 및 USB 연결을 켜면 내 네트워크에 있는 노트북도 찾아요.",
  "docs.install.phoneStep4":
    "이후 릴리스는 이 버전 위에 설치되며 설정은 그대로 유지해요. 휴대전화가 알림을 띄우고 **나중에**와 **이 버전 건너뛰기**를 제공해요. **설정 > 정보 및 업데이트**와 노트북의 **업데이트 가능** 행에서도 알 수 있어요. 양쪽을 함께 업데이트하세요.",
  "docs.install.pairingHeading": "페어링과 첫 연결",
  "docs.install.pairingStep1":
    "블루투스는 노트북의 자체 설정에서 휴대전화와 한 번 페어링하세요. Windows는 **설정 > Bluetooth 및 장치**, macOS는 **시스템 설정 > 블루투스**, Linux 데스크톱은 해당 데스크톱의 블루투스 설정이에요. 운영 체제가 코드를 보여 주면 양쪽에서 확인하세요. 이 단계에 Edgepad가 더하는 것은 없어요. Wi-Fi 및 USB는 대신 자체 일회용 페어링 코드를 사용해요(아래 참고).",
  "docs.install.pairingStep2":
    "Edgepad는 노트북의 알림 영역에, Mac에서는 메뉴 막대에 계속 실행해 두세요. 휴대전화가 연결을 시도하기 전에 이미 실행 중이어야 해요. 노트북 쪽에는 검색이나 재시도가 없어요.",
  "docs.install.pairingStep3":
    "휴대전화에서 Edgepad를 열고 노트북을 탭하세요. 처음에는 노트북이 **NAME 신뢰할까요?**라고 물어봐요(NAME은 휴대전화예요). 그곳에서 **신뢰**를 선택하세요. 페어링한 휴대전화마다 한 번씩 물어보고, 신뢰한 휴대전화는 각각 기억해 둬요. 휴대전화를 등록 해제하려면 알림 영역이나 메뉴 막대 메뉴에서 **보안…**을 여세요. 신뢰한 휴대전화가 나열되고 각각 **등록 해제**가 있으며 **모두 등록 해제…**도 있어요. 한 번에 휴대전화 하나만 노트북을 제어해요. 신뢰한 휴대전화가 연결되면 연결되어 있던 휴대전화를 넘겨받고, 밀려난 휴대전화는 30초 동안 거부된 뒤에 다시 시도 버튼으로 다시 연결할 수 있어요.",
  "docs.install.pairingStep4":
    "휴대전화는 노트북을 기억하고, 앱을 열면 다시 연결해요. 연결 확인이 끝난 뒤 연결이 끊어지면 휴대전화가 2초 간격으로 최대 열 번 다시 시도하며 그 사실을 알려 줘요. **그만하기** 버튼을 누르면 더 일찍 끝낼 수 있어요. 직접 연결을 끊은 경우에는 다시 시도하지 않아요. 휴대전화는 연결한 노트북 모두와 연결된 상태로 있고, 어느 쪽을 제어할지는 사용자가 골라요. 연결 유지를 켜 두면 Edgepad가 최소화되어 있는 동안 알림이 연결을 붙잡아 두고 ‘NAME에 다시 연결하는 중…’이라며 계속 다시 시도해요. 클립보드 공유는 꺼진 상태로, 연결 유지는 켜진 상태로 시작하고, 둘 다 첫 실행 때 표시돼요.",
  "docs.install.wifiHeading": "Wi-Fi 및 USB 연결",
  "docs.install.wifiIntro":
    "선택 사항이며, 켜기 전까지는 꺼져 있어요. Wi-Fi 및 USB는 Android 휴대전화 한 대와 Windows 노트북 한 대로는 시험했지만 Mac이나 Linux 노트북으로는 시험하지 않았으니, 그쪽에는 거친 부분이 있을 수 있어요.",
  "docs.install.wifiStep1":
    "노트북의 알림 영역 메뉴에서 **Wi-Fi 및 USB 연결**을 켜세요(Mac에서는 **Wi-Fi 연결**이며 USB는 지원하지 않아요). 처음 실행하면 노트북이 **휴대전화가 이 노트북을 찾도록 할까요?**라고 물어보는데, **허용**을 선택하세요.",
  "docs.install.wifiStep2":
    "Windows에서는 방화벽 안내 창에서 허용하거나, 메뉴에서 **Windows 방화벽을 통해 허용…**을 한 번 선택하세요. Edgepad는 47321번 포트에서 연결을 받아요.",
  "docs.install.wifiStep3":
    "Wi-Fi를 쓰려면 양쪽을 같은 네트워크에 두세요. USB를 쓰려면 케이블을 연결하고 휴대전화에서 **USB 테더링**을 켜세요. 그다음 휴대전화에서 Edgepad를 열고 기기에서 노트북을 고른 뒤, 물어보면 **근처 기기**를 허용하세요. 노트북이 목록에 없으면 **주소로 추가**를 눌러 주소를 입력하세요(`192.168.1.20`, 47321이 아닌 포트를 쓰는 경우에는 포트까지).",
  "docs.install.wifiStep4":
    "휴대전화에 여섯 자리 페어링 코드가 표시돼요. 만료되기 전에 노트북의 페어링 창(‘휴대전화에 표시된 페어링 코드를 입력하세요:’)에 입력하세요. Windows에서는 창에 숫자마다 입력란 하나가 있고, 붙여 넣으면 전부 채워져요. 노트북이 코드가 일치한다고 하면 휴대전화에서 **예, 페어링됐어요**를 탭하세요. 그러면 이후로는 노트북이 기억돼요.",
  "docs.install.wifiStep5":
    "코드를 건너뛰려면 노트북에서 **휴대전화 페어링**을 선택하세요. 2분 동안 QR 코드가 표시되고, 휴대전화의 **기기 › QR 스캔**에서 스캔하면 돼요. QR 코드 하나로 한 번만 페어링돼요.",
} satisfies Record<keyof typeof en, string>;

export default install;
