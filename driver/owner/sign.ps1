# Makes the owner's test package on a throwaway runner: a certificate whose key cannot be exported, the DLL and the
# catalogue signed with it, the public certificate exported, then the certificate and its key deleted and shown gone.
param(
    [Parameter(Mandatory)][string] $Package,
    [Parameter(Mandatory)][string] $Out,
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
    if ($LASTEXITCODE) { throw "$(Split-Path $exe -Leaf) gave $LASTEXITCODE" }
}

$signtool = Find-Tool signtool.exe
$inf2cat = Find-Tool Inf2Cat.exe
[void] (New-Item $Out -ItemType Directory)
Copy-Item "$Package\EdgepadDisplay.inf", "$Package\EdgepadDisplay.dll", "$Package\LICENSE-MS-PL.txt" $Out

$cert = New-SelfSignedCertificate -Type Custom -Subject "CN=`"Edgepad test driver $env:GITHUB_RUN_ID, not for distribution`"" `
    -CertStoreLocation Cert:\LocalMachine\My -KeyExportPolicy NonExportable -KeyUsage DigitalSignature -KeyAlgorithm RSA -KeyLength 3072 `
    -HashAlgorithm SHA256 -NotAfter (Get-Date).AddDays(30) `
    -TextExtension '2.5.29.19={critical}{text}ca=false', '2.5.29.37={text}1.3.6.1.5.5.7.3.3'
$thumbprint = $cert.Thumbprint
$key = [Security.Cryptography.X509Certificates.RSACertificateExtensions]::GetRSAPrivateKey($cert).Key
$keyName = $key.KeyName
$provider = $key.Provider
$key.Dispose()
try {
    Invoke-Tool $signtool sign /sm /sha1 $thumbprint /fd sha256 "$Out\EdgepadDisplay.dll"
    Invoke-Tool $inf2cat "/driver:$Out" /os:10_VB_X64 /uselocaltime
    Invoke-Tool $signtool sign /sm /sha1 $thumbprint /fd sha256 "$Out\EdgepadDisplay.cat"
    [IO.File]::WriteAllBytes("$Out\EdgepadTest.cer", $cert.Export('Cert'))
}
finally {
    foreach ($copy in @(Get-ChildItem Cert:\LocalMachine, Cert:\CurrentUser -Recurse | Where-Object Thumbprint -EQ $thumbprint)) {
        if (Test-Path $copy.PSPath) { Remove-Item -Path $copy.PSPath -DeleteKey:($copy.PSParentPath -like '*\My') }
    }
}
if (Get-ChildItem Cert:\LocalMachine, Cert:\CurrentUser -Recurse | Where-Object Thumbprint -EQ $thumbprint) { throw 'the certificate is still in a store' }
if ([Security.Cryptography.CngKey]::Exists($keyName, $provider, 'MachineKey')) { throw 'the private key still exists' }
Write-Host "gone: certificate $thumbprint is in no store, and its key '$keyName' no longer exists in '$($provider.Provider)'"

# The two scripts for the laptop, with this package's values written in.
$setup = Get-Content -Raw "$Repo\windows\src\Edgepad\SecondScreen\driver-setup.ps1"
$from = $setup.IndexOf('# By the property')
$to = $setup.IndexOf("if (`$Verb -eq 'remove')")
if ($from -lt 0 -or $to -le $from) { throw "driver-setup.ps1 no longer has the device functions where they were" }
$common = (Get-Content -Raw "$PSScriptRoot\common.ps1").Replace('@THUMBPRINT@', $thumbprint).Replace('@DEVICE@', $setup.Substring($from, $to - $from).TrimEnd())
$hashes = 'EdgepadDisplay.inf', 'EdgepadDisplay.dll', 'EdgepadDisplay.cat', 'EdgepadTest.cer' | ForEach-Object {
    "    '$_' = '$((Get-FileHash "$Out\$_" -Algorithm SHA256).Hash)'"
}
$launch = (Get-Content -Raw "$PSScriptRoot\launch.ps1").TrimEnd()
foreach ($script in 'install.ps1', 'remove.ps1') {
    $text = (Get-Content -Raw "$PSScriptRoot\$script").Replace('@COMMON@', $common).Replace('@HASHES@', ($hashes -join "`r`n")).Replace('@LAUNCH@', $launch)
    Set-Content "$Out\$script" $text -Encoding ascii
}
$hashes | Out-Host
