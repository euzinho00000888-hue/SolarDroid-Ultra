#!/usr/bin/env bash
# Testes que rodam no PC, sem Android.
set -euo pipefail
cd "$(dirname "$0")/.."
T="$(mktemp -d)"
S=src/com/mkapp/solardroid
javac -encoding UTF-8 -d "$T" $S/LuaTools.java $S/FileUtil.java $S/Exporter.java $S/Templates.java $S/AiProtocol.java $S/ProjectCheck.java $S/PluginTools.java tests/ToolsTest.java tests/AiTest.java tests/PluginTest.java
java -cp "$T" ToolsTest "$T/envio.zip"
java -cp "$T" AiTest
java -cp "$T" PluginTest
bash tests/push_test.sh "$T/envio.zip"
bash tests/pc_build_test.sh
rm -rf "$T"
