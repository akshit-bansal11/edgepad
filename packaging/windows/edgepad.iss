; Edgepad's installer, built by build.ps1 with Inno Setup from the very Edgepad.exe that is also released on its own.
; Per user, no administrator rights. The settings folder (%LOCALAPPDATA%\Edgepad) is never touched: kept on uninstall.
; The camera is not installed here: Edgepad asks for it at its first start, and --uninstall takes it away.

[Setup]
; InstalledCopy.cs reads the uninstall entry this id names.
AppId={{C9E1B2A4-6F3D-4E7B-9A51-2D8C0F4A7B16}
AppName=Edgepad
AppVersion={#AppVersion}
AppVerName=Edgepad {#AppVersion}
AppPublisher=Akshit Bansal
AppPublisherURL=https://edgepad.akshitbansal.dev
AppSupportURL=https://github.com/akshit-bansal11/edgepad/issues
AppUpdatesURL=https://github.com/akshit-bansal11/edgepad/releases
VersionInfoVersion={#NumericVersion}
PrivilegesRequired=lowest
DefaultDirName={localappdata}\Programs\Edgepad
DisableDirPage=yes
DisableProgramGroupPage=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.19041
; Edgepad is asked to close below; Windows' Restart Manager would end it without that.
CloseApplications=no
SetupIconFile=..\..\windows\src\Edgepad\edgepad.ico
UninstallDisplayIcon={app}\Edgepad.exe
OutputBaseFilename=Edgepad-{#AppVersion}-setup
Compression=lzma2
WizardStyle=modern
ShowLanguageDialog=auto

; The app's languages that Inno Setup translates officially. It has no Hindi: English is used there.
[Languages]
Name: "en"; MessagesFile: "compiler:Default.isl"
Name: "zhHans"; MessagesFile: "compiler:Languages\ChineseSimplified.isl"
Name: "es"; MessagesFile: "compiler:Languages\Spanish.isl"
Name: "de"; MessagesFile: "compiler:Languages\German.isl"
Name: "fr"; MessagesFile: "compiler:Languages\French.isl"
Name: "ptBR"; MessagesFile: "compiler:Languages\BrazilianPortuguese.isl"
Name: "ja"; MessagesFile: "compiler:Languages\Japanese.isl"
Name: "ar"; MessagesFile: "compiler:Languages\Arabic.isl"
Name: "ru"; MessagesFile: "compiler:Languages\Russian.isl"
Name: "ko"; MessagesFile: "compiler:Languages\Korean.isl"
Name: "it"; MessagesFile: "compiler:Languages\Italian.isl"
Name: "nl"; MessagesFile: "compiler:Languages\Dutch.isl"
Name: "tr"; MessagesFile: "compiler:Languages\Turkish.isl"
Name: "pl"; MessagesFile: "compiler:Languages\Polish.isl"

; The words of the app's own menu (windows/src/Edgepad/Ui/Strings*.resx).
[CustomMessages]
en.StartWithWindows=Start with Windows
en.StillRunning=Edgepad is still running. Choose "Quit Edgepad" in its tray menu, then try again.
zhHans.StartWithWindows=开机时启动
zhHans.StillRunning=Edgepad 仍在运行。请在托盘菜单中选择“退出 Edgepad”，然后重试。
es.StartWithWindows=Iniciar con Windows
es.StillRunning=Edgepad sigue en ejecución. Elija "Salir de Edgepad" en el menú de la bandeja e inténtelo de nuevo.
de.StartWithWindows=Mit Windows starten
de.StillRunning=Edgepad läuft noch. Wählen Sie im Menü im Infobereich "Edgepad beenden" und versuchen Sie es erneut.
fr.StartWithWindows=Démarrer avec Windows
fr.StillRunning=Edgepad est toujours en cours d'exécution. Choisissez « Quitter Edgepad » dans son menu de la zone de notification, puis réessayez.
ptBR.StartWithWindows=Iniciar com o Windows
ptBR.StillRunning=O Edgepad ainda está em execução. Escolha "Sair do Edgepad" no menu da bandeja e tente novamente.
ja.StartWithWindows=Windowsの起動時に開始
ja.StillRunning=Edgepadがまだ実行中です。トレイメニューで「Edgepadを終了」を選んでから、もう一度お試しください。
ar.StartWithWindows=التشغيل مع Windows
ar.StillRunning=ما زال Edgepad قيد التشغيل. اختر "إنهاء Edgepad" من قائمته في شريط النظام، ثم أعد المحاولة.
ru.StartWithWindows=Автозапуск с Windows
ru.StillRunning=Edgepad всё ещё работает. Выберите «Выйти из Edgepad» в его меню в области уведомлений и повторите попытку.
ko.StartWithWindows=Windows 시작 시 실행
ko.StillRunning=Edgepad가 아직 실행 중입니다. 트레이 메뉴에서 "Edgepad 종료"를 선택한 다음 다시 시도하세요.
it.StartWithWindows=Avvia con Windows
it.StillRunning=Edgepad è ancora in esecuzione. Scegli "Esci da Edgepad" dal menu nell'area di notifica, poi riprova.
nl.StartWithWindows=Starten met Windows
nl.StillRunning=Edgepad is nog actief. Kies "Edgepad afsluiten" in het menu in het systeemvak en probeer het opnieuw.
tr.StartWithWindows=Windows ile başlat
tr.StillRunning=Edgepad hâlâ çalışıyor. Sistem tepsisindeki menüsünden "Edgepad’den çık"ı seçip yeniden deneyin.
pl.StartWithWindows=Uruchamiaj z systemem Windows
pl.StillRunning=Edgepad nadal działa. Wybierz "Zakończ Edgepad" w jego menu w zasobniku i spróbuj ponownie.

; Start with Windows is off, as in the app, and offered only on a first install: an update must not turn it back on.
[Tasks]
Name: "startup"; Description: "{cm:StartWithWindows}"; Flags: unchecked; Check: IsFirstInstall
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[Files]
Source: "{#SourceExe}"; DestDir: "{app}"; DestName: "Edgepad.exe"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\Edgepad"; Filename: "{app}\Edgepad.exe"
Name: "{autodesktop}\Edgepad"; Filename: "{app}\Edgepad.exe"; Tasks: desktopicon

[Run]
; A setup run as administrator starts nothing: Edgepad would inherit that token.
Filename: "{app}\Edgepad.exe"; Description: "{cm:LaunchProgram,Edgepad}"; Flags: nowait postinstall skipifsilent; Check: not IsAdmin
; A silent run (an update from inside the app, winget) starts again what it closed, unless it runs as administrator.
Filename: "{app}\Edgepad.exe"; Parameters: "--background"; Flags: nowait; Check: RestartAfterSilent

[Code]
const
  UninstallKey = 'Software\Microsoft\Windows\CurrentVersion\Uninstall\{C9E1B2A4-6F3D-4E7B-9A51-2D8C0F4A7B16}_is1';
  RunKey = 'Software\Microsoft\Windows\CurrentVersion\Run';

var
  WasRunning, Installed: Boolean;

{ Program.cs: the running copy, portable or installed, holds the mutex and quits on the event. }
function OpenQuitEvent(Access: DWORD; Inherit: BOOL; Name: String): THandle;
  external 'OpenEventW@kernel32.dll stdcall';
function SignalEvent(Event: THandle): BOOL;
  external 'SetEvent@kernel32.dll stdcall';
function CloseEvent(Event: THandle): BOOL;
  external 'CloseHandle@kernel32.dll stdcall';

function IsRunning(): Boolean;
begin
  Result := CheckForMutexes('Local\Edgepad');
end;

{ Asks Edgepad to quit and waits up to 30 seconds. }
function CloseEdgepad(): Boolean;
var
  Tries: Integer;
  Event: THandle;
begin
  Tries := 0;
  while IsRunning() and (Tries < 60) do
  begin
    Event := OpenQuitEvent($0002, False, 'Local\Edgepad.Quit');
    if Event <> 0 then
    begin
      SignalEvent(Event);
      CloseEvent(Event);
    end;
    Sleep(500);
    Tries := Tries + 1;
  end;
  Result := not IsRunning();
  { The process outlives its lock by a moment, and its exe stays in use until it has gone. }
  if Result and (Tries > 0) then
    Sleep(1000);
end;

function IsFirstInstall(): Boolean;
begin
  Result := not RegKeyExists(HKCU, UninstallKey);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  if IsRunning() then
    WasRunning := True;
  { WasRunning stays: a copy slow to quit may still go, and DeinitializeSetup then starts it again. }
  if not CloseEdgepad() then
    Result := CustomMessage('StillRunning');
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssPostInstall then
  begin
    Installed := True;
    { The app's own value, so there is never a second one. One a portable copy wrote now names the installed copy. }
    if WizardIsTaskSelected('startup') or RegValueExists(HKCU, RunKey, 'Edgepad') then
      RegWriteStringValue(HKCU, RunKey, 'Edgepad', ExpandConstant('"{app}\Edgepad.exe" --background'));
  end;
end;

function RestartAfterSilent(): Boolean;
begin
  { Never elevated: Edgepad would inherit that token. CI's runner is an administrator, and passes this to test the restart. }
  Result := WasRunning and WizardSilent()
    and (not IsAdmin() or (ExpandConstant('{param:RestartElevated|0}') = '1'));
end;

{ A setup that asked Edgepad to quit and then did not install it starts the old copy again. }
procedure DeinitializeSetup();
var
  Code, Tries: Integer;
begin
  if not WasRunning or Installed or IsAdmin() then
    Exit;
  { One that took longer than CloseEdgepad waited is given another minute to go. }
  Tries := 0;
  while IsRunning() and (Tries < 120) do
  begin
    Sleep(500);
    Tries := Tries + 1;
  end;
  if not IsRunning() and FileExists(ExpandConstant('{app}\Edgepad.exe')) then
    Exec(ExpandConstant('{app}\Edgepad.exe'), '--background', '', SW_SHOWNORMAL, ewNoWait, Code);
end;

function InitializeUninstall(): Boolean;
begin
  Result := CloseEdgepad();
  while not Result do
  begin
    if SuppressibleMsgBox(CustomMessage('StillRunning'), mbError, MB_RETRYCANCEL, IDCANCEL) <> IDRETRY then
      Exit;
    Result := CloseEdgepad();
  end;
end;

{ Before the exe goes, it takes back what it added to Windows (Startup/Uninstall.cs). Whatever it answers, go on. }
procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Code: Integer;
begin
  if CurUninstallStep = usUninstall then
    Exec(ExpandConstant('{app}\Edgepad.exe'), '--uninstall', '', SW_HIDE, ewWaitUntilTerminated, Code);
end;
