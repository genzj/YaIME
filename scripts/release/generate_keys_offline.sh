#!/usr/bin/env bash
set -euo pipefail

# Offline key generator for YaIME release signing (production, --dev, or --test-dir).
#
# Production mode (default):
#   - Refuses to run when CI=true
#   - Generates all keys strictly inside RAM (/dev/shm)
#   - Produces:
#       1) Google Play Upload Key (RSA-4096, PKCS#12 AES-256) + upload_certificate.pem
#       2) Direct APK Standalone Key (RSA-4096) for Android 8-16 (APK Sig v2/v3)
#       3) Direct APK Hybrid Keystore (ECDSA P-384 + ML-DSA-65) + apksigner v3.2 lineages
#       4) OpenSSL ML-DSA-87 Release Manifest Signing Key (encrypted PEM + public PEM)
#       5) Optional age v1.3+ hybrid PQ (mlkem768x25519) recovery archive
#
# Contributor local testing mode (--dev):
#   - Generates throwaway self-signed keys into gitignored .local-signing/
#   - Writes .local-signing/env.sh so contributors can test release signing locally

MODE="prod"
OUT_DIR=""
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

while [[ $# -gt 0 ]]; do
    case "$1" in
        --dev)
            MODE="dev"
            shift
            ;;
        --test-dir)
            MODE="test"
            OUT_DIR="${2:?Missing path for --test-dir}"
            shift 2
            ;;
        -h|--help)
            sed -n '3,22p' "$0"
            exit 0
            ;;
        *)
            echo "Unknown argument: $1" >&2
            exit 2
            ;;
    esac
done

if [[ "$MODE" == "prod" && "${CI:-}" == "true" ]]; then
    echo "Error: Production key generation must NEVER run in CI. Run offline on a trusted machine." >&2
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

find_apksigner_37() {
    if [[ -n "${APKSIGNER_BIN:-}" && -x "$APKSIGNER_BIN" ]]; then
        echo "$APKSIGNER_BIN"
        return 0
    fi
    local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
    local match=""
    for d in "$sdk"/build-tools/37* "$sdk"/build-tools/38* "$sdk"/build-tools/39*; do
        if [[ -x "$d/apksigner" ]]; then
            match="$d/apksigner"
        fi
    done
    if [[ -n "$match" ]]; then
        echo "$match"
        return 0
    fi
    return 1
}

gen_pass() {
    openssl rand -base64 32 | tr -d '\n/+' | cut -c1-36
}

PQC_JDK="$(find_pqc_jdk || true)"
APKSIGNER_37="$(find_apksigner_37 || true)"
OPENSSL_SUPPORTS_MLDSA=0
if openssl list -signature-algorithms 2>/dev/null | grep -qi "ML-DSA-87"; then
    OPENSSL_SUPPORTS_MLDSA=1
fi

if [[ "$MODE" == "prod" ]]; then
    if [[ -z "$PQC_JDK" ]]; then
        echo "Error: JDK 24+ (e.g. JDK 25/27) is required for ML-DSA-65 keystore generation. Set JAVA_HOME_PQC." >&2
        exit 1
    fi
    if [[ -z "$APKSIGNER_37" ]]; then
        echo "Error: Android SDK Build-Tools 37+ (apksigner) is required for APK Signature Scheme v3.2 lineages." >&2
        exit 1
    fi
    if (( OPENSSL_SUPPORTS_MLDSA == 0 )); then
        echo "Error: OpenSSL 3.5+ with ML-DSA-87 support is required." >&2
        exit 1
    fi
fi

KEYTOOL_BIN="keytool"
if [[ -n "$PQC_JDK" ]]; then
    KEYTOOL_BIN="$PQC_JDK/bin/keytool"
fi

umask 077
if [[ "$MODE" == "prod" ]]; then
    if [[ ! -d /dev/shm ]]; then
        echo "Error: /dev/shm RAM disk not available for offline production key generation." >&2
        exit 1
    fi
    WORK_DIR="$(mktemp -d /dev/shm/yaime-keys.XXXXXX)"
    chmod 700 "$WORK_DIR"
    DNAME_PREFIX="CN=YaIME Release"
