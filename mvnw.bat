@echo off
setlocal
if exist "%~dp0..\tools\apache-maven-3.9.6\bin\mvn.cmd" (
    call "%~dp0..\tools\apache-maven-3.9.6\bin\mvn.cmd" %*
    exit /b
)
where mvn.cmd >nul 2>&1
if errorlevel 1 (
    echo Maven was not found. Install Maven and add its bin directory to PATH.
    exit /b 1
)
call mvn.cmd %*
exit /b
