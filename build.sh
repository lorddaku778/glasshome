#!/bin/sh
# Builds GlassHome-v5.apk on Linux / macOS / Termux
# Needs: JDK 8+ (javac, keytool), aapt, d8 (or dalvik-exchange), apksigner, zipalign (optional), android.jar
set -e
cd "$(dirname "$0")"

J=""
for cand in \
    "./android.jar" \
    "$ANDROID_HOME/platforms/android-31/android.jar" \
    "$ANDROID_SDK_ROOT/platforms/android-31/android.jar" \
    "/usr/lib/android-sdk/platforms/android-31/android.jar" \
    "/usr/lib/android-sdk/platforms/android-30/android.jar" \
    "/usr/lib/android-sdk/platforms/android-29/android.jar" \
    "/usr/lib/android-sdk/platforms/android-23/android.jar"; do
    if [ -f "$cand" ]; then J="$cand"; break; fi
done

if [ -z "$J" ]; then
    echo "Error: android.jar not found. Place android.jar here or set ANDROID_HOME." >&2
    exit 1
fi
echo "Using SDK jar: $J"

rm -rf build && mkdir -p build/classes
javac --release 8 -Xlint:-options -classpath "$J" -d build/classes src/com/example/glassphone/*.java

if command -v d8 >/dev/null 2>&1; then
    d8 --lib "$J" --output build $(find build/classes -name '*.class')
else
    dalvik-exchange --dex --output=build/classes.dex build/classes
fi

aapt package -f -M AndroidManifest.xml -A assets -I "$J" -F build/u.apk
(cd build && aapt add u.apk classes.dex >/dev/null)

IN_APK="build/u.apk"
if command -v zipalign >/dev/null 2>&1; then
    zipalign -f 4 build/u.apk build/a.apk
    IN_APK="build/a.apk"
else
    echo "Warning: zipalign not found, signing unaligned APK"
fi

[ -f glasshome.keystore ] || keytool -genkeypair -keystore glasshome.keystore -storepass glasshome -keypass glasshome -alias gh -keyalg RSA -keysize 2048 -validity 10000 -dname CN=GlassHome
apksigner sign --ks glasshome.keystore --ks-pass pass:glasshome --v1-signing-enabled true --v2-signing-enabled true --out GlassHome-v5.apk "$IN_APK"
echo "Built GlassHome-v5.apk"
