<#
Prepara o acesso pelos celulares e tablets da rede, com HTTPS. Pode ser repetido, por exemplo quando o endereço
deste computador mudar:

  powershell -ExecutionPolicy Bypass -File rede\instalar.ps1 -Endereco 192.168.1.132

Copia os arquivos para C:\StockOnYou\rede, grava rede.properties (lido pela API) e publica a tela. Não liga nada:
no fim, mostra o que falta fazer.
#>
param(
    [Parameter(Mandatory)][ValidatePattern('^\d{1,3}(\.\d{1,3}){3}$')][string]$Endereco,
    [string]$Destino = 'C:\StockOnYou\rede',
    # Senha nova do banco do estoque; sem ela, mantém a que já estiver em rede.properties
    [string]$SenhaBanco,
    [switch]$SemTela
)
$ErrorActionPreference = 'Stop'
$projeto = Resolve-Path (Join-Path $PSScriptRoot '..')
if (-not (Get-NetIPAddress -IPAddress $Endereco -ErrorAction SilentlyContinue)) {
    Write-Warning "Este computador não está com o endereço $Endereco agora."
}

New-Item -ItemType Directory -Force $Destino, "$Destino\temas", "$Destino\site" | Out-Null
Copy-Item "$PSScriptRoot\docker-compose.yml", "$PSScriptRoot\Caddyfile" $Destino -Force
Copy-Item "$PSScriptRoot\pagina" $Destino -Recurse -Force
Copy-Item "$projeto\keycloak\temas\stockonyou" "$Destino\temas" -Recurse -Force

# Senha do banco do Keycloak: a que já está em uso, lida do .env ou do contêiner atual
$arquivoEnv = "$Destino\.env"
$senhaKc = $null
if (Test-Path $arquivoEnv) { $senhaKc = (Select-String -Path $arquivoEnv -Pattern '^KC_DB_PASSWORD=(.+)$').Matches.Groups[1].Value }
if (-not $senhaKc) { $senhaKc = & docker exec keycloak-estoque printenv KC_DB_PASSWORD }
if (-not $senhaKc) { throw 'Não encontrei a senha do banco do Keycloak. O contêiner keycloak-estoque está ligado?' }
$semBom = [Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText($arquivoEnv, "ENDERECO=$Endereco`nKC_DB_PASSWORD=$senhaKc`n", $semBom)
& icacls $arquivoEnv /inheritance:r /grant:r "$($env:USERDOMAIN)\$($env:USERNAME):F" '*S-1-5-18:F' '*S-1-5-32-544:F' /q | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Não foi possível proteger o arquivo .env' }

$arquivoApi = Join-Path $projeto 'rede.properties'
if (-not $SenhaBanco -and (Test-Path $arquivoApi)) {
    $m = Select-String -Path $arquivoApi -Pattern '^spring\.datasource\.password=(.+)$'
    if ($m) { $SenhaBanco = $m.Matches.Groups[1].Value }
}
$linhas = @(
    '# Gerado por rede/instalar.ps1. Não versionar.'
    "app.url-frontend=https://$Endereco"
    "app.cors.allowed-origins=http://localhost:4200,https://$Endereco"
    "app.keycloak.url-publica=https://${Endereco}:8443"
)
if ($SenhaBanco) { $linhas += "spring.datasource.password=$SenhaBanco" }
[IO.File]::WriteAllText($arquivoApi, ($linhas -join "`n") + "`n", $semBom)

if (-not $SemTela) { & "$PSScriptRoot\publicar-tela.ps1" -Destino "$Destino\site" }

"Pronto para https://$Endereco. Falta:"
"  1. No Keycloak (http://localhost:8091), cliente estoque-app: incluir https://$Endereco/* e a origem https://$Endereco"
"  2. docker compose --project-directory $Destino up -d"
"  3. Reiniciar a API"
"  4. Em cada aparelho, abrir http://$Endereco e seguir as instruções"
