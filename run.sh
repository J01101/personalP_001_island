#!/bin/sh
# 컴파일 후 실행. 추가 옵션은 그대로 넘어간다. 예: ./run.sh --seed 42
cd "$(dirname "$0")"
mkdir -p out && javac -encoding UTF-8 -sourcepath src -d out src/*.java && java -Dfile.encoding=UTF-8 -cp out Main "$@"
