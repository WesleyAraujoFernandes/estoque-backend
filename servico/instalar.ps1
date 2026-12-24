<#
Deixa a API iniciando sozinha quando este usuário entra no Windows. Execute também a cada atualização do backend:
compila, troca a versão instalada e liga. Não precisa de administrador.

  Desligar:   Stop-ScheduledTask -TaskName 'StockOnYou - API'
  Ligar:      Start-ScheduledTask -TaskName 'StockOnYou - API'
  Remover:    Unregister-ScheduledTask -TaskName 'StockOnYou - API'
#>
param(
    [string]$Destino = 'C:\StockOnYou\api',
    # Pasta com rede.properties, email.properties e keycloak.properties; são lidos dali, sem cópia
    [string]$Configuracao = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path,
    [int]$Porta = 8080,
    [string]$Tarefa = 'StockOnYou - API',
    # Usa um .jar pronto, em vez de compilar
    [string]$Jar
)
$ErrorActionPreference = 'Stop'
$projeto = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$java = Join-Path $env:JAVA_HOME 'bin\java.exe'
if (-not $env:JAVA_HOME -or -not (Test-Path $java)) { throw 'JAVA_HOME não aponta para um JDK 21' }
if (-not (Test-Path (Join-Path $Configuracao 'rede.properties'))) { throw "Não encontrei rede.properties em $Configuracao" }

if (-not $Jar) {
    & mvn -q -B -f "$projeto\pom.xml" -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'A compilação falhou; a versão instalada não mudou' }
    $Jar = (Get-ChildItem "$projeto\target\estoque-backend-*.jar" | Sort-Object LastWriteTime | Select-Object -Last 1).FullName
}
if (-not $Jar -or -not (Test-Path $Jar)) { throw 'Não encontrei o .jar compilado' }

function Test-ApiAberta {
    [bool](Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { "$($_.CommandLine)".Contains("$Destino\api.jar") })
}
function Get-Dono { Get-NetTCPConnection -State Listen -LocalPort $Porta -ErrorAction SilentlyContinue | Select-Object -First 1 }
$existe = Get-ScheduledTask -TaskName $Tarefa -ErrorAction SilentlyContinue
if ($existe) { Stop-ScheduledTask -TaskName $Tarefa }
for ($i = 0; $i -lt 20 -and ((Get-Dono) -or (Test-ApiAberta)); $i++) { Start-Sleep 1 }
if ((Get-Dono) -or (Test-ApiAberta)) {
    if ($existe) { Start-ScheduledTask -TaskName $Tarefa }
    throw "A porta $Porta está em uso por outro programa. Se a API estiver aberta em uma janela, encerre-a com Ctrl+C e execute de novo."
}

New-Item -ItemType Directory -Force $Destino | Out-Null
if (Test-Path "$Destino\api.jar") { Move-Item "$Destino\api.jar" "$Destino\api-anterior.jar" -Force }
Copy-Item $Jar "$Destino\api.jar" -Force
Copy-Item "$PSScriptRoot\iniciar.ps1" $Destino -Force

# conhost --headless: roda sem abrir janela
$acao = New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\conhost.exe" -Argument (
    "--headless powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$Destino\iniciar.ps1`" -Java `"$java`" " +
    "-Configuracao `"$Configuracao`" -Porta $Porta")
$usuario = "$($env:USERDOMAIN)\$($env:USERNAME)"
# Sem limite de tempo; prioridade 5 = normal (o padrão das tarefas é abaixo do normal)
$opcoes = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -MultipleInstances IgnoreNew `
    -ExecutionTimeLimit ([TimeSpan]::Zero) -Priority 5
Register-ScheduledTask -TaskName $Tarefa -Force -Action $acao -Trigger (New-ScheduledTaskTrigger -AtLogOn -User $usuario) `
    -Settings $opcoes -Principal (New-ScheduledTaskPrincipal -UserId $usuario -LogonType Interactive) `
    -Description 'Mantém a API do StockOnYou no ar.' | Out-Null
Start-ScheduledTask -TaskName $Tarefa

'Ligando a API (cerca de 1 minuto)...'
$limite = (Get-Date).AddMinutes(4)
while ((Get-Date) -lt $limite) {
    try {
        if ((Invoke-RestMethod "http://127.0.0.1:$Porta/actuator/health" -TimeoutSec 3).status -eq 'UP') {
            "No ar na porta $Porta. Ela inicia sozinha quando $usuario entra no Windows. Registros em $Destino."
            return
        }
    } catch { }
    Start-Sleep 2
}
throw "A API não respondeu. Veja $Destino\api.log e $Destino\servico.log. A versão anterior, se havia, está em $Destino\api-anterior.jar."
