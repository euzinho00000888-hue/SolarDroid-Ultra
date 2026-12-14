#!/usr/bin/env bash
# Compila o SolarDroid Ultra num PC com Linux/macOS ou no GitHub Actions.
# Precisa do Android SDK (variável ANDROID_HOME) e de um JDK.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:?defina ANDROID_HOME com a pasta do Android SDK}"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAR="$(ls -d "$SDK"/platforms/android-3[4-9]*/android.jar | sort -V | head -1)"
OUT=out
rm -rf "$OUT"; mkdir -p "$OUT"/{classes,dex,gen,apk/lib,apk/assets}

echo "== recursos"
"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$JAR" --manifest AndroidManifest.xml \
  --custom-package com.mkapp.solardroid --java "$OUT/gen" "$OUT/res.zip"

echo "== java"
CP="libs/jnlua-only.jar:libs/apksig-android-4.1.1.jar"
# android.jar vai no classpath (e não no bootclasspath) porque a engine usa lambdas
javac -nowarn -encoding UTF-8 -source 8 -target 8 -classpath "$JAR:$CP" \
  -d "$OUT/classes" $(find src "$OUT/gen" -name '*.java')
(cd "$OUT/classes" && jar cf ../app.jar .)

echo "== dex"
"$BT/d8" --release --min-api 21 --lib "$JAR" --output "$OUT/dex" \
  "$OUT/app.jar" libs/jnlua-only.jar libs/apksig-android-4.1.1.jar

echo "== empacotando"
cp -r lib/. "$OUT/apk/lib/"
cp -r assets/. "$OUT/apk/assets/"
cp "$OUT/res.zip" "$OUT/apk/assets/tools/res.zip"
cp "$OUT/dex/"*.dex "$OUT/apk/"
(cd "$OUT/apk" && zip -qr ../base.apk .)
"$BT/zipalign" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks assets/tools/solardroid.keystore --ks-type pkcs12 \
  --ks-key-alias solardroid --ks-pass pass:solardroid123 \
  --out "$OUT/SolarDroid-Ultra.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/SolarDroid-Ultra.apk"
echo "PRONTO: $OUT/SolarDroid-Ultra.apk"
