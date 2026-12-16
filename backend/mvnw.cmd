@echo off
@setlocal

set "WRAPPER_DIR=%~dp0"
if "%WRAPPER_DIR:~-1%"=="\" set "WRAPPER_DIR=%WRAPPER_DIR:~0,-1%"

for /f "usebackq delims=" %%i in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "$props = ConvertFrom-StringData (Get-Content -Raw (Join-Path $env:WRAPPER_DIR '.mvn\wrapper\maven-wrapper.properties')); $distUrl = $props.distributionUrl; $distZipName = [System.IO.Path]::GetFileName($distUrl); $distName = $distZipName -replace '-bin\.zip$',''; $targetDir = Join-Path $env:USERPROFILE ('.m2\wrapper\dists\' + $distName); $mvnCmd = Join-Path $targetDir ($distName + '\bin\mvn.cmd'); if (-not (Test-Path $mvnCmd)) { New-Item -ItemType Directory -Force -Path $targetDir | Out-Null; $zipPath = Join-Path $targetDir $distZipName; Invoke-WebRequest -Uri $distUrl -OutFile $zipPath; Expand-Archive -Path $zipPath -DestinationPath $targetDir -Force; Remove-Item -Force $zipPath }; Write-Output $mvnCmd"`) do set "MVN_CMD=%%i"

if errorlevel 1 exit /b %errorlevel%
if "%MVN_CMD%"=="" (
  echo Failed to locate Maven executable.
  exit /b 1
)

call "%MVN_CMD%" %*
exit /b %errorlevel%
