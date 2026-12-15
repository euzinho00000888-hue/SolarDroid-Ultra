# SolarDroid: compila o projeto para Windows. Roda no GitHub Actions (windows-latest).
# 1) instala o Solar2D e tenta gerar o .exe com o CoronaBuilder;
# 2) se não der, monta um pacote portátil (jogo + executor do Solar2D + Jogar.bat);
# 3) grava o resultado e o log em dist\ (o workflow guarda essa pasta).
$ErrorActionPreference = 'Continue'
$ProgressPreference = 'SilentlyContinue'

$root = (Get-Location).Path
$dist = Join-Path $env:RUNNER_TEMP 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$logFile = Join-Path $dist 'build-log.txt'

function Log([string]$m) {
    Write-Host $m
    Add-Content -Path $logFile -Value $m
}

function Finish([string]$mode, [string[]]$lines) {
    $text = @($mode) + $lines
    Set-Content -Path (Join-Path $dist 'RESULTADO.txt') -Value $text -Encoding UTF8
    Log "Resultado: $mode"
}

$name = ($env:GITHUB_REPOSITORY -split '/')[1]
$name = $name -replace '[^A-Za-z0-9_-]', ''
if (-not $name) { $name = 'Jogo' }
Log "Projeto: $name"

if (-not (Test-Path (Join-Path $root 'main.lua'))) {
    Log 'ERRO: main.lua nao esta na raiz do repositorio.'
    Finish 'erro' @('O repositório não tem main.lua na raiz.')
    exit 1
}

# ---------- cópia limpa do projeto (sem .git, workflow e dist) ----------
$stage = Join-Path $env:RUNNER_TEMP 'game'
New-Item -ItemType Directory -Force -Path $stage | Out-Null
robocopy $root $stage /E /XD .git .github .solardroid /NFL /NDL /NJH /NJS /NP | Out-Null
$global:LASTEXITCODE = 0

# ---------- instalar o Solar2D ----------
$repo = 'coronalabs/corona'
$tmp = Join-Path $env:RUNNER_TEMP 'solar2d'
New-Item -ItemType Directory -Force -Path $tmp | Out-Null

$tag = $env:SOLAR2D_TAG
if (-not $tag) { $tag = (gh release view --repo $repo --json tagName --jq '.tagName' 2>$null) }
Log "Versao do Solar2D: $tag"

$assetName = $null
if ($tag) {
    $assets = @(gh release view $tag --repo $repo --json assets --jq '.assets[].name' 2>$null)
    Log ('Arquivos da versao: ' + ($assets -join ', '))
    $assetName = $assets | Where-Object { $_ -like '*.msi' } | Select-Object -First 1
}

$installed = $false
if ($assetName) {
    gh release download $tag --repo $repo --pattern $assetName --dir $tmp --clobber 2>&1 | ForEach-Object { Log "$_" }
    $msi = Join-Path $tmp $assetName
    if (Test-Path $msi) {
        Log "Instalando $assetName ..."
        $p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', "`"$msi`"", '/qn', '/norestart') -Wait -PassThru
        Log "msiexec saiu com codigo $($p.ExitCode)"
        $installed = ($p.ExitCode -eq 0 -or $p.ExitCode -eq 3010)
    }
} else {
    Log 'Nao achei um instalador .msi do Solar2D nessa versao.'
}

function Find-Tool([string]$file) {
    $roots = @($env:ProgramFiles, ${env:ProgramFiles(x86)}, $env:LOCALAPPDATA) | Where-Object { $_ -and (Test-Path $_) }
    foreach ($r in $roots) {
        $dirs = Get-ChildItem -Path $r -Directory -ErrorAction SilentlyContinue | Where-Object { $_.Name -match 'Solar2D|Corona' }
        foreach ($d in $dirs) {
            $hit = Get-ChildItem -Path $d.FullName -Recurse -Filter $file -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($hit) { return $hit }
        }
    }
    return $null
}

$builder = Find-Tool 'CoronaBuilder.exe'
$shell = Find-Tool 'Corona.Shell.exe'
if ($builder) { Log "CoronaBuilder: $($builder.FullName)" } else { Log 'CoronaBuilder: nao achei' }
if ($shell) { Log "Corona.Shell: $($shell.FullName)" } else { Log 'Corona.Shell: nao achei' }

