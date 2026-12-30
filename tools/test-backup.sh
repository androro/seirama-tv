#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p out/backup-tests
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" -encoding UTF-8 -d out/backup-tests \
  app/src/app/seirama/tv/BackupRules.java tests/BackupRulesTest.java
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp out/backup-tests app.seirama.tv.BackupRulesTest
if command -v python3 >/dev/null; then python3 tests/settings_tool_test.py; else python tests/settings_tool_test.py; fi