elif [[ "$MODE" == "dev" ]]; then
    WORK_DIR="$ROOT_DIR/.local-signing"
    mkdir -p "$WORK_DIR"
    chmod 700 "$WORK_DIR"
    DNAME_PREFIX="CN=YaIME Local Dev (DO NOT DISTRIBUTE)"
else
    WORK_DIR="$OUT_DIR"
    mkdir -p "$WORK_DIR"
    chmod 700 "$WORK_DIR"
    DNAME_PREFIX="CN=YaIME Test Key (DO NOT DISTRIBUTE)"
fi

echo "==> Generating YaIME signing keyset (mode=$MODE) in: $WORK_DIR"
echo "    keytool:   $KEYTOOL_BIN"
echo "    apksigner: ${APKSIGNER_37:-not found (classical-only dev fallback)}"
echo "    openssl:   $(openssl version)"

PLAY_UPLOAD_PASS="$(gen_pass)"
STANDALONE_PASS="$(gen_pass)"
HYBRID_PASS="$(gen_pass)"
MANIFEST_PASS="$(gen_pass)"

PLAY_UPLOAD_KS="$WORK_DIR/yaime-play-upload.p12"
STANDALONE_KS="$WORK_DIR/yaime-direct-standalone.p12"
HYBRID_KS="$WORK_DIR/yaime-direct-hybrid.p12"
CLASSICAL_LINEAGE="$WORK_DIR/classical-lineage.bin"
PQC_LINEAGE="$WORK_DIR/pqc-lineage.bin"
MANIFEST_PRIV="$WORK_DIR/yaime-manifest-mldsa87.enc.pem"
MANIFEST_PUB="$WORK_DIR/yaime-release-mldsa87.pub.pem"

rm -f "$PLAY_UPLOAD_KS" "$STANDALONE_KS" "$HYBRID_KS" "$CLASSICAL_LINEAGE" "$PQC_LINEAGE" "$MANIFEST_PRIV" "$MANIFEST_PUB"

# 1. Google Play Upload Key (RSA-4096, PKCS#12 AES-256)
echo "--> [1/4] Generating Google Play Upload Key (RSA-4096, PKCS#12 AES-256)..."
"$KEYTOOL_BIN" -genkeypair \
    -keystore "$PLAY_UPLOAD_KS" \
    -storetype PKCS12 \
    -J-Dkeystore.pkcs12.certPbeAlgorithm=PBEWithHmacSHA256AndAES_256 \
    -J-Dkeystore.pkcs12.keyPbeAlgorithm=PBEWithHmacSHA256AndAES_256 \
    -storepass:env PLAY_UPLOAD_PASS \
    -keypass:env PLAY_UPLOAD_PASS \
    -alias play-upload \
    -keyalg RSA \
    -keysize 4096 \
    -sigalg SHA256withRSA \
    -validity 10000 \
    -dname "$DNAME_PREFIX - Play Upload, O=YaIME" \
    >/dev/null 2>&1 < <(PLAY_UPLOAD_PASS="$PLAY_UPLOAD_PASS" true) || \
PLAY_UPLOAD_PASS="$PLAY_UPLOAD_PASS" "$KEYTOOL_BIN" -genkeypair \
    -keystore "$PLAY_UPLOAD_KS" \
    -storetype PKCS12 \
    -storepass:env PLAY_UPLOAD_PASS \
    -keypass:env PLAY_UPLOAD_PASS \
    -alias play-upload \
    -keyalg RSA \
    -keysize 4096 \
    -sigalg SHA256withRSA \
    -validity 10000 \
    -dname "$DNAME_PREFIX - Play Upload, O=YaIME"

PLAY_UPLOAD_PASS="$PLAY_UPLOAD_PASS" "$KEYTOOL_BIN" -exportcert -rfc \
    -keystore "$PLAY_UPLOAD_KS" \
    -storetype PKCS12 \
    -storepass:env PLAY_UPLOAD_PASS \
    -alias play-upload \
    -file "$WORK_DIR/upload_certificate.pem"

