# Builds out\RetroWriter.jar with plain javac (JDK 21+). Usage: .\build.ps1 [-Run]
param([switch]$Run)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

$classes = 'out\classes'
if (Test-Path $classes) { Remove-Item -Recurse -Force $classes }
New-Item -ItemType Directory -Force $classes | Out-Null

$sources = Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName }
javac -encoding UTF-8 --release 21 -Xlint:all,-serial,-this-escape -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

jar --create --file out\RetroWriter.jar --main-class retrowriter.Main -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'jar failed' }
Write-Host 'Built out\RetroWriter.jar'

if ($Run) { java -jar out\RetroWriter.jar }
