param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]] $GradleArgs = @('build')
)

$previousJavaOptions = $env:JAVA_TOOL_OPTIONS
$socketDirectory = Join-Path ([System.IO.Path]::GetTempPath()) 'srps-build-tcp-only'
if (Test-Path -LiteralPath $socketDirectory) {
    $socketDirectory += '-' + [guid]::NewGuid().ToString('N')
}
$env:JAVA_TOOL_OPTIONS = "$previousJavaOptions -Djdk.net.unixdomain.tmpdir=`"$socketDirectory`""
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat @GradleArgs
    $result = $LASTEXITCODE
} finally {
    Pop-Location
    $env:JAVA_TOOL_OPTIONS = $previousJavaOptions
}
exit $result
