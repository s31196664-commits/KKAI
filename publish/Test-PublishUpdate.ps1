[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$stage = Join-Path $PSScriptRoot ('test-publish-' + [guid]::NewGuid().ToString('N'))
$actualStage = [System.IO.Path]::GetFullPath($stage)
$parent = [System.IO.Path]::GetFullPath($PSScriptRoot)
if ([System.IO.Path]::GetDirectoryName($actualStage) -ne $parent) { throw 'Invalid test directory' }
[void][System.IO.Directory]::CreateDirectory($actualStage)
try {
    $apk = Join-Path $actualStage 'kkai-2.apk'
    [System.IO.File]::WriteAllBytes($apk, [byte[]](97, 98, 99))
    $out = Join-Path $actualStage 'static'
    $script = Join-Path $PSScriptRoot 'New-UpdateManifest.ps1'
    $notes = ([char]0x4FEE).ToString() + ([char]0x590D).ToString() + "`n2.0"
    & $script -ApkPath $apk -VersionCode 2 -VersionName '2.0' -Notes $notes -OutputDirectory $out | Out-Null
    $manifestPath = Join-Path $out 'latest.json'
    $manifestBytes = [System.IO.File]::ReadAllBytes($manifestPath)
    if ($manifestBytes[0] -ne 123) { throw 'latest.json must start with { and not include a UTF-8 BOM' }
    $manifest = [System.Text.Encoding]::UTF8.GetString($manifestBytes) | ConvertFrom-Json
    if ($manifest.versionCode -ne 2 -or $manifest.versionCode -is [string] -or $manifest.versionName -cne '2.0') {
        throw 'Wrong release version'
    }
    if ($manifest.notes -cne $notes) { throw 'Chinese notes and line breaks must round-trip' }
    if ($manifest.apkUrl -cne 'kkai-2.apk' -or $manifest.apkFileName -cne 'kkai-2.apk') { throw 'Wrong update path' }
    if ($manifest.sha256 -cne 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad') {
        throw 'Wrong APK hash'
    }
    if ([System.IO.File]::ReadAllText((Join-Path $out 'kkai-2.apk')) -cne 'abc') { throw 'APK changed when copied' }

    & $script -ApkPath $apk -VersionCode 2 -VersionName '2.0' -Notes 'new notes' -OutputDirectory $out | Out-Null
    if (([System.IO.File]::ReadAllText($manifestPath) | ConvertFrom-Json).notes -cne 'new notes') {
        throw 'Existing manifest was not replaced'
    }

    [System.IO.File]::WriteAllBytes($apk, [byte[]](97, 98, 100))
    $rejected = $false
    try {
        & $script -ApkPath $apk -VersionCode 3 -VersionName '3.0' -Notes 'different APK' -OutputDirectory $out | Out-Null
    } catch { $rejected = $true }
    if (-not $rejected -or [System.IO.File]::ReadAllText((Join-Path $out 'kkai-2.apk')) -cne 'abc') {
        throw 'Script let a published APK filename change its content'
    }

    'Test-PublishUpdate: verified output, UTF-8, digest, repeat publication, and immutable APK bytes'
} finally {
    Remove-Item -LiteralPath $actualStage -Recurse -Force
}
