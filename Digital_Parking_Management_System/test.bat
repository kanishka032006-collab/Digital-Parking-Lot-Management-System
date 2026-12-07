@echo off
rem Runs the automated tests against a temporary database (your data is not touched).
setlocal
cd /d "%~dp0"
call setup_jdbc.bat
if errorlevel 1 exit /b 1
if exist out-test rmdir /s /q out-test
mkdir out-test
javac --release 11 -encoding UTF-8 -d out-test src\*.java tests\SystemTest.java
if errorlevel 1 exit /b 1
java -XX:+IgnoreUnrecognizedVMOptions --enable-native-access=ALL-UNNAMED -cp "out-test;lib\*" SystemTest
exit /b %errorlevel%
