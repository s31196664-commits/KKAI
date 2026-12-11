[CmdletBinding()]
param(
    [string] $Apk,
    [string] $PackageName = 'com.kkai.mobile',
    [string] $ToolchainDir,
    [ValidateRange(30, 1200)] [int] $BootTimeoutSeconds = 300,
    [ValidateSet('swiftshader', 'software', 'off', 'host')] [string] $GpuMode = 'swiftshader',
    [switch] $SoftwareOnly,
    [switch] $Visible
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if ($PackageName -notmatch '^[A-Za-z_][A-Za-z0-9_]*(\.[A-Za-z_][A-Za-z0-9_]*)+$') { throw 'Invalid application package name.' }
if (!$Apk) { $Apk = Join-Path $PSScriptRoot 'build/kkai.apk' }
if (!$ToolchainDir) { $ToolchainDir = Join-Path (Split-Path $PSScriptRoot -Parent) 'android-toolchain' }
$Apk = (Resolve-Path -LiteralPath $Apk).Path
$ToolchainDir = (Resolve-Path -LiteralPath $ToolchainDir).Path
$sdk = Join-Path $ToolchainDir 'sdk'
$emulator = Join-Path $sdk 'emulator/emulator.exe'
$adb = Join-Path $sdk 'platform-tools/adb.exe'
$image = Join-Path $sdk 'system-images/android-35/default/x86_64/system.img'
foreach ($path in @($emulator, $adb, $image)) {
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw 'Emulator components missing. Run setup-toolchain.ps1 -WithEmulator.' }
}
if (!$SoftwareOnly) {
    & $emulator -accel-check
    if ($LASTEXITCODE -ne 0) { throw 'No usable Android Emulator hypervisor was detected. To try CPU emulation use -SoftwareOnly.' }
}

$adbPort = '5039'
$consolePort = '5582'
$serial = "emulator-$consolePort"
if (Get-NetTCPConnection -LocalPort ([int[]] @($adbPort, $consolePort, ([int] $consolePort + 1))) -State Listen -ErrorAction SilentlyContinue) {
    throw "The emulator's isolated ports ($adbPort, $consolePort, $([int] $consolePort + 1)) are already in use."
}
$runtime = Join-Path $ToolchainDir 'emulator-home'
$tempDir = Join-Path $runtime 'temp'
$avdName = 'kkai-smoke'
$avdHome = Join-Path $runtime 'avd'
$avd = Join-Path $avdHome "$avdName.avd"
$null = New-Item -ItemType Directory -Path $avd,$tempDir -Force
$iniPath = Join-Path $avdHome "$avdName.ini"
$configPath = Join-Path $avd 'config.ini'
[IO.File]::WriteAllLines($iniPath, @('avd.ini.encoding=UTF-8', "path=$avd", 'target=android-35'), [Text.UTF8Encoding]::new($false))
@'
AvdId=kkai-smoke
abi.type=x86_64
avd.ini.displayname=kkAI Smoke
disk.dataPartition.size=3G
hw.cpu.arch=x86_64
hw.cpu.ncore=2
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader
hw.lcd.density=320
hw.lcd.height=1600
hw.lcd.width=720
hw.ramSize=2048
image.sysdir.1=system-images/android-35/default/x86_64/
tag.id=default
tag.display=Default Android System Image
PlayStore.enabled=false
'@ | Set-Content -LiteralPath $configPath -Encoding ASCII

