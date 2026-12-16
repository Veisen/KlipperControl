param(
    [ValidateSet("all", "x86_64", "aarch64", "package-only")]
    [string]$Arch = "all"
)

$ErrorActionPreference = "Stop"

$HarnessDir = $PSScriptRoot
$WebDir = Split-Path -Parent $HarnessDir
$NativeDir = Join-Path $WebDir "native"
$WorkBase = Join-Path $WebDir ".orcacore-work"
$DistDir = Join-Path $NativeDir "release-upload"

New-Item -ItemType Directory -Force -Path $NativeDir, $WorkBase, $DistDir | Out-Null

function Build-Arch {
    param(
        [string]$TargetArch,
        [string]$DockerPlatform
    )
    $WorkDir = Join-Path $WorkBase $TargetArch
    New-Item -ItemType Directory -Force -Path $WorkDir | Out-Null
    $Tag = "klippercontrol-orcacore-builder:$TargetArch"

    Write-Host ">>> Building Docker builder image ($DockerPlatform)..."
    docker build --platform $DockerPlatform -t $Tag -f (Join-Path $HarnessDir "Dockerfile.builder") $HarnessDir
    if ($LASTEXITCODE -ne 0) { throw "docker build failed for $TargetArch" }

    Write-Host ">>> Building liborcacore.so for $TargetArch..."
    docker run --rm --platform $DockerPlatform `
        -v "${WorkDir}:/work" `
        -v "${NativeDir}:/out" `
        -v "${HarnessDir}:/harness:ro" `
        $Tag `
        bash /harness/build-orcacore-linux.sh
    if ($LASTEXITCODE -ne 0) { throw "orcacore build failed for $TargetArch" }
}

if ($Arch -eq "all" -or $Arch -eq "x86_64") {
    Build-Arch -TargetArch "x86_64" -DockerPlatform "linux/amd64"
}
if ($Arch -eq "all" -or $Arch -eq "aarch64") {
    Build-Arch -TargetArch "aarch64" -DockerPlatform "linux/arm64"
}

Write-Host ">>> Staging direct-upload files for GitHub Release 'orcacore-native'..."
$x64So = Join-Path $NativeDir "linux-x86_64\liborcacore.so"
$arm64So = Join-Path $NativeDir "linux-aarch64\liborcacore.so"
$resZip = Join-Path $NativeDir "assets\resources.zip"
$layoutJson = Join-Path $NativeDir "assets\settings_layout.json"

if (Test-Path $x64So) { Copy-Item $x64So (Join-Path $DistDir "liborcacore-linux-x86_64.so") -Force }
if (Test-Path $arm64So) { Copy-Item $arm64So (Join-Path $DistDir "liborcacore-linux-aarch64.so") -Force }
if (Test-Path $resZip) { Copy-Item $resZip (Join-Path $DistDir "resources.zip") -Force }
if (Test-Path $layoutJson) { Copy-Item $layoutJson (Join-Path $DistDir "settings_layout.json") -Force }

Write-Host ""
Write-Host "Ready in: $DistDir"
Get-ChildItem $DistDir | Select-Object Name, @{Name="MB";Expression={[math]::Round($_.Length / 1MB, 1)}}
Write-Host ""
Write-Host "Upload these files to GitHub Release tag 'orcacore-native' so GitHub Actions skips C++ compilation!"
