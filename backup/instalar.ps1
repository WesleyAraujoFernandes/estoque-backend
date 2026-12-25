<#
Instala o backup diário: copia os scripts para C:\StockOnYou\backup (fora do repositório, para não depender da branch
aberta) e cria a tarefa agendada. Pode ser repetido. Não precisa de administrador.
Para remover: Unregister-ScheduledTask -TaskName 'StockOnYou - Backup diário'
#>
param([string]$Raiz = 'C:\StockOnYou')
$ErrorActionPreference = 'Stop'
$scripts = Join-Path $Raiz 'backup'
$copias = Join-Path $Raiz 'backups'
New-Item -ItemType Directory -Force $scripts, $copias | Out-Null

# As cópias têm dados de clientes e as contas do Keycloak: só este usuário, o sistema e os administradores leem
& icacls $copias /inheritance:r /grant:r "$($env:USERDOMAIN)\$($env:USERNAME):(OI)(CI)F" '*S-1-5-18:(OI)(CI)F' '*S-1-5-32-544:(OI)(CI)F' /q
if ($LASTEXITCODE -ne 0) { throw 'Não foi possível proteger a pasta das cópias' }
Copy-Item "$PSScriptRoot\bancos.ps1", "$PSScriptRoot\backup.ps1", "$PSScriptRoot\restaurar.ps1", "$PSScriptRoot\cifra.ps1",
    "$PSScriptRoot\pendrive.ps1" $scripts -Force

# conhost --headless: roda sem abrir janela
$acao = New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\conhost.exe" -Argument (
    "--headless powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$scripts\backup.ps1`" -Pasta `"$copias`"")
$gatilho = New-ScheduledTaskTrigger -Once -At (Get-Date).Date.AddMinutes(5) -RepetitionInterval (New-TimeSpan -Hours 1)
$opcoes = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
    -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Minutes 20)
$quem = New-ScheduledTaskPrincipal -UserId "$($env:USERDOMAIN)\$($env:USERNAME)" -LogonType Interactive
Register-ScheduledTask -TaskName 'StockOnYou - Backup diário' -Force -Action $acao -Trigger $gatilho -Settings $opcoes `
    -Principal $quem -Description 'Copia os bancos do estoque e do Keycloak uma vez por dia (18h).' | Out-Null
"Instalado. Cópias em $copias; scripts em $scripts."
