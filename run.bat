@echo off
rem Island Guardian - console (text) version. Graphic version: play.bat
rem Keep this file ASCII only with CRLF line endings (Windows cmd breaks on UTF-8 / LF).
chcp 65001 > nul
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -sourcepath engine\src\main\java;console\src\main\java -d out console\src\main\java\island\console\Main.java engine\src\main\java\island\engine\Defs.java || (pause & exit /b 1)
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out island.console.Main %*
echo.
echo Game logs are saved in the logs folder.
pause
