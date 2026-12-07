@echo off
rem Sets up the driver if needed, compiles if needed, then starts the application.
setlocal
cd /d "%~dp0"
call setup_jdbc.bat
if errorlevel 1 goto failed
if exist out\Main.class goto start
call compile.bat
if errorlevel 1 exit /b 1

:start
java -XX:+IgnoreUnrecognizedVMOptions --enable-native-access=ALL-UNNAMED -cp "out;lib\*" Main
if errorlevel 1 goto failed
exit /b 0

:failed
pause
exit /b 1
