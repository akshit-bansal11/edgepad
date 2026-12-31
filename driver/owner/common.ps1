# What the elevated parts of install.ps1 and remove.ps1 share. sign.ps1 pastes it into both, so each is one file to run.
$ErrorActionPreference = 'Stop'
# Only Windows' own modules: an elevated run must not load one from the user's folders.
$env:PSModulePath = "$PSHOME\Modules"
$hardwareId = 'Root\EdgepadDisplay'
$system = [Environment]::SystemDirectory
$pnputil = Join-Path $system 'pnputil.exe'
$thumbprint = '@THUMBPRINT@'
$folder = Join-Path ([Environment]::GetFolderPath('ProgramFiles')) 'Edgepad test driver'

@DEVICE@

function Stop-Here([int] $code, [string] $line) {
    Write-Host $line
    if ($Pause) { [void] (Read-Host 'Press Enter to close') }
    exit $code
}

function Remove-All {
    Remove-Ours
    foreach ($name in 'Root', 'TrustedPublisher') {
        $path = "Cert:\LocalMachine\$name\$thumbprint"
        if (Test-Path $path) { Remove-Item -Path $path }
    }
    if (Test-Path -LiteralPath $folder) { Remove-Item -LiteralPath $folder -Recurse -Force }
}
