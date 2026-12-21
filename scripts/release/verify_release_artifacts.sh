#!/usr/bin/env bash
set -euo pipefail

# Release artifact gatekeeper for YaIME.
# Verifies:
#   1. All release APKs pass 16 KB alignment (zipalign -c -P 16 -v 4)
#   2. All release APKs pass apksigner verify (v2 + v3 + v3.2 ML-DSA hybrid)
#   3. No APK is signed with Android's debug certificate
#   4. Debug harness (ImeTestHarnessActivity) is absent from all release APKs
#   5. Optional AAB passes jarsigner verification
#   6. Optional SHA256SUMS matches files & OpenSSL ML-DSA-87 signature verifies

REQUIRE_V32=1
AAB_FILE=""
CHECKSUMS_FILE=""
SIG_FILE=""
PUB_KEY=""
APKS=()

while [[ $# -gt 0 ]]; do
    case "$1" in
        --allow-classical-only)
            REQUIRE_V32=0
            shift
            ;;
        --aab)
            AAB_FILE="$2"
            shift 2
            ;;
        --checksums)
            CHECKSUMS_FILE="$2"
            shift 2
            ;;
        --sig)
            SIG_FILE="$2"
            shift 2
            ;;
        --pub)
            PUB_KEY="$2"
            shift 2
            ;;
        --apk)
            APKS+=("$2")
            shift 2
            ;;
        *)
            echo "Unknown argument: $1" >&2
            exit 2
            ;;
    esac
done

if (( ${#APKS[@]} == 0 )); then
    echo "Error: At least one --apk <path> must be provided." >&2
    exit 2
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
    if (( REQUIRE_V32 == 1 )); then
        for d in "$sdk"/build-tools/37* "$sdk"/build-tools/38* "$sdk"/build-tools/39*; do
            [[ -x "$d/apksigner" && -x "$d/zipalign" && -x "$d/aapt2" ]] && match="$d"
        done
    else
        for d in "$sdk"/build-tools/*; do
            [[ -x "$d/apksigner" && -x "$d/zipalign" && -x "$d/aapt2" ]] && match="$d"
        done
    fi
    [[ -n "$match" ]] && echo "$match" && return 0
    return 1
}

BUILD_TOOLS_DIR="$(find_build_tools_dir || true)"
if [[ -z "$BUILD_TOOLS_DIR" ]]; then
    echo "Error: Could not find Android SDK Build-Tools (37+ required when v3.2 is enforced)." >&2
    exit 1
fi

if (( REQUIRE_V32 == 1 )); then
    PQC_JDK="$(find_pqc_jdk || true)"
    if [[ -z "$PQC_JDK" ]]; then
        echo "Error: JDK 24+ required to verify v3.2 ML-DSA signatures." >&2
        exit 1
    fi
    export JAVA_HOME="$PQC_JDK"
    export PATH="$PQC_JDK/bin:$PATH"
fi

ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"
AAPT2="$BUILD_TOOLS_DIR/aapt2"

for apk in "${APKS[@]}"; do
    echo "==> Auditing APK: $(basename "$apk")"
    [[ -f "$apk" ]] || { echo "Error: Missing APK $apk" >&2; exit 1; }

    # 1. 16 KB page alignment
    "$ZIPALIGN" -c -P 16 -v 4 "$apk" >/dev/null
    echo "    [OK] 16 KB zipalign passed"

    # 2. APK signature verification
    VERIFY_OUT="$("$APKSIGNER" verify -v --print-certs "$apk" 2>&1)"
    if grep -qi "CN=Android Debug" <<<"$VERIFY_OUT"; then
        echo "$VERIFY_OUT" >&2
        echo "Error: APK is signed with the Android Debug certificate!" >&2
        exit 1
    fi
    grep -q "Verified using v2 scheme (APK Signature Scheme v2): true" <<<"$VERIFY_OUT" || {
        echo "$VERIFY_OUT" >&2
        echo "Error: Missing APK Signature Scheme v2 on $apk" >&2
        exit 1
    }
    grep -q "Verified using v3 scheme (APK Signature Scheme v3): true" <<<"$VERIFY_OUT" || {
        echo "$VERIFY_OUT" >&2
        echo "Error: Missing APK Signature Scheme v3 on $apk" >&2
        exit 1
    }
    if (( REQUIRE_V32 == 1 )); then
        grep -q "Verified using v3.2 scheme (APK Signature Scheme v3.2): true" <<<"$VERIFY_OUT" || {
            echo "$VERIFY_OUT" >&2
            echo "Error: Missing APK Signature Scheme v3.2 (Hybrid PQC) on $apk" >&2
            exit 1
        }
        echo "    [OK] APK Signature Scheme v2 + v3 + v3.2 (Hybrid PQC ML-DSA) verified"
    else
        echo "    [OK] APK Signature Scheme v2 + v3 verified"
    fi

    # 3. Debug harness isolation
    MANIFEST_XML="$("$AAPT2" dump xmltree "$apk" --file AndroidManifest.xml)"
    if grep -q "ImeTestHarnessActivity" <<<"$MANIFEST_XML"; then
        echo "Error: Debug-only ImeTestHarnessActivity leaked into release APK $apk!" >&2
        exit 1
    fi
    echo "    [OK] Debug harness absent from release manifest"
done

if [[ -n "$AAB_FILE" ]]; then
    echo "==> Auditing AAB: $(basename "$AAB_FILE")"
    [[ -f "$AAB_FILE" ]] || { echo "Error: Missing AAB $AAB_FILE" >&2; exit 1; }
    JARSIGNER_OUT="$(jarsigner -verify -verbose -certs "$AAB_FILE" 2>&1)"
    if grep -qi "CN=Android Debug" <<<"$JARSIGNER_OUT"; then
        echo "Error: AAB is signed with Android Debug certificate!" >&2
        exit 1
    fi
    grep -q "jar verified." <<<"$JARSIGNER_OUT" || {
        echo "$JARSIGNER_OUT" >&2
        echo "Error: AAB verification failed." >&2
        exit 1
    }
    echo "    [OK] AAB upload signature verified"
fi

if [[ -n "$CHECKSUMS_FILE" ]]; then
    echo "==> Auditing SHA256SUMS..."
    (
        cd "$(dirname "$CHECKSUMS_FILE")"
        grep -E '^[0-9a-f]{64}  ' "$(basename "$CHECKSUMS_FILE")" | sha256sum -c -
    )
    echo "    [OK] SHA256SUMS verified"
fi

if [[ -n "$SIG_FILE" && -n "$PUB_KEY" && -n "$CHECKSUMS_FILE" ]]; then
    echo "==> Auditing OpenSSL ML-DSA-87 detached signature..."
    openssl pkeyutl -verify \
        -pubin \
        -inkey "$PUB_KEY" \
        -rawin \
        -in "$CHECKSUMS_FILE" \
        -sigfile "$SIG_FILE"
    echo "    [OK] ML-DSA-87 detached signature verified"
fi

echo "==> All release artifact checks PASSED."
