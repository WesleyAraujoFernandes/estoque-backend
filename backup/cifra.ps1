# Cifra e decifra as cópias do pen drive com uma senha. Usado pelos outros scripts.
# O formato é o do OpenSSL: sem estes scripts, a cópia também abre com
#   openssl enc -d -aes-256-cbc -pbkdf2 -iter 300000 -md sha256 -in X.dump.enc -out X.dump
$Iteracoes = 300000

function New-Cifra([Security.SecureString]$Senha, [byte[]]$Sal) {
    # O cálculo da chave é lento de propósito: a conferência logo depois de cifrar reaproveita o que já foi feito
    $feita = $script:UltimaChave
    if (-not $feita -or $feita.Senha -ne $Senha -or $feita.Sal -ne [BitConverter]::ToString($Sal)) {
        $script:UltimaChave = $feita = New-Chave $Senha $Sal
    }
    $aes = [Security.Cryptography.Aes]::Create()
    $aes.Mode = 'CBC'
    $aes.Padding = 'PKCS7'
    $aes.Key = $feita.Key
    $aes.IV = $feita.IV
    $aes
}

function New-Chave([Security.SecureString]$Senha, [byte[]]$Sal) {
    $texto = [Text.Encoding]::UTF8.GetBytes((New-Object Net.NetworkCredential('', $Senha)).Password)
    $kdf = New-Object Security.Cryptography.Rfc2898DeriveBytes($texto, $Sal, $Iteracoes,
        [Security.Cryptography.HashAlgorithmName]::SHA256)
    @{ Senha = $Senha; Sal = [BitConverter]::ToString($Sal); Key = $kdf.GetBytes(32); IV = $kdf.GetBytes(16) }
    $kdf.Dispose()
}

function Protect-Bytes([byte[]]$Dados, [Security.SecureString]$Senha) {
    $sal = New-Object byte[] 8
    $sorteio = [Security.Cryptography.RandomNumberGenerator]::Create()
    $sorteio.GetBytes($sal)
    $aes = New-Cifra $Senha $sal
    $cifrado = $aes.CreateEncryptor().TransformFinalBlock($Dados, 0, $Dados.Length)
    $aes.Dispose()
    , ([byte[]]([Text.Encoding]::ASCII.GetBytes('Salted__') + $sal + $cifrado))
}

function Unprotect-Bytes([byte[]]$Dados, [Security.SecureString]$Senha) {
    if ($Dados.Length -lt 32 -or [Text.Encoding]::ASCII.GetString($Dados, 0, 8) -ne 'Salted__') {
        throw 'O arquivo não é uma cópia cifrada ou está danificado'
    }
    $aes = New-Cifra $Senha ([byte[]]$Dados[8..15])
    try {
        $claro = $aes.CreateDecryptor().TransformFinalBlock($Dados, 16, $Dados.Length - 16)
    } catch {
        throw 'Senha errada ou arquivo danificado'
    } finally {
        $aes.Dispose()
    }
    # Uma senha errada às vezes passa pela decifragem: toda cópia do pg_dump começa com PGDMP
    if ($claro.Length -lt 5 -or [Text.Encoding]::ASCII.GetString($claro, 0, 5) -ne 'PGDMP') {
        throw 'Senha errada ou arquivo danificado'
    }
    , $claro
}
