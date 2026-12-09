@REM Minimal Maven Wrapper for Windows (PowerShell does the download/extract). UNTESTED on Windows.
@echo off
setlocal
set "BASE_DIR=%~dp0"
set "PROPS=%BASE_DIR%.mvn\wrapper\maven-wrapper.properties"
if not exist "%PROPS%" (
  echo mvnw: missing %PROPS% 1>&2
  exit /b 1
)

for /f "usebackq tokens=1,* delims==" %%A in ("%PROPS%") do (
  if "%%A"=="distributionUrl" set "DIST_URL=%%B"
)
if not defined DIST_URL (
  echo mvnw: distributionUrl is not set 1>&2
  exit /b 1
)

for %%F in ("%DIST_URL%") do set "ZIP_NAME=%%~nxF"
set "DIST_NAME=%ZIP_NAME:-bin.zip=%"
if defined MAVEN_USER_HOME (set "ROOT=%MAVEN_USER_HOME%") else (set "ROOT=%USERPROFILE%\.m2")
set "MVNW_HOME=%ROOT%\wrapper\dists\%DIST_NAME%"
set "MVN_CMD=%MVNW_HOME%\%DIST_NAME%\bin\mvn.cmd"

if not exist "%MVN_CMD%" (
  echo mvnw: downloading %DIST_URL% 1>&2
  powershell -NoProfile -Command "$ErrorActionPreference='Stop'; New-Item -ItemType Directory -Force -Path '%MVNW_HOME%' | Out-Null; $zip = Join-Path '%MVNW_HOME%' 'dist.zip'; Invoke-WebRequest -UseBasicParsing -Uri '%DIST_URL%' -OutFile $zip; Expand-Archive -Force -Path $zip -DestinationPath '%MVNW_HOME%'; Remove-Item $zip"
  if errorlevel 1 exit /b 1
)

"%MVN_CMD%" %*
endlocal