# ---------- tentativa 1: .exe de verdade ----------
$mode = ''
if ($builder) {
    $dst = Join-Path $env:RUNNER_TEMP 'win32-out'
    New-Item -ItemType Directory -Force -Path $dst | Out-Null
    $projFwd = $stage -replace '\\', '/'
    $dstFwd = $dst -replace '\\', '/'
    $luaFile = Join-Path $env:RUNNER_TEMP 'build_win32.lua'
    @"
return {
    appName = '$name',
    platform = 'win32',
    appVersion = '1.0',
    projectPath = '$projFwd',
    dstPath = '$dstFwd',
}
"@ | Set-Content -Path $luaFile -Encoding ASCII
    Log 'Rodando o CoronaBuilder (win32)...'
    $out = & $builder.FullName build --lua $luaFile 2>&1
    $out | ForEach-Object { Log "$_" }
    Log "CoronaBuilder saiu com codigo $LASTEXITCODE"
    $exes = @(Get-ChildItem -Path $dst -Recurse -Filter *.exe -ErrorAction SilentlyContinue)
    if ($exes.Count -gt 0) {
        Log ('Gerou: ' + (($exes | ForEach-Object { $_.FullName }) -join ', '))
        Compress-Archive -Path (Join-Path $dst '*') -DestinationPath (Join-Path $dist "$name-windows-exe.zip") -Force
        $mode = 'exe'
        Finish 'exe' @("Arquivo: $name-windows-exe.zip", 'Extraia e abra o .exe dentro da pasta.')
    } else {
        Log 'O CoronaBuilder nao gerou nenhum .exe. Vou montar o pacote portatil.'
        Write-Host '::warning::O CoronaBuilder nao gerou .exe; usando o pacote portatil.'
    }
}

# ---------- tentativa 2: pacote portátil ----------
if ($mode -eq '') {
    $bundle = Join-Path $env:RUNNER_TEMP "$name-portatil"
    New-Item -ItemType Directory -Force -Path (Join-Path $bundle 'game') | Out-Null
    Copy-Item -Path (Join-Path $stage '*') -Destination (Join-Path $bundle 'game') -Recurse -Force
    if ($shell) {
        $runtime = Join-Path $bundle 'runtime'
        New-Item -ItemType Directory -Force -Path $runtime | Out-Null
        Copy-Item -Path (Join-Path $shell.Directory.FullName '*') -Destination $runtime -Recurse -Force
        @(
            '@echo off',
            'cd /d "%~dp0game"',
            'start "" "%~dp0runtime\Corona.Shell.exe" "%~dp0game\main.lua"'
        ) | Set-Content -Path (Join-Path $bundle 'Jogar.bat') -Encoding ASCII
        $mode = 'portatil'
        Finish 'portatil' @(
            "Arquivo: $name-windows-portatil.zip",
            'Não saiu um .exe único, então vai o jogo junto com o executor do Solar2D.',
            'Extraia a pasta inteira e dê dois cliques em Jogar.bat.'
        )
    } else {
        @(
            '@echo off',
            'set SIM=%ProgramFiles(x86)%\Corona Labs\Corona\Corona Simulator.exe',
            'if not exist "%SIM%" set SIM=%ProgramFiles%\Solar2D\Solar2D Simulator.exe',
            'if not exist "%SIM%" (',
            '  echo Instale o Solar2D em https://solar2d.com',
            '  pause',
            '  exit /b 1',
            ')',
            'start "" "%SIM%" "%~dp0game\main.lua"'
        ) | Set-Content -Path (Join-Path $bundle 'Jogar.bat') -Encoding ASCII
        $mode = 'so-projeto'
        Write-Host '::warning::Nao consegui instalar o Solar2D no GitHub; so o projeto foi empacotado.'
        Finish 'so-projeto' @(
            "Arquivo: $name-windows-portatil.zip",
            'O GitHub não conseguiu instalar o Solar2D. O zip tem o projeto e um Jogar.bat que usa o Solar2D instalado no seu PC.',
            'Veja build-log.txt para o motivo.'
        )
    }
    Compress-Archive -Path (Join-Path $bundle '*') -DestinationPath (Join-Path $dist "$name-windows-portatil.zip") -Force
}

Log 'Fim.'
exit 0
