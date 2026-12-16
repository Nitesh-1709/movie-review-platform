<#
  Starts Frameline locally: Spring Boot API on :8080 and the React dev server on :5173.
  Needs JDK 21+, Maven 3.9+, Node 20+ and MySQL 8 running. Credentials come from .env (see .env.example).
  Usage:  powershell -ExecutionPolicy Bypass -File scripts\run.ps1
#>
$root = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $root '.env'
if (Test-Path $envFile) {
  Get-Content $envFile | Where-Object { $_ -match '^\s*[^#\s][^=]*=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2
    [Environment]::SetEnvironmentVariable($k.Trim(), $v.Trim(), 'Process')
  }
} else {
  Write-Warning ".env not found - copy .env.example to .env and set DB_PASSWORD."
}

# Optional: point at a specific JDK/Maven without changing your machine settings.
# If none is given, fall back to a user-level install in ~\tools (what the setup notes use).
if (-not $env:FRAMELINE_JAVA_HOME -and -not (Get-Command mvn -ErrorAction SilentlyContinue)) {
  $jdk = Get-ChildItem "$HOME\tools" -Directory -Filter "jdk-21*" -ErrorAction SilentlyContinue | Select-Object -First 1
  $mvn = Get-ChildItem "$HOME\tools" -Directory -Filter "apache-maven-*" -ErrorAction SilentlyContinue | Select-Object -First 1
  if ($jdk) { $env:FRAMELINE_JAVA_HOME = $jdk.FullName }
  if ($mvn) { $env:FRAMELINE_MAVEN_HOME = $mvn.FullName }
}
if ($env:FRAMELINE_JAVA_HOME) { $env:JAVA_HOME = $env:FRAMELINE_JAVA_HOME; $env:Path = "$env:JAVA_HOME\bin;$env:Path" }
if ($env:FRAMELINE_MAVEN_HOME) { $env:Path = "$env:FRAMELINE_MAVEN_HOME\bin;$env:Path" }

if (-not (Test-Path (Join-Path $root 'frontend\node_modules'))) {
  Push-Location (Join-Path $root 'frontend'); npm install; Pop-Location
}
$ui = Start-Process -PassThru -WindowStyle Minimized -FilePath 'cmd.exe' -ArgumentList '/c', 'npm run dev' -WorkingDirectory (Join-Path $root 'frontend')
Write-Host "Frontend: http://localhost:5173   (API: http://localhost:8080)" -ForegroundColor Yellow
try {
  Push-Location (Join-Path $root 'backend'); mvn spring-boot:run
} finally {
  Pop-Location
  if ($ui -and -not $ui.HasExited) { taskkill /PID $ui.Id /T /F | Out-Null }
}
