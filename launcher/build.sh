#!/usr/bin/env bash
# Buduje APK launchera bez Gradle (aapt2 + javac + d8) i opcjonalnie instaluje na boxie.
#   ./build.sh                 tylko build -> build/home.apk
#   ./build.sh install [ip:port]   build + instalacja + ustawienie jako ekran glowny
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/jdk/jdk-21.0.13.1+2}"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$SDK/platforms/android-35/android.jar"
VERSION_CODE="${VERSION_CODE:-$(date +%y%m%d%H)}"
B=build
rm -rf "$B" && mkdir -p "$B/gen" "$B/classes" "$B/dex"
"$BT/aapt2" compile --dir res -o "$B/res.zip"
"$BT/aapt2" link -o "$B/base.apk" -I "$JAR" --manifest AndroidManifest.xml --java "$B/gen" \
  --min-sdk-version 26 --target-sdk-version 34 --version-code "$VERSION_CODE" --version-name "1.0.$VERSION_CODE" "$B/res.zip"
javac -nowarn -Xlint:-options --release 17 -classpath "$JAR" -d "$B/classes" $(find src "$B/gen" -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output "$B/dex" $(find "$B/classes" -name '*.class')
python3 -I -c 'import sys,zipfile,shutil; shutil.copy(sys.argv[1], sys.argv[2]); z=zipfile.ZipFile(sys.argv[2],"a",zipfile.ZIP_DEFLATED); z.write(sys.argv[3],"classes.dex"); z.close()' \
  "$B/base.apk" "$B/unsigned.apk" "$B/dex/classes.dex"
"$BT/zipalign" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
[ -f release.keystore ] || keytool -genkeypair -keystore release.keystore -storepass tvhome -keypass tvhome \
  -alias tvhome -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=tvhome" >/dev/null 2>&1
"$BT/apksigner" sign --ks release.keystore --ks-pass pass:tvhome --out "$B/home.apk" "$B/aligned.apk"
echo "zbudowano $B/home.apk ($(wc -c < "$B/home.apk") B, versionCode $VERSION_CODE)"
[ "${1:-}" = install ] || exit 0

DEV="${2:-192.168.1.100:2025}"
adb -s "$DEV" install -r "$B/home.apk"
for c in "cmd package set-home-activity --user 0 pl.tvhome.launcher/.MainActivity" \
         "pm disable-user --user 0 com.google.android.apps.tv.launcherx" \
         "pm disable-user --user 0 com.google.android.tvrecommendations" \
         "cmd package set-home-activity --user 0 pl.tvhome.launcher/.MainActivity" \
         "am force-stop com.android.tv.settings" \
         "input keyevent KEYCODE_HOME"; do
  adb -s "$DEV" shell "$c" </dev/null
done
echo "Zainstalowano. Wcisnij Home na pilocie."
