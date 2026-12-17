@echo off
rem Island Guardian - PC (graphic) version. Double-click to play.
rem Keep this file ASCII only with CRLF line endings (Windows cmd breaks on UTF-8 / LF).
cd /d "%~dp0"
echo Starting the game. The first run downloads files and can take a few minutes.
echo Run log: %~dp0log.txt
call gradlew.bat desktop:run %* > log.txt 2>&1
if errorlevel 1 (
    echo.
    echo Something went wrong. Last lines of log.txt:
    echo ------------------------------------------------------------
    powershell -NoProfile -Command "Get-Content -Path 'log.txt' -Tail 40 -Encoding UTF8"
    echo ------------------------------------------------------------
    echo Please send log.txt to find the cause.
    pause
)
