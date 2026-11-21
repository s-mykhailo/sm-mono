#!/bin/sh
# Збірка без Gradle. Потрібні: JDK 17+, Android SDK (platforms;android-35, build-tools;35.0.0)
set -e
# Signing: set SM_KS (path to keystore, default smmono.jks) and SM_KS_PASS.
: "${SM_KS_PASS:?Set SM_KS_PASS (keystore password)}"
KS=${SM_KS:-smmono.jks}
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
BT=$SDK/build-tools/35.0.0
AJ=$SDK/platforms/android-35/android.jar
rm -rf build && mkdir -p build/gen build/classes build/dex
$BT/aapt2 compile --dir res -o build/res.zip
$BT/aapt2 link -o build/base.apk -I $AJ --manifest AndroidManifest.xml --min-sdk-version 33 --target-sdk-version 35 --java build/gen build/res.zip
javac -source 17 -target 17 -classpath $AJ -d build/classes $(find src build/gen -name '*.java')
$BT/d8 --min-api 33 --lib $AJ --output build/dex $(find build/classes -name '*.class')
cp build/base.apk build/unsigned.apk && (cd build/dex && zip -q ../unsigned.apk classes.dex)
$BT/zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f "$KS" ] || keytool -genkeypair -keystore "$KS" -storepass "$SM_KS_PASS" -keypass "$SM_KS_PASS" -alias smmono -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=S-Mykhailo"
$BT/apksigner sign --ks "$KS" --ks-pass env:SM_KS_PASS --out SM-Mono.apk build/aligned.apk
echo "Готово: SM-Mono.apk"
