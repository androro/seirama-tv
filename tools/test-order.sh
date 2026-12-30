#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/order-tests
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -encoding UTF-8 -d out/order-tests \
  app/src/app/seirama/tv/VisibleOrder.java tests/VisibleOrderTest.java \
  app/src/app/seirama/tv/Folders.java tests/FoldersTest.java
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/order-tests app.seirama.tv.VisibleOrderTest
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/order-tests app.seirama.tv.FoldersTest
