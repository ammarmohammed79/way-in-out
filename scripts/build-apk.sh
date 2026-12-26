#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_SDK="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="${ANDROID_SDK}/build-tools/35.0.0"
PLATFORM_JAR="${ANDROID_SDK}/platforms/android-35/android.jar"

BUILD_DIR="${ROOT_DIR}/build"
GEN_DIR="${BUILD_DIR}/gen"
OBJ_DIR="${BUILD_DIR}/obj"
DEX_DIR="${BUILD_DIR}/dex"
RES_ZIP="${BUILD_DIR}/res.zip"
UNALIGNED_APK="${BUILD_DIR}/WayInOut-unaligned.apk"
ALIGNED_APK="${BUILD_DIR}/WayInOut-aligned.apk"
OUTPUT_APK="${1:-${BUILD_DIR}/WayInOut-v1.0.0.apk}"

KEYSTORE_PATH="${KEYSTORE_PATH:-${HOME}/.android/wayinout-release.jks}"
KEY_ALIAS="${KEY_ALIAS:-wayinout}"
KEYSTORE_PASS="${KEYSTORE_PASS:-wayinout2026}"

rm -rf "${BUILD_DIR}"
mkdir -p "${GEN_DIR}" "${OBJ_DIR}" "${DEX_DIR}"

echo "==> 1. Compiling Android resources with aapt2..."
"${BUILD_TOOLS}/aapt2" compile \
  --dir "${ROOT_DIR}/app/src/main/res" \
  -o "${RES_ZIP}"

echo "==> 2. Linking resources, manifest, and assets..."
"${BUILD_TOOLS}/aapt2" link \
  -I "${PLATFORM_JAR}" \
  --manifest "${ROOT_DIR}/app/src/main/AndroidManifest.xml" \
  -A "${ROOT_DIR}/app/src/main/assets" \
  --java "${GEN_DIR}" \
  -o "${UNALIGNED_APK}" \
  "${RES_ZIP}"

echo "==> 3. Compiling Java sources..."
javac -source 11 -target 11 \
  -classpath "${PLATFORM_JAR}" \
  -d "${OBJ_DIR}" \
  "${GEN_DIR}/com/wayinout/app/R.java" \
  "${ROOT_DIR}/app/src/main/java/com/wayinout/app/MainActivity.java"

echo "==> 4. Converting bytecode to DEX with d8..."
"${BUILD_TOOLS}/d8" \
  --release \
  --min-api 24 \
  --lib "${PLATFORM_JAR}" \
  --output "${DEX_DIR}" \
  $(find "${OBJ_DIR}" -name '*.class')

echo "==> 5. Packaging classes.dex into APK..."
(cd "${DEX_DIR}" && zip -q -u "${UNALIGNED_APK}" classes.dex)

echo "==> 6. Aligning APK with zipalign..."
"${BUILD_TOOLS}/zipalign" -f -p 4 "${UNALIGNED_APK}" "${ALIGNED_APK}"

if [[ ! -f "${KEYSTORE_PATH}" ]]; then
  echo "==> Generating release keystore at ${KEYSTORE_PATH}..."
  mkdir -p "$(dirname "${KEYSTORE_PATH}")"
  keytool -genkeypair -v \
    -keystore "${KEYSTORE_PATH}" \
    -alias "${KEY_ALIAS}" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -storepass "${KEYSTORE_PASS}" \
    -keypass "${KEYSTORE_PASS}" \
    -dname "CN=Way In Out, OU=Open Source, O=Way In Out, L=Baghdad, C=IQ"
fi

echo "==> 7. Signing APK with apksigner..."
"${BUILD_TOOLS}/apksigner" sign \
  --ks "${KEYSTORE_PATH}" \
  --ks-key-alias "${KEY_ALIAS}" \
  --ks-pass "pass:${KEYSTORE_PASS}" \
  --key-pass "pass:${KEYSTORE_PASS}" \
  --out "${OUTPUT_APK}" \
  "${ALIGNED_APK}"

echo "==> 8. Verifying APK signature..."
"${BUILD_TOOLS}/apksigner" verify --verbose --print-certs "${OUTPUT_APK}"
sha256sum "${OUTPUT_APK}"
echo "==> Done! APK written to: ${OUTPUT_APK}"
