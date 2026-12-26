#!/usr/bin/env bash
set -euo pipefail

if [[ -z "${ANDROID_HOME:-}" && -z "${ANDROID_SDK_ROOT:-}" ]]; then
  echo "ANDROID_HOME or ANDROID_SDK_ROOT must point to the Android SDK" >&2
  exit 1
fi

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT}}"
BUILD_TOOLS="${SDK}/build-tools/34.0.0"
PLATFORM="${SDK}/platforms/android-34"
WORK="${RUNNER_TEMP:-/tmp}/aslogger-build"
JAVA="${JAVA_HOME:+${JAVA_HOME}/bin/}"
JAVAC="${JAVA}javac"
KEYTOOL="${JAVA}keytool"

rm -rf "${WORK}"
mkdir -p "${WORK}/gen" "${WORK}/classes" "${WORK}/dex" "${WORK}/apk"
mkdir -p build/outputs/apk/debug

"${BUILD_TOOLS}/aapt2" compile --dir res -o "${WORK}/resources.zip"
"${BUILD_TOOLS}/aapt2" link -o "${WORK}/ASLogger-unsigned.apk" \
  -I "${PLATFORM}/android.jar" \
  --manifest AndroidManifest.xml \
  --java "${WORK}/gen" \
  "${WORK}/resources.zip"

${JAVAC} --release 8 \
  -classpath "${PLATFORM}/android.jar" \
  -d "${WORK}/classes" \
  $(find "${WORK}/gen" -name '*.java') \
  $(find src -name '*.java')

"${BUILD_TOOLS}/d8" --lib "${PLATFORM}/android.jar" \
  --output "${WORK}/dex" \
  $(find "${WORK}/classes" -name '*.class')

unzip -q -o "${WORK}/ASLogger-unsigned.apk" -d "${WORK}/apk"
cp "${WORK}/dex/classes.dex" "${WORK}/apk/classes.dex"
(cd "${WORK}/apk" && zip -qr "${WORK}/ASLogger-unaligned.apk" .)
"${BUILD_TOOLS}/zipalign" -f -p 4 \
  "${WORK}/ASLogger-unaligned.apk" "${WORK}/ASLogger-aligned.apk"

KEYSTORE="${RUNNER_TEMP:-/tmp}/ASLogger-debug.keystore"
if [[ ! -f "${KEYSTORE}" ]]; then
  ${KEYTOOL} -genkeypair -keystore "${KEYSTORE}" \
    -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname 'CN=Android Debug,O=Android,C=US' -noprompt
fi

"${BUILD_TOOLS}/apksigner" sign \
  --ks "${KEYSTORE}" \
  --ks-key-alias androiddebugkey \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out build/outputs/apk/debug/ASLogger-debug.apk \
  "${WORK}/ASLogger-aligned.apk"
