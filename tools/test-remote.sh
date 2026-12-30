#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/remote-tests
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -encoding UTF-8 -d out/remote-tests \
  app/src/app/seirama/tv/SabrinaRemote.java app/src/app/seirama/tv/SkyworthRemote.java app/src/app/seirama/tv/TclRemote.java \
  app/src/app/seirama/tv/SleepSteps.java app/src/app/seirama/tv/PhilipsRemote.java \
  tests/SabrinaRemoteTest.java tests/SkyworthRemoteTest.java tests/TclRemoteTest.java tests/SleepStepsTest.java tests/PhilipsRemoteTest.java
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/remote-tests app.seirama.tv.SabrinaRemoteTest
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/remote-tests app.seirama.tv.SkyworthRemoteTest
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/remote-tests app.seirama.tv.TclRemoteTest
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/remote-tests app.seirama.tv.SleepStepsTest
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/remote-tests app.seirama.tv.PhilipsRemoteTest
