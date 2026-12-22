@echo off
setlocal
cd /d "%~dp0"

rem =====================================================================
rem  Multiplayer server.
rem    server.bat                  port 7777, 20 laps, 800 ms per lap
rem    server.bat 7777 40 500      port / laps / ms per lap
rem =====================================================================
call "%~dp0java-env.bat" java
if errorlevel 1 exit /b 1

if not exist "out\classes\com\endurance\dev\ServerMain.class" (
    call "%~dp0build.bat"
    if errorlevel 1 (
        echo [ERROR] Build failed.
        pause
        exit /b 1
    )
)

"%JDK%\bin\java.exe" --module-path "lib" --add-modules javafx.controls,javafx.graphics ^
    -cp "out\classes" com.endurance.dev.ServerMain %*
pause
