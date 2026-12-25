<#
Prepara um pen drive para receber as cópias cifradas. Execute depois do instalar.ps1, no PowerShell:

  powershell -ExecutionPolicy Bypass -File backup\pendrive-instalar.ps1 -Unidade E

Pede a senha uma vez. Ela fica guardada neste computador, legível só pelo seu usuário do Windows. Para restaurar em
outro computador, é preciso digitá-la: SEM A SENHA, AS CÓPIAS DO PEN DRIVE NÃO ABREM. Anote-a fora daqui.
Um segundo pen drive usa a mesma senha: basta executar de novo com a outra letra.
#>
param(
    [Parameter(Mandatory)][string]$Unidade,
    [string]$Raiz = 'C:\StockOnYou',
    # Só para testes: sem ela, a senha é pedida na tela
    [Security.SecureString]$Senha
)
$ErrorActionPreference = 'Stop'
$scripts = Join-Path $Raiz 'backup'
$copias = Join-Path $Raiz 'backups'
$configuracao = Join-Path $scripts 'pendrive.xml'
if (-not (Test-Path (Join-Path $scripts 'backup.ps1'))) { throw 'Execute antes backup\instalar.ps1' }
if ($Unidade -match '^[A-Za-z]:?\\?$') { $Unidade = "$($Unidade[0]):\" }
if (-not (Test-Path $Unidade)) { throw "A unidade $Unidade não está conectada" }
if ($Unidade[0] -eq "$env:SystemDrive"[0] -and -not $Senha) { throw 'Escolha o pen drive, não o disco do Windows' }

if (Test-Path $configuracao) {
    $config = Import-Clixml $configuracao
    'Já há uma senha configurada: este pen drive vai usar a mesma.'
} else {
    while (-not $Senha) {
        $Senha = Read-Host 'Senha das cópias (12 caracteres ou mais)' -AsSecureString
        $de_novo = Read-Host 'Repita a senha' -AsSecureString
        $igual = (New-Object Net.NetworkCredential('', $Senha)).Password -ceq (New-Object Net.NetworkCredential('', $de_novo)).Password
        if (-not $igual) { Write-Warning 'As senhas não são iguais.'; $Senha = $null }
        elseif ($Senha.Length -lt 12) { Write-Warning 'Use pelo menos 12 caracteres.'; $Senha = $null }
    }
    $config = [pscustomobject]@{ Id = [guid]::NewGuid().ToString(); Senha = $Senha; Desde = Get-Date }
}

Copy-Item "$PSScriptRoot\*.ps1" $scripts -Force -Exclude 'instalar.ps1', 'pendrive-instalar.ps1'
if (-not (Test-Path $configuracao)) { $config | Export-Clixml $configuracao }

$destino = Join-Path $Unidade 'StockOnYou-backups'
New-Item -ItemType Directory -Force $destino | Out-Null
Set-Content (Join-Path $destino 'identificacao.txt') $config.Id
# Para restaurar mesmo sem este computador
Copy-Item "$PSScriptRoot\bancos.ps1", "$PSScriptRoot\cifra.ps1", "$PSScriptRoot\restaurar.ps1" $destino -Force
Copy-Item "$PSScriptRoot\LEIA-ME-pendrive.txt" (Join-Path $destino 'LEIA-ME.txt') -Force

$antes = @(Get-ChildItem $copias -File | Where-Object { $_.Name -match '\.dump$' }).Count
if ($antes -eq 0) { Write-Warning 'Ainda não há cópias no computador; elas irão para o pen drive quando saírem.' }
$opcoes = @{ Pasta = $copias; Configuracao = $configuracao }
if ($Unidade -notmatch '^[A-Z]:\\$') { $opcoes.Raizes = @($Unidade) }
& (Join-Path $scripts 'pendrive.ps1') @opcoes
"Pronto. Cópias cifradas em ${destino}: $(@(Get-ChildItem $destino -Filter *.dump.enc).Count)"
