#!/usr/bin/env bash
set -euo pipefail

# Zero-Gradle offline Android APK builder using the locally installed Android SDK
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK_DIR="${ANDROID_HOME:-/home/mani/Android/Sdk}"
BUILD_TOOLS="${SDK_DIR}/build-tools/36.0.0"
PLATFORM_JAR="${SDK_DIR}/platforms/android-34/android.jar"

SRC_DIR="${SCRIPT_DIR}/app/src/main/java"
RES_DIR="${SCRIPT_DIR}/app/src/main/res"
MANIFEST="${SCRIPT_DIR}/app/src/main/AndroidManifest.xml"

BUILD_DIR="${SCRIPT_DIR}/build"
OUT_APK="${SCRIPT_DIR}/../CallShield.apk"
KEYSTORE="${SCRIPT_DIR}/debug.keystore"

rm -rf "${BUILD_DIR}"
mkdir -p "${BUILD_DIR}/compiled_res" "${BUILD_DIR}/gen" "${BUILD_DIR}/classes" "${BUILD_DIR}/dex"

echo "1/6 Compiling Android resources (aapt2 compile)..."
"${BUILD_TOOLS}/aapt2" compile --dir "${RES_DIR}" -o "${BUILD_DIR}/compiled_res/res.zip"

echo "2/6 Linking resources & generating R.java (aapt2 link)..."
"${BUILD_TOOLS}/aapt2" link \
  -I "${PLATFORM_JAR}" \
  --manifest "${MANIFEST}" \
  --java "${BUILD_DIR}/gen" \
  -o "${BUILD_DIR}/unsigned.apk" \
  "${BUILD_DIR}/compiled_res/res.zip" \
  --auto-add-overlay

echo "3/6 Compiling Java sources (javac --release 11)..."
mapfile -t JAVA_FILES < <(find "${SRC_DIR}" "${BUILD_DIR}/gen" -name "*.java" | sort)
javac --release 11 -encoding UTF-8 -cp "${PLATFORM_JAR}" -d "${BUILD_DIR}/classes" "${JAVA_FILES[@]}"

echo "4/6 Dexing bytecode (d8)..."
mapfile -t CLASS_FILES < <(find "${BUILD_DIR}/classes" -name "*.class" | sort)
"${BUILD_TOOLS}/d8" --lib "${PLATFORM_JAR}" --min-api 26 --output "${BUILD_DIR}/dex" "${CLASS_FILES[@]}"

echo "5/6 Packaging & zipaligning APK..."
python3 - <<PY
import zipfile
with zipfile.ZipFile("${BUILD_DIR}/unsigned.apk", "a") as zf:
    zf.write("${BUILD_DIR}/dex/classes.dex", arcname="classes.dex", compress_type=zipfile.ZIP_DEFLATED)
PY
"${BUILD_TOOLS}/zipalign" -p -f 4 "${BUILD_DIR}/unsigned.apk" "${BUILD_DIR}/aligned.apk"

echo "6/6 Signing APK with persistent debug keystore (apksigner)..."
if [ ! -f "${KEYSTORE}" ]; then
  keytool -genkeypair \
    -keystore "${KEYSTORE}" \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=CallShield Debug,O=CallShield,C=IN" >/dev/null 2>&1
fi

"${BUILD_TOOLS}/apksigner" sign \
  --ks "${KEYSTORE}" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out "${OUT_APK}" \
  "${BUILD_DIR}/aligned.apk"

echo "Verifying APK signature & manifest metadata..."
"${BUILD_TOOLS}/apksigner" verify --verbose "${OUT_APK}" | head -n 12
"${BUILD_TOOLS}/aapt2" dump badging "${OUT_APK}" | head -n 14
ls -lh "${OUT_APK}"
echo "SUCCESS: Built signed installable APK at ${OUT_APK}"
