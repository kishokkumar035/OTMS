################################################################################
#  OTMS Employee Backend – One-Time Setup Script
#  Run from: d:\Project\otms-attendance\
#  Usage:  .\setup-employee-backend.ps1 -PgPassword "YOUR_POSTGRES_PASSWORD"
################################################################################

param(
    [Parameter(Mandatory=$false)]
    [string]$PgPassword = "Otms@2026",
    [string]$PgUser = "postgres",
    [string]$PgHost = "127.0.0.1",
    [int]   $PgPort = 5432,
    [string]$DbName = "otms_employee_db"
)

$psql    = "C:\Program Files\PostgreSQL\18\bin\psql.exe"
$backend = Join-Path $PSScriptRoot "employee-backend"
$env:PGPASSWORD = $PgPassword

Write-Host ""
Write-Host "============================================================" -ForegroundColor Cyan
Write-Host "  OTMS Employee Portal Backend - Setup & Start" -ForegroundColor Cyan
Write-Host "============================================================" -ForegroundColor Cyan

Write-Host "`n[1/4] Verifying PostgreSQL connection at ${PgHost}:${PgPort}..." -ForegroundColor Yellow
$pgTest = & $psql -U $PgUser -h $PgHost -p $PgPort -c "SELECT 1;" 2>&1
if ($LASTEXITCODE -ne 0) {
    Write-Host "FAILED: Cannot connect to PostgreSQL as '$PgUser'. Verify service & password." -ForegroundColor Red
    exit 1
}
Write-Host "  PostgreSQL connected OK" -ForegroundColor Green

Write-Host "`n[2/4] Ensuring database '$DbName' exists..." -ForegroundColor Yellow
$exists = (& $psql -U $PgUser -h $PgHost -p $PgPort -tAc "SELECT 1 FROM pg_database WHERE datname='$DbName';") 2>&1
if ("$exists".Trim() -eq "1") {
    Write-Host "  '$DbName' already exists." -ForegroundColor Green
} else {
    & $psql -U $PgUser -h $PgHost -p $PgPort -c "CREATE DATABASE $DbName;" 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Host "FAILED: Could not create database '$DbName'." -ForegroundColor Red
        exit 1
    }
    Write-Host "  Database '$DbName' created successfully." -ForegroundColor Green
}

Write-Host "`n[3/4] Writing employee-backend/application-local.yml..." -ForegroundColor Yellow
$localYml = Join-Path $backend "application-local.yml"
@"
spring:
  datasource:
    url: jdbc:postgresql://${PgHost}:${PgPort}/${DbName}
    username: ${PgUser}
    password: "${PgPassword}"
  data:
    mongodb:
      uri: mongodb://localhost:27017/otms_attendance

app:
  jwt:
    secret: `${JWT_SECRET:OTMSOfficeTimeManagementSuperSecretKeyForJwtSigning2026UltraSecure!}
    expiration-ms: 28800000
    refresh-expiration-ms: 604800000
  cors:
    allowed-origins: "http://localhost:5173,http://127.0.0.1:5173"
  attendance:
    default-radius-meters: 30.0
    max-gps-accuracy-meters: 500.0
"@ | Set-Content -Path $localYml -Encoding UTF8
Write-Host "  Wrote $localYml" -ForegroundColor Green

Write-Host "`n[4/4] Starting employee-backend on port 8081..." -ForegroundColor Yellow
Set-Location $backend
mvn spring-boot:run
