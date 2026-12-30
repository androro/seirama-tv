#!/usr/bin/env bash
# Builds SeiramaTV.apk without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
# Needs a JDK (17+) and the Android SDK command-line tools (build-tools 34+, platform android-34). See README.md.
# --generic remains an alias for existing build scripts.
set -euo pipefail
cd "$(dirname "$0")"
if [ "$#" -gt 1 ] || { [ "$#" -eq 1 ] && [ "$1" != --generic ]; }; then
  echo "Usage: bash build.sh [--generic]. Configure the device in Settings on the TV." >&2
  exit 2
fi

# --- Tools
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  for d in "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" /opt/homebrew/share/android-commandlinetools \
           /usr/local/share/android-commandlinetools /usr/lib/android-sdk; do
    if [ -d "$d/build-tools" ]; then SDK="$d"; break; fi
  done
fi
[ -n "$SDK" ] && [ -d "$SDK/build-tools" ] || { echo "Android SDK not found. Install it and set ANDROID_HOME (see README)."; exit 1; }
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
AJ="$(ls -d "$SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -1 || true)"
[ -f "${AJ:-}" ] || { echo "Android platform not found. Run: sdkmanager \"platforms;android-34\""; exit 1; }
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
KEYTOOL="${JAVA_HOME:+$JAVA_HOME/bin/}keytool"
command -v "$JAVAC" >/dev/null 2>&1 || { echo "JDK not found. Install JDK 17 and set JAVA_HOME."; exit 1; }

# Public release metadata only. Preferences and credentials belong to the device.
release_value() {
  grep -E "^[[:space:]]*$1[[:space:]]*=" release.properties | tail -1 | cut -d= -f2- |
    sed -e 's/^[[:space:]]*//' -e 's/[[:space:]]*$//' || true
}
REPO="$(release_value repository)"
CERT="$(release_value certificate_sha256)"
# A public About link alone never enables the updater. Updates also require a pinned signer.
if [ -n "$REPO$CERT" ]; then
  [[ "$REPO" =~ ^[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}$ ]] ||
    { echo "Invalid public GitHub owner/repository."; exit 1; }
  [[ -z "$CERT" || "$CERT" =~ ^[a-f0-9]{64}$ ]] ||
    { echo "Invalid certificate_sha256."; exit 1; }
fi
[ ! -L out ] || { echo "Refusing a symlinked out directory"; exit 1; }
rm -rf -- out/android
mkdir -p out/android/gen/app/seirama/tv out/android/classes
cat > out/android/gen/app/seirama/tv/ReleaseInfo.java <<EOF
package app.seirama.tv;

final class ReleaseInfo {
    static final String REPO = "$REPO";
    static final String CERT = "$CERT";
}
EOF

# --- Build

# Remote keys and widget badges share a single stroked SVG path in a 24-unit viewport.
mkdir -p out/android/res/drawable
compile_symbol() {
    local source="app/assets/symbols/$1.svg" path stroke
    path=$(sed -n 's/.*<path d="\([^"]*\)".*/\1/p' "$source")
    stroke=$(sed -n 's/.*stroke-width="\([^"]*\)".*/\1/p' "$source")
    [[ -n "$path" && -n "$stroke" ]] || { echo "Invalid $source" >&2; exit 1; }
    cat > "out/android/res/drawable/$2.xml" <<EOF
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">
  <path android:pathData="$path" android:strokeColor="#FFFFFFFF" android:strokeWidth="$stroke"
      android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000"/>
</vector>
EOF
}
# GitHub's Invertocat has a solid silhouette and its own 98 by 96 viewport.
github_svg=app/assets/symbols/github.svg
github_path=$(sed -n 's/.*<path d="\([^"]*\)".*/\1/p' "$github_svg")
[[ -n "$github_path" ]] && grep -Fq 'viewBox="0 0 98 96"' "$github_svg" || { echo "Invalid $github_svg" >&2; exit 1; }
cat > out/android/res/drawable/github.xml <<EOF
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="98dp" android:height="96dp" android:viewportWidth="98" android:viewportHeight="96">
  <path android:pathData="$github_path" android:fillColor="#FF000000"/>
