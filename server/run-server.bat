@echo off
setlocal
cd /d "%~dp0"

rem Usage: run-server.bat [battlePort] [httpPort]    default: 8888 8080
rem e.g. if 8080 is taken by another program: run-server.bat 8888 8081
set "BATTLE_PORT=%~1"
set "HTTP_PORT=%~2"
if "%BATTLE_PORT%"=="" set "BATTLE_PORT=8888"
if "%HTTP_PORT%"=="" set "HTTP_PORT=8080"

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
if errorlevel 1 goto :compile_error

"%JAVA%" --add-modules jdk.httpserver -cp out aircraftserver.AircraftServer %BATTLE_PORT% %HTTP_PORT%
if errorlevel 1 goto :run_error
goto :eof

:compile_error
echo.
echo [ERROR] compile failed. Install JDK 11+ and set JAVA_HOME, or put javac/java on PATH.
pause
goto :eof

:run_error
echo.
echo [ERROR] server stopped abnormally.
echo   "Address already in use" means another program owns that port.
echo   The exact retry command is printed just above; or try:
echo       run-server.bat %BATTLE_PORT% 8081
echo       run-server.bat 8889 8080
pause
goto :eof
