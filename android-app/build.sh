#!/bin/sh
# Builds the APK without Android Studio, on Ubuntu or Debian. Needs:
#   apt install aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 openjdk-21-jdk-headless
set -eu
cd "$(dirname "$0")"
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
SRC=app/src/main
if [ ! -f signing.p12 ]; then
    echo "signing.p12 is missing. See 'Building the app' in README.md." >&2
    exit 1
fi
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
mkdir "$OUT/gen" "$OUT/classes"

# Gradle takes the package name from build.gradle, aapt needs it in the manifest.
sed 's|<manifest |<manifest package="be.sm08p.ledbridge" |' "$SRC/AndroidManifest.xml" > "$OUT/AndroidManifest.xml"
aapt package -f -M "$OUT/AndroidManifest.xml" -S "$SRC/res" -I "$SDK" -J "$OUT/gen" -F "$OUT/app.apk" \
    --min-sdk-version 21 --target-sdk-version 29 --version-code 1 --version-name 1.0.0
find "$SRC/java" "$OUT/gen" -name '*.java' > "$OUT/sources"
javac -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$SDK" -d "$OUT/classes" @"$OUT/sources"
dalvik-exchange --dex --min-sdk-version=21 --output="$OUT/classes.dex" "$OUT/classes"
(cd "$OUT" && aapt add app.apk classes.dex > /dev/null)
zipalign -f 4 "$OUT/app.apk" "$OUT/aligned.apk"
apksigner sign --ks signing.p12 --ks-type PKCS12 --ks-key-alias led --ks-pass pass:sm08p-led \
    --out ../SM08P-LED-Bridge.apk "$OUT/aligned.apk"
rm -f ../SM08P-LED-Bridge.apk.idsig
echo "Built SM08P-LED-Bridge.apk"
