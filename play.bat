@echo off
chcp 65001 >nul
rem 섬의 수호령 PC 버전 실행. 더블클릭하면 됩니다. 실행 기록은 log.txt 에 남습니다.
cd /d "%~dp0"
echo 섬의 수호령을 실행합니다. 처음 한 번은 필요한 파일을 내려받느라 몇 분 걸릴 수 있어요.
echo 실행 기록: %~dp0log.txt
call gradlew.bat desktop:run %* > log.txt 2>&1
if errorlevel 1 (
    echo.
    echo 실행 중 문제가 생겼습니다. log.txt 마지막 부분:
    echo ------------------------------------------------------------
    powershell -NoProfile -Command "Get-Content -Path 'log.txt' -Tail 40 -Encoding UTF8"
    echo ------------------------------------------------------------
    echo log.txt 파일을 보내 주시면 원인을 찾아 드릴게요.
    pause
)
