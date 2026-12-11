[CmdletBinding()]
param(
    [string] $OutputApk,
    [string] $AndroidSdk,
    [string] $JavaHome,
    [string] $KeyStore = $env:KKAI_KEYSTORE,
    [string] $KeyAlias = $env:KKAI_KEY_ALIAS,
    [string] $LocalSigningDir
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

function Invoke-Tool {
    param([string] $Path, [string[]] $ToolArguments)
    & $Path @ToolArguments
    if ($LASTEXITCODE -ne 0) {
        throw ("{0} exited with code {1}." -f (Split-Path $Path -Leaf), $LASTEXITCODE)
    }
}

function First-Path {
    param([string[]] $Paths, [string] $RequiredChild)
    foreach ($path in $Paths) {
        if ($path -and (Test-Path -LiteralPath (Join-Path $path $RequiredChild) -PathType Leaf)) {
            return (Resolve-Path -LiteralPath $path).Path
        }
    }
    return $null
}

function Full-Path {
    param([string] $Path)
    return $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Path)
}

$toolchain = Join-Path (Split-Path $PSScriptRoot -Parent) 'android-toolchain'
if (!$AndroidSdk) {
    $AndroidSdk = First-Path @((Join-Path $toolchain 'sdk'), $env:ANDROID_HOME, $env:ANDROID_SDK_ROOT) 'platforms/android-35/android.jar'
}
if (!$JavaHome) {
    $JavaHome = First-Path @((Join-Path $toolchain 'jdk'), $env:JAVA_HOME) 'bin/javac.exe'
}
if (!$AndroidSdk -or !$JavaHome) {
    throw 'Android SDK 35 or the JDK is missing. Run setup-toolchain.ps1 or supply -AndroidSdk and -JavaHome.'
}
$AndroidSdk = Full-Path $AndroidSdk
$JavaHome = Full-Path $JavaHome
$tools = Join-Path $AndroidSdk 'build-tools/35.0.0'
$platform = Join-Path $AndroidSdk 'platforms/android-35/android.jar'
$aapt = Join-Path $tools 'aapt.exe'
$aapt2 = Join-Path $tools 'aapt2.exe'
$zipalign = Join-Path $tools 'zipalign.exe'
$d8 = Join-Path $tools 'lib/d8.jar'
$apksigner = Join-Path $tools 'lib/apksigner.jar'
$java = Join-Path $JavaHome 'bin/java.exe'
$javac = Join-Path $JavaHome 'bin/javac.exe'
$jar = Join-Path $JavaHome 'bin/jar.exe'
$keytool = Join-Path $JavaHome 'bin/keytool.exe'
foreach ($path in @($platform, $aapt, $aapt2, $zipalign, $d8, $apksigner, $java, $javac, $jar, $keytool)) {
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw "Required tool file not found: $path" }
}

$source = Join-Path $PSScriptRoot 'app/src/main'
$manifest = Join-Path $source 'AndroidManifest.xml'
$resource = Join-Path $source 'res'
$assets = Join-Path $source 'assets'
$javaSources = @(Get-ChildItem -LiteralPath (Join-Path $source 'java') -Filter '*.java' -File -Recurse | Sort-Object FullName)
if ($javaSources.Count -eq 0) { throw 'No Java sources found in app/src/main/java.' }
[xml] $xml = Get-Content -LiteralPath $manifest -Encoding UTF8 -Raw
$sdkNode = $xml.DocumentElement.SelectSingleNode('./uses-sdk')
if (!$sdkNode) { throw 'AndroidManifest.xml must declare uses-sdk.' }
$minSdk = $sdkNode.GetAttribute('minSdkVersion', 'http://schemas.android.com/apk/res/android')
if ($minSdk -notmatch '^\d+$') { throw 'AndroidManifest.xml must declare a numeric minSdkVersion.' }

