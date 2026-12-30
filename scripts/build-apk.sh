#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_SDK="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="${ANDROID_SDK}/build-tools/35.0.0"
PLATFORM_JAR="${ANDROID_SDK}/platforms/android-35/android.jar"

BUILD_DIR="${ROOT_DIR}/build"
GEN_DIR="${BUILD_DIR}/gen"
R_OBJ_DIR="${BUILD_DIR}/r_obj"
KT_JAR="${BUILD_DIR}/kotlin_classes.jar"
DEX_DIR="${BUILD_DIR}/dex"
RES_ZIP="${BUILD_DIR}/res.zip"
UNALIGNED_APK="${BUILD_DIR}/WayInOut-unaligned.apk"
ALIGNED_APK="${BUILD_DIR}/WayInOut-aligned.apk"
OUTPUT_APK="${1:-${BUILD_DIR}/WayInOut-v3.0.0.apk}"

KEYSTORE_PATH="${KEYSTORE_PATH:-${HOME}/.android/wayinout-release.jks}"
KEY_ALIAS="${KEY_ALIAS:-wayinout}"
KEYSTORE_PASS="${KEYSTORE_PASS:-wayinout2026}"

# Locate Kotlin compiler & stdlib (supports Gradle bundled Kotlin or standalone kotlinc)
KOTLIN_MODE=""
KOTLIN_LIB_DIR=""
KOTLIN_STDLIB=""

if [[ -n "${KOTLIN_HOME:-}" && -f "${KOTLIN_HOME}/lib/kotlin-stdlib.jar" ]]; then
  KOTLIN_MODE="kotlinc"
  KOTLIN_STDLIB="${KOTLIN_HOME}/lib/kotlin-stdlib.jar"
elif command -v kotlinc >/dev/null 2>&1; then
  KOTLIN_MODE="kotlinc"
  KOTLINC_REAL="$(readlink -f "$(command -v kotlinc)")"
  KOTLIN_HOME_GUESS="$(cd "$(dirname "${KOTLINC_REAL}")/.." && pwd)"
  KOTLIN_STDLIB="$(find "${KOTLIN_HOME_GUESS}/lib" -maxdepth 1 -name 'kotlin-stdlib*.jar' ! -name '*sources*' ! -name '*jdk*' | head -n 1)"
fi

if [[ -z "${KOTLIN_STDLIB}" ]]; then
  for cand in /usr/share/gradle/lib /usr/share/gradle-*/lib; do
    if [[ -d "${cand}" ]] && ls "${cand}"/kotlin-compiler-embeddable-*.jar >/dev/null 2>&1; then
      KOTLIN_MODE="gradle-embed"
      KOTLIN_LIB_DIR="${cand}"
      KOTLIN_STDLIB="$(ls "${cand}"/kotlin-stdlib-*.jar | grep -v 'jdk\|common\|sources' | head -n 1)"
      break
    fi
  done
fi

if [[ -z "${KOTLIN_STDLIB}" || ! -f "${KOTLIN_STDLIB}" ]]; then
  echo "ERROR: Could not locate Kotlin compiler & kotlin-stdlib.jar." >&2
  exit 1
fi

echo "==> Using Kotlin (${KOTLIN_MODE}) stdlib: ${KOTLIN_STDLIB}"

rm -rf "${BUILD_DIR}"
mkdir -p "${GEN_DIR}" "${R_OBJ_DIR}" "${DEX_DIR}"

echo "==> 1. Compiling Android resources with aapt2..."
"${BUILD_TOOLS}/aapt2" compile \
  --dir "${ROOT_DIR}/app/src/main/res" \
  -o "${RES_ZIP}"

echo "==> 2. Linking resources and manifest..."
ASSETS_ARGS=()
if [[ -d "${ROOT_DIR}/app/src/main/assets" ]]; then
  ASSETS_ARGS=(-A "${ROOT_DIR}/app/src/main/assets")
fi
"${BUILD_TOOLS}/aapt2" link \
  -I "${PLATFORM_JAR}" \
  --manifest "${ROOT_DIR}/app/src/main/AndroidManifest.xml" \
  "${ASSETS_ARGS[@]}" \
  --java "${GEN_DIR}" \
  -o "${UNALIGNED_APK}" \
  "${RES_ZIP}"

echo "==> 3. Compiling generated R.java..."
javac -source 11 -target 11 \
  -classpath "${PLATFORM_JAR}" \
  -d "${R_OBJ_DIR}" \
  "${GEN_DIR}/com/wayinout/app/R.java"

echo "==> 4. Compiling Kotlin sources..."
KT_SOURCES=($(find "${ROOT_DIR}/app/src/main/kotlin" -name '*.kt' | sort))
if [[ "${KOTLIN_MODE}" == "kotlinc" ]]; then
  kotlinc \
    -no-stdlib -no-reflect \
    -jvm-target 11 \
    -classpath "${PLATFORM_JAR}:${R_OBJ_DIR}:${KOTLIN_STDLIB}" \
    -d "${KT_JAR}" \
    "${KT_SOURCES[@]}"
else
  java -cp "${KOTLIN_LIB_DIR}/*" \
    org.jetbrains.kotlin.cli.jvm.K2JVMCompiler \
    -no-stdlib -no-reflect \
    -jvm-target 11 \
    -classpath "${PLATFORM_JAR}:${R_OBJ_DIR}:${KOTLIN_STDLIB}" \
    -d "${KT_JAR}" \
    "${KT_SOURCES[@]}"
fi

echo "==> 5. Converting Kotlin bytecode + stdlib to DEX with d8..."
"${BUILD_TOOLS}/d8" \
  --release \
  --min-api 24 \
  --lib "${PLATFORM_JAR}" \
  --output "${DEX_DIR}" \
  $(find "${R_OBJ_DIR}" -name '*.class') \
  "${KT_JAR}" \
  "${KOTLIN_STDLIB}"

echo "==> 6. Packaging DEX files into APK..."
(cd "${DEX_DIR}" && zip -q -u "${UNALIGNED_APK}" classes*.dex)

echo "==> 7. Aligning APK with zipalign..."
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

echo "==> 8. Signing APK with apksigner..."
"${BUILD_TOOLS}/apksigner" sign \
  --ks "${KEYSTORE_PATH}" \
  --ks-key-alias "${KEY_ALIAS}" \
  --ks-pass "pass:${KEYSTORE_PASS}" \
  --key-pass "pass:${KEYSTORE_PASS}" \
  --out "${OUTPUT_APK}" \
  "${ALIGNED_APK}"

echo "==> 9. Verifying APK signature..."
"${BUILD_TOOLS}/apksigner" verify --verbose --print-certs "${OUTPUT_APK}"
sha256sum "${OUTPUT_APK}"
echo "==> Done! Native Kotlin APK written to: ${OUTPUT_APK}"
