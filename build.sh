#!/bin/sh
# Builds out/RetroWriter.jar with plain javac (JDK 21+). Usage: ./build.sh [run]
set -e
cd "$(dirname "$0")"
rm -rf out/classes
mkdir -p out/classes
find src -name '*.java' > out/sources.txt
javac -encoding UTF-8 --release 21 -Xlint:all,-serial,-this-escape -d out/classes @out/sources.txt
jar --create --file out/RetroWriter.jar --main-class retrowriter.Main -C out/classes .
echo "Built out/RetroWriter.jar"
if [ "$1" = "run" ]; then java -jar out/RetroWriter.jar; fi
