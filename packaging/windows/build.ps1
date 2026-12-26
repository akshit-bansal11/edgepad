# Builds Edgepad-<version>-setup.exe from a published Edgepad.exe, on a Windows CI runner.
#
#   pwsh packaging/windows/build.ps1 -Exe publish\Edgepad.exe -Version 6.0.0 -Out setup
#
# Inno Setup is downloaded from its own GitHub release and run only when its SHA-256 is the one pinned here: the digest
# GitHub shows for the asset innosetup-7.1.1-x64.exe of jrsoftware/issrc release is-7_1_1
# (gh api repos/jrsoftware/issrc/releases/tags/is-7_1_1). A new version changes both lines together.
param(
    [Parameter(Mandatory)][string]$Exe,
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][string]$Out
)

$ErrorActionPreference = 'Stop'
$url = 'https://github.com/jrsoftware/issrc/releases/download/is-7_1_1/innosetup-7.1.1-x64.exe'
$sha256 = '8a5a6711c3766a6e5fb74f280ba0e3551e719ce94538d901fdbd1f8f9920b3f0'

$work = Join-Path ([IO.Path]::GetTempPath()) ([IO.Path]::GetRandomFileName())
$null = New-Item -ItemType Directory -Path $work
$installer = Join-Path $work 'innosetup.exe'
Invoke-WebRequest -Uri $url -OutFile $installer
$got = (Get-FileHash -Algorithm SHA256 -Path $installer).Hash.ToLowerInvariant()
if ($got -ne $sha256) {
    throw "Inno Setup's download has SHA-256 $got, not the pinned $sha256"
}

$inno = Join-Path $work 'inno'
$install = Start-Process -FilePath $installer -Wait -PassThru -ArgumentList @(
    '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/SP-', '/CURRENTUSER', "/DIR=$inno")
if ($install.ExitCode -ne 0) {
    throw "Inno Setup's installer ended with $($install.ExitCode)"
}

$exePath = (Resolve-Path $Exe).Path
$outPath = (New-Item -ItemType Directory -Force -Path $Out).FullName
# The file's version resource takes numbers only: 6.0.0-draft.12 is 6.0.0 there.
$numeric = $Version.Split('-')[0]
& (Join-Path $inno 'ISCC.exe') /Qp "/DAppVersion=$Version" "/DNumericVersion=$numeric" "/DSourceExe=$exePath" "/O$outPath" (Join-Path $PSScriptRoot 'edgepad.iss')
if ($LASTEXITCODE -ne 0) {
    throw "ISCC ended with $LASTEXITCODE"
}

$setup = Join-Path $outPath "Edgepad-$Version-setup.exe"
$bytes = (Get-Item $setup).Length
Write-Host "$setup $bytes bytes"
# The updater takes 200 MiB at most.
if ($bytes -gt 190MB) {
    throw 'The setup is over 190 MB.'
}