$buildDir = Join-Path $PSScriptRoot 'build'
$stage = Join-Path $buildDir ('stage-' + [Guid]::NewGuid().ToString('N'))
$generated = Join-Path $stage 'generated'
$classes = Join-Path $stage 'classes'
$dex = Join-Path $stage 'dex'
foreach ($path in @($generated, $classes, $dex)) {
    $null = New-Item -ItemType Directory -Path $path -Force
}
if (!$OutputApk) { $OutputApk = Join-Path $buildDir 'kkai.apk' }
$OutputApk = Full-Path $OutputApk
if ([IO.Path]::GetExtension($OutputApk) -ne '.apk') { throw 'Output path must end in .apk.' }
$aligned = Join-Path $stage 'aligned.apk'
$unsigned = Join-Path $stage 'unsigned.apk'
$signed = Join-Path $stage 'signed.apk'
$compiled = Join-Path $stage 'compiled.zip'
$classesJar = Join-Path $stage 'classes.jar'

$linkArgs = @('link', '-I', $platform, '--manifest', $manifest, '--java', $generated, '-o', $unsigned)
if ((Test-Path -LiteralPath $resource -PathType Container) -and @(Get-ChildItem -LiteralPath $resource -File -Recurse).Count -gt 0) {
    Invoke-Tool $aapt2 @('compile', '--dir', $resource, '-o', $compiled)
    $linkArgs += $compiled
}
if (Test-Path -LiteralPath $assets -PathType Container) { $linkArgs += @('-A', $assets) }
Invoke-Tool $aapt2 $linkArgs

