# Local development only. Generated keys last for this PowerShell session.
# Use stable environment secrets for deployed environments.
$ErrorActionPreference = 'Stop'
foreach ($secretName in @('JWT_ACCESS_SECRET', 'JWT_REFRESH_SECRET')) {
    if (-not [Environment]::GetEnvironmentVariable($secretName, 'Process')) {
        $secretBytes = New-Object byte[] 32
        $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try {
            $generator.GetBytes($secretBytes)
            [Environment]::SetEnvironmentVariable($secretName, [Convert]::ToBase64String($secretBytes), 'Process')
        } finally {
            $generator.Dispose()
        }
    }
}
Push-Location $PSScriptRoot
try {
    & .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw "Backend exited with code $LASTEXITCODE" }
} finally {
    Pop-Location
}