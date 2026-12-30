# Installs the built driver on a throwaway CI runner, runs the test client against it, removes it and checks that
# nothing is left. Refuses to run anywhere else. The certificate is made here, its key cannot be exported, and it is
# deleted at the end; neither it nor the signed copy leaves the runner.
param(
    [Parameter(Mandatory)][string] $Package,
    [Parameter(Mandatory)][string] $Client,
    [Parameter(Mandatory)][string] $Tools,
    [Parameter(Mandatory)][string] $Repo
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

$signtool = Find-Tool signtool.exe
$inf2cat = Find-Tool Inf2Cat.exe
$devcon = Find-Tool devcon.exe
$signed = Join-Path $env:RUNNER_TEMP 'signed'
$cert = $null
try {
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

    Write-Host "Windows $([Environment]::OSVersion.Version)"
    Invoke-Tool $devcon install "$signed\EdgepadDisplay.inf" 'Root\EdgepadDisplay'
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

    # Act as display itself, from the Windows test project, already built.
    $env:EDGEPAD_DRIVER_CLIENT = $Client
    $env:EDGEPAD_DRIVER_LOG = Join-Path $env:RUNNER_TEMP 'second-screen.log'
    Push-Location $Repo
    try {
        & dotnet test --project windows/tests/Edgepad.Tests -c Release --no-build --filter-class '*RealDriverTests' | Out-Host
        $failed = $LASTEXITCODE
    }
    finally {
        Pop-Location
        if (Test-Path $env:EDGEPAD_DRIVER_LOG) { Get-Content $env:EDGEPAD_DRIVER_LOG | Out-Host }
    }
    if ($failed) { throw "the second screen checks reported $failed" }
}
catch {
    Write-Host "::error::$($_.Exception.Message)"
    Get-Ours | Get-PnpDeviceProperty -ErrorAction Ignore | Where-Object KeyName -Match 'Problem|DriverInfPath' | Out-Host
    if (Test-Path "$env:windir\INF\setupapi.dev.log") { Get-Content "$env:windir\INF\setupapi.dev.log" -Tail 80 | Out-Host }
    Get-WinEvent -LogName Microsoft-Windows-DriverFrameworks-UserMode/Operational -MaxEvents 30 -ErrorAction Ignore |
        Format-List TimeCreated, Id, Message | Out-Host
    throw
}
finally {
    if (Get-Ours) { & $devcon remove 'Root\EdgepadDisplay' | Out-Host }
    Get-WindowsDriver -Online | Where-Object OriginalFileName -Like '*\edgepaddisplay.inf' |
        ForEach-Object { & pnputil /delete-driver $_.Driver /uninstall /force | Out-Host }
    if ($cert) {
        # Every store: New-SelfSignedCertificate also leaves a copy among the intermediate authorities. By path, not by
        # pipeline: -DeleteKey exists only when the path says it is a certificate, and only My holds the key.
        foreach ($copy in @(Get-ChildItem Cert:\LocalMachine -Recurse | Where-Object Thumbprint -EQ $cert.Thumbprint)) {
            if (Test-Path $copy.PSPath) { Remove-Item -Path $copy.PSPath -DeleteKey:($copy.PSParentPath -like '*\My') }
        }
    }
    $left = @()
    if (Get-Ours) { $left += 'device' }
    if (Get-WindowsDriver -Online | Where-Object OriginalFileName -Like '*\edgepaddisplay.inf') { $left += 'driver package' }
    if (Get-ChildItem Cert:\LocalMachine -Recurse | Where-Object Subject -EQ 'CN=Edgepad CI throwaway') { $left += 'certificate' }
    if (Get-ChildItem "$env:windir\System32\DriverStore\FileRepository" -Filter 'edgepaddisplay.inf_*') { $left += 'driver file' }
    if (Get-PnpDevice -PresentOnly -Class Monitor -ErrorAction Ignore | Where-Object InstanceId -Match 'EPD0001') { $left += 'monitor' }
    if ($left) { throw "left behind: $($left -join ', ')" }
    Write-Host 'uninstalled: nothing is left'
}
# GitHub ends the step with the last program's exit code, which here is the cleanup's (3010: restart wanted).
$global:LASTEXITCODE = 0
