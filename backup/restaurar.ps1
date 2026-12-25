<#
Restaura uma cópia num banco NOVO. Nunca altera nem apaga um banco que já existe.

  .\restaurar.ps1 -Testar                                      restaura as últimas cópias, confere e apaga o teste
  .\restaurar.ps1 -Arquivo C:\...\estoque-....dump -Banco estoque_restaurado
  .\restaurar.ps1 -Testar -Pasta E:\StockOnYou-backups        o mesmo com as cópias do pen drive (pede a senha)
#>
param(
    [string]$Pasta = 'C:\StockOnYou\backups',
    [string]$Arquivo,
    [string]$Banco,
    [switch]$Testar,
    # Só das cópias cifradas (.enc); sem ela, é pedida na tela
    [Security.SecureString]$Senha
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\bancos.ps1"
. "$PSScriptRoot\cifra.ps1"

function Restore-Copia($b, [string]$Origem, [string]$Destino) {
    if ($Origem -notlike '*.enc') { Restore-Dump $b $Origem $Destino; return }
    if (-not $script:Senha) { $script:Senha = Read-Host 'Senha das cópias do pen drive' -AsSecureString }
    $claro = [IO.Path]::GetTempFileName()
    try {
        [IO.File]::WriteAllBytes($claro, (Unprotect-Bytes ([IO.File]::ReadAllBytes($Origem)) $script:Senha))
        Restore-Dump $b $claro $Destino
    } finally {
        Remove-Item $claro
    }
}

function Restore-Dump($b, [string]$Origem, [string]$Destino) {
    $interno = "/tmp/restaurar-$([guid]::NewGuid().ToString('N')).dump"
    # createdb falha se o banco já existir
    Invoke-Docker exec $b.Conteiner createdb -U $b.Usuario $Destino
    try {
        Invoke-Docker cp --quiet $Origem "$($b.Conteiner):$interno"
        Invoke-Docker exec $b.Conteiner pg_restore -U $b.Usuario -d $Destino --exit-on-error $interno
    } catch {
        Invoke-Docker exec $b.Conteiner dropdb -U $b.Usuario $Destino
        throw
    } finally {
        try { Invoke-Docker exec $b.Conteiner rm -f $interno } catch { }
    }
}

# "tabelas|linhas" de todas as tabelas do banco
function Get-Contagem($b, [string]$Nome) {
    $sql = "select count(*), sum((xpath('/row/n/text()', query_to_xml(format('select count(*) as n from %I.%I', " +
        "schemaname, tablename), false, true, '')))[1]::text::bigint) from pg_tables where schemaname = 'public'"
    Invoke-Docker exec $b.Conteiner psql -U $b.Usuario -d $Nome -Atc $sql
}

if ($Testar) {
    foreach ($b in $Bancos) {
        $ultima = Get-ChildItem -Path $Pasta -File | Where-Object { $_.Name -match "^$($b.Nome)-\d{8}-\d{6}\.dump(\.enc)?$" } |
            Sort-Object Name -Descending | Select-Object -First 1
        if (-not $ultima) { throw "Nenhuma cópia de $($b.Nome) em $Pasta" }
        $teste = "teste_restauracao_$(Get-Date -Format 'yyyyMMddHHmmss')"
        Restore-Copia $b $ultima.FullName $teste
        try {
            "$($ultima.Name): restaurado. Tabelas|linhas na cópia: $(Get-Contagem $b $teste); no banco atual: $(Get-Contagem $b $b.Banco)"
        } finally {
            Invoke-Docker exec $b.Conteiner dropdb -U $b.Usuario $teste
        }
    }
    return
}

if (-not $Arquivo -or -not $Banco) { throw 'Informe -Arquivo e -Banco, ou use -Testar' }
if ($Banco -notmatch '^[a-z][a-z0-9_]{0,62}$') { throw 'O nome do banco deve ter só letras minúsculas, números e _' }
$nome = (Split-Path $Arquivo -Leaf) -replace '-\d{8}-\d{6}\.dump(\.enc)?$', ''
$b = $Bancos | Where-Object { $_.Nome -eq $nome }
if (-not $b) { throw "Arquivo desconhecido: esperado estoque-AAAAMMDD-HHMMSS.dump ou keycloak-AAAAMMDD-HHMMSS.dump" }
Restore-Copia $b (Resolve-Path $Arquivo).Path $Banco
"Restaurado em '$Banco', no contêiner $($b.Conteiner). Tabelas|linhas: $(Get-Contagem $b $Banco)"
