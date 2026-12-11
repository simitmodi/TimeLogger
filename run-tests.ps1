$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $root

$junitJar = Join-Path $root "out\test-lib\junit-platform-console-standalone-1.11.4.jar"
if (-not (Test-Path $junitJar)) {
    throw "JUnit console jar not found at $junitJar"
}

$mainOut = Join-Path $root "out\classes"
$testOut = Join-Path $root "out\test-classes"

if (Test-Path $testOut) { Remove-Item -Recurse -Force $testOut }
New-Item -ItemType Directory -Path $mainOut -Force | Out-Null
New-Item -ItemType Directory -Path $testOut -Force | Out-Null

$mainFiles = Get-ChildItem -Path (Join-Path $root "src\main\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -d $mainOut $mainFiles
if ($LASTEXITCODE -ne 0) { throw "Main compilation failed" }

$testFiles = Get-ChildItem -Path (Join-Path $root "src\test\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac -cp "$mainOut;$junitJar" -d $testOut $testFiles
if ($LASTEXITCODE -ne 0) { throw "Test compilation failed" }

java -jar $junitJar execute --class-path "$mainOut;$testOut" --scan-class-path
if ($LASTEXITCODE -ne 0) { throw "Tests failed" }
