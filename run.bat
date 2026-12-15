@echo off
chcp 65001 > nul
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -sourcepath src -d out src\*.java || (pause & exit /b 1)
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out Main %*
echo.
echo 게임 기록은 logs 폴더에 저장됩니다.
pause
