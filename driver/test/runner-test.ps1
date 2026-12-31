# Installs the built driver on a throwaway CI runner, runs the test client against it, removes it and checks that
# nothing is left. Refuses to run anywhere else. The certificate is made here, its key cannot be exported, and it is
# deleted at the end; neither it nor the signed copy leaves the runner.
param(
    [Parameter(Mandatory)][string] $Package,
    [Parameter(Mandatory)][string] $Client,
    [Parameter(Mandatory)][string] $Tools,
    [Parameter(Mandatory)][string] $Repo,
    [string] $Symbols = "$PSScriptRoot\..\build",
    [int] $Rounds = 20,
    # The owner's test package (owner/sign.ps1): installed and removed by its own two scripts instead.
    [string] $Owner = ''
)
$ErrorActionPreference = 'Stop'
if ($env:GITHUB_ACTIONS -ne 'true' -or $env:RUNNER_ENVIRONMENT -ne 'github-hosted') { throw 'for a GitHub-hosted runner only' }

function Find-Tool([string] $name) {
    $found = Get-ChildItem $Tools -Recurse -Filter $name
    $pick = @($found | Where-Object FullName -Match '\\x64\\') + @($found | Where-Object FullName -Match '\\x86\\')
    if (-not $pick) { throw "$name not found" }
    $pick[0].FullName
}
function Invoke-Tool([string] $exe) {
    & $exe @args | Out-Host
    if ($LASTEXITCODE -notin 0, 3010) { throw "$(Split-Path $exe -Leaf) $args gave $LASTEXITCODE" }
}
# By the property: Get-PnpDevice leaves HardwareID empty for this device on the runner.
function Get-Ours {
    Get-PnpDevice -Class Display -ErrorAction Ignore | Where-Object {
        (Get-PnpDeviceProperty -InstanceId $_.InstanceId -KeyName DEVPKEY_Device_HardwareIds -ErrorAction Ignore).Data -contains 'Root\EdgepadDisplay'
    }
}
# The app's own setup, started as the app starts it: Windows PowerShell, the script as an encoded command.
function Invoke-Setup([string] $verb, [string] $source, [string] $publisher = 'Edgepad CI throwaway') {
    $script = "`$Publisher = '$publisher'`n`$Verb = '$verb'`n`$Source = '$source'`n" + (Get-Content -Raw "$Repo\windows\src\Edgepad\SecondScreen\driver-setup.ps1")
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($script))
    & "$env:windir\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand $encoded | Out-Host
    if ($LASTEXITCODE -notin 0, 3010) { throw "the app's driver $verb gave $LASTEXITCODE" }
}

# What a failure needs: the driver's own events, a dump of its host process, and what Windows logged.
$trace = Join-Path $env:RUNNER_TEMP 'driver.etl'
$dumps = Join-Path $env:RUNNER_TEMP 'dumps'
function Start-Diagnostics {
    $key = 'HKLM:\SOFTWARE\Microsoft\Windows\Windows Error Reporting\LocalDumps\WUDFHost.exe'
    New-Item $key -Force | Out-Null
    Set-ItemProperty $key DumpFolder $dumps -Type ExpandString
    Set-ItemProperty $key DumpType 2 -Type DWord
    & logman start EdgepadTrace -p '{7a9d1e52-3c8b-4f0e-9c41-5b2d8e6a1f30}' -o $trace -ets | Out-Null
}
function Show-Diagnostics {
    & logman stop EdgepadTrace -ets | Out-Null
    if (Test-Path $trace) {
        & tracerpt $trace -o "$trace.xml" -of XML -y | Out-Null
        $events = ([xml](Get-Content -Raw "$trace.xml")).Events.Event
        $events | Select-Object -Last 120 | ForEach-Object {
            $data = ($_.EventData.Data | ForEach-Object { "$($_.Name)=$($_.'#text')" }) -join ' '
            "$($_.System.TimeCreated.SystemTime) pid $($_.System.Execution.ProcessID) tid $($_.System.Execution.ThreadID) $($_.RenderingInfo.Task) $data"
        } | Out-Host
    }
    Get-WinEvent -FilterHashtable @{ LogName = 'System', 'Application'; StartTime = (Get-Date).AddMinutes(-20) } -ErrorAction Ignore |
        Where-Object { $_.ProviderName -match 'UserModeDriverFramework|Application Error|Windows Error Reporting' -or $_.Message -match 'WUDFHost|EdgepadDisplay' } |
        Select-Object -First 20 | Format-List TimeCreated, ProviderName, Id, Message | Out-Host
    $found = @(Get-ChildItem $dumps, "$env:ProgramData\Microsoft\WDF" -Filter *.dmp -Recurse -ErrorAction Ignore)
    Write-Host "dumps: $($found.FullName -join ', ')"
    $cdb = "${env:ProgramFiles(x86)}\Windows Kits\10\Debuggers\x64\cdb.exe"
    foreach ($dump in $found | Select-Object -First 2) {
        if (Test-Path $cdb) { & $cdb -z $dump.FullName -y "srv*$env:RUNNER_TEMP\symbols*https://msdl.microsoft.com/download/symbols;$Symbols" -c '.ecxr; kv 40; !analyze -v; ~*k 20; q' | Select-Object -Last 250 | Out-Host }
    }
}

