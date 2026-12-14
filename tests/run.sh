#!/usr/bin/env bash
# Testes que rodam no PC, sem Android.
set -euo pipefail
cd "$(dirname "$0")/.."
T="$(mktemp -d)"
S=src/com/mkapp/solardroid
javac -encoding UTF-8 -d "$T" $S/LuaTools.java $S/FileUtil.java $S/Exporter.java $S/Templates.java tests/ToolsTest.java
java -cp "$T" ToolsTest "$T/envio.zip"
bash tests/push_test.sh "$T/envio.zip"
rm -rf "$T"
