@echo off
setlocal
cd /d "%~dp0"

if "%~1"=="" (
    set "EXE_VERSION=1.0.0"
) else (
    set "EXE_VERSION=%~1"
)

set "JPACKAGE_EXE="
if defined JPACKAGE_HOME if exist "%JPACKAGE_HOME%\bin\jpackage.exe" set "JPACKAGE_EXE=%JPACKAGE_HOME%\bin\jpackage.exe"
if not defined JPACKAGE_EXE for /d %%D in ("C:\Program Files\Java\java17\jdk-*") do if exist "%%~fD\bin\jpackage.exe" set "JPACKAGE_EXE=%%~fD\bin\jpackage.exe"
if not defined JPACKAGE_EXE for /d %%D in ("C:\Program Files\Java\java18\jdk-*") do if exist "%%~fD\bin\jpackage.exe" set "JPACKAGE_EXE=%%~fD\bin\jpackage.exe"
if not defined JPACKAGE_EXE (
    echo [ERROR] 未找到 jpackage，请安装 JDK 17+ 并设置 JPACKAGE_HOME 指向 JDK 目录
    exit /b 1
)

echo [INFO] jpackage: %JPACKAGE_EXE%
echo [INFO] 版本: %EXE_VERSION%

call mvn -Pexe clean package -Dexe.version=%EXE_VERSION% -Djpackage.exe="%JPACKAGE_EXE%"
if errorlevel 1 (
    echo [ERROR] 打包失败
    exit /b 1
)

echo [OK] 程序目录: %~dp0dist\QDAttendanceCheck-%EXE_VERSION%-win-x64
echo [OK] 压缩包:   %~dp0dist\QDAttendanceCheck-%EXE_VERSION%-win-x64.zip
echo [OK] 外部配置: dist\QDAttendanceCheck-%EXE_VERSION%-win-x64\QDAttendanceCheck\application-local.yml
endlocal
