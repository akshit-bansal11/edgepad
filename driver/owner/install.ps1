# Installs the test-signed Edgepad display driver on one laptop. The driver.yml job writes the thumbprint, the hashes and
# the device functions (from the app's driver-setup.ps1) into this file. It changes no Windows setting: no test signing
# mode, no Secure Boot, no core isolation. Undo with remove.ps1 beside it.
param([switch] $CommandOnly)
$ErrorActionPreference = 'Stop'

$elevated = {
@COMMON@

$hashes = @{
@HASHES@
}

try {
    # Start clean: only what this script or the app made for this driver.
    Remove-All
    [void] (New-Item $folder -ItemType Directory)
    foreach ($file in $hashes.Keys) {
        # Copied first, where only administrators can write; only the copy is checked, read and installed.
        Copy-Item -LiteralPath (Join-Path $Source $file) -Destination (Join-Path $folder $file)
        if ((Get-FileHash -LiteralPath (Join-Path $folder $file) -Algorithm SHA256).Hash -ne $hashes[$file]) {
            throw "$file is not the file this script was made for"
        }
    }
    $cert = New-Object Security.Cryptography.X509Certificates.X509Certificate2((Join-Path $folder 'EdgepadTest.cer'))
    if ($cert.Thumbprint -ne $thumbprint) { throw 'the certificate is not the one this script was made for' }
    foreach ($name in 'Root', 'TrustedPublisher') {
        $store = New-Object Security.Cryptography.X509Certificates.X509Store($name, 'LocalMachine')
        $store.Open('ReadWrite'); $store.Add($cert); $store.Close()
    }
    $inf = Join-Path $folder 'EdgepadDisplay.inf'
    & $pnputil /add-driver $inf | Out-Null
    if ($LASTEXITCODE -notin 0, 3010) { throw "pnputil gave $LASTEXITCODE" }
    $restart = $LASTEXITCODE -eq 3010
    if (Add-Device $inf) { $restart = $true }
    if (-not (Get-Ours)) { throw 'the device is not there after the install' }
    Stop-Here 0 $(if ($restart) { 'OK: installed, restart Windows to finish' } else { 'OK: installed' })
}
catch {
    $why = $_.Exception.Message
    try { Remove-All } catch { $why += " (and undoing failed: $($_.Exception.Message))" }
    Stop-Here 1 "FAILED: $why"
}
}

@LAUNCH@
