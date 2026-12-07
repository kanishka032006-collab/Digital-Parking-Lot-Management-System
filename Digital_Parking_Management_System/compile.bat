@echo off
rem Compiles all Java sources into the out folder.
setlocal
cd /d "%~dp0"
where javac >nul 2>nul
if errorlevel 1 goto nojdk
if exist out rmdir /s /q out
mkdir out
javac --release 11 -encoding UTF-8 -d out src\*.java
if errorlevel 1 goto failed
echo [OK] Compilation successful.
exit /b 0

:nojdk
echo [ERROR] javac not found. Install JDK 11 or newer and add its bin folder to PATH.
pause
exit /b 1

:failed
echo [ERROR] Compilation failed.
pause
exit /b 1