</vector>
EOF

for icon in code bug license book people heart chat send; do
    compile_symbol "about_$icon" "about_$icon"
done
compile_symbol dpad dpad_direction
compile_symbol dpad_ok dpad_ok
compile_symbol ambient_cast ambient_cast
compile_symbol ambient_lan ambient_lan
compile_symbol ambient_offline ambient_offline
for widget in network calendar news device prayer; do
    compile_symbol "widget_$widget" "widget_$widget"
done
for icon in home explore apps settings music camera; do
    compile_symbol "nothing_$icon" "nothing_$icon"
done

"$BT/aapt2" compile --dir app/res -o out/android/res.zip
"$BT/aapt2" compile --dir out/android/res -o out/android/res-gen.zip
# Fonts uncompressed: Android reads them straight from the APK.
"$BT/aapt2" link -o out/android/base.apk -I "$AJ" --manifest app/AndroidManifest.xml --java out/android/gen out/android/res.zip out/android/res-gen.zip \
  --min-sdk-version 26 --target-sdk-version 33 -A app/assets -0 ttf
# Windows aapt2 packs assets with backslash separators ("assets/symbols\x.png") and Android
# cannot find them: the home screen loses its icons and fonts. Rename the zip entries to "/".
case "$(uname -s 2>/dev/null)" in
  MINGW*|MSYS*|CYGWIN*)
    cat > out/android/FixAssets.java <<'EOF'
import java.nio.file.*;
import java.util.zip.*;

class FixAssets {
    public static void main(String[] args) throws Exception {
        Path apk = Paths.get(args[0]);
        Path tmp = apk.resolveSibling(apk.getFileName() + ".fixed");
        int renamed = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(apk));
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tmp))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                byte[] data = in.readAllBytes();
                String name = e.getName().replace('\\', '/');
                if (!name.equals(e.getName())) renamed++;
                ZipEntry n = new ZipEntry(name);
                if (e.getMethod() == ZipEntry.STORED) { // Android reads fonts straight from the APK
                    n.setMethod(ZipEntry.STORED);
                    n.setSize(data.length);
                    n.setCompressedSize(data.length);
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    n.setCrc(crc.getValue());
                }
                out.putNextEntry(n);
                out.write(data);
                out.closeEntry();
            }
        }
        if (renamed > 0) Files.move(tmp, apk, StandardCopyOption.REPLACE_EXISTING);
        else Files.delete(tmp);
        System.out.println("FixAssets: renamed " + renamed + " asset paths in " + apk.getFileName());
    }
}
EOF
    "$JAVA" out/android/FixAssets.java out/android/base.apk
    ;;
esac
# On Windows javac separates paths with ";", and d8 and apksigner are .bat files. Git Bash can't start a .bat whose
# path has a space (and the wrappers trip over a JAVA_HOME that has one), so there the jars inside them are run with the
# JDK's java instead; on macOS and Linux the usual executables are used.
CPSEP=:; BAT=; case "$(uname -s 2>/dev/null)" in MINGW*|MSYS*|CYGWIN*) CPSEP=";"; BAT=.bat ;; esac
d8() {
  if [ -n "$BAT" ]; then "$JAVA" -Xmx1024M -Xss1m -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 "$@"
  else "$BT/d8" "$@"; fi
}
apksigner() {
  if [ -n "$BAT" ]; then "$JAVA" -jar "$BT/lib/apksigner.jar" "$@"
  else "$BT/apksigner" "$@"; fi
}
# One pinned dependency provides animated covers and the optional camera player.
JAR="${JAVA_HOME:+$JAVA_HOME/bin/}jar"
AAR=app/teras/libvlc-3.7.8.aar
HASH=ee3392ee90b8dc36bee683191aed1c77a250e8329b8688630d05f8f9486ed726
if [ ! -f "$AAR" ]; then
  curl -fsS 'https://repo.maven.apache.org/maven2/org/videolan/android/libvlc-all/3.7.8/libvlc-all-3.7.8.aar' -o "$AAR"
