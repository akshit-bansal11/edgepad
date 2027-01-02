# Builds the direct connection's library (native/shim over libdatachannel and Mbed TLS, both static inside it) and its
# two-peer test, from the pinned sources in native/sources.txt.
#
#   pwsh scripts/build-native.ps1 -Target win-x64|arm64-v8a|armeabi-v7a|x86_64|linux-asan
#
# Results go to native/out/<target>/dist. The library is also copied to where its app packs it: the Windows project's
# desktop folder, or jniLibs for the two phone ABIs (x86_64 is for the emulator test only, linux-asan for the test
# under AddressSanitizer on a Linux host; neither is shipped).
# CI runs it for native changes, and release.yml only while the repository variable EDGEPAD_REMOTE is 1.
param(
    [Parameter(Mandatory)]
    [ValidateSet('win-x64', 'arm64-v8a', 'armeabi-v7a', 'x86_64', 'linux-asan')]
    [string]$Target
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$ndkVersion = '28.2.13676358'
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root 'native/out'
$src = Join-Path $out 'src'

function Invoke-Step([string]$Name, [scriptblock]$Command) {
    Write-Host "==> $Name"
    & $Command
    if ($LASTEXITCODE -ne 0) {
        throw "$Name failed with exit code $LASTEXITCODE"
    }
}

# Each archive is checked before anything in it is unpacked.
New-Item -ItemType Directory -Force $src | Out-Null
foreach ($line in Get-Content (Join-Path $root 'native/sources.txt')) {
    if (-not $line -or $line.StartsWith('#')) { continue }
    $name, $sha256, $url = $line -split ' '
    $dir = Join-Path $src $name
    if (Test-Path $dir) { continue }
    $archive = Join-Path $src ($url -split '/')[-1]
    Write-Host "==> download $url"
    Invoke-WebRequest -Uri $url -OutFile $archive
    $actual = (Get-FileHash $archive -Algorithm SHA256).Hash
    if ($actual -ne $sha256) {
        throw "$name has SHA-256 $actual, not the pinned $sha256"
    }
    New-Item -ItemType Directory -Force $dir | Out-Null
    if ($archive.EndsWith('.zip')) {
        Expand-Archive $archive -DestinationPath $dir
    }
    else {
        Invoke-Step "unpack $name" { tar -xjf $archive -C $dir --strip-components=1 }
    }
}
$ldc = (Join-Path $src 'libdatachannel') -replace '\\', '/'
$mbed = (Join-Path $src 'mbedtls') -replace '\\', '/'

$work = (Join-Path $out $Target) -replace '\\', '/'
$prefix = "$work/mbed"
$dist = "$work/dist"

$common = @(
    '-DCMAKE_BUILD_TYPE=Release'
    '-DCMAKE_POSITION_INDEPENDENT_CODE=ON'
    # Some of these projects still name a CMake older than CMake 4 accepts.
    '-DCMAKE_POLICY_VERSION_MINIMUM=3.5'
)

if ($Target -eq 'win-x64') {
    # The C runtime inside the DLL: the self-contained exe does not bring one. Control Flow Guard everywhere.
    $platform = @(
        '-A', 'x64'
        '-DCMAKE_POLICY_DEFAULT_CMP0091=NEW'
        '-DCMAKE_MSVC_RUNTIME_LIBRARY=MultiThreaded'
        '-DCMAKE_C_FLAGS=/DWIN32 /D_WINDOWS /guard:cf'
        '-DCMAKE_CXX_FLAGS=/DWIN32 /D_WINDOWS /EHsc /guard:cf'
    )
    $tls, $crypto, $x509 = 'mbedtls.lib', 'mbedcrypto.lib', 'mbedx509.lib'
}
elseif ($Target -eq 'linux-asan') {
    # Every part of it instrumented, the libraries included.
    $asan = '-fsanitize=address -fno-omit-frame-pointer -g'
    $platform = @(
        '-G', 'Ninja'
        '-DCMAKE_C_COMPILER=clang'
        '-DCMAKE_CXX_COMPILER=clang++'
        "-DCMAKE_C_FLAGS=$asan"
        "-DCMAKE_CXX_FLAGS=$asan"
        '-DCMAKE_SHARED_LINKER_FLAGS=-fsanitize=address'
        '-DCMAKE_EXE_LINKER_FLAGS=-fsanitize=address'
    )
    $tls, $crypto, $x509 = 'libmbedtls.a', 'libmbedcrypto.a', 'libmbedx509.a'
}
else {
    $ndk = "$env:ANDROID_HOME/ndk/$ndkVersion"
    if (-not (Test-Path $ndk)) {
        Invoke-Step 'install the NDK' { & "$env:ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --install "ndk;$ndkVersion" | Out-Null }
    }
    $hardening = '-fstack-protector-strong -D_FORTIFY_SOURCE=2'
    # 16 KB pages, as Android 15 and later may use; read-only relocations; no executable stack.
    $link = '-Wl,-z,max-page-size=16384 -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack'
    $platform = @(
        '-G', 'Ninja'
        "-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake"
        "-DANDROID_ABI=$Target"
        # The app's minSdk.
        '-DANDROID_PLATFORM=android-28'
        '-DANDROID_STL=c++_static'
        "-DCMAKE_C_FLAGS=$hardening"
        "-DCMAKE_CXX_FLAGS=$hardening"
        "-DCMAKE_SHARED_LINKER_FLAGS=$link"
        "-DCMAKE_EXE_LINKER_FLAGS=$link"
    )
    $tls, $crypto, $x509 = 'libmbedtls.a', 'libmbedcrypto.a', 'libmbedx509.a'
}

# libdatachannel's DTLS code uses the SRTP names even with media left out.
$options = @('MBEDTLS_SSL_DTLS_SRTP')
if ($Target -ne 'win-x64') {
    # Threads share Mbed TLS's random generator. The installed header carries these, so libdatachannel sees them too.
    $options += 'MBEDTLS_THREADING_C', 'MBEDTLS_THREADING_PTHREAD'
}
foreach ($option in $options) {
    Invoke-Step "mbedtls: $option" { python3 "$mbed/scripts/config.py" -f "$mbed/include/mbedtls/mbedtls_config.h" set $option }
}

Invoke-Step 'mbedtls: configure' {
    cmake -S $mbed -B "$work/mbed-build" @platform @common "-DCMAKE_INSTALL_PREFIX=$prefix" -DCMAKE_INSTALL_LIBDIR=lib `
        -DENABLE_PROGRAMS=OFF -DENABLE_TESTING=OFF -DMBEDTLS_FATAL_WARNINGS=OFF
}
Invoke-Step 'mbedtls: build' { cmake --build "$work/mbed-build" --config Release --target install --parallel }

Invoke-Step 'shim: configure' {
    cmake -S "$root/native/shim" -B "$work/build" @platform @common `
        "-DLIBDATACHANNEL_DIR=$ldc" "-DEDGEPAD_DIST=$dist" `
        "-DMbedTLS_INCLUDE_DIR=$prefix/include" "-DMbedTLS_LIBRARY=$prefix/lib/$tls" `
        "-DMbedCrypto_LIBRARY=$prefix/lib/$crypto" "-DMbedX509_LIBRARY=$prefix/lib/$x509" `
        -DUSE_MBEDTLS=ON -DNO_MEDIA=ON -DNO_WEBSOCKET=ON -DNO_EXAMPLES=ON -DNO_TESTS=ON
}
Invoke-Step 'shim: build' { cmake --build "$work/build" --config Release --target edgepad_rtc two_peer_test --parallel }

$library = "$dist/" + ($Target -eq 'win-x64' ? 'edgepad_rtc.dll' : 'libedgepad_rtc.so')
$pack = switch ($Target) {
    'win-x64' { 'windows/src/Edgepad/desktop' }
    'x86_64' { $null }
    'linux-asan' { $null }
    default { "android/app/src/main/jniLibs/$Target" }
}
if ($pack) {
    $to = Join-Path $root $pack
    New-Item -ItemType Directory -Force $to | Out-Null
    Copy-Item $library $to
}
Write-Host "$library $((Get-Item $library).Length) bytes SHA-256 $((Get-FileHash $library -Algorithm SHA256).Hash)"
