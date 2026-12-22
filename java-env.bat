@echo off
rem Return JDK to the caller (which uses setlocal); no permanent settings.
set "JDK="
set "JAVA_TOOL=java.exe"
if /I "%~1"=="javac" set "JAVA_TOOL=javac.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\%JAVA_TOOL%" set "JDK=%JAVA_HOME%"
if defined JDK exit /b 0
for /f "delims=" %%J in ('where %JAVA_TOOL% 2^>nul') do if not defined JDK for %%D in ("%%~dpJ..") do set "JDK=%%~fD"
if defined JDK if exist "%JDK%\bin\%JAVA_TOOL%" exit /b 0
echo [ERROR] Java 17+ not found. Install a JDK 17 or newer.
echo         Set JAVA_HOME to its folder or add its bin folder to PATH.
exit /b 1
