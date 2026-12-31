# What install.ps1 and remove.ps1 share. The job pastes this into both, so each is one file to run.
$ErrorActionPreference = 'Stop'

function Stop-Here([int] $code, [string] $line) {
    Write-Host $line
    if ($Pause) { [void] (Read-Host 'Press Enter to close') }
    exit $code
}

# One Windows prompt: the script starts itself again as administrator, under Windows' own PowerShell.
$admin = ([Security.Principal.WindowsPrincipal] [Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole('Administrators')
if (-not $admin -or $PSVersionTable.PSEdition -ne 'Desktop') {
    try {
        $again = Start-Process "$env:windir\System32\WindowsPowerShell\v1.0\powershell.exe" -Verb RunAs -Wait -PassThru `
            -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -Pause"
    }
    catch { Stop-Here 1 "FAILED: administrator rights were not given ($($_.Exception.Message))" }
    Stop-Here $again.ExitCode $(if ($again.ExitCode) { 'FAILED: see the line in the other window' } else { 'OK' })
}

# Only Windows' own modules: an elevated run must not load one from the user's folders.
$env:PSModulePath = "$PSHOME\Modules"
$hardwareId = 'Root\EdgepadDisplay'
$system = [Environment]::SystemDirectory
$pnputil = Join-Path $system 'pnputil.exe'
$thumbprint = '@THUMBPRINT@'
$folder = Join-Path ([Environment]::GetFolderPath('ProgramFiles')) 'Edgepad test driver'

@DEVICE@

function Remove-All {
    Remove-Ours
    foreach ($name in 'Root', 'TrustedPublisher') {
        $path = "Cert:\LocalMachine\$name\$thumbprint"
        if (Test-Path $path) { Remove-Item -Path $path }
    }
    if (Test-Path -LiteralPath $folder) { Remove-Item -LiteralPath $folder -Recurse -Force }
}
