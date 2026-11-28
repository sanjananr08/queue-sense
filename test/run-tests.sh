#!/usr/bin/env sh
# Runs the plain-Java self test. Needs only a JDK (no Maven). If target/queuesense.jar exists, the SQLite checks run too.
set -e
cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
javac -d "$OUT/main" $(find src/main/java -name '*.java')
CP="$OUT/main:src/main/resources"
if [ -f target/queuesense.jar ]; then CP="$CP:target/queuesense.jar"; fi
javac -cp "$CP" -d "$OUT/test" test/SelfTest.java
java -cp "$CP:$OUT/test" SelfTest
