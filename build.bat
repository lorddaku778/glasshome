@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "SDK=C:\android"
if defined ANDROID_HOME set "SDK=%ANDROID_HOME%"
if defined ANDROID_SDK_ROOT set "SDK=%ANDROID_SDK_ROOT%"

set "JAR=%SDK%\platforms\android-31\android.jar"
if not exist "%JAR%" (
    echo Error: "%JAR%" not found.
    echo Set ANDROID_HOME or install platforms;android-31 in C:\android.
    exit /b 1
)

set "BT=%SDK%\build-tools\31.0.0"
if not exist "%BT%\aapt.exe" (
    for /d %%D in ("%SDK%\build-tools\*") do (
        if exist "%%D\aapt.exe" set "BT=%%D"
    )
)
if not exist "%BT%\aapt.exe" (
    echo Error: build-tools not found under "%SDK%\build-tools".
    exit /b 1
)

echo Using SDK jar: %JAR%
echo Using build-tools: %BT%

if exist build rmdir /s /q build
mkdir build\classes

javac --release 8 -Xlint:-options -classpath "%JAR%" -d build\classes src\com\example\glassphone\*.java || exit /b 1
jar cf build\classes.jar -C build\classes . || exit /b 1
call "%BT%\d8.bat" --lib "%JAR%" --output build build\classes.jar || exit /b 1
"%BT%\aapt.exe" package -f -M AndroidManifest.xml -A assets -I "%JAR%" -F build\u.apk || exit /b 1

pushd build
"%BT%\aapt.exe" add u.apk classes.dex >nul || exit /b 1
popd

"%BT%\zipalign.exe" -f 4 build\u.apk build\a.apk || exit /b 1
if not exist glasshome.keystore (
    keytool -genkeypair -keystore glasshome.keystore -storepass glasshome -keypass glasshome -alias gh -keyalg RSA -keysize 2048 -validity 10000 -dname CN=GlassHome || exit /b 1
)
call "%BT%\apksigner.bat" sign --ks glasshome.keystore --ks-pass pass:glasshome --v1-signing-enabled true --v2-signing-enabled true --out GlassHome-v5.apk build\a.apk || exit /b 1

echo Built GlassHome-v5.apk successfully!
echo Install with: adb install -r GlassHome-v5.apk
