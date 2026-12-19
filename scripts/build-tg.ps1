[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$TuxGuitarHome,
    [Parameter(Mandatory)][string]$InputPath,
    [Parameter(Mandatory)][string]$ConfigPath,
    [Parameter(Mandatory)][string]$OutputPath,
    [string]$CompilerJar,
    [switch]$Preview,
    [switch]$Force
)
$ErrorActionPreference = 'Stop'
$tgRoot = (Resolve-Path -LiteralPath $TuxGuitarHome).Path
$inputFile = (Resolve-Path -LiteralPath $InputPath).Path
$configFile = (Resolve-Path -LiteralPath $ConfigPath).Path
$outputFile = [IO.Path]::GetFullPath($OutputPath)
$previewFile = $outputFile + '.preview.pdf'
foreach ($target in @($outputFile, ($outputFile + '.audit.tsv')) + $(if ($Preview) { @($previewFile) } else { @() })) {
    if ((Test-Path -LiteralPath $target) -and -not $Force) { throw "Output exists: $target. Use -Force only for an intended replacement." }
}
$javaFile = Join-Path $tgRoot 'jre\bin\java.exe'
if (-not (Test-Path -LiteralPath $javaFile)) { $javaFile = (Get-Command java -ErrorAction Stop).Source }
$jars = @(Get-ChildItem -LiteralPath (Join-Path $tgRoot 'lib') -Filter '*.jar')
$pluginFolder = Join-Path $tgRoot 'share\plugins'
if (Test-Path -LiteralPath $pluginFolder) { $jars += @(Get-ChildItem -LiteralPath $pluginFolder -Filter '*.jar') }
if (-not ($jars.Name -contains 'tuxguitar-lib.jar') -or -not ($jars.Name -contains 'tuxguitar-pdf.jar')) { throw 'Use a complete TuxGuitar 2.x distribution, including lib and share/plugins.' }
$classpath = ($jars.FullName -join [IO.Path]::PathSeparator)
$buildFolder = Join-Path ([IO.Path]::GetDirectoryName($outputFile)) '.screenshot-to-tg-build'
New-Item -ItemType Directory -Force -Path $buildFolder | Out-Null
$sourceFile = Join-Path $PSScriptRoot 'BuildTab.java'
if ($CompilerJar) {
    $ecjFile = (Resolve-Path -LiteralPath $CompilerJar).Path
    & $javaFile -jar $ecjFile -17 -encoding UTF-8 -cp $classpath -d $buildFolder $sourceFile
} else {
    $javacFile = (Get-Command javac -ErrorAction Stop).Source
    & $javacFile --release 17 -encoding UTF-8 -cp $classpath -d $buildFolder $sourceFile
}
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
$runArgs = @('-cp', ($buildFolder + [IO.Path]::PathSeparator + $classpath), 'BuildTab', $inputFile, $configFile, $outputFile)
if ($Preview) { $runArgs += $previewFile }
& $javaFile @runArgs
if ($LASTEXITCODE -ne 0) { throw 'TG generation or validation failed; inspect the reported measure.' }
Get-Item -LiteralPath $outputFile
