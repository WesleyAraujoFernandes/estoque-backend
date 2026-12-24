<#
Compila a tela e publica para os aparelhos da rede. Execute sempre que o frontend for atualizado.
#>
param(
    [string]$Frontend = (Join-Path $PSScriptRoot '..\..\estoque-frontend'),
    [string]$Destino = 'C:\StockOnYou\rede\site'
)
$ErrorActionPreference = 'Stop'
$saida = 'dist/rede'
Push-Location (Resolve-Path $Frontend)
try {
    & npx nx build --configuration=production --outputPath=$saida
    if ($LASTEXITCODE -ne 0) { throw 'A compilação da tela falhou; a versão publicada não mudou' }
    $novo = Join-Path $saida 'browser'
    if (-not (Test-Path "$novo\index.html")) { throw "Não encontrei a tela compilada em $novo" }
    New-Item -ItemType Directory -Force $Destino | Out-Null
    # Primeiro os arquivos novos, depois a página que aponta para eles. Os antigos ficam até a próxima
    # publicação, para quem estava com o sistema aberto.
    $antigos = Get-ChildItem $Destino -File | Where-Object LastWriteTime -lt (Get-Date).AddDays(-7)
    Copy-Item "$novo\*" $Destino -Recurse -Force -Exclude index.html
    Copy-Item "$novo\index.html" $Destino -Force
    $antigos | Where-Object { -not (Test-Path (Join-Path $novo $_.Name)) } | Remove-Item
    "Tela publicada em $Destino"
} finally {
    Pop-Location
}
