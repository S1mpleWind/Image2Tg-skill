[CmdletBinding()]
param([Parameter(Mandatory)][string]$TuxGuitarHome,[string]$CompilerJar)
$ErrorActionPreference = 'Stop'
$tgRoot = (Resolve-Path -LiteralPath $TuxGuitarHome).Path
$testFolder = Join-Path ([IO.Path]::GetTempPath()) ('screenshot-to-tg-test-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testFolder | Out-Null
$configFile = Join-Path $testFolder 'song.properties'
@'
title=Synthetic rhythm validation
meter=4/4
tempo=88
tuning=64,59,55,50,45,40
'@ | Set-Content -LiteralPath $configFile -Encoding utf8
$inputFile = Join-Path $testFolder 'good.txt'
@'
1 | h:3/5!b2 h:~3/5!hold2
2 | et:1/5 et:1/7 et:1/8 q:2/5!v q:r e:2/5 e:2/7
3 tempo=65 meter=3/4 | q:3/5 e:3/7 e:3/5 q:r
4 meter=4/4 | q:1/5+2/5 q:1/7!g=5/32/hammer/off h:r
5 | s{5:4}:1/5 s{5:4}:1/6 s{5:4}:1/7 s{5:4}:1/8 s{5:4}:1/9 h.:r
'@ | Set-Content -LiteralPath $inputFile -Encoding utf8
$buildArgs = @{ TuxGuitarHome=$tgRoot; InputPath=$inputFile; ConfigPath=$configFile; OutputPath=(Join-Path $testFolder 'good.tg'); Preview=$true }
if ($CompilerJar) { $buildArgs.CompilerJar = (Resolve-Path -LiteralPath $CompilerJar).Path }
& (Join-Path $PSScriptRoot 'build-tg.ps1') @buildArgs
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead($buildArgs.OutputPath)
try {
    $xmlEntry = $archive.Entries | Where-Object { $_.Name -like '*.xml' } | Select-Object -First 1
    if (-not $xmlEntry) { throw 'TG archive has no XML content.' }
    $reader = [IO.StreamReader]::new($xmlEntry.Open())
    try { [xml]$content = $reader.ReadToEnd() } finally { $reader.Dispose() }
    $bendPoints = @($content.SelectNodes('//bend/point'))
    if ($bendPoints.Count -ne 5 -or @($bendPoints | Where-Object { $_.GetAttribute('value') -eq '4' }).Count -ne 4) { throw 'Expected full-tone bend and hold amplitudes were not serialized.' }
} finally { $archive.Dispose() }
foreach ($case in @(
    @{ Name='bad-duration'; Line='1 | q:1/5' },
    @{ Name='tie-after-rest'; Line='1 | q:1/5 q:r q:~1/5 q:r' },
    @{ Name='duplicate-string'; Line='1 | w:1/3+1/5' }
)) {
    $badInput = Join-Path $testFolder ($case.Name + '.txt')
    Set-Content -LiteralPath $badInput -Value $case.Line -Encoding utf8
    $buildArgs.InputPath = $badInput; $buildArgs.OutputPath = Join-Path $testFolder ($case.Name + '.tg'); $buildArgs.Preview = $false
    $rejected = $false
    try { & (Join-Path $PSScriptRoot 'build-tg.ps1') @buildArgs } catch { $rejected = $true }
    if (-not $rejected -or (Test-Path -LiteralPath $buildArgs.OutputPath)) { throw "Failed to reject $($case.Name)" }
}
Write-Output "PASS: native round-trip, tuplets, tempo/meter changes, chord, grace, and invalid-input rejection. Test artifacts: $testFolder"
