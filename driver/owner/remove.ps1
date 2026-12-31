# Removes the test-signed Edgepad display driver: the device, the driver package, the two certificate entries and the
# folder install.ps1 made. Safe to run twice, and after an install that stopped half way. The driver.yml job writes the
# thumbprint and the device functions into this file.
param([switch] $CommandOnly)
$ErrorActionPreference = 'Stop'

$elevated = {
@COMMON@

try {
    Remove-All
    $left = @()
    if (Get-Ours) { $left += 'the device' }
    if (Get-WindowsDriver -Online | Where-Object OriginalFileName -Like '*\edgepaddisplay.inf') { $left += 'the driver package' }
    foreach ($name in 'Root', 'TrustedPublisher') {
        if (Test-Path "Cert:\LocalMachine\$name\$thumbprint") { $left += "the certificate in $name" }
    }
    if (Test-Path -LiteralPath $folder) { $left += $folder }
    if ($left) { Stop-Here 1 "FAILED: still there: $($left -join ', '). Restart Windows and run this again." }
    Stop-Here 0 'OK: removed, nothing is left'
}
catch {
    Stop-Here 1 "FAILED: $($_.Exception.Message)"
}
}

@LAUNCH@
