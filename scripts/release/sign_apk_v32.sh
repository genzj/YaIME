#!/usr/bin/env bash
set -euo pipefail

# Aligns (16 KB ELF page alignment) and signs an unsigned YaIME release APK
# using Android SDK Build-Tools 37+ apksigner with APK Signature Scheme v3.2
# (hybrid classical + ML-DSA-65 for Android 17+, v2/v3 fallback for Android 8-16).
#
# Usage:
#   sign_apk_v32.sh [--classical-only] <unsigned-apk> <signed-output-apk>

CLASSICAL_ONLY=0
if [[ "${1:-}" == "--classical-only" ]]; then
    CLASSICAL_ONLY=1
    shift
fi

if [[ $# -ne 2 ]]; then
    echo "Usage: $0 [--classical-only] <unsigned-apk> <signed-output-apk>" >&2
    exit 2
fi

INPUT_APK="$1"
OUTPUT_APK="$2"

if [[ ! -f "$INPUT_APK" ]]; then
    echo "Error: Unsigned APK not found: $INPUT_APK" >&2
    exit 1
fi

find_pqc_jdk() {
    local candidates=()
    [[ -n "${JAVA_HOME_PQC:-}" ]] && candidates+=("$JAVA_HOME_PQC")
    [[ -n "${JAVA_HOME:-}" ]] && candidates+=("$JAVA_HOME")
    for d in /usr/lib/jvm/java-27* /usr/lib/jvm/java-26* /usr/lib/jvm/java-25* /usr/lib/jvm/java-24* /usr/lib/jvm/temurin-25* /usr/lib/jvm/temurin-24*; do
        [[ -d "$d" ]] && candidates+=("$d")
    done
    local java_bin ver
    for home in "${candidates[@]}"; do
        java_bin="$home/bin/java"
        if [[ -x "$java_bin" ]]; then
            ver="$("$java_bin" -version 2>&1 | awk -F'"' '/version/ {print $2}' | cut -d. -f1)"
            if [[ "$ver" =~ ^[0-9]+$ ]] && (( ver >= 24 )); then
                echo "$home"
                return 0
            fi
        fi
    done
    return 1
}

find_build_tools_dir() {
    if [[ -n "${ANDROID_BUILD_TOOLS_DIR:-}" && -d "$ANDROID_BUILD_TOOLS_DIR" ]]; then
        echo "$ANDROID_BUILD_TOOLS_DIR"
        return 0
    fi
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
    local match=""
    if (( CLASSICAL_ONLY == 0 )); then
        for d in "$sdk"/build-tools/37* "$sdk"/build-tools/38* "$sdk"/build-tools/39*; do
            [[ -x "$d/apksigner" && -x "$d/zipalign" ]] && match="$d"
        done
    else
        for d in "$sdk"/build-tools/*; do
            [[ -x "$d/apksigner" && -x "$d/zipalign" ]] && match="$d"
        done
    fi
    if [[ -n "$match" ]]; then
        echo "$match"
        return 0
    fi
    return 1
}

BUILD_TOOLS_DIR="$(find_build_tools_dir || true)"
if [[ -z "$BUILD_TOOLS_DIR" ]]; then
    echo "Error: Could not find required Android SDK Build-Tools (37+ required for v3.2). Set ANDROID_BUILD_TOOLS_DIR." >&2
    exit 1
fi

ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"

: "${YAIME_DIRECT_STANDALONE_KS:?Missing YAIME_DIRECT_STANDALONE_KS}"
: "${YAIME_DIRECT_STANDALONE_PASS:?Missing YAIME_DIRECT_STANDALONE_PASS}"
STANDALONE_ALIAS="${YAIME_DIRECT_STANDALONE_ALIAS:-direct-standalone}"

if (( CLASSICAL_ONLY == 0 )); then
    PQC_JDK="$(find_pqc_jdk || true)"
    if [[ -z "$PQC_JDK" ]]; then
        echo "Error: JDK 24+ required for APK Signature Scheme v3.2 (ML-DSA). Set JAVA_HOME_PQC." >&2
        exit 1
    fi
    export JAVA_HOME="$PQC_JDK"
    export PATH="$PQC_JDK/bin:$PATH"

    : "${YAIME_DIRECT_HYBRID_KS:?Missing YAIME_DIRECT_HYBRID_KS}"
    : "${YAIME_DIRECT_HYBRID_PASS:?Missing YAIME_DIRECT_HYBRID_PASS}"
    : "${YAIME_DIRECT_CLASSICAL_LINEAGE:?Missing YAIME_DIRECT_CLASSICAL_LINEAGE}"
    : "${YAIME_DIRECT_PQC_LINEAGE:?Missing YAIME_DIRECT_PQC_LINEAGE}"
    HYBRID_CLASSICAL_ALIAS="${YAIME_DIRECT_HYBRID_CLASSICAL_ALIAS:-direct-hybrid-classical}"
    HYBRID_PQC_ALIAS="${YAIME_DIRECT_HYBRID_PQC_ALIAS:-direct-hybrid-pqc}"
fi

mkdir -p "$(dirname "$OUTPUT_APK")"
TMP_ALIGNED="$(mktemp "${TMPDIR:-/tmp}/yaime-aligned.XXXXXX.apk")"
trap 'rm -f "$TMP_ALIGNED"' EXIT

echo "==> Aligning APK for 16 KB ELF page size: $(basename "$INPUT_APK")"
"$ZIPALIGN" -P 16 -f 4 "$INPUT_APK" "$TMP_ALIGNED"

if (( CLASSICAL_ONLY == 1 )); then
    echo "==> Signing APK (classical v2/v3 fallback): $(basename "$OUTPUT_APK")"
    "$APKSIGNER" sign \
        --v1-signing-enabled false \
        --v2-signing-enabled true \
        --v3-signing-enabled true \
        --ks "$YAIME_DIRECT_STANDALONE_KS" \
        --ks-key-alias "$STANDALONE_ALIAS" \
        --ks-pass env:YAIME_DIRECT_STANDALONE_PASS \
        --out "$OUTPUT_APK" \
        "$TMP_ALIGNED"
else
    echo "==> Signing APK (v2 + v3 + v3.2 Hybrid Classical + ML-DSA-65): $(basename "$OUTPUT_APK")"
    "$APKSIGNER" sign \
        --v1-signing-enabled false \
        --v2-signing-enabled true \
        --v3-signing-enabled true \
        --ks "$YAIME_DIRECT_STANDALONE_KS" \
        --ks-key-alias "$STANDALONE_ALIAS" \
        --ks-pass env:YAIME_DIRECT_STANDALONE_PASS \
        --next-signer \
        --ks "$YAIME_DIRECT_HYBRID_KS" \
        --ks-key-alias "$HYBRID_CLASSICAL_ALIAS" \
        --ks-pass env:YAIME_DIRECT_HYBRID_PASS \
        --signer-lineage "$YAIME_DIRECT_CLASSICAL_LINEAGE" \
        --hybrid-signer-role classical \
        --next-signer \
        --ks "$YAIME_DIRECT_HYBRID_KS" \
        --ks-key-alias "$HYBRID_PQC_ALIAS" \
        --ks-pass env:YAIME_DIRECT_HYBRID_PASS \
        --signer-lineage "$YAIME_DIRECT_PQC_LINEAGE" \
        --hybrid-signer-role pqc \
        --out "$OUTPUT_APK" \
        "$TMP_ALIGNED"
fi

echo "==> Verifying 16 KB alignment & APK signatures..."
"$ZIPALIGN" -c -P 16 -v 4 "$OUTPUT_APK" >/dev/null
"$APKSIGNER" verify -v --print-certs "$OUTPUT_APK"
