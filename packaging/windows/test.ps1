# CI only: installs, upgrades and uninstalls the setup on a throwaway Windows runner and checks each step.
#
#   pwsh packaging/windows/test.ps1 -Setup setup\Edgepad-1.0.0-setup.exe -Upgrade setup\Edgepad-1.0.1-setup.exe
param(
    [Parameter(Mandatory)][string]$Setup,
    [Parameter(Mandatory)][string]$Upgrade
)

$ErrorActionPreference = 'Stop'
if (-not $env:CI) { throw 'This test installs and removes Edgepad: it runs on a CI runner only.' }

$app = Join-Path $env:LOCALAPPDATA 'Programs\Edgepad'
$exe = Join-Path $app 'Edgepad.exe'
$uninstallKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\{C9E1B2A4-6F3D-4E7B-9A51-2D8C0F4A7B16}_is1'
$runKey = 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run'
$verbs = 'HKCU:\Software\Classes\*\shell\Edgepad', 'HKCU:\Software\Classes\Directory\shell\Edgepad'
$camera = 'HKLM:\SOFTWARE\Classes\CLSID\{7A1F3C52-9D0E-4B8A-A6C4-2F5B8E91D7C3}'
$settings = Join-Path $env:LOCALAPPDATA 'Edgepad'
$portable = Join-Path $env:RUNNER_TEMP 'portable\Edgepad-1.0.0.exe'

function Check([string]$What, [bool]$Holds) {
    if (-not $Holds) {
        Get-Content (Join-Path $settings 'edgepad.log') -ErrorAction SilentlyContinue
        throw "Not so: $What"
    }
    Write-Host "ok: $What"
}

function Invoke-Silent([string]$File, [string[]]$More = @()) {
    $log = Join-Path $env:RUNNER_TEMP ([IO.Path]::GetRandomFileName() + '.log')
    $process = Start-Process -FilePath $File -PassThru -ArgumentList (@('/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', "/LOG=$log") + $More)
    if (-not $process.WaitForExit(180000)) {
        $process.Kill($true)
        Get-Content $log -ErrorAction SilentlyContinue
        throw "$File did not end"
    }
    if ($process.ExitCode -ne 0) {
        Get-Content $log -ErrorAction SilentlyContinue
        throw "$File ended with $($process.ExitCode)"
    }
}

function Get-Installed { Get-Process -Name Edgepad -ErrorAction SilentlyContinue | Where-Object Path -EQ $exe }

function Wait-Installed {
    foreach ($try in 1..30) {
        $found = Get-Installed
        if ($found) { Start-Sleep 5; return Get-Installed }
        Start-Sleep 1
    }
}

function Get-Rules([string]$Program) {
    Get-NetFirewallApplicationFilter -Program $Program -ErrorAction SilentlyContinue
}

# A portable copy that starts with Windows, as before the setup existed.
$null = New-Item -ItemType Directory -Force -Path (Split-Path $portable), $settings
$null = New-Item -ItemType File -Force -Path $portable, (Join-Path $settings 'keep-me.txt')
# A fresh runner account has no Run key yet.
if (-not (Test-Path $runKey)) { $null = New-Item -Path $runKey -Force }
$null = New-ItemProperty -Path $runKey -Name Edgepad -Value "`"$portable`" --background" -Force

Invoke-Silent $Setup
Check 'the exe is installed' (Test-Path $exe)
Check 'the Start menu entry is there' (Test-Path (Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs\Edgepad.lnk'))
Check 'no desktop shortcut without the choice' (-not (Test-Path (Join-Path ([Environment]::GetFolderPath('Desktop')) 'Edgepad.lnk')))
Check 'the uninstall entry records the folder' ((Get-ItemProperty -LiteralPath $uninstallKey).InstallLocation -eq "$app\")
Check 'the uninstall entry has the version' ((Get-ItemProperty -LiteralPath $uninstallKey).DisplayVersion -eq '1.0.0')
Check 'the Run value moved to the installed copy' ((Get-ItemProperty $runKey).Edgepad -eq "`"$exe`" --background")
Check 'the portable copy is left alone' (Test-Path $portable)
Check 'a silent install of a stopped app starts nothing' (-not (Get-Installed))

