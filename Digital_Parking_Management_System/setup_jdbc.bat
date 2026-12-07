@echo off
rem Downloads the SQLite JDBC driver from Maven Central into the lib folder (needed once).
setlocal
cd /d "%~dp0"
set "VERSION=3.54.1.0"
set "JAR=lib\sqlite-jdbc-%VERSION%.jar"
set "URL=https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/%VERSION%/sqlite-jdbc-%VERSION%.jar"

if exist "lib\sqlite-jdbc*.jar" goto present
if not exist lib mkdir lib
echo Downloading SQLite JDBC driver %VERSION% ...
curl -f -L -o "%JAR%" "%URL%"
if errorlevel 1 goto failed
echo [OK] Driver saved to %JAR%
exit /b 0

:present
echo [OK] SQLite JDBC driver is already in the lib folder.
exit /b 0

:failed
if exist "%JAR%" del "%JAR%"
echo [ERROR] Download failed. Download this file in a browser and put it in the lib folder:
echo   %URL%
exit /b 1
