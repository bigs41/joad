@echo off

echo =======================================================
echo          Building EchoLoad to .EXE Distribution        
echo =======================================================
echo.

cd /d "%~dp0"

REM 1. Setup Java and Maven Environment
if exist "D:\Project\loadtest\tools\jdk-17.0.20.1+1\bin\javac.exe" (
    set "JAVA_HOME=D:\Project\loadtest\tools\jdk-17.0.20.1+1"
) else if exist "C:\Program Files\Chat2DB Community\runtime\bin\javac.exe" (
    set "JAVA_HOME=C:\Program Files\Chat2DB Community\runtime"
)
set "MAVEN_BIN=D:\Project\loadtest\tools\apache-maven-3.9.6\bin"
set "PATH=%JAVA_HOME%\bin;%MAVEN_BIN%;%PATH%"

REM 2. Check Java Compiler
if exist "%JAVA_HOME%\bin\javac.exe" goto CHECK_CSC
echo [ERROR] JDK not found at "%JAVA_HOME%".
echo Please install or configure a valid JDK 17+ path.
if not "%1"=="--no-pause" pause
exit /b 1

:CHECK_CSC
set CSC=C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe
if exist "%CSC%" goto DO_BUILD
set CSC=C:\Windows\Microsoft.NET\Framework\v4.0.30319\csc.exe
if exist "%CSC%" goto DO_BUILD
echo [ERROR] C# Compiler (csc.exe) not found in Microsoft.NET Framework 4.0.
if not "%1"=="--no-pause" pause
exit /b 1

:DO_BUILD
REM 3. Package Jar and Copy Dependencies with Maven (avoid deleting target\classes if dev mode is running)
echo [1/5] Compiling Java code and packaging JAR...
call "%MAVEN_BIN%\mvn.cmd" package -DskipTests
if errorlevel 1 goto BUILD_FAIL

echo [2/5] Collecting library dependencies...
call "%MAVEN_BIN%\mvn.cmd" dependency:copy-dependencies -DoutputDirectory=target\lib
if errorlevel 1 goto BUILD_FAIL

REM 4. Bundle Distribution Directories & JRE Runtime
echo [3/5] Assembling standalone distribution package...
if not exist "dist\EchoLoad\lib" mkdir "dist\EchoLoad\lib"

copy /y "target\loadtest-gui-1.0.0.jar" "dist\EchoLoad\loadtest-gui-1.0.0.jar" >nul
copy /y "target\loadtest-gui-1.0.0.jar" "loadtest-gui-1.0.0.jar" >nul
copy /y "install-surrealdb.ps1" "dist\EchoLoad\install-surrealdb.ps1" >nul
copy /y "surrealdb.properties.example" "dist\EchoLoad\surrealdb.properties.example" >nul
copy /y "SURREALDB.md" "dist\EchoLoad\SURREALDB.md" >nul
xcopy /y /e /q "target\lib\*" "dist\EchoLoad\lib\" >nul

echo [4/5] Bundling standalone Java 17 Runtime...
if not exist "dist\EchoLoad\runtime\bin\javaw.exe" (
    robocopy "%JAVA_HOME%" "dist\EchoLoad\runtime" /E /NFL /NDL /NJH /NJS /nc /ns /np >nul
)

REM 5. Compile C# Native Launcher directly into both locations
echo [5/5] Compiling EchoLoad.exe native launcher...
"%CSC%" /nologo /target:winexe /optimize+ /out:"dist\EchoLoad\EchoLoad.exe" "Launcher.cs"
if errorlevel 1 goto BUILD_FAIL
"%CSC%" /nologo /target:winexe /optimize+ /out:"EchoLoad.exe" "Launcher.cs"
if errorlevel 1 goto BUILD_FAIL

echo.
echo =======================================================
echo              BUILD SUCCESSFUL!                         
echo =======================================================
echo.
echo Standalone folder: "%~dp0dist\EchoLoad"
echo Executable file:   "%~dp0dist\EchoLoad\EchoLoad.exe"
echo Root executable:   "%~dp0EchoLoad.exe"
echo.
if not "%1"=="--no-pause" pause
exit /b 0

:BUILD_FAIL
echo.
echo [ERROR] Build encountered an error!
echo.
if not "%1"=="--no-pause" pause
exit /b 1
