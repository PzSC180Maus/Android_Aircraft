@echo off
cd /d "%~dp0"

if not defined JAVA_HOME if exist "D:\android\jbr\bin\javac.exe" set "JAVA_HOME=D:\android\jbr"

if defined JAVA_HOME (
    set "JAVAC=%JAVA_HOME%\bin\javac.exe"
    set "JAVA=%JAVA_HOME%\bin\java.exe"
) else (
    set "JAVAC=javac"
    set "JAVA=java"
)

if not exist out mkdir out
"%JAVAC%" -encoding UTF-8 --add-modules jdk.httpserver -d out src\aircraftserver\*.java
if errorlevel 1 goto :error
"%JAVA%" --add-modules jdk.httpserver -cp out aircraftserver.AircraftServer
goto :eof

:error
echo.
echo Server compile failed. Install JDK 11+ and set JAVA_HOME, or put javac/java on PATH.
pause
