[CmdletBinding()]
param(
    [Parameter(Mandatory)][string] $ApkPath,
    [Parameter(Mandatory)][string] $VersionCode,
    [Parameter(Mandatory)][string] $VersionName,
    [Parameter(Mandatory)][AllowEmptyString()][string] $Notes,
    [Parameter(Mandatory)][string] $OutputDirectory
)

$ErrorActionPreference = 'Stop'
$numericVersion = [long]0
if ($VersionCode -cnotmatch '\A[1-9][0-9]{0,18}\z' -or -not [long]::TryParse(
    $VersionCode, [System.Globalization.NumberStyles]::None,
    [System.Globalization.CultureInfo]::InvariantCulture, [ref]$numericVersion)) {
    throw 'VersionCode must be a positive whole number that matches the APK.'
}
$VersionName = $VersionName.Trim()
if ($VersionName.Length -lt 1 -or $VersionName.Length -gt 100 -or $VersionName -match '[\x00-\x1F\x7F]') {
    throw 'VersionName must be 1 to 100 characters without control characters.'
}
if ($Notes.Length -gt 16000) { throw 'Notes must be at most 16000 characters.' }

$source = Get-Item -LiteralPath $ApkPath
if ($source -isnot [System.IO.FileInfo] -or $source.Name -cnotmatch '\A[A-Za-z0-9][A-Za-z0-9._-]{0,115}\.apk\z') {
    throw 'Provide an APK with an ASCII filename such as kkai-2.apk.'
}
if ($source.Length -lt 1 -or $source.Length -gt 256MB) { throw 'APK size must be between 1 byte and 256 MiB.' }

$destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputDirectory)
[void][System.IO.Directory]::CreateDirectory($destination)
$apk = Join-Path $destination $source.Name
$manifest = Join-Path $destination 'latest.json'
$token = [guid]::NewGuid().ToString('N')
$apkTemp = Join-Path $destination ('.kkai-apk-' + $token + '.part')
$manifestTemp = Join-Path $destination ('.kkai-manifest-' + $token + '.part')

try {
    [System.IO.File]::Copy($source.FullName, $apkTemp)
    $copy = Get-Item -LiteralPath $apkTemp
    if ($copy.Length -lt 1 -or $copy.Length -gt 256MB) { throw 'Copied APK size is outside the accepted range.' }
    $sha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $apkTemp).Hash.ToLowerInvariant()
    if ([System.IO.File]::Exists($apk)) {
        $publishedSha = (Get-FileHash -Algorithm SHA256 -LiteralPath $apk).Hash.ToLowerInvariant()
        if ($publishedSha -cne $sha256) { throw 'That APK filename already has different content. Use a new versioned filename.' }
    } else {
        [System.IO.File]::Move($apkTemp, $apk)
    }

    $body = [ordered]@{
        versionCode = $numericVersion
        versionName = $VersionName
        notes = $Notes
        apkUrl = $source.Name
        apkFileName = $source.Name
        sha256 = $sha256
    } | ConvertTo-Json
    $utf8 = [System.Text.UTF8Encoding]::new($false, $true)
    if ($utf8.GetByteCount($body) -gt 128KB) { throw 'The UTF-8 manifest exceeds 128 KiB.' }
    [System.IO.File]::WriteAllText($manifestTemp, $body + "`n", $utf8)
    if ([System.IO.File]::Exists($manifest)) {
        [System.IO.File]::Replace($manifestTemp, $manifest, [NullString]::Value)
    } else {
        [System.IO.File]::Move($manifestTemp, $manifest)
    }
    Get-Item -LiteralPath $manifest, $apk
} finally {
    foreach ($part in @($apkTemp, $manifestTemp)) {
        if ([System.IO.File]::Exists($part)) { [System.IO.File]::Delete($part) }
    }
}
