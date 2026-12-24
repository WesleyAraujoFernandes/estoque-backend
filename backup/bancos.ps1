# Bancos copiados: nome do arquivo, contêiner, usuário e banco. Usado pelos outros scripts.
$Bancos = @(
    @{ Nome = 'estoque';  Conteiner = 'estoque-postgres'; Usuario = 'estoque';  Banco = 'estoque' }
    @{ Nome = 'keycloak'; Conteiner = 'postgres-estoque'; Usuario = 'postgres'; Banco = 'keycloak_db' }
)

# Executa o docker e para o script se ele falhar. Sem redirecionar o stderr: no PowerShell 5.1 isso vira exceção.
function Invoke-Docker {
    $saida = & docker @args
    if ($LASTEXITCODE -ne 0) { throw "docker $($args[0..1] -join ' ') falhou (código $LASTEXITCODE)" }
    $saida
}
