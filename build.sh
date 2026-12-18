#!/bin/bash
set -e
export JAVA_HOME=$HOME/android/jdk17
export PATH=$JAVA_HOME/bin:$PATH
SDK=$HOME/android/sdk
BT=$SDK/build-tools/34.0.0
AJ=$SDK/platforms/android-34/android.jar
cd "$(dirname "$0")"

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "== aapt2 compile =="
$BT/aapt2 compile --dir res -o build/res.zip

echo "== aapt2 link =="
$BT/aapt2 link -o build/unsigned.apk -I "$AJ" \
  --manifest AndroidManifest.xml \
  -R build/res.zip \
  --java build/gen \
  --min-sdk-version 21 --target-sdk-version 34 \
  --version-code 2 --version-name 1.01 \
  --auto-add-overlay

echo "== javac =="
find src build/gen -name "*.java" > build/sources.txt
javac -nowarn -source 8 -target 8 -bootclasspath "$AJ" -d build/classes @build/sources.txt

echo "== d8 =="
find build/classes -name "*.class" > build/classes.txt
$BT/d8 --release --lib "$AJ" --min-api 21 --output build/dex @build/classes.txt

echo "== package =="
cp build/unsigned.apk build/stage.apk
(cd build/dex && zip -q ../stage.apk classes.dex)
$BT/zipalign -f -p 4 build/stage.apk build/aligned.apk

if [ ! -f jinlu.keystore ]; then
  keytool -genkeypair -keystore jinlu.keystore -alias jinlu -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass jinlu123456 -keypass jinlu123456 \
    -dname "CN=Jinlu Music, OU=Jinlu, O=Jinlu, L=Yuhuan, S=Zhejiang, C=CN" >/dev/null 2>&1
fi

$BT/apksigner sign --ks jinlu.keystore --ks-pass pass:jinlu123456 --key-pass pass:jinlu123456 \
  --out jinlu-music-1.01.apk build/aligned.apk

$BT/apksigner verify --print-certs jinlu-music-1.01.apk | head -5
ls -lh jinlu-music-1.01.apk
echo "BUILD OK"