$null = Start-Process -FilePath $exe -ArgumentList '--background'
$before = Wait-Installed
Check 'the installed Edgepad runs' ($null -ne $before)

Invoke-Silent $Upgrade
Check 'the upgrade closed the running copy' (-not (Get-Process -Id $before.Id -ErrorAction SilentlyContinue))
Start-Sleep 5
Check 'an upgrade run as administrator starts nothing' (-not (Get-Installed))

$null = Start-Process -FilePath $exe -ArgumentList '--background'
$before = Wait-Installed
Invoke-Silent $Upgrade '/RestartElevated=1'
$after = Wait-Installed
Check 'the upgrade closed the running copy again' (-not (Get-Process -Id $before.Id -ErrorAction SilentlyContinue))
Check 'the upgrade started it again' ($null -ne $after)
Check 'the upgrade is recorded' ((Get-ItemProperty -LiteralPath $uninstallKey).DisplayVersion -eq '1.0.1')

# What a copy in use adds: the verbs the app writes itself, a firewall rule, the camera. The camera is only its registry
# key here, which its own setup program removes.
foreach ($verb in $verbs) { Check "the app wrote $verb" (Test-Path -LiteralPath $verb) }
netsh advfirewall firewall add rule name=Edgepad dir=in action=allow "program=$exe" | Out-Null
netsh advfirewall firewall add rule name=Other dir=in action=allow "program=$portable" | Out-Null
$null = New-Item -Path "$camera\InprocServer32" -Force -Value 'C:\nothing.dll'
# The app remembers that it asked for the rule; a reinstall must ask again.
$asked = Join-Path $settings 'firewall.txt'
Set-Content -LiteralPath $asked -Value $exe

Invoke-Silent (Join-Path $app 'unins000.exe')
foreach ($try in 1..30) { if (-not (Test-Path $app)) { break }; Start-Sleep 1 }
Check 'the program folder is gone' (-not (Test-Path $app))
Check 'the app is not running' (-not (Get-Process -Name Edgepad -ErrorAction SilentlyContinue))
Check 'the uninstall entry is gone' (-not (Test-Path -LiteralPath $uninstallKey))
Check 'the Start menu entry is gone' (-not (Test-Path (Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs\Edgepad.lnk')))
Check 'the Run value is gone' ($null -eq (Get-ItemProperty $runKey).Edgepad)
foreach ($verb in $verbs) { Check "$verb is gone" (-not (Test-Path -LiteralPath $verb)) }
Check 'the firewall rule is gone' (-not (Get-Rules $exe))
Check 'the firewall step is forgotten' (-not (Test-Path -LiteralPath $asked))
Check "another path's rule stays" ([bool](Get-Rules $portable))
Check 'the camera is gone' (-not (Test-Path -LiteralPath $camera))
Check 'the settings are kept' (Test-Path (Join-Path $settings 'keep-me.txt'))
Check 'the portable copy is kept' (Test-Path $portable)

# The installed exe, started with Wi-Fi and USB on: it stays up, writes its log and listens. On windows-2022 too, the
# nearest to Windows 10 that Actions has (issue #158: an exe that did not start on Windows 10 and left no log).
Invoke-Silent $Setup
Set-Content -LiteralPath (Join-Path $settings 'network.txt') -Value "enabled=1`nport=47321`n" -NoNewline
$logFile = Join-Path $settings 'edgepad.log'
$linesBefore = @(Get-Content -LiteralPath $logFile -ErrorAction SilentlyContinue).Count
$null = Start-Process -FilePath $exe -ArgumentList '--background'
$running = Wait-Installed
Check 'Edgepad starts with Wi-Fi and USB on' ($null -ne $running)
$listening = $false
foreach ($try in 1..60) {
    if (Get-NetTCPConnection -State Listen -LocalPort 47321 -ErrorAction SilentlyContinue) { $listening = $true; break }
    Start-Sleep 1
}
Check 'it listens on port 47321' $listening
$new = @(Get-Content -LiteralPath $logFile | Select-Object -Skip $linesBefore)
Check 'it wrote its log' ([bool]($new -match 'Edgepad \S+ starting'))
Check 'it is still running' ($null -ne (Get-Process -Id $running.Id -ErrorAction SilentlyContinue))
Invoke-Silent (Join-Path $app 'unins000.exe')
