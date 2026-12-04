#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$sdk" ]]; then
  echo '请设置 ANDROID_HOME，指向已安装的 Android SDK。' >&2
  exit 1
fi
tools="$sdk/build-tools/${ANDROID_BUILD_TOOLS:-35.0.1}"
android_jar="$sdk/platforms/android-${ANDROID_COMPILE_SDK:-36}/android.jar"
for executable in aapt2 d8 zipalign apksigner; do
  test -x "$tools/$executable" || { echo "缺少 $tools/$executable" >&2; exit 1; }
done
test -f "$android_jar" || { echo "缺少 $android_jar" >&2; exit 1; }

mkdir -p .build
scratch=$(mktemp -d .build/compile.XXXXXX)
trap 'rm -rf -- "$scratch"' EXIT
mkdir -p "$scratch/classes" "$scratch/dex"
java_files=()
while IFS= read -r -d '' path; do
  java_files+=("$path")
done < <(find src/main/java -name '*.java' -type f -print0)
test "${#java_files[@]}" -gt 0
javac --release 8 -classpath "$android_jar" -d "$scratch/classes" "${java_files[@]}"
jar cf "$scratch/input.jar" -C "$scratch/classes" .
"$tools/d8" --lib "$android_jar" --min-api 24 --output "$scratch/dex" "$scratch/input.jar"

asset_args=()
if [[ -d src/main/assets ]]; then
  asset_args=(-A src/main/assets -0 mp4)
fi
if [[ "${#asset_args[@]}" -gt 0 ]]; then
  "$tools/aapt2" link -I "$android_jar" --manifest src/main/AndroidManifest.xml \
    --min-sdk-version 24 --target-sdk-version 34 --version-code 1 --version-name 1.0 \
    "${asset_args[@]}" -o "$scratch/unaligned.apk"
else
  "$tools/aapt2" link -I "$android_jar" --manifest src/main/AndroidManifest.xml \
    --min-sdk-version 24 --target-sdk-version 34 --version-code 1 --version-name 1.0 \
    -o "$scratch/unaligned.apk"
fi
zip -q -j "$scratch/unaligned.apk" "$scratch/dex/classes.dex"
"$tools/zipalign" -f -p 4 "$scratch/unaligned.apk" "$scratch/aligned.apk"
if [[ ! -f .build/debug.p12 ]]; then
  keytool -genkeypair -storetype PKCS12 -keystore .build/debug.p12 -storepass android \
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
    -dname 'CN=OpenGL Teaching Lab, O=Local Debug, C=US'
fi
"$tools/apksigner" sign --ks .build/debug.p12 --ks-pass pass:android \
  --ks-key-alias androiddebugkey --out "$scratch/opengl-lab.apk" "$scratch/aligned.apk"
"$tools/apksigner" verify --verbose "$scratch/opengl-lab.apk"
mv "$scratch/opengl-lab.apk" .build/opengl-lab.apk
echo 'APK: .build/opengl-lab.apk'