fi
if command -v sha256sum >/dev/null; then echo "$HASH  $AAR" | sha256sum -c -
else echo "$HASH  $AAR" | shasum -a 256 -c -; fi
mkdir -p out/android/vlc
(cd out/android/vlc && "$JAR" xf "../../../$AAR" classes.jar jni && mv jni lib)
EXTRA=(app/teras/VlcTeras.java app/teras/VlcCover.java)
CP="$AJ${CPSEP}out/android/vlc/classes.jar"
DEX_LIB=(out/android/vlc/classes.jar)
# Package the exact project notices. LICENSE.txt remains the upstream MIT copy for compatibility.
cmp LICENSE-UPSTREAM app/assets/LICENSE.txt
mkdir -p out/android/legal/assets
cp LICENSE out/android/legal/assets/GPL-3.0.txt
cp NOTICE.md THIRD_PARTY_NOTICES.md SOURCES.md out/android/legal/assets/
cp -R licenses/libvlc out/android/legal/assets/libvlc
"$JAR" -u -M -f out/android/base.apk -C out/android/vlc lib -C out/android/legal assets
"$JAVAC" -nowarn -Xlint:-options -source 8 -target 8 -bootclasspath "$AJ$CPSEP$BT/core-lambda-stubs.jar" -classpath "$CP" \
  -encoding UTF-8 -d out/android/classes $(find app/src out/android/gen -name '*.java') "${EXTRA[@]}"
"$JAR" cf out/android/program.jar -C out/android/classes .
d8 --release --min-api 26 --lib "$AJ" --output out/android out/android/program.jar "${DEX_LIB[@]}"
if command -v zip >/dev/null; then (cd out/android && zip -qj base.apk classes.dex)
else "${JAVA_HOME:+$JAVA_HOME/bin/}jar" -u -M -f out/android/base.apk -C out/android classes.dex; fi # Git Bash has no zip
"$BT/zipalign" -f -p 4 out/android/base.apk out/android/aligned.apk

# Keep debug output and release signing separate.
APK=SeiramaTV.apk
if [ -n "${SEIRAMATV_KEYSTORE:-}" ]; then
  [ -n "$CERT" ] || { echo "Release signing requires a pinned certificate in release.properties"; exit 1; }
  [ -n "${SEIRAMATV_KEYSTORE_PASS:-}" ] || { echo "SEIRAMATV_KEYSTORE_PASS is empty"; exit 1; }
  apksigner sign --ks "$SEIRAMATV_KEYSTORE" --ks-pass env:SEIRAMATV_KEYSTORE_PASS --key-pass env:SEIRAMATV_KEYSTORE_PASS \
    --out out/android/signed.apk out/android/aligned.apk
  apksigner verify --print-certs out/android/signed.apk > out/android/certs.txt
  grep -Fxq "Signer #1 certificate SHA-256 digest: $CERT" out/android/certs.txt || { echo "Certificate mismatch"; exit 1; }
else
  APK=SeiramaTV-debug.apk
  if [ ! -f out/debug.keystore ]; then
    "$KEYTOOL" -genkeypair -keystore out/debug.keystore -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
      -storepass android -keypass android -dname "CN=Android Debug" >/dev/null 2>&1
  fi
  apksigner sign --ks out/debug.keystore --ks-pass pass:android --key-pass pass:android --out out/android/signed.apk out/android/aligned.apk
  apksigner verify out/android/signed.apk
fi
cp out/android/signed.apk "$APK"
echo "Built $APK ($(du -h "$APK" | cut -f1))."
