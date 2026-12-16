@echo off
chcp 65001 > nul
rem 콘솔 버전 실행. (그래픽 버전은 gradlew desktop:run)
cd /d "%~dp0"
if not exist out mkdir out
javac -encoding UTF-8 -sourcepath engine\src\main\java;console\src\main\java -d out console\src\main\java\island\console\Main.java engine\src\main\java\island\engine\Defs.java || (pause & exit /b 1)
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp out island.console.Main %*
echo.
echo 게임 기록은 logs 폴더에 저장됩니다.
pause
