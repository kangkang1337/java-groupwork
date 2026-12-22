@echo off
setlocal
cd /d "%~dp0"

rem =====================================================================
rem  Endurance Strategy self-check
rem  Runs the JSON/data layer test suite.
rem =====================================================================
call "%~dp0java-env.bat" java
if errorlevel 1 exit /b 1

if not exist "out\classes\com\endurance\dev\DataCheck.class" (
    call "%~dp0build.bat"
    if errorlevel 1 (
        echo [ERROR] Build failed.
        pause
        exit /b 1
    )
)

"%JDK%\bin\java.exe" --module-path "lib" --add-modules javafx.controls,javafx.graphics ^
    -cp "out\classes" com.endurance.dev.DataCheck
set RESULT=%errorlevel%

echo.
if %RESULT%==0 (
    echo ALL CHECKS PASSED
) else (
    echo SOME CHECKS FAILED
)
pause
exit /b %RESULT%
