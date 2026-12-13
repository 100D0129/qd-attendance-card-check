@echo off
setlocal
cd /d "%~dp0"

set "EXE_VERSION=%~1"
if "%EXE_VERSION%"=="" set "EXE_VERSION=1.0.0"

if "%FLOW_API_BASE_URL%"=="" (
    echo [ERROR] FLOW_API_BASE_URL is empty. Set it before packaging, e.g.:
    echo         set FLOW_API_BASE_URL=https://your-flow-api-host/context-path
    exit /b 1
)
if "%FLOW_API_CORPID%"=="" (
    echo [ERROR] FLOW_API_CORPID is empty. Set it before packaging, e.g.:
    echo         set FLOW_API_CORPID=your-corpid
    exit /b 1
)
if "%SERVER_PORT%"=="" set "SERVER_PORT=8081"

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

call mvn -Pexe clean package -Dexe.version=%EXE_VERSION% "-Djpackage.exe=%JPACKAGE_EXE%" "-Dexe.server.port=%SERVER_PORT%" "-Dexe.flow-api.base-url=%FLOW_API_BASE_URL%" "-Dexe.flow-api.corpid=%FLOW_API_CORPID%"
if errorlevel 1 (
    echo [ERROR] Build failed.
    exit /b 1
)

echo [OK] output: dist\QDAttendanceCheck-%EXE_VERSION%-win-x64
echo [OK] zip:    dist\QDAttendanceCheck-%EXE_VERSION%-win-x64.zip
echo [OK] config: dist\QDAttendanceCheck-%EXE_VERSION%-win-x64\QDAttendanceCheck\app\QDAttendanceCheck.cfg
endlocal
