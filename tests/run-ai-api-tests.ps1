param(
    [Parameter(Mandatory = $true)][string]$JavaHome,
    [Parameter(Mandatory = $true)][string]$JsonJar,
    [Parameter(Mandatory = $true)][string]$OutputDir
)

$ErrorActionPreference = 'Stop'
$java = Join-Path $JavaHome 'bin/java.exe'
$javac = Join-Path $JavaHome 'bin/javac.exe'
$source = Join-Path $PSScriptRoot '../app/src/main/java/com/kkai/mobile/AiApi.java'
$reasoning = Join-Path $PSScriptRoot '../app/src/main/java/com/kkai/mobile/Reasoning.java'
$test = Join-Path $PSScriptRoot 'AiApiTest.java'
$testReasoning = Join-Path $PSScriptRoot 'ReasoningTest.java'

New-Item -ItemType Directory -Force $OutputDir | Out-Null
& $javac -encoding UTF-8 -classpath $JsonJar -d $OutputDir $source $reasoning (Join-Path $PSScriptRoot '../app/src/main/java/com/kkai/mobile/MemoryEngine.java') (Join-Path $PSScriptRoot '../app/src/main/java/com/kkai/mobile/Timeline.java') $test $testReasoning (Join-Path (Split-Path $source) 'MediaApi.java') (Join-Path $PSScriptRoot 'MediaApiTest.java') (Join-Path (Split-Path $source) 'Motion.java') (Join-Path $PSScriptRoot 'MotionTest.java') (Join-Path $PSScriptRoot 'TimelineTest.java')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
foreach($suite in 'MediaApiTest','TimelineTest','MotionTest'){
    & $java -classpath "$OutputDir;$JsonJar" "com.kkai.mobile.$suite"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}
& $java -classpath "$OutputDir;$JsonJar" com.kkai.mobile.AiApiTest
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -classpath "$OutputDir;$JsonJar" com.kkai.mobile.ReasoningTest
exit $LASTEXITCODE
