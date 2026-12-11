@echo off
rem ---------------------------------------------------------------------------
rem Maven Wrapper (script-only distribution) for SAFE SENSE - Windows.
rem Downloads the Maven version named in .mvn\wrapper\maven-wrapper.properties
rem into %USERPROFILE%\.m2\wrapper\dists on first use, then runs it.
rem ---------------------------------------------------------------------------
setlocal
set "BASEDIR=%~dp0"
set "PATHFILE=%TEMP%\safesense-mvn-path.txt"

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference = 'Stop';" ^
  "$line = Get-Content -Path '%BASEDIR%.mvn\wrapper\maven-wrapper.properties' | Where-Object { $_ -match '^distributionUrl=' } | Select-Object -First 1;" ^
  "$url = $line.Substring('distributionUrl='.Length).Trim();" ^
  "$name = [IO.Path]::GetFileNameWithoutExtension($url) -replace '-bin$','';" ^
  "$mh = if ($env:MAVEN_USER_HOME) { $env:MAVEN_USER_HOME } else { Join-Path $env:USERPROFILE '.m2' };" ^
  "$dir = Join-Path $mh ('wrapper\dists\' + $name);" ^
  "$mvn = Join-Path $dir ($name + '\bin\mvn.cmd');" ^
  "if (-not (Test-Path $mvn)) {" ^
  "  New-Item -ItemType Directory -Force -Path $dir | Out-Null;" ^
  "  $zip = Join-Path $dir 'maven-dist.zip';" ^
  "  Write-Host ('Downloading Maven: ' + $url);" ^
  "  [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12;" ^
  "  Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing;" ^
  "  Expand-Archive -Path $zip -DestinationPath $dir -Force;" ^
  "  Remove-Item $zip;" ^
  "}" ^
  "Set-Content -Path '%PATHFILE%' -Value $mvn -NoNewline"

if errorlevel 1 (
  echo Failed to prepare Maven. 1>&2
  exit /b 1
)

set /p MVN_CMD=<"%PATHFILE%"
cd /d "%BASEDIR%"
call "%MVN_CMD%" %*
exit /b %ERRORLEVEL%
