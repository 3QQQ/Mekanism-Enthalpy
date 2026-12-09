param([string]$QaName)

if ($QaName -notmatch '^[A-Za-z0-9_-]+$') { throw 'Supply a QA run name before the Gradle arguments.' }
$gradleArguments = $args

$projectRoot = Split-Path -Parent $PSScriptRoot
$stateDir = Join-Path $projectRoot "run/qa-gradle-state/$QaName"
Push-Location -LiteralPath $projectRoot
try {
    & (Join-Path $projectRoot 'gradlew.bat') '--project-cache-dir' $stateDir @gradleArguments
    $result = $LASTEXITCODE
} finally {
    Pop-Location
}
exit $result
