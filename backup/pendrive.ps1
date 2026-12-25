<#
Leva ao pen drive, cifradas, as cópias que ainda não estão nele. É chamado pelo backup.ps1 de hora em hora: se o pen
drive ficou dias fora, ao ser conectado ele recebe tudo o que falta. Aceita mais de um pen drive.
Não faz nada enquanto pendrive-instalar.ps1 não for executado.
#>
param(
    [string]$Pasta = 'C:\StockOnYou\backups',
    [string]$Configuracao = "$PSScriptRoot\pendrive.xml",
    [int]$Dias = 30,
    [int]$AvisarDepoisDe = 7,
    # Só para testes: pastas que fazem o papel de unidades
    [string[]]$Raizes
)
$ErrorActionPreference = 'Stop'
if (-not (Test-Path $Configuracao)) { return }
. "$PSScriptRoot\cifra.ps1"
$config = Import-Clixml $Configuracao
$log = Join-Path $Pasta 'backup.log'
$padrao = '^(estoque|keycloak)-(\d{8}-\d{6})\.dump'

function Write-LogPendrive([string]$Texto) {
    $linha = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $Texto"
    Add-Content -Path $log -Value $linha -Encoding UTF8
    Write-Output $linha
}

function Get-DataCopia([string]$Nome) {
    $null = $Nome -match $padrao
    [datetime]::ParseExact($Matches[2], 'yyyyMMdd-HHmmss', $null)
}

# A letra da unidade pode mudar: o pen drive é reconhecido pelo arquivo de identificação
function Get-Destinos {
    $unidades = if ($Raizes) { $Raizes } else {
        [IO.DriveInfo]::GetDrives() | Where-Object { $_.IsReady -and $_.DriveType -in 'Removable', 'Fixed' } | ForEach-Object { $_.Name }
    }
    foreach ($u in $unidades) {
        $destino = Join-Path $u 'StockOnYou-backups'
        $id = Join-Path $destino 'identificacao.txt'
        if ((Test-Path $id) -and "$(Get-Content $id -TotalCount 1)".Trim() -eq $config.Id) { $destino }
    }
}

function Copy-Pendentes([string]$Destino) {
    $copiadas = 0
    foreach ($origem in Get-ChildItem $Pasta -File | Where-Object { $_.Name -match "$padrao$" } | Sort-Object Name) {
        $final = Join-Path $Destino "$($origem.Name).enc"
        if ((Test-Path $final) -or (Get-DataCopia $origem.Name) -lt (Get-Date).AddDays(-$Dias)) { continue }
        $claro = [IO.File]::ReadAllBytes($origem.FullName)
        $cifrado = Protect-Bytes $claro $config.Senha
        $parcial = "$final.parcial"
        try {
            # WriteThrough: grava no pen drive na hora, sem ficar na memória do Windows
            $saida = New-Object IO.FileStream($parcial, 'Create', 'Write', 'None', 65536, 'WriteThrough')
            try { $saida.Write($cifrado, 0, $cifrado.Length); $saida.Flush($true) } finally { $saida.Dispose() }
            # Lê de volta e decifra: tem de sair igual ao original
            $volta = Unprotect-Bytes ([IO.File]::ReadAllBytes($parcial)) $config.Senha
            if ([Convert]::ToBase64String($volta) -cne [Convert]::ToBase64String($claro)) { throw 'a cópia não confere' }
            Move-Item $parcial $final
            $copiadas++
        } finally {
            if (Test-Path $parcial) { Remove-Item $parcial }
        }
    }
    if ($copiadas) { Write-LogPendrive "OK pen drive ${Destino}: $copiadas cópia(s) nova(s)" }
    # Como na pasta do computador: apaga as antigas, mas sempre deixa as 7 mais recentes de cada banco
    foreach ($nome in 'estoque', 'keycloak') {
        Get-ChildItem $Destino -File | Where-Object { $_.Name -match "$padrao\.enc$" -and $Matches[1] -eq $nome } |
            Sort-Object Name -Descending | Select-Object -Skip 7 |
            Where-Object { (Get-DataCopia $_.Name) -lt (Get-Date).AddDays(-$Dias) } | ForEach-Object { Remove-Item $_.FullName }
    }
}

$recente = Join-Path $Pasta 'ultimo-pendrive.txt'
foreach ($d in @(Get-Destinos)) {
    try {
        Copy-Pendentes $d
        Set-Content $recente (Get-Date -Format 's')
    } catch {
        Write-LogPendrive "FALHA pen drive ${d}: $($_.Exception.Message)"
    }
}

# Sem pen drive há dias: avisa na tela, uma vez por dia
$ultima = if (Test-Path $recente) { [datetime](Get-Content $recente -TotalCount 1) } else { [datetime]$config.Desde }
$aviso = Join-Path $Pasta 'ultimo-aviso-pendrive.txt'
$hoje = Get-Date -Format 'yyyy-MM-dd'
if ($ultima -lt (Get-Date).AddDays(-$AvisarDepoisDe) -and (-not (Test-Path $aviso) -or (Get-Content $aviso) -ne $hoje)) {
    Set-Content $aviso $hoje
    if ($Raizes) { Write-LogPendrive 'AVISO pen drive atrasado'; return }
    (New-Object -ComObject WScript.Shell).Popup(
        "O pen drive não recebe backups desde $($ultima.ToString('dd/MM')).`nConecte-o e deixe por cerca de 1 hora, ou execute:`n" +
        "$PSScriptRoot\pendrive.ps1", 120, 'StockOnYou: backup no pen drive', 48) | Out-Null
}
