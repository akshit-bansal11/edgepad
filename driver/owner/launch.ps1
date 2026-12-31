# Runs $elevated as administrator, under Windows' own PowerShell. The elevated run gets no code from a file: it is handed
# the text PowerShell has already read, so a file changed while Windows' prompt is open changes nothing. The package's
# folder goes along as base64, so no character of its name can end the string it stands in.
$powershell = Join-Path ([Environment]::SystemDirectory) 'WindowsPowerShell\v1.0\powershell.exe'
$admin = ([Security.Principal.WindowsPrincipal] [Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole('Administrators')
if ($admin -and $PSVersionTable.PSEdition -eq 'Desktop' -and -not $CommandOnly) {
    $Source = $PSScriptRoot
    $Pause = $false
    & $elevated
}

$from = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($PSScriptRoot))
$lines = ($elevated.ToString() -split "`r?`n") | Where-Object { $_ -notmatch '^\s*(#|$)' }
$head = "`$Source = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('$from'))`n`$Pause = `$$(-not $CommandOnly)`n"
$encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($head + ($lines -join "`n")))
# Windows takes no longer a command line than this.
if ($encoded.Length -gt 32000) { throw "the elevated part is too long: $($encoded.Length)" }
if ($CommandOnly) {
    # For the test: what would be elevated.
    Write-Output $encoded
    exit 0
}
try {
    $again = Start-Process $powershell -Verb RunAs -Wait -PassThru -WorkingDirectory ([Environment]::SystemDirectory) `
        -ArgumentList "-NoProfile -ExecutionPolicy Bypass -EncodedCommand $encoded"
}
catch {
    Write-Host "FAILED: administrator rights were not given ($($_.Exception.Message))"
    exit 1
}
Write-Host $(if ($again.ExitCode) { 'FAILED: see the line in the other window' } else { 'OK' })
exit $again.ExitCode
