[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repository = Split-Path -Parent $PSScriptRoot
$environmentFile = Join-Path $repository '.env'

if (Test-Path -LiteralPath $environmentFile) {
    throw 'The development .env already exists. It has not been changed.'
}

$random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $bytes = New-Object byte[] 32
    $random.GetBytes($bytes)
    $password = [Convert]::ToBase64String($bytes)
    $random.GetBytes($bytes)
    $throttleSecret = [Convert]::ToBase64String($bytes)
    $lines = @(
        'DLS_DB_URL=jdbc:postgresql://127.0.0.1:5432/digitallegacy'
        'DLS_DB_USERNAME=digitallegacy'
        "DLS_DB_PASSWORD=$password"
        "DLS_THROTTLE_SECRET=$throttleSecret"
        'SPRING_PROFILES_ACTIVE=dev'
    )
    Set-Content -LiteralPath $environmentFile -Value $lines -Encoding Ascii
}
finally {
    $random.Dispose()
}

Write-Output 'Created the ignored development .env with generated database and throttle secrets.'
Write-Output 'Keep this file private. This configuration is for local development only.'