$allSources = $javaSources + @(Get-ChildItem -LiteralPath $generated -Filter '*.java' -File -Recurse)
function Javac-Arg {
    param([string] $Argument)
    return ('"' + $Argument.Replace('\', '/').Replace('"', '\"') + '"')
}
$argPath = Join-Path $stage 'javac.args'
$argLines = @('-encoding', 'UTF-8', '--release', '8', '-Xlint:-options', '-classpath', (Javac-Arg $platform), '-d', (Javac-Arg $classes))
$argLines += $allSources | ForEach-Object { Javac-Arg $_.FullName }
[IO.File]::WriteAllLines($argPath, [string[]] $argLines, [Text.UTF8Encoding]::new($false))
Invoke-Tool $javac @("-J-Dfile.encoding=UTF-8", "@$argPath")
Invoke-Tool $jar @('--create', '--file', $classesJar, '-C', $classes, '.')
Invoke-Tool $java @('-cp', $d8, 'com.android.tools.r8.D8', '--release', '--min-api', $minSdk, '--lib', $platform, '--output', $dex, $classesJar)

$dexFiles = @(Get-ChildItem -LiteralPath $dex -Filter 'classes*.dex' -File | Sort-Object Name)
if ($dexFiles.Count -eq 0) { throw 'D8 did not produce classes.dex.' }
Push-Location -LiteralPath $dex
try { Invoke-Tool $aapt (@('add', $unsigned) + $dexFiles.Name) }
finally { Pop-Location }
Invoke-Tool $zipalign @('-f', '-P', '16', '4', $unsigned, $aligned)

$storeEnv = 'KKAI_SIGN_STORE_PASSWORD'
$keyEnv = 'KKAI_SIGN_KEY_PASSWORD'
$priorStore = [Environment]::GetEnvironmentVariable($storeEnv, 'Process')
$priorKey = [Environment]::GetEnvironmentVariable($keyEnv, 'Process')
try {
    if ($KeyStore) {
        $KeyStore = Full-Path $KeyStore
        if (!$KeyAlias -or !$env:KKAI_STORE_PASSWORD) {
            throw 'For an external keystore, specify -KeyAlias (or KKAI_KEY_ALIAS) and KKAI_STORE_PASSWORD.'
        }
        if (!(Test-Path -LiteralPath $KeyStore -PathType Leaf)) { throw 'External keystore does not exist.' }
        if ($KeyStore.Equals($OutputApk, [StringComparison]::OrdinalIgnoreCase)) { throw 'OutputApk must not be the keystore.' }
        [Environment]::SetEnvironmentVariable($storeEnv, $env:KKAI_STORE_PASSWORD, 'Process')
        [Environment]::SetEnvironmentVariable($keyEnv, $(if ($env:KKAI_KEY_PASSWORD) { $env:KKAI_KEY_PASSWORD } else { $env:KKAI_STORE_PASSWORD }), 'Process')
    } else {
        if ($KeyAlias) { throw 'KeyAlias requires an external keystore.' }
        $KeyAlias = 'kkai-local'
        if (!$LocalSigningDir) { $LocalSigningDir = Join-Path (Split-Path $PSScriptRoot -Parent) 'kkai-signing' }
        $LocalSigningDir = Full-Path $LocalSigningDir
        $KeyStore = Join-Path $LocalSigningDir 'kkai-local.p12'
        $passwordFile = Join-Path $LocalSigningDir 'kkai-local.password'
        $newSigningDir = !(Test-Path -LiteralPath $LocalSigningDir -PathType Container)
        $null = New-Item -ItemType Directory -Path $LocalSigningDir -Force
        if ($newSigningDir) {
            $acl = Get-Acl -LiteralPath $LocalSigningDir
            $acl.SetAccessRuleProtection($true, $false)
            $owner = [Security.Principal.WindowsIdentity]::GetCurrent().User
            $rights = [Security.AccessControl.FileSystemRights]::FullControl
            $inheritance = [Security.AccessControl.InheritanceFlags]::ContainerInherit -bor [Security.AccessControl.InheritanceFlags]::ObjectInherit
            $rule = [Security.AccessControl.FileSystemAccessRule]::new($owner, $rights, $inheritance,
                [Security.AccessControl.PropagationFlags]::None, [Security.AccessControl.AccessControlType]::Allow)
            $acl.SetAccessRule($rule)
            Set-Acl -LiteralPath $LocalSigningDir -AclObject $acl
        }
        $lockFile = Join-Path $LocalSigningDir 'signing.lock'
        $lock = [IO.File]::Open($lockFile, [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None)
        try {
            if (!(Test-Path -LiteralPath $passwordFile -PathType Leaf)) {
                if (Test-Path -LiteralPath $KeyStore) { throw 'Local keystore password file is missing. Restore it from your backup.' }
                $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
                try {
                    $random = New-Object byte[] 32
                    $rng.GetBytes($random)
                    [IO.File]::WriteAllText($passwordFile, [Convert]::ToBase64String($random), [Text.UTF8Encoding]::new($false))
                } finally { $rng.Dispose() }
            }
            $password = [IO.File]::ReadAllText($passwordFile).Trim()
            if ($password.Length -lt 6) { throw 'The local keystore password file is invalid.' }
            [Environment]::SetEnvironmentVariable($storeEnv, $password, 'Process')
            [Environment]::SetEnvironmentVariable($keyEnv, $password, 'Process')
            if (!(Test-Path -LiteralPath $KeyStore -PathType Leaf)) {
                $newKey = Join-Path $LocalSigningDir ("new-" + [Guid]::NewGuid().ToString('N') + '.p12')
                Invoke-Tool $keytool @('-genkeypair', '-keystore', $newKey, '-storetype', 'PKCS12',
                    '-storepass:env', $storeEnv, '-alias', $KeyAlias, '-keyalg', 'RSA', '-keysize', '3072',
                    '-validity', '10000', '-dname', 'CN=kkAI APK Signing', '-noprompt')
                Move-Item -LiteralPath $newKey -Destination $KeyStore
            }
        } finally { $lock.Dispose() }
    }

    Invoke-Tool $java @('-jar', $apksigner, 'sign', '--ks', $KeyStore, '--ks-key-alias', $KeyAlias,
        '--ks-pass', "env:$storeEnv", '--key-pass', "env:$keyEnv", '--out', $signed, $aligned)
} finally {
    [Environment]::SetEnvironmentVariable($storeEnv, $priorStore, 'Process')
    [Environment]::SetEnvironmentVariable($keyEnv, $priorKey, 'Process')
}

Invoke-Tool $zipalign @('-c', '-P', '16', '4', $signed)
Invoke-Tool $java @('-jar', $apksigner, 'verify', '--verbose', '--print-certs', $signed)
$null = New-Item -ItemType Directory -Path (Split-Path $OutputApk -Parent) -Force
Copy-Item -LiteralPath $signed -Destination $OutputApk -Force
Write-Output "APK: $OutputApk"