$environment = @{
    ANDROID_HOME = $sdk
    ANDROID_SDK_ROOT = $sdk
    ANDROID_USER_HOME = $runtime
    ANDROID_EMULATOR_HOME = $runtime
    ANDROID_AVD_HOME = $avdHome
    ANDROID_ADB_SERVER_PORT = $adbPort
    TEMP = $tempDir
    TMP = $tempDir
}
if ($SoftwareOnly) { $environment.ANDROID_I_WANT_MY_TCG = 'yes' }
$restore = @{}
foreach ($name in $environment.Keys) {
    $restore[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
    [Environment]::SetEnvironmentVariable($name, $environment[$name], 'Process')
}

$outLog = Join-Path $runtime 'emulator.out'
$errLog = Join-Path $runtime 'emulator.err'
$emulatorArgs = @('-avd', $avdName, '-port', $consolePort, '-no-boot-anim', '-no-snapshot', '-no-audio', '-no-metrics',
    '-gpu', $GpuMode, '-feature', '-Vulkan')
if (!$Visible) { $emulatorArgs += '-no-window' }
if ($SoftwareOnly) { $emulatorArgs += @('-accel', 'off') }

$emulatorProcess = $null
$adbStarted = $false
try {
    & $adb -P $adbPort start-server
    if ($LASTEXITCODE -ne 0) { throw 'Failed to start isolated adb server.' }
    $adbStarted = $true
    $options = @{
        FilePath = $emulator
        ArgumentList = $emulatorArgs
        RedirectStandardOutput = $outLog
        RedirectStandardError = $errLog
        PassThru = $true
    }
    if (!$Visible) { $options.WindowStyle = 'Hidden' }
    $emulatorProcess = Start-Process @options
    Write-Output "Waiting for Android to boot on $serial (emulator PID $($emulatorProcess.Id))."
    $deadline = [DateTime]::UtcNow.AddSeconds($BootTimeoutSeconds)
    $boot = $false
    while ([DateTime]::UtcNow -lt $deadline) {
        if ($emulatorProcess.HasExited) {
            Get-Content -LiteralPath $outLog,$errLog -Tail 30 -ErrorAction SilentlyContinue | Where-Object { $_ -notmatch 'adb.pubkey' }
            throw "Emulator exited before boot, code $($emulatorProcess.ExitCode). Logs: $outLog, $errLog"
        }
        $result = & $adb -P $adbPort -s $serial shell getprop sys.boot_completed 2>$null
        if ($LASTEXITCODE -eq 0 -and ($result -join '').Trim() -eq '1') { $boot = $true; break }
        Start-Sleep -Seconds 4
    }
    if (!$boot) { throw "Android did not finish boot within $BootTimeoutSeconds seconds. Logs: $outLog, $errLog" }
    $sdkLevel = & $adb -P $adbPort -s $serial shell getprop ro.build.version.sdk
    Write-Output "Android booted (API $sdkLevel)."
    & $adb -P $adbPort -s $serial install -r $Apk
    if ($LASTEXITCODE -ne 0) { throw 'APK installation failed.' }
    $launch = & $adb -P $adbPort -s $serial shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $PackageName
    $launch
    if ($LASTEXITCODE -ne 0 -or ($launch -join "`n") -notmatch '(?m)^Status: ok\s*$') { throw 'Launcher activity did not start.' }
    Start-Sleep -Seconds 2
    $activities = & $adb -P $adbPort -s $serial shell dumpsys activity activities
    $foreground = $activities | Where-Object { $_ -match 'topResumedActivity|mResumedActivity' -and $_ -match ([Regex]::Escape($PackageName) + '/') }
    if (!$foreground) { throw 'Launcher did not remain as the resumed activity.' }
    Write-Output "Resumed activity: $($foreground | Select-Object -First 1)"
} finally {
    if ($emulatorProcess -and !$emulatorProcess.HasExited) {
        if ($adbStarted) {
            $stop = Start-Process -FilePath $adb -ArgumentList @('-P', $adbPort, '-s', $serial, 'emu', 'kill') -WindowStyle Hidden -PassThru
            if (!$stop.WaitForExit(3000)) { Stop-Process -Id $stop.Id -ErrorAction SilentlyContinue }
        }
        if (!$emulatorProcess.WaitForExit(5000)) {
            & taskkill.exe /PID $emulatorProcess.Id /T /F 2>$null | Out-Null
        }
    }
    if ($adbStarted) { & $adb -P $adbPort kill-server 2>$null | Out-Null }
    foreach ($name in $restore.Keys) { [Environment]::SetEnvironmentVariable($name, $restore[$name], 'Process') }
}
