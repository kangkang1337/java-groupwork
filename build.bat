@echo off
setlocal
cd /d "%~dp0"

rem =====================================================================
rem  Endurance Strategy build script
rem  Java is detected from JAVA_HOME or PATH.
rem  Only entry points need to be listed: -sourcepath resolves the rest.
rem =====================================================================
call "%~dp0java-env.bat" javac
if errorlevel 1 exit /b 1

echo [1/3] Cleaning output...
if exist "out\classes" rmdir /s /q "out\classes"
mkdir "out\classes"

echo [2/3] Compiling Java sources...
"%JDK%\bin\javac.exe" --release 17 -encoding UTF-8 -g -d "out\classes" -sourcepath "src\main\java" ^
    --module-path "lib" --add-modules javafx.controls,javafx.graphics ^
    "src\main\java\com\endurance\App.java" ^
    "src\main\java\com\endurance\dev\SnapshotTool.java" ^
    "src\main\java\com\endurance\dev\RaceCli.java" ^
    "src\main\java\com\endurance\dev\SimDebug.java" ^
    "src\main\java\com\endurance\dev\BalanceLab.java" ^
    "src\main\java\com\endurance\dev\DataCheck.java" ^
    "src\main\java\com\endurance\dev\PlayCheck.java" ^
    "src\main\java\com\endurance\dev\AiCheck.java" ^
    "src\main\java\com\endurance\dev\AiDebug.java" ^
    "src\main\java\com\endurance\dev\ReviewCheck.java" ^
    "src\main\java\com\endurance\dev\NetCheck.java" ^
    "src\main\java\com\endurance\dev\LogSnapshot.java" ^
    "src\main\java\com\endurance\dev\RealDataCheck.java" ^
    "src\main\java\com\endurance\dev\SettingsSnapshot.java" ^
    "src\main\java\com\endurance\dev\CalendarSnapshot.java" ^
    "src\main\java\com\endurance\dev\RateCheck.java" ^
    "src\main\java\com\endurance\dev\FetchTracks.java" ^
    "src\main\java\com\endurance\dev\TrackCheck.java" ^
    "src\main\java\com\endurance\dev\ReviewSnapshot.java" ^
    "src\main\java\com\endurance\dev\ServerMain.java" ^
    "src\main\java\com\endurance\dev\ClientMain.java" ^
    "src\main\java\com\endurance\dev\StartSnapshot.java"
if errorlevel 1 (
    echo.
    echo [ERROR] Compilation failed.
    exit /b 1
)

echo [3/3] Copying resources...
if exist "src\main\resources" xcopy /E /I /Y /Q "src\main\resources\*" "out\classes\" >nul

echo.
echo BUILD OK  -^>  out\classes
exit /b 0