# 2. Direct APK Standalone Compatibility Key (Android 8-16, RSA-4096)
echo "--> [2/4] Generating Direct APK Standalone Key (RSA-4096, API 26-36 fallback)..."
STANDALONE_PASS="$STANDALONE_PASS" "$KEYTOOL_BIN" -genkeypair \
    -keystore "$STANDALONE_KS" \
    -storetype PKCS12 \
    -storepass:env STANDALONE_PASS \
    -keypass:env STANDALONE_PASS \
    -alias direct-standalone \
    -keyalg RSA \
    -keysize 4096 \
    -sigalg SHA256withRSA \
    -validity 10000 \
    -dname "$DNAME_PREFIX - Direct Standalone, O=YaIME"

HAS_V32=0
if [[ -n "$PQC_JDK" && -n "$APKSIGNER_37" ]]; then
    echo "--> [3/4] Generating Direct APK Hybrid v3.2 Keyset (ECDSA P-384 + ML-DSA-65) & lineages..."
    HYBRID_PASS="$HYBRID_PASS" "$KEYTOOL_BIN" -genkeypair \
        -keystore "$HYBRID_KS" \
        -storetype PKCS12 \
        -storepass:env HYBRID_PASS \
        -keypass:env HYBRID_PASS \
        -alias direct-hybrid-classical \
        -keyalg EC \
        -groupname secp384r1 \
        -sigalg SHA384withECDSA \
        -validity 10000 \
        -dname "$DNAME_PREFIX - Direct Hybrid Classical, O=YaIME"

    HYBRID_PASS="$HYBRID_PASS" "$KEYTOOL_BIN" -genkeypair \
        -keystore "$HYBRID_KS" \
        -storetype PKCS12 \
        -storepass:env HYBRID_PASS \
        -keypass:env HYBRID_PASS \
        -alias direct-hybrid-pqc \
        -keyalg ML-DSA \
        -groupname ML-DSA-65 \
        -validity 10000 \
        -dname "$DNAME_PREFIX - Direct Hybrid ML-DSA-65, O=YaIME"

    JAVA_HOME="$PQC_JDK" PATH="$PQC_JDK/bin:$PATH" \
    STANDALONE_PASS="$STANDALONE_PASS" HYBRID_PASS="$HYBRID_PASS" \
    "$APKSIGNER_37" rotate \
        --out "$CLASSICAL_LINEAGE" \
        --old-signer --ks "$STANDALONE_KS" --ks-key-alias direct-standalone --ks-pass env:STANDALONE_PASS \
        --new-signer --ks "$HYBRID_KS" --ks-key-alias direct-hybrid-classical --ks-pass env:HYBRID_PASS

    JAVA_HOME="$PQC_JDK" PATH="$PQC_JDK/bin:$PATH" \
    STANDALONE_PASS="$STANDALONE_PASS" HYBRID_PASS="$HYBRID_PASS" \
    "$APKSIGNER_37" rotate \
        --out "$PQC_LINEAGE" \
        --old-signer --ks "$STANDALONE_KS" --ks-key-alias direct-standalone --ks-pass env:STANDALONE_PASS \
        --new-signer --ks "$HYBRID_KS" --ks-key-alias direct-hybrid-pqc --ks-pass env:HYBRID_PASS

    HAS_V32=1
else
    echo "--> [3/4] Skipping v3.2 Hybrid ML-DSA-65 generation (requires JDK 24+ and Build-Tools 37+)."
fi

# 4. OpenSSL ML-DSA-87 Release Manifest Signing Key
HAS_MLDSA87=0
if (( OPENSSL_SUPPORTS_MLDSA == 1 )); then
    echo "--> [4/4] Generating OpenSSL ML-DSA-87 Release Manifest Key (AES-256 encrypted PEM)..."
    MANIFEST_PASS="$MANIFEST_PASS" openssl genpkey \
        -algorithm ML-DSA-87 \
        -aes-256-cbc \
        -pass env:MANIFEST_PASS \
        -out "$MANIFEST_PRIV"
    MANIFEST_PASS="$MANIFEST_PASS" openssl pkey \
        -in "$MANIFEST_PRIV" \
        -passin env:MANIFEST_PASS \
        -pubout \
        -out "$MANIFEST_PUB"
    HAS_MLDSA87=1
else
    echo "--> [4/4] Skipping OpenSSL ML-DSA-87 manifest key (requires OpenSSL 3.5+)."
