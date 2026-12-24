[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$fixture = Join-Path ([System.IO.Path]::GetTempPath()) ('dls-setup-' + [Guid]::NewGuid())
$fixtureScripts = Join-Path $fixture 'scripts'
$fixtureScript = Join-Path $fixtureScripts 'Initialize-Development.ps1'
$environmentFile = Join-Path $fixture '.env'

try {
    New-Item -ItemType Directory -Path $fixtureScripts | Out-Null
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'Initialize-Development.ps1') -Destination $fixtureScript
    & $fixtureScript | Out-Null
    $content = @(Get-Content -LiteralPath $environmentFile)
    if ($content.Count -ne 5) {
        throw 'Expected exactly five development settings.'
    }
    $passwordLine = @($content | Where-Object { $_.StartsWith('DLS_DB_PASSWORD=') })
    if ($passwordLine.Count -ne 1) {
        throw 'Expected exactly one generated database password.'
    }
    $password = ($passwordLine[0] -split '=', 2)[1]
    if ([Convert]::FromBase64String($password).Length -ne 32) {
        throw 'The generated password must contain 32 random bytes.'
    }
    $throttleLine = @($content | Where-Object { $_.StartsWith('DLS_THROTTLE_SECRET=') })
    if ($throttleLine.Count -ne 1) {
        throw 'Expected exactly one generated throttle secret.'
    }
    $throttleSecret = ($throttleLine[0] -split '=', 2)[1]
    if ([Convert]::FromBase64String($throttleSecret).Length -ne 32) {
        throw 'The throttle secret must contain 32 random bytes.'
    }
    $originalHash = (Get-FileHash -LiteralPath $environmentFile -Algorithm SHA256).Hash
    $refused = $false
    try {
        & $fixtureScript | Out-Null
    }
    catch [System.Management.Automation.RuntimeException] {
        if ($_.Exception.Message -ne 'The development .env already exists. It has not been changed.') {
            throw
        }
        $refused = $true
    }
    if (!$refused -or (Get-FileHash -LiteralPath $environmentFile -Algorithm SHA256).Hash -ne $originalHash) {
        throw 'Existing development settings were not preserved.'
    }
    Write-Output 'PASS: generated settings, credential size, and overwrite protection.'
}
finally {
    foreach ($file in @($environmentFile, $fixtureScript)) {
        if (Test-Path -LiteralPath $file) {
            Remove-Item -LiteralPath $file
        }
    }
    foreach ($directory in @($fixtureScripts, $fixture)) {
        if (Test-Path -LiteralPath $directory) {
            Remove-Item -LiteralPath $directory
        }
    }
}
