param(
    [switch]$PackageApp
)

$ErrorActionPreference = "Stop"
$pcRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$srcDir = Join-Path $pcRoot "src"
$outDir = Join-Path $pcRoot "out\production\HybridFileXfer-PC"
$jarDir = Join-Path $pcRoot "out\artifacts\HybridFileXfer_jar"

$annJar = Get-ChildItem -Recurse -ErrorAction SilentlyContinue "$env:USERPROFILE\.gradle\caches\modules-2\files-2.1\org.jetbrains" -Filter "annotations-*.jar" | Select-Object -First 1 -ExpandProperty FullName
if (-not $annJar) {
    $annJar = Get-ChildItem -Recurse -ErrorAction SilentlyContinue "$env:USERPROFILE\.gradle\caches" -Filter "annotations-*.jar" | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $annJar) {
    throw "Could not find JetBrains annotations jar in Gradle cache."
}

if (Test-Path $outDir) {
    Remove-Item -Recurse -Force $outDir
}
New-Item -ItemType Directory -Force -Path $outDir, $jarDir | Out-Null

$javaFiles = Get-ChildItem -Recurse -Filter *.java $srcDir | ForEach-Object { $_.FullName }
& javac --release 8 -encoding UTF-8 -cp $annJar -d $outDir $javaFiles
if ($LASTEXITCODE -ne 0) {
    throw "javac failed with exit code $LASTEXITCODE"
}

Copy-Item (Join-Path $srcDir "messages_*.properties") $outDir -Force
if (Test-Path (Join-Path $srcDir "assets")) {
    Copy-Item (Join-Path $srcDir "assets") (Join-Path $outDir "assets") -Recurse -Force
}

$jarPath = Join-Path $jarDir "HybridFileXfer.jar"
$manifestPath = Join-Path $srcDir "META-INF\MANIFEST.MF"
& jar cfm $jarPath $manifestPath -C $outDir .
if ($LASTEXITCODE -ne 0) {
    throw "jar failed with exit code $LASTEXITCODE"
}

Copy-Item $jarPath (Join-Path $pcRoot "HybridFileXfer.jar") -Force
Write-Host "Built: $jarPath and $(Join-Path $pcRoot 'HybridFileXfer.jar')"

if ($PackageApp) {
    $distDir = Join-Path $pcRoot "dist"
    $stageDir = Join-Path $pcRoot "out\jpackage-input"
    if (Test-Path $stageDir) { Remove-Item -Recurse -Force $stageDir }
    if (Test-Path $distDir) { Remove-Item -Recurse -Force $distDir }
    New-Item -ItemType Directory -Force -Path $stageDir, $distDir | Out-Null
    Copy-Item $jarPath $stageDir -Force

    & jpackage --type app-image --name HybridFileXfer --input $stageDir --main-jar HybridFileXfer.jar --dest $distDir
    if ($LASTEXITCODE -ne 0) {
        throw "jpackage failed with exit code $LASTEXITCODE"
    }
    $appRoot = Join-Path $distDir "HybridFileXfer"
    if (Test-Path (Join-Path $pcRoot "adb")) {
        Copy-Item (Join-Path $pcRoot "adb") (Join-Path $appRoot "adb") -Recurse -Force
    }
    Write-Host "Packaged standalone app image at: $appRoot"
}
