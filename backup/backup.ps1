<#
Cópia diária dos bancos do estoque e do Keycloak.
A tarefa agendada chama este script de hora em hora, mas ele só copia se ainda não houver backup desde o último
horário marcado (18h). Assim, se o computador estava desligado às 18h, a cópia sai quando ele for ligado.
#>
param(
    [string]$Pasta = 'C:\StockOnYou\backups',
    [int]$Hora = 18,
    [int]$Dias = 30,
    # Copia agora, mesmo que já haja backup do dia
    [switch]$Agora
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\bancos.ps1"
$log = Join-Path $Pasta 'backup.log'
$aviso = Join-Path $Pasta 'ultimo-aviso.txt'

function Write-Log([string]$Texto) {
    $linha = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $Texto"
    Add-Content -Path $log -Value $linha -Encoding UTF8
    Write-Output $linha
}

# Só os arquivos criados por este script, do mais novo para o mais antigo
function Get-Copias([string]$Nome) {
    Get-ChildItem -Path $Pasta -File |
        Where-Object { $_.Name -match "^$Nome-\d{8}-\d{6}\.dump$" } |
        Sort-Object Name -Descending
}

function Get-Data($Arquivo) {
    [datetime]::ParseExact(($Arquivo.BaseName -replace '^.*?-(?=\d{8}-)', ''), 'yyyyMMdd-HHmmss', $null)
}

function Copy-Banco($b, [string]$Momento) {
    $arquivo = "$($b.Nome)-$Momento.dump"
    $interno = "/tmp/$arquivo"
    $parcial = Join-Path $Pasta "$arquivo.parcial"
    try {
        Invoke-Docker exec $b.Conteiner pg_dump -U $b.Usuario -d $b.Banco -Fc -f $interno
        # O arquivo tem de ser legível e chegar inteiro ao Windows
        Invoke-Docker exec $b.Conteiner pg_restore --list $interno | Out-Null
        $esperado = (Invoke-Docker exec $b.Conteiner sha256sum $interno).Split(' ')[0]
        Invoke-Docker cp --quiet "$($b.Conteiner):$interno" $parcial
        if ((Get-FileHash $parcial -Algorithm SHA256).Hash -ne $esperado) { throw 'arquivo copiado com erro' }
        Rename-Item $parcial $arquivo
        Write-Log "OK $arquivo ($([math]::Ceiling((Get-Item (Join-Path $Pasta $arquivo)).Length / 1KB)) KB)"
    } finally {
        if (Test-Path $parcial) { Remove-Item $parcial }
        try { Invoke-Docker exec $b.Conteiner rm -f $interno } catch { }
    }
    # Apaga as antigas só depois de uma cópia boa, e sempre deixa as 7 mais recentes
    Get-Copias $b.Nome | Select-Object -Skip 7 | Where-Object { (Get-Data $_) -lt (Get-Date).AddDays(-$Dias) } |
        ForEach-Object { Remove-Item $_.FullName; Write-Log "Apagado (mais de $Dias dias): $($_.Name)" }
}

New-Item -ItemType Directory -Force $Pasta | Out-Null
$marcado = (Get-Date).Date.AddHours($Hora)
if ($marcado -gt (Get-Date)) { $marcado = $marcado.AddDays(-1) }
$momento = Get-Date -Format 'yyyyMMdd-HHmmss'
$falhou = $false

foreach ($b in $Bancos) {
    $ultima = Get-Copias $b.Nome | Select-Object -First 1
    if (-not $Agora -and $ultima -and (Get-Data $ultima) -ge $marcado) { continue }
    try {
        Copy-Banco $b $momento
    } catch {
        $falhou = $true
        Write-Log "FALHA $($b.Nome): $($_.Exception.Message)"
        # Um backup que falha em silêncio não serve: depois de 2 dias sem cópia, avisa na tela uma vez por dia
        $atrasado = -not $ultima -or (Get-Data $ultima) -lt (Get-Date).AddDays(-2)
        $hoje = Get-Date -Format 'yyyy-MM-dd'
        if ($atrasado -and -not $Agora -and (-not (Test-Path $aviso) -or (Get-Content $aviso) -ne $hoje)) {
            Set-Content $aviso $hoje
            $desde = if ($ultima) { "desde $((Get-Data $ultima).ToString('dd/MM HH:mm'))" } else { 'ainda' }
            (New-Object -ComObject WScript.Shell).Popup(
                "Não há backup do banco $($b.Nome) $desde.`nConfira se o Docker Desktop está aberto.`nDetalhes: $log",
                120, 'StockOnYou: backup atrasado', 48) | Out-Null
        }
    }
}

# O pen drive é uma cópia a mais: um problema nele não muda o resultado do backup
try { & "$PSScriptRoot\pendrive.ps1" -Pasta $Pasta } catch { Write-Log "FALHA pen drive: $($_.Exception.Message)" }
exit [int]$falhou