fi

# Export non-secret certificate fingerprints
FP_FILE="$WORK_DIR/public-fingerprints.txt"
{
    echo "YaIME Signing Key Fingerprints (generated $(date -u +%Y-%m-%dT%H:%M:%SZ), mode=$MODE)"
    echo "========================================================================"
    echo ""
    echo "[Google Play Upload Key: play-upload]"
    PLAY_UPLOAD_PASS="$PLAY_UPLOAD_PASS" "$KEYTOOL_BIN" -list -v -keystore "$PLAY_UPLOAD_KS" -storetype PKCS12 -storepass:env PLAY_UPLOAD_PASS -alias play-upload | grep -E "Owner:|Signature algorithm name:|Subject Public Key Algorithm:|SHA256:"
    echo ""
    echo "[Direct Standalone Key: direct-standalone]"
    STANDALONE_PASS="$STANDALONE_PASS" "$KEYTOOL_BIN" -list -v -keystore "$STANDALONE_KS" -storetype PKCS12 -storepass:env STANDALONE_PASS -alias direct-standalone | grep -E "Owner:|Signature algorithm name:|Subject Public Key Algorithm:|SHA256:"
    if (( HAS_V32 == 1 )); then
        echo ""
        echo "[Direct Hybrid Classical Key: direct-hybrid-classical]"
        HYBRID_PASS="$HYBRID_PASS" "$KEYTOOL_BIN" -list -v -keystore "$HYBRID_KS" -storetype PKCS12 -storepass:env HYBRID_PASS -alias direct-hybrid-classical | grep -E "Owner:|Signature algorithm name:|Subject Public Key Algorithm:|SHA256:"
        echo ""
        echo "[Direct Hybrid PQC Key: direct-hybrid-pqc]"
        HYBRID_PASS="$HYBRID_PASS" "$KEYTOOL_BIN" -list -v -keystore "$HYBRID_KS" -storetype PKCS12 -storepass:env HYBRID_PASS -alias direct-hybrid-pqc | grep -E "Owner:|Signature algorithm name:|Subject Public Key Algorithm:|SHA256:"
    fi
    if (( HAS_MLDSA87 == 1 )); then
        echo ""
        echo "[Release Manifest Public Key: yaime-release-mldsa87.pub.pem]"
        echo "SHA-256: $(sha256sum "$MANIFEST_PUB" | awk '{print $1}')"
    fi
} > "$FP_FILE"

# Write env helper (strictly 0600)
ENV_FILE="$WORK_DIR/env.sh"
cat > "$ENV_FILE" <<EOF
# Source this file in your shell for local signing tests (chmod 600, NEVER commit)
export YAIME_KEYSTORE_FILE="$STANDALONE_KS"
export YAIME_KEYSTORE_PASSWORD="$STANDALONE_PASS"
export YAIME_KEY_ALIAS="direct-standalone"
export YAIME_KEY_PASSWORD="$STANDALONE_PASS"

export YAIME_PLAY_UPLOAD_KS="$PLAY_UPLOAD_KS"
export YAIME_PLAY_UPLOAD_ALIAS="play-upload"
export YAIME_PLAY_UPLOAD_PASS="$PLAY_UPLOAD_PASS"

export YAIME_DIRECT_STANDALONE_KS="$STANDALONE_KS"
export YAIME_DIRECT_STANDALONE_ALIAS="direct-standalone"
export YAIME_DIRECT_STANDALONE_PASS="$STANDALONE_PASS"

export YAIME_DIRECT_HYBRID_KS="$HYBRID_KS"
export YAIME_DIRECT_HYBRID_CLASSICAL_ALIAS="direct-hybrid-classical"
export YAIME_DIRECT_HYBRID_PQC_ALIAS="direct-hybrid-pqc"
export YAIME_DIRECT_HYBRID_PASS="$HYBRID_PASS"
export YAIME_DIRECT_CLASSICAL_LINEAGE="$CLASSICAL_LINEAGE"
export YAIME_DIRECT_PQC_LINEAGE="$PQC_LINEAGE"

