# Starts the built Windows app with its sample engine and reads #main through the WebView2 debugging port, which only
# this process is given. CI only: it opens a window.
param([Parameter(Mandatory)][string]$Exe)
$ErrorActionPreference = 'Stop'

# Port 0: the web view picks a free one and writes it into its data folder.
$port = 0
$env:WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS = "--remote-debugging-port=$port"
# An elevated process, as on the runner, is not given the variable. The same argument as a policy for this exe's name.
$policy = 'HKLM:\SOFTWARE\Policies\Microsoft\Edge\WebView2\AdditionalBrowserArguments'
New-Item $policy -Force | Out-Null
Set-ItemProperty $policy (Split-Path $Exe -Leaf) "--remote-debugging-port=$port"
$data = Join-Path ([IO.Path]::GetTempPath()) "edgepad-start-check-$PID"
$app = Start-Process -FilePath (Resolve-Path $Exe) -ArgumentList '--data', $data -PassThru

function Read-Main([string]$Url) {
    $socket = [Net.WebSockets.ClientWebSocket]::new()
    $limit = [Threading.CancellationTokenSource]::new(10000).Token
    try {
        $socket.ConnectAsync([Uri]$Url, $limit).Wait()
        $ask = '{"id":1,"method":"Runtime.evaluate","params":{"expression":"document.getElementById(''main'').innerText.trim()"}}'
        $bytes = [Text.Encoding]::UTF8.GetBytes($ask)
        $socket.SendAsync([ArraySegment[byte]]::new($bytes), 'Text', $true, $limit).Wait()
        $buffer = [byte[]]::new(65536)
        $answer = [IO.MemoryStream]::new()
        do {
            $part = $socket.ReceiveAsync([ArraySegment[byte]]::new($buffer), $limit).GetAwaiter().GetResult()
            $answer.Write($buffer, 0, $part.Count)
        } until ($part.EndOfMessage)
        ([Text.Encoding]::UTF8.GetString($answer.ToArray()) | ConvertFrom-Json).result.result.value
    }
    finally {
        $socket.Dispose()
    }
}

try {
    $text = ''
    $page = $null
    for ($try = 0; $try -lt 60 -and -not $text; $try++) {
        Start-Sleep -Seconds 1
        if ($app.HasExited) { throw "the app ended with $($app.ExitCode)" }
        try {
            $open = Get-Content (Join-Path $data 'EBWebView/DevToolsActivePort') -TotalCount 1
            $page = Invoke-RestMethod "http://localhost:$open/json" | Where-Object type -EQ 'page' | Select-Object -First 1
            if ($page) { $text = Read-Main $page.webSocketDebuggerUrl }
        }
        catch {
            Write-Host "not yet: $($_.Exception.Message)"
        }
    }
    if (-not $page) {
        Get-NetTCPConnection -State Listen -ErrorAction Ignore |
            Where-Object { (Get-Process -Id $_.OwningProcess -ErrorAction Ignore).Name -eq 'msedgewebview2' } |
            ForEach-Object { Write-Host "listening: $($_.LocalAddress):$($_.LocalPort)" }
        Get-CimInstance Win32_Process -Filter "Name='msedgewebview2.exe'" |
            Where-Object CommandLine -Like "*$data*" | ForEach-Object { Write-Host $_.CommandLine }
        throw 'no page answered on the debugging port'
    }
    if (-not $text) { throw "#main is empty at $($page.url)" }
    Write-Host "#main at $($page.url):`n$text"
}
finally {
    if (-not $app.HasExited) { Stop-Process -Id $app.Id -Force }
    Remove-ItemProperty $policy (Split-Path $Exe -Leaf) -ErrorAction Ignore
}
