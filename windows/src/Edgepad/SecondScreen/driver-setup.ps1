# Installs or removes the Edgepad display driver. Run as administrator by the app (DriverSetup.cs) and by the CI runner's
# test. $Verb is 'install' or 'remove'; $Source is the folder of the signed package and $Publisher the one signer it may
# have (install only; empty refuses).
# The package is read from a folder only administrators can change: it is copied there first, and the copy is what is
# checked and installed. Exit code 0, or 3010 when Windows wants a restart.
$ErrorActionPreference = 'Stop'
# Only Windows' own modules: an elevated run must not load one from the user's folders.
$env:PSModulePath = "$PSHOME\Modules"
$hardwareId = 'Root\EdgepadDisplay'
$system = [Environment]::SystemDirectory
$pnputil = Join-Path $system 'pnputil.exe'

# By the property: Get-PnpDevice leaves HardwareID empty for this device on some Windows.
function Get-Ours {
    Get-PnpDevice -Class Display -ErrorAction Ignore | Where-Object {
        (Get-PnpDeviceProperty -InstanceId $_.InstanceId -KeyName DEVPKEY_Device_HardwareIds -ErrorAction Ignore).Data -contains $hardwareId
    }
}

# The device node and its driver, as devcon's install does it (SetupDi* and UpdateDriverForPlugAndPlayDevices), with the
# calls declared in memory: Add-Type would compile through files in a temporary folder.
function Add-Device([string] $inf) {
    $assembly = [AppDomain]::CurrentDomain.DefineDynamicAssembly([Reflection.AssemblyName]'EdgepadSetup', 'Run')
    $type = $assembly.DefineDynamicModule('EdgepadSetup').DefineType('Native', 'Public')
    function Add-Import([string] $name, [string] $dll, [Type] $returns, [Type[]] $takes) {
        $method = $type.DefineMethod($name, 'Public,Static,PinvokeImpl', $returns, $takes)
        $import = [Runtime.InteropServices.DllImportAttribute]
        $fields = [Reflection.FieldInfo[]] @('EntryPoint', 'SetLastError', 'CharSet', 'PreserveSig' | ForEach-Object { $import.GetField($_) })
        $values = [object[]] @($name, $true, [Runtime.InteropServices.CharSet]::Unicode, $true)
        $method.SetCustomAttribute((New-Object Reflection.Emit.CustomAttributeBuilder($import.GetConstructor([string]), [object[]] @($dll), $fields, $values)))
    }
    $setupapi = Join-Path $system 'setupapi.dll'
    Add-Import SetupDiGetINFClassW $setupapi ([bool]) @([string], [Guid].MakeByRefType(), [Text.StringBuilder], [int], [IntPtr])
    Add-Import SetupDiCreateDeviceInfoList $setupapi ([IntPtr]) @([Guid].MakeByRefType(), [IntPtr])
    Add-Import SetupDiCreateDeviceInfoW $setupapi ([bool]) @([IntPtr], [string], [Guid].MakeByRefType(), [string], [IntPtr], [int], [byte[]])
    Add-Import SetupDiSetDeviceRegistryPropertyW $setupapi ([bool]) @([IntPtr], [byte[]], [int], [byte[]], [int])
    Add-Import SetupDiCallClassInstaller $setupapi ([bool]) @([int], [IntPtr], [byte[]])
    Add-Import SetupDiDestroyDeviceInfoList $setupapi ([bool]) @([IntPtr])
    Add-Import UpdateDriverForPlugAndPlayDevicesW (Join-Path $system 'newdev.dll') ([bool]) @([IntPtr], [string], [string], [int], [bool].MakeByRefType())
    $native = $type.CreateType()

    function Assert([bool] $done, [string] $what) {
        if (-not $done) { throw "$what failed: $([Runtime.InteropServices.Marshal]::GetLastWin32Error())" }
    }
    $class = [Guid]::Empty
    $name = New-Object Text.StringBuilder 32
    Assert ($native::SetupDiGetINFClassW($inf, [ref] $class, $name, $name.Capacity, [IntPtr]::Zero)) 'reading the class'
    $list = $native::SetupDiCreateDeviceInfoList([ref] $class, [IntPtr]::Zero)
    Assert ($list -ne [IntPtr](-1)) 'making the device list'
    try {
        # SP_DEVINFO_DATA: its size first, 32 bytes in a 64-bit process.
        $data = New-Object byte[] $(if ([IntPtr]::Size -eq 8) { 32 } else { 28 })
        [BitConverter]::GetBytes([int] $data.Length).CopyTo($data, 0)
        # DICD_GENERATE_ID, SPDRP_HARDWAREID, DIF_REGISTERDEVICE.
        Assert ($native::SetupDiCreateDeviceInfoW($list, $name.ToString(), [ref] $class, $null, [IntPtr]::Zero, 1, $data)) 'making the device'
        $ids = [Text.Encoding]::Unicode.GetBytes("$hardwareId`0`0")
        Assert ($native::SetupDiSetDeviceRegistryPropertyW($list, $data, 1, $ids, $ids.Length)) 'naming the device'
        Assert ($native::SetupDiCallClassInstaller(0x19, $list, $data)) 'registering the device'
    }
    finally {
        [void] $native::SetupDiDestroyDeviceInfoList($list)
    }
    $restart = $false
    # INSTALLFLAG_FORCE.
    Assert ($native::UpdateDriverForPlugAndPlayDevicesW([IntPtr]::Zero, $hardwareId, $inf, 1, [ref] $restart)) 'installing the driver'
    return $restart
}

