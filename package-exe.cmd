@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "EXE_VERSION=%~1"
if "%EXE_VERSION%"=="" set "EXE_VERSION=1.0.0"

set "CONFIG_FILE=%~dp0exe-config.properties"
if not exist "%CONFIG_FILE%" (
    echo [ERROR] Missing exe-config.properties. Copy exe-config.properties.example and fill it.
    exit /b 1
)

set "FLOW_API_BASE_URL="
set "FLOW_API_CORPID="
set "SERVER_PORT=8081"
set "MAX_AUDIT_COUNT=100000"
for /f "usebackq eol=# tokens=1,* delims==" %%A in ("%CONFIG_FILE%") do (
    if /i "%%A"=="exe.flow-api.base-url" set "FLOW_API_BASE_URL=%%B"
    if /i "%%A"=="exe.flow-api.corpid" set "FLOW_API_CORPID=%%B"
    if /i "%%A"=="exe.server.port" set "SERVER_PORT=%%B"
    if /i "%%A"=="exe.max-audit-count" set "MAX_AUDIT_COUNT=%%B"
)
if "%FLOW_API_BASE_URL%"=="" (
    echo [ERROR] exe.flow-api.base-url is empty in exe-config.properties
    exit /b 1
)
if "%FLOW_API_CORPID%"=="" (
    echo [ERROR] exe.flow-api.corpid is empty in exe-config.properties
    exit /b 1
)

set "JPACKAGE_EXE="
if defined JPACKAGE_HOME if exist "%JPACKAGE_HOME%\bin\jpackage.exe" set "JPACKAGE_EXE=%JPACKAGE_HOME%\bin\jpackage.exe"
if not defined JPACKAGE_EXE for /d %%D in ("C:\Program Files\Java\java17\jdk-*") do if exist "%%~fD\bin\jpackage.exe" set "JPACKAGE_EXE=%%~fD\bin\jpackage.exe"
if not defined JPACKAGE_EXE for /d %%D in ("C:\Program Files\Java\java18\jdk-*") do if exist "%%~fD\bin\jpackage.exe" set "JPACKAGE_EXE=%%~fD\bin\jpackage.exe"
if not defined JPACKAGE_EXE (
    echo [ERROR] jpackage not found. Install JDK 17+ or set JPACKAGE_HOME.
    exit /b 1
)

echo [INFO] jpackage: %JPACKAGE_EXE%
echo [INFO] version: %EXE_VERSION%

call mvn -Pexe clean package -Dexe.version=%EXE_VERSION% "-Djpackage.exe=%JPACKAGE_EXE%" "-Dexe.server.port=%SERVER_PORT%" "-Dexe.max-audit-count=%MAX_AUDIT_COUNT%" "-Dexe.flow-api.base-url=%FLOW_API_BASE_URL%" "-Dexe.flow-api.corpid=%FLOW_API_CORPID%"
if errorlevel 1 (
    echo [ERROR] Build failed.
    exit /b 1
)

echo [OK] output: dist\QDAttendanceCheck-%EXE_VERSION%-win-x64
echo [OK] zip:    dist\QDAttendanceCheck-%EXE_VERSION%-win-x64.zip
echo [OK] config: dist\QDAttendanceCheck-%EXE_VERSION%-win-x64\QDAttendanceCheck\app\QDAttendanceCheck.cfg
endlocal
