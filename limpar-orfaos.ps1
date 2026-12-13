# Remove arquivos que sobraram de outra implementação/versão e conflitam com esta.
# Rode na raiz do repositório (PowerShell):  .\limpar-orfaos.ps1
$ErrorActionPreference = "Stop"
$S = "src/main/java/com/uptime"
$T = "src/test/java/com/uptime"
$files = @(
  "$S/config/DatabaseCredentialsCheck.java",
  "$S/config/InsecureDefaults.java",
  "$S/service/AuthRateLimiter.java",
  "$S/service/BlockedHostException.java",
  "$S/service/DueTracker.java",
  "$S/service/JdkHttpChecker.java",
  "$S/service/LoginAttemptLimiter.java",
  "$S/service/RateLimiter.java",
  "$S/service/RefreshTokenCleanup.java",
  "$S/service/RetentionJob.java",
  "$S/service/SafeHttp.java",
  "src/main/resources/db/migration/V3__refresh_tokens.sql",
  "$T/AuthRateLimitIntegrationTest.java",
  "$T/AuthTokensIntegrationTest.java",
  "$T/DueTrackerTest.java",
  "$T/InsecureDefaultsTest.java",
  "$T/JdkHttpCheckerTest.java",
  "$T/LoginAttemptLimiterTest.java",
  "$T/MetricsSecurityTest.java",
  "$T/RateLimiterTest.java",
  "$T/SafeHttpTest.java",
  "src/main/frontend/index.html"
)
foreach ($f in $files) {
  if (Test-Path $f) { Remove-Item $f -Force; Write-Host "removido $f" }
}
if (Test-Path "src/main/java/db") { Remove-Item "src/main/java/db" -Recurse -Force; Write-Host "removido src/main/java/db" }
if ((Test-Path "src/main/frontend") -and -not (Get-ChildItem "src/main/frontend" -Force)) { Remove-Item "src/main/frontend" }
