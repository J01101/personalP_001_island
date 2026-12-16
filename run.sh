#!/bin/sh
# 콘솔 버전: 컴파일 후 실행. 추가 옵션은 그대로 넘어간다. 예: ./run.sh --seed 42
# (그래픽 버전은 ./gradlew desktop:run)
cd "$(dirname "$0")"
mkdir -p out && javac -encoding UTF-8 -sourcepath engine/src/main/java:console/src/main/java -d out \
  console/src/main/java/island/console/Main.java engine/src/main/java/island/engine/Defs.java \
  && java -Dfile.encoding=UTF-8 -cp out island.console.Main "$@"
