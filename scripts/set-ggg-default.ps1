#Requires -Version 7.0
# Dùng cho bản debug do chính máy này build.
param(
    [string]$Serial,
    [switch]$Install,
    [int]$Port = 5037,
    [switch]$ChangeKey
)
$ErrorActionPreference = 'Stop'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
$adb = Join-Path $sdk 'platform-tools\adb.exe'
$apk = Join-Path $PSScriptRoot '..\app\build\outputs\apk\debug\app-debug.apk'
if (!$Serial) {
    $devices = @(& $adb -P $Port devices | Where-Object { $_ -match '\sdevice$' })
    if ($devices.Count -ne 1) { throw 'Chỉ kết nối một thiết bị hoặc dùng -Serial.' }
    $Serial = ($devices[0] -split '\s+')[0]
}
$target = @('-P', $Port, '-s', $Serial)
if ($Install) {
    & $adb @target install -r $apk
    if ($LASTEXITCODE) { throw 'Không thể cài APK.' }
}
$installed = & $adb @target shell pm path com.gggnet.gweather | Select-Object -First 1
if (!$installed -or !$installed.StartsWith('package:')) { throw 'Chưa cài GWeather trên thiết bị.' }
$hash = & $adb @target shell sha256sum $installed.Substring(8).Trim()
if (!$hash -or ($hash -split '\s+')[0] -ne (Get-FileHash $apk).Hash) {
    throw 'APK trên máy khác bản debug vừa build.'
}
$folder = New-Item -ItemType Directory -Force "$env:LOCALAPPDATA\GWeather"
$file = Join-Path $folder 'nda-production.dpapi'
if ($ChangeKey -or !(Test-Path -LiteralPath $file)) {
    $secure = Read-Host 'Khóa NDA Production' -AsSecureString
    if ($secure.Length -lt 32 -or $secure.Length -gt 512) { throw 'Độ dài khóa không hợp lệ.' }
    $secure | ConvertFrom-SecureString | Set-Content -LiteralPath $file -Encoding ascii
} else {
    $secure = Get-Content -LiteralPath $file | ConvertTo-SecureString
}
& $adb @target shell am force-stop com.gggnet.gweather
& $adb @target shell run-as com.gggnet.gweather mkdir -p no_backup
if ($LASTEXITCODE) { throw 'Cần bản debug cho phép run-as.' }
$start = [Diagnostics.ProcessStartInfo]::new($adb)
$start.UseShellExecute = $false
$start.RedirectStandardInput = $true
$start.CreateNoWindow = $true
foreach ($arg in ($target + @('shell','-T',"run-as com.gggnet.gweather sh -c 'umask 077; cat > no_backup/ggg-bootstrap'"))) {
    $start.ArgumentList.Add([string]$arg)
}
$process = [Diagnostics.Process]::Start($start)
try {
    $bytes = [Text.Encoding]::ASCII.GetBytes([Net.NetworkCredential]::new('', $secure).Password)
    $process.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
    $process.StandardInput.Close()
    $process.WaitForExit()
    $size = & $adb @target shell run-as com.gggnet.gweather stat -c %s no_backup/ggg-bootstrap
    if ($process.ExitCode -ne 0 -or [int]$size -ne $bytes.Length) { throw 'Chưa cấp được khóa.' }
    & $adb @target shell am start -n com.gggnet.gweather/.MainActivity
    for ($attempt=0; $attempt -lt 60; $attempt++) {
        Start-Sleep -Milliseconds 1000
        & $adb @target shell run-as com.gggnet.gweather test -f no_backup/ggg-bootstrap
        if ($LASTEXITCODE -eq 1) { break }
    }
    & $adb @target shell run-as com.gggnet.gweather test -s no_backup/ggg_nda_v1
    if ($LASTEXITCODE -or $attempt -eq 60) { throw 'Chưa xác nhận được cấu hình mã hóa.' }
} finally {
    & $adb @target shell run-as com.gggnet.gweather rm -f no_backup/ggg-bootstrap
    $secure.Dispose()
    if ($bytes) { [Array]::Clear($bytes,0,$bytes.Length) }
    $process.Dispose()
}
Write-Output 'Mở Cài đặt → GWeather để kiểm tra. Cấu hình đã lưu được ưu tiên.'