# The owner's scripts, run as the owner runs them.
function Invoke-Owner([string] $script, [int] $expect) {
    & "$env:windir\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File $script | Out-Host
    if ($LASTEXITCODE -ne $expect) { throw "$(Split-Path $script -Leaf) gave $LASTEXITCODE, not $expect" }
}

function Get-Elevated([string] $script) {
    $command = & "$env:windir\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File $script -CommandOnly
    if ($LASTEXITCODE) { throw "$script -CommandOnly gave $LASTEXITCODE" }
    Write-Host "elevated command: $("$command".Length) characters"
    "$command"
}
function Invoke-Elevated([string] $command, [int] $expect) {
    & "$env:windir\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -EncodedCommand $command | Out-Host
    if ($LASTEXITCODE -ne $expect) { throw "the elevated command gave $LASTEXITCODE, not $expect" }
}

$signtool = Find-Tool signtool.exe
$inf2cat = Find-Tool Inf2Cat.exe
$signed = Join-Path $env:RUNNER_TEMP 'signed'
$cert = $null
try {
    Write-Host "Windows $([Environment]::OSVersion.Version)"
    # Before the install: a device that fails to start is over by the time it returns.
    Start-Diagnostics
    if ($Owner) {
        # A file that is not the one the script was made for: it fails and leaves nothing.
        $changed = Join-Path $env:RUNNER_TEMP 'changed'
        Copy-Item $Owner $changed -Recurse
        Add-Content "$changed\EdgepadDisplay.inf" '; changed'
        Invoke-Owner "$changed\install.ps1" 1
        if ((Get-Ours) -or (Test-Path "$env:ProgramFiles\Edgepad test driver")) { throw 'a failed install left something' }

        # Changed after the start, while Windows' prompt would be open: what gets elevated is taken first, then the files.
        $late = Join-Path $env:RUNNER_TEMP 'late'
        Copy-Item $Owner $late -Recurse
        $command = Get-Elevated "$late\install.ps1"
        $marker = Join-Path $env:RUNNER_TEMP 'injected'
        Set-Content "$late\install.ps1" "Set-Content '$marker' x"
        Add-Content "$late\EdgepadDisplay.dll" 'changed'
        Invoke-Elevated $command 1
        if ((Get-Ours) -or (Test-Path "$env:ProgramFiles\Edgepad test driver")) { throw 'a changed package was installed' }
        # The package as it was, the script still changed: the change never runs.
        Copy-Item "$Owner\EdgepadDisplay.dll" "$late\EdgepadDisplay.dll" -Force
        Invoke-Elevated $command 0
        if (Test-Path $marker) { throw 'a script changed after the start was run' }
        Invoke-Elevated (Get-Elevated "$Owner\remove.ps1") 0

        Invoke-Owner "$Owner\install.ps1" 0
    }
    else {
        Copy-Item $Package $signed -Recurse
        $cert = New-SelfSignedCertificate -Type CodeSigningCert -Subject 'CN=Edgepad CI throwaway' -CertStoreLocation Cert:\LocalMachine\My `
            -KeyExportPolicy NonExportable -NotAfter (Get-Date).AddDays(1)
        $public = [Security.Cryptography.X509Certificates.X509Certificate2]::new($cert.RawData)
        foreach ($name in 'Root', 'TrustedPublisher') {
            $store = [Security.Cryptography.X509Certificates.X509Store]::new($name, 'LocalMachine')
            $store.Open('ReadWrite'); $store.Add($public); $store.Close()
        }
        Invoke-Tool $signtool sign /sm /sha1 $cert.Thumbprint /fd sha256 "$signed\EdgepadDisplay.dll"
        Remove-Item "$signed\EdgepadDisplay.cat"
        Invoke-Tool $inf2cat "/driver:$signed" /os:10_VB_X64 /uselocaltime
        Invoke-Tool $signtool sign /sm /sha1 $cert.Thumbprint /fd sha256 "$signed\EdgepadDisplay.cat"


        # No publisher, or another one, and nothing is installed.
        foreach ($wrong in '', 'Somebody else') {
            $refused = $false
            try { Invoke-Setup install $signed $wrong } catch { $refused = $true }
            if (-not $refused -or (Get-Ours)) { throw "the setup did not refuse the publisher '$wrong'" }
        }
        Invoke-Setup install $signed
    }
    $device = Get-Ours
    if (-not $device) { throw "the installed device was not found" }
    $device | Format-List Status, Problem, InstanceId, FriendlyName | Out-Host

    $sddl = (Get-PnpDeviceProperty -InstanceId $device.InstanceId -KeyName DEVPKEY_Device_SecuritySDS).Data
    Write-Host "security: $sddl"
    $who = ([Security.AccessControl.RawSecurityDescriptor]::new($sddl)).DiscretionaryAcl.SecurityIdentifier.Value | Sort-Object
    # SYSTEM, administrators, the interactive user.
    if (($who -join ' ') -ne 'S-1-5-18 S-1-5-32-544 S-1-5-4') { throw "access is open to: $who" }

    & $Client | Out-Host
    if ($LASTEXITCODE) { throw "the test client reported $LASTEXITCODE" }

    # The add, the kill, the add again: the driver's host has to survive every round.
    & $Client rounds $Rounds | Out-Host
    if ($LASTEXITCODE) { throw "$LASTEXITCODE of $Rounds rounds of add, kill, add failed" }

    # Act as display itself, from the Windows test project, already built. The four modes and the way back, $Rounds times.
    $env:EDGEPAD_DRIVER_CLIENT = $Client
    $log = Join-Path $env:RUNNER_TEMP 'second-screen.log'
    $env:EDGEPAD_DRIVER_LOG = $log
    $slowest = @{}
    $good = 0
    Push-Location $Repo
    try {
        for ($round = 1; $round -le $Rounds; $round++) {
            Set-Content $log "round $round"
            # The first round runs every real-driver test, the rest the four modes.
            $filter = if ($round -eq 1) { '--filter-class', '*RealDriverTests' } else { '--filter-method', '*TheFourModesAndTheWayBack' }
            & dotnet test --project windows/tests/Edgepad.Tests -c Release --no-build @filter | Out-Host
            $failed = $LASTEXITCODE
            foreach ($line in Get-Content $log) {
                if ($line -match '^(.+): (\d+\.\d\d) s$') { $slowest[$Matches[1]] = [Math]::Max([double]$slowest[$Matches[1]], [double]$Matches[2]) }
            }
            if ($failed) { Get-Content $log | Out-Host; Write-Host "round $round failed" } else { $good++ }
            if ($failed) { break }
        }
    }
    finally {
        Pop-Location
        $slowest.GetEnumerator() | Sort-Object Name | ForEach-Object { Write-Host ('SLOWEST {0}: {1:F2} s' -f $_.Name, $_.Value) }
        Write-Host "MODES $good of $Rounds good"
    }
    if ($good -ne $Rounds) { throw "the second screen checks failed in round $($good + 1)" }
}
catch {
    Write-Host "::error::$($_.Exception.Message)"
    Get-Ours | Get-PnpDeviceProperty -ErrorAction Ignore | Where-Object KeyName -Match 'Problem|DriverInfPath' | Out-Host
    if (Test-Path "$env:windir\INF\setupapi.dev.log") { Get-Content "$env:windir\INF\setupapi.dev.log" -Tail 80 | Out-Host }
    Show-Diagnostics
    throw
}
finally {
    & logman stop EdgepadTrace -ets 2>&1 | Out-Null
    try {
        if ($Owner) {
            # Half finished: the device already gone. Then twice, the second time with nothing there.
            foreach ($device in @(Get-Ours)) { & pnputil /remove-device $device.InstanceId | Out-Host }
            Invoke-Owner "$Owner\remove.ps1" 0
            Invoke-Owner "$Owner\remove.ps1" 0
        }
        else { Invoke-Setup remove '' }
    }
    catch { Write-Host "::error::$($_.Exception.Message)" }
    if ($cert) {
        # Every store: New-SelfSignedCertificate also leaves a copy among the intermediate authorities. By path, not by
        # pipeline: -DeleteKey exists only when the path says it is a certificate, and only My holds the key.
        foreach ($copy in @(Get-ChildItem Cert:\LocalMachine -Recurse | Where-Object Thumbprint -EQ $cert.Thumbprint)) {
            if (Test-Path $copy.PSPath) { Remove-Item -Path $copy.PSPath -DeleteKey:($copy.PSParentPath -like '*\My') }
        }
    }
    $left = @()
    if (Get-Ours) { $left += 'device' }
    if (Get-ChildItem $env:ProgramFiles -Filter 'Edgepad driver setup *') { $left += 'setup folder' }
    if (Get-WindowsDriver -Online | Where-Object OriginalFileName -Like '*\edgepaddisplay.inf') { $left += 'driver package' }
    if (Get-ChildItem Cert:\LocalMachine -Recurse | Where-Object Subject -Match 'Edgepad (CI throwaway|test driver)') { $left += 'certificate' }
    if (Test-Path "$env:ProgramFiles\Edgepad test driver") { $left += 'test folder' }
    if (Get-ChildItem "$env:windir\System32\DriverStore\FileRepository" -Filter 'edgepaddisplay.inf_*') { $left += 'driver file' }
    if (Get-PnpDevice -PresentOnly -Class Monitor -ErrorAction Ignore | Where-Object InstanceId -Match 'EPD0001') { $left += 'monitor' }
    if ($left) { throw "left behind: $($left -join ', ')" }
    Write-Host 'uninstalled: nothing is left'
}
# GitHub ends the step with the last program's exit code, which here is the cleanup's (3010: restart wanted).
$global:LASTEXITCODE = 0
