#!/bin/bash
# Builds HER.apk without Gradle: aapt2 + javac + d8 + apksigner. Copy the newest HER.html into assets/ first.
set -e
cd "$(dirname "$0")"
SDK="$LOCALAPPDATA/Android/Sdk"; BT="$SDK/build-tools/36.0.0"; AJ="$SDK/platforms/android-37.0/android.jar"
JBR="/c/Program Files/Android/Android Studio/jbr/bin"; export PATH="$JBR:$PATH"
rm -rf build && mkdir -p build/classes build/dex
"$BT/aapt2.exe" compile --dir res -o build/res.zip
"$BT/aapt2.exe" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 --version-code 1 --version-name 1.0 -A assets build/res.zip
javac -nowarn --release 8 -classpath "$AJ" -d build/classes src/com/her/app/MainActivity.java 2>&1 | grep -v "^Note\|warning" || true
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --lib "$AJ" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && "$BT/aapt.exe" add ../base.apk classes.dex)
"$BT/zipalign.exe" -f 4 build/base.apk build/aligned.apk
[ -f her.keystore ] || keytool -genkeypair -keystore her.keystore -storepass herher -keypass herher -alias her -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=HER"
java -jar "$BT/lib/apksigner.jar" sign --ks her.keystore --ks-pass pass:herher --key-pass pass:herher --out HER.apk build/aligned.apk
java -jar "$BT/lib/apksigner.jar" verify HER.apk && ls -la HER.apk
