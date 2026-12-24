#Requires -Version 5.1
<#
.SYNOPSIS
    Empacota o NexusMod como executavel unico do Windows (x64).

.DESCRIPTION
    Executa o build Maven, gera o runtime Java minimo com jlink (JDK do
    Windows), monta a pasta do aplicativo (bin, lib, plugins, runtime e
    NexusMod.cmd) e compacta tudo num .exe SFX (7zsfxmm) que se extrai em
    %LOCALAPPDATA%\NexusMod\app e executa a aplicacao.

.PARAMETER SkipBuild
    Reaproveita dist/target/NexusMod-app sem rodar o Maven.

.PARAMETER Version
    Versao do pacote (padrao: NEXUSMOD_VERSION ou a versao do pom.xml).

.PARAMETER SfxModule
    Caminho para o 7zsd.sfx (padrao: SFX_MODULE ou download na primeira execucao).

.PARAMETER JavaHome
    JDK 25 usado pelo jlink (padrao: JAVA_HOME).

.EXAMPLE
    .\dist\pack-windows.ps1

.EXAMPLE
    .\dist\pack-windows.ps1 -SkipBuild
#>
[CmdletBinding()]
param(
    [switch]$SkipBuild,
    [string]$Version = $env:NEXUSMOD_VERSION,
    [string]$SfxModule = $env:SFX_MODULE,
    [string]$JavaHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$ScriptDir = $PSScriptRoot
$RepoRoot = Split-Path -Parent $ScriptDir
$AppHome = Join-Path $ScriptDir 'target\NexusMod-app'
$OutDir = Join-Path $ScriptDir 'target\windows'
$Stage = Join-Path $OutDir 'NexusMod-win'
$CacheDir = Join-Path $OutDir 'cache'

$SevenZipUrl = 'https://www.7-zip.org/a/7zr.exe'
$SfxUrl = 'https://github.com/chrislake/7zsfxmm/releases/download/1.7.1.3901/7zsd_171_3901.7z'

# Mesmos modulos usados no AppImage (Swing, SQLite, HTTP) e extras de
# TLS/locale/zip que bibliotecas costumam carregar por reflexao.
$Modules = @(
    'java.base', 'java.compiler', 'java.desktop', 'java.logging', 'java.management', 'java.naming',
    'java.net.http', 'java.prefs', 'java.security.jgss', 'java.security.sasl', 'java.sql', 'java.xml',
    'jdk.charsets', 'jdk.crypto.ec', 'jdk.httpserver', 'jdk.localedata', 'jdk.management',
    'jdk.naming.dns', 'jdk.unsupported', 'jdk.zipfs'
) -join ','

function Resolve-SevenZip {
    $cmd = Get-Command '7z.exe' -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    foreach ($dir in @($env:ProgramFiles, ${env:ProgramFiles(x86)})) {
        if ($dir) {
            $candidate = Join-Path $dir '7-Zip\7z.exe'
            if (Test-Path $candidate) { return $candidate }
        }
    }
    $cached = Join-Path $CacheDir '7zr.exe'
    if (-not (Test-Path $cached)) {
        Write-Host '==> Baixando 7zr.exe...'
        New-Item -ItemType Directory -Force -Path $CacheDir | Out-Null
        Invoke-WebRequest -Uri $SevenZipUrl -OutFile $cached -UseBasicParsing
    }
    return $cached
}

function Resolve-JLink {
    if ($JavaHome) {
        $candidate = Join-Path $JavaHome.TrimEnd('\') 'bin\jlink.exe'
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command 'jlink.exe' -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    throw 'jlink.exe nao encontrado. Defina JAVA_HOME apontando para um JDK 25.'
}

if (-not $SkipBuild) {
    Write-Host '==> Compilando e montando NexusMod-app...'
    Push-Location $RepoRoot
    try {
        & mvn -B -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Build Maven falhou.' }
    }
    finally {
        Pop-Location
    }
}

if (-not (Test-Path (Join-Path $AppHome 'bin')) -or -not (Test-Path (Join-Path $AppHome 'lib'))) {
    throw "Aplicacao nao encontrada em $AppHome. Execute o build sem -SkipBuild."
}

$JLink = Resolve-JLink

if (-not $Version) {
    [xml]$pom = Get-Content (Join-Path $RepoRoot 'pom.xml')
    $Version = $pom.project.version
}
if (-not $Version) { $Version = '0.0.1' }

Write-Host "==> Preparando aplicativo em $Stage..."
if (Test-Path $Stage) { Remove-Item -Recurse -Force $Stage }
New-Item -ItemType Directory -Force -Path $Stage | Out-Null

Write-Host '==> Gerando runtime Java do Windows (jlink)...'
& $JLink --add-modules $Modules --strip-debug --no-man-pages --no-header-files --compress=zip-6 --output (Join-Path $Stage 'runtime')
if ($LASTEXITCODE -ne 0) { throw 'jlink falhou.' }

Write-Host '==> Copiando aplicacao e plugins empacotados...'
Copy-Item -Recurse -Force (Join-Path $AppHome 'bin') (Join-Path $Stage 'bin')
Copy-Item -Recurse -Force (Join-Path $AppHome 'lib') (Join-Path $Stage 'lib')
$pluginsSource = Join-Path $AppHome 'plugins'
if (Test-Path $pluginsSource) {
    $pluginsTarget = Join-Path $Stage 'plugins'
    New-Item -ItemType Directory -Force -Path $pluginsTarget | Out-Null
    Get-ChildItem -Path $pluginsSource -Filter '*.jar' -File | Copy-Item -Destination $pluginsTarget
}
Copy-Item -Force (Join-Path $ScriptDir 'windows\NexusMod.cmd') (Join-Path $Stage 'NexusMod.cmd')

$SevenZip = Resolve-SevenZip

if (-not $SfxModule) {
    $SfxModule = Join-Path $CacheDir '7zsd.sfx'
    if (-not (Test-Path $SfxModule)) {
        Write-Host '==> Obtendo modulo SFX (7zsfxmm)...'
        New-Item -ItemType Directory -Force -Path $CacheDir | Out-Null
        $pkg = Join-Path $CacheDir '7zsd.7z'
        if (-not (Test-Path $pkg)) {
            Invoke-WebRequest -Uri $SfxUrl -OutFile $pkg -UseBasicParsing
        }
        $sfxExtract = Join-Path $CacheDir 'sfx'
        if (Test-Path $sfxExtract) { Remove-Item -Recurse -Force $sfxExtract }
        & $SevenZip x -y "-o$sfxExtract" $pkg | Out-Null
        if ($LASTEXITCODE -ne 0) { throw 'Falha ao extrair o modulo SFX.' }
        Copy-Item -Force (Join-Path $sfxExtract '7zsd.sfx') $SfxModule
    }
}
if (-not (Test-Path $SfxModule)) {
    throw "Modulo SFX nao encontrado em $SfxModule."
}

# 7zsd.sfx desta versao so descompacta LZMA, por isso -m0=lzma.
$payload = Join-Path $OutDir 'payload.7z'
if (Test-Path $payload) { Remove-Item -Force $payload }
Write-Host '==> Compactando aplicacao (7z)...'
Push-Location $Stage
try {
    & $SevenZip a -t7z -m0=lzma -mx=7 -md=32m $payload .
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao compactar o payload.' }
}
finally {
    Pop-Location
}

$configText = @(
    ';!@Install@!UTF-8!'
    'Title="NexusMod"'
    'ExtractTitle="NexusMod"'
    'ExtractDialogText="Preparando o NexusMod..."'
    'GUIMode="1"'
    'OverwriteMode="2"'
    'InstallPath="%LOCALAPPDATA%\\NexusMod\\app"'
    'RunProgram="hidcon:NexusMod.cmd"'
    ';!@InstallEnd@!'
) -join "`r`n"
$configFile = Join-Path $OutDir 'config.txt'
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($configFile, $configText + "`r`n", $utf8NoBom)

$output = Join-Path $OutDir ("NexusMod-{0}-x64.exe" -f $Version)
if (Test-Path $output) { Remove-Item -Force $output }
Write-Host "==> Gerando $output..."
$outStream = [System.IO.File]::Create($output)
try {
    foreach ($part in @($SfxModule, $configFile, $payload)) {
        $inStream = [System.IO.File]::OpenRead($part)
        try {
            $inStream.CopyTo($outStream)
        }
        finally {
            $inStream.Dispose()
        }
    }
}
finally {
    $outStream.Dispose()
}
Remove-Item -Force $payload, $configFile
Write-Host "Executavel gerado: $output"
