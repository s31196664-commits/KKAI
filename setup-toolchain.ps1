[CmdletBinding()]
param(
    [string] $ToolchainDir,
    [switch] $WithEmulator
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (!$ToolchainDir) { $ToolchainDir = Join-Path (Split-Path $PSScriptRoot -Parent) 'android-toolchain' }
$ToolchainDir = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($ToolchainDir)
$downloads = Join-Path $ToolchainDir 'downloads'
$null = New-Item -ItemType Directory -Path $downloads -Force

# JDK SHA-256: Microsoft OpenJDK download page. Android sizes and SHA-1:
# Google Android SDK repository2-3.xml and sys-img/android/sys-img2-3.xml.
$packages = @(
    @{
        Archive = 'microsoft-jdk.zip'; Target = 'jdk'; Marker = 'bin/javac.exe'
        Url = 'https://aka.ms/download-jdk/microsoft-jdk-21.0.13.1-1-windows-x64.zip'
        Size = 202060375; Algorithm = 'SHA256'; Hash = '206e1fff36e6651cf3317901f185b66e755b4a4cbac916260b3595444deb5452'
    },
    @{
        Archive = 'platform-35_r02.zip'; Target = 'sdk/platforms/android-35'; Marker = 'android.jar'
        Url = 'https://dl.google.com/android/repository/platform-35_r02.zip'
        Size = 64273788; Algorithm = 'SHA1'; Hash = '0bb560a90a7a2cbd0dd8348224d518b638fe7949'
    },
    @{
        Archive = 'build-tools_r35_windows.zip'; Target = 'sdk/build-tools/35.0.0'; Marker = 'lib/d8.jar'
        Url = 'https://dl.google.com/android/repository/build-tools_r35_windows.zip'
        Size = 59878107; Algorithm = 'SHA1'; Hash = 'af059bb67cf7786f45ee0db85e2d24985df1b4b6'
    },
    @{
        Archive = 'platform-tools_r37.0.3-win.zip'; Target = 'sdk/platform-tools'; Marker = 'adb.exe'
        Url = 'https://dl.google.com/android/repository/platform-tools_r37.0.3-win.zip'
        Size = 8188601; Algorithm = 'SHA1'; Hash = '7fea85bc18d0480bc81d3603952d666f49496e5a'
    }
)
if ($WithEmulator) {
    $packages += @(
        @{
            Archive = 'emulator-windows_x64-16982698.zip'; Target = 'sdk/emulator'; Marker = 'emulator.exe'
            Url = 'https://dl.google.com/android/repository/emulator-windows_x64-16982698.zip'
            Size = 451667809; Algorithm = 'SHA1'; Hash = '7c3653178d1c61e073b2c245ece357eda7dd4a03'
        },
        @{
            Archive = 'x86_64-35_r02.zip'; Target = 'sdk/system-images/android-35/default/x86_64'; Marker = 'system.img'
            Url = 'https://dl.google.com/android/repository/sys-img/android/x86_64-35_r02.zip'
            Size = 782404023; Algorithm = 'SHA1'; Hash = '2d857d170c0d1b827149565da34b3383e5306f7f'
        }
    )
}

function Test-Archive {
    param([string] $Path, [hashtable] $Package)
    return (Test-Path -LiteralPath $Path -PathType Leaf) -and
        ((Get-Item -LiteralPath $Path).Length -eq $Package.Size) -and
        ((Get-FileHash -LiteralPath $Path -Algorithm $Package.Algorithm).Hash -eq $Package.Hash)
}

foreach ($package in $packages) {
    $archive = Join-Path $downloads $package.Archive
    $destination = Join-Path $ToolchainDir $package.Target
    $stamp = Join-Path $destination ('.verified-' + $package.Hash)
    $marker = Join-Path $destination $package.Marker
    if ((Test-Path -LiteralPath $stamp) -and (Test-Path -LiteralPath $marker -PathType Leaf)) {
        Write-Output "Ready: $destination"
        continue
    }
    if (!(Test-Archive $archive $package)) {
        $partial = "$archive.part"
        curl.exe --fail --show-error --silent --location --proto '=https' --proto-redir '=https' --connect-timeout 30 --retry 2 --output $partial $package.Url
        if ($LASTEXITCODE -ne 0 -or !(Test-Archive $partial $package)) { throw "Download or checksum failed: $($package.Archive)" }
        Move-Item -LiteralPath $partial -Destination $archive -Force
    }
    $null = New-Item -ItemType Directory -Path $destination -Force
    tar.exe -xf $archive --strip-components 1 -C $destination
    if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $marker -PathType Leaf)) { throw "Extraction failed: $($package.Archive)" }
    [IO.File]::WriteAllText($stamp, $package.Hash)
    Write-Output "Ready: $destination"
}
