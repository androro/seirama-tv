#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/choice-tests
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -encoding UTF-8 -d out/choice-tests \
  app/src/app/seirama/tv/TheirChoice.java tests/TheirChoiceTest.java
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/choice-tests app.seirama.tv.TheirChoiceTest
