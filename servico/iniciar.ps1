<#
Mantém a API no ar: liga, espera e liga de novo se ela cair. Quem chama é a tarefa "StockOnYou - API", criada por
instalar.ps1. Desligar a tarefa desliga a API junto.
#>
param(
    [Parameter(Mandatory)][string]$Java,
    # Onde estão rede.properties, email.properties e keycloak.properties
    [Parameter(Mandatory)][string]$Configuracao,
    [int]$Porta = 8080
)
$ErrorActionPreference = 'Stop'
$registro = Join-Path $PSScriptRoot 'servico.log'
function Write-Registro([string]$texto) {
    if ((Test-Path $registro) -and (Get-Item $registro).Length -gt 1MB) { Move-Item $registro "$registro.1" -Force }
    "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $texto" | Out-File $registro -Append -Encoding utf8
}
# Desligar a tarefa encerra só o conhost que abriu este script; o script percebe e encerra a API
$conhost = Get-Process -Id (Get-CimInstance Win32_Process -Filter "ProcessId=$PID").ParentProcessId
function Wait-Tarefa([int]$segundos) {
    if ($conhost.WaitForExit($segundos * 1000)) { Write-Registro 'Tarefa desligada.'; exit }
}
function Test-PortaOcupada { [bool](Get-NetTCPConnection -State Listen -LocalPort $Porta -ErrorAction SilentlyContinue) }

$argumentos = @(
    # Um só usuário por vez na maioria das horas: menos memória, sem perda sensível de velocidade
    '-Xmx400m', '-XX:+UseSerialGC', '-Dfile.encoding=UTF-8'
    '-jar', "`"$PSScriptRoot\api.jar`""
    "--server.port=$Porta"
    # O Docker ainda pode estar abrindo quando o Windows inicia: espera o banco por até 5 minutos
    '--spring.datasource.hikari.initialization-fail-timeout=300000'
    "`"--logging.file.name=$PSScriptRoot\api.log`""
    '--logging.threshold.console=off'
)
$avisou = $false
while ($true) {
    if (Test-PortaOcupada) {
        # Alguém ligou a API à mão, por exemplo pelo Maven
        if (-not $avisou) { Write-Registro "Porta $Porta ocupada; esperando ficar livre."; $avisou = $true }
        Wait-Tarefa 15
        continue
    }
    $avisou = $false
    Write-Registro 'Ligando a API.'
    $inicio = Get-Date
    $p = Start-Process $Java -ArgumentList $argumentos -WorkingDirectory $Configuracao -NoNewWindow -PassThru `
        -RedirectStandardOutput "$PSScriptRoot\saida.log" -RedirectStandardError "$PSScriptRoot\erros.log"
    $null = $p.Handle # sem isto, o Windows não guarda o código de saída
    while (-not $p.WaitForExit(1000)) {
        if ($conhost.HasExited) {
            $p.Kill()
            $p.WaitForExit()
            Write-Registro 'Tarefa desligada; API encerrada.'
            exit
        }
    }
    # Se cair logo depois de ligar, não insiste sem parar
    $espera = if (((Get-Date) - $inicio).TotalMinutes -lt 2) { 60 } else { 10 }
    Write-Registro "A API parou (código $($p.ExitCode)). Nova tentativa em $espera segundos."
    Wait-Tarefa $espera
}