function Remove-Ours {
    foreach ($device in @(Get-Ours)) { & $pnputil /remove-device $device.InstanceId | Out-Null }
    Get-WindowsDriver -Online | Where-Object OriginalFileName -Like '*\edgepaddisplay.inf' |
        ForEach-Object { & $pnputil /delete-driver $_.Driver /uninstall /force | Out-Null }
}

if ($Verb -eq 'remove') {
    Remove-Ours
    if (Get-Ours) { exit 1 }
    exit 0
}

if ([string]::IsNullOrEmpty($Publisher)) {
    Write-Output 'no publisher is named for the driver: it cannot be set up'
    exit 1
}

# Program Files: only administrators can change what is in it.
$safe = Join-Path ([Environment]::GetFolderPath('ProgramFiles')) "Edgepad driver setup $([Guid]::NewGuid().ToString('N'))"
[void] (New-Item $safe -ItemType Directory)
try {
    foreach ($file in 'EdgepadDisplay.inf', 'EdgepadDisplay.dll', 'EdgepadDisplay.cat') {
        Copy-Item -LiteralPath (Join-Path $Source $file) -Destination (Join-Path $safe $file)
    }
    $signature = Get-AuthenticodeSignature -LiteralPath (Join-Path $safe 'EdgepadDisplay.cat')
    if ($signature.Status -ne 'Valid') { throw "the catalogue's signature is $($signature.Status)" }
    $signer = $signature.SignerCertificate.GetNameInfo('SimpleName', $false)
    if ($signer -cne $Publisher) { throw "the catalogue is signed by '$signer', not by '$Publisher'" }
    $inf = Join-Path $safe 'EdgepadDisplay.inf'
    # Windows checks the files against the catalogue here, and refuses a package that does not match.
    & $pnputil /add-driver $inf | Out-Null
    if ($LASTEXITCODE -notin 0, 3010) { throw "pnputil gave $LASTEXITCODE" }
    $restart = $false
    if (-not (Get-Ours)) { $restart = Add-Device $inf }
}
catch {
    Write-Output $_.Exception.Message
    # Nothing half made stays: it would read as set up.
    try { Remove-Ours } catch { Write-Output $_.Exception.Message }
    exit 1
}
finally {
    Remove-Item -LiteralPath $safe -Recurse -Force -ErrorAction Ignore
}
if ($restart) { exit 3010 }
exit 0