export YAIME_MANIFEST_MLDSA87_KEY="$MANIFEST_PRIV"
export YAIME_MANIFEST_MLDSA87_PUB="$MANIFEST_PUB"
export YAIME_MANIFEST_MLDSA87_PASS="$MANIFEST_PASS"
EOF
chmod 600 "$ENV_FILE"

# Optional PQ-encrypted cold backup archive in prod mode using age v1.3+ (-pq / mlkem768x25519)
if [[ "$MODE" == "prod" ]]; then
    if command -v age-keygen >/dev/null 2>&1 && age-keygen -h 2>&1 | grep -q -- "-pq"; then
        echo "--> Creating post-quantum hybrid age backup archive (mlkem768x25519)..."
        AGE_KEY_FILE="$WORK_DIR/yaime-backup-pq.agekey"
        age-keygen -pq -o "$AGE_KEY_FILE" 2>/dev/null
        AGE_RECIPIENT="$(grep -E '^# public key:' "$AGE_KEY_FILE" | awk '{print $NF}')"
        tar -C "$WORK_DIR" -cf - \
            yaime-play-upload.p12 \
            upload_certificate.pem \
            yaime-direct-standalone.p12 \
            yaime-direct-hybrid.p12 \
            classical-lineage.bin \
            pqc-lineage.bin \
            yaime-manifest-mldsa87.enc.pem \
            yaime-release-mldsa87.pub.pem \
            public-fingerprints.txt \
            env.sh \
            | age -r "$AGE_RECIPIENT" -o "$WORK_DIR/yaime-keys-master.tar.age"
        echo "    Created: $WORK_DIR/yaime-keys-master.tar.age (recipient: $AGE_RECIPIENT)"
        echo "    Store $AGE_KEY_FILE in KeePassXC separately from the .tar.age cold copy."
    else
        echo "Note: age v1.3+ (with -pq / mlkem768x25519) not found; skipping optional .tar.age cold archive."
        echo "      Your KeePassXC KDBX 4.1 vault (Argon2id + ChaCha20/AES-256) remains the primary backup."
    fi
fi

echo ""
echo "========================================================================"
echo "Done! Public fingerprints saved to: $FP_FILE"
cat "$FP_FILE"
echo "========================================================================"
if [[ "$MODE" == "prod" ]]; then
    cat <<EOF

NEXT STEPS (CRITICAL — DO BEFORE WIPING RAM DISK):
1. Open your KeePassXC KDBX 4.1 vault (Argon2id + ChaCha20/AES-256) and import:
   - Entry 1: YaIME - Direct APK Signing Keyset (v3.2 Hybrid PQC)
     Attachments: yaime-direct-standalone.p12, yaime-direct-hybrid.p12, classical-lineage.bin, pqc-lineage.bin
   - Entry 2: YaIME - Google Play Upload Key
     Attachments: yaime-play-upload.p12, upload_certificate.pem
   - Entry 3: YaIME - Release Manifest ML-DSA-87 Key
     Attachments: yaime-manifest-mldsa87.enc.pem, yaime-release-mldsa87.pub.pem
   - Copy all passwords from $ENV_FILE and fingerprints from $FP_FILE into the entries.
2. Copy public key into the Git repo:
   cp "$MANIFEST_PUB" "$ROOT_DIR/docs/release/yaime-release-mldsa87.pub.pem"
3. Upload base64-encoded keystores/lineages and passwords to GitHub Environment 'release' secrets
   (see docs/release/RELEASE_PROCEDURE.md for exact secret names).
4. Verify you can decrypt one attachment from KeePassXC, then wipe RAM disk:
   rm -rf "$WORK_DIR"
EOF
elif [[ "$MODE" == "dev" ]]; then
    cat <<EOF

Local dev signing keys ready in $WORK_DIR (gitignored).
Quick test with Gradle inline signing:
  source "$ENV_FILE" && ./gradlew assembleRelease
Full v3.2 hybrid PQC APK signing test:
  ./gradlew assembleRelease -PyaimeEnableAbiSplits=true
  source "$ENV_FILE" && ./scripts/release/sign_apk_v32.sh app/build/outputs/apk/release/app-universal-release-unsigned.apk /tmp/yaime-dev-signed.apk
EOF
fi
