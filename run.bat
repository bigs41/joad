@echo off
set "JAVA_HOME=C:\Program Files\Chat2DB Community\runtime"
set "PATH=%JAVA_HOME%\bin;d:\Project\loadtest\tools\apache-maven-3.9.6\bin;%PATH%"
echo Starting EchoLoad JMeter GUI with JavaFX...
"d:\Project\loadtest\tools\apache-maven-3.9.6\bin\mvn.cmd" javafx:run
pause
