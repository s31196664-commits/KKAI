[CmdletBinding()]
param(
    [string] $JdkPath = (Join-Path $PSScriptRoot '../../android-toolchain/jdk'),
    [string] $AndroidJar = (Join-Path $PSScriptRoot '../../android-toolchain/sdk/platforms/android-35/android.jar'),
    [string] $HostJsonJar = (Join-Path $PSScriptRoot '../../kkai-api-test/android-json-test.jar')
)

$ErrorActionPreference = 'Stop'
$jdk = (Get-Item -LiteralPath $JdkPath).FullName
$android = (Get-Item -LiteralPath $AndroidJar).FullName
$json = (Get-Item -LiteralPath $HostJsonJar).FullName
$source = Join-Path $PSScriptRoot '../app/src/main/java/com/kkai/mobile'
$scratch = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot ('test-updates-' + [guid]::NewGuid().ToString('N'))))
if ([System.IO.Path]::GetDirectoryName($scratch) -ne [System.IO.Path]::GetFullPath($PSScriptRoot)) {
    throw 'Invalid test directory'
}
[void][System.IO.Directory]::CreateDirectory($scratch)
try {
    $compileArgs = @('-encoding', 'UTF-8', '--add-modules', 'jdk.httpserver', '-cp', $android, '-d', $scratch,
        (Join-Path $source 'Updates.java'), (Join-Path $source 'UpdateProvider.java'), (Join-Path $PSScriptRoot 'UpdateSmoke.java'))
    & (Join-Path $jdk 'bin/javac.exe') @compileArgs
    if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
    $classpath = @($scratch, $json, $android) -join [System.IO.Path]::PathSeparator
    & (Join-Path $jdk 'bin/java.exe') --add-modules jdk.httpserver -cp $classpath com.kkai.mobile.UpdateSmoke $scratch
    if ($LASTEXITCODE -ne 0) { throw 'Update smoke test failed.' }
} finally {
    Remove-Item -LiteralPath $scratch -Recurse -Force
}
