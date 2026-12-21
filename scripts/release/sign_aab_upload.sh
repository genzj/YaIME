#!/usr/bin/env bash
set -euo pipefail

# Signs an unsigned Android App Bundle (.aab) with the Google Play Upload Key
# using jarsigner (passwords supplied via environment variables only).
#
# Usage:
#   sign_aab_upload.sh <unsigned-aab> <signed-output-aab>

if [[ $# -ne 2 ]]; then
    echo "Usage: $0 <unsigned-aab> <signed-output-aab>" >&2
    exit 2
fi

INPUT_AAB="$1"
OUTPUT_AAB="$2"

if [[ ! -f "$INPUT_AAB" ]]; then
    echo "Error: Unsigned AAB not found: $INPUT_AAB" >&2
    exit 1
fi

: "${YAIME_PLAY_UPLOAD_KS:?Missing YAIME_PLAY_UPLOAD_KS}"
: "${YAIME_PLAY_UPLOAD_PASS:?Missing YAIME_PLAY_UPLOAD_PASS}"
UPLOAD_ALIAS="${YAIME_PLAY_UPLOAD_ALIAS:-play-upload}"

JARSIGNER_BIN="jarsigner"
if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/jarsigner" ]]; then
    JARSIGNER_BIN="$JAVA_HOME/bin/jarsigner"
fi

mkdir -p "$(dirname "$OUTPUT_AAB")"
cp -f "$INPUT_AAB" "$OUTPUT_AAB"

echo "==> Signing AAB with Google Play Upload Key ($UPLOAD_ALIAS): $(basename "$OUTPUT_AAB")"
"$JARSIGNER_BIN" \
    -sigalg SHA256withRSA \
    -digestalg SHA-256 \
    -keystore "$YAIME_PLAY_UPLOAD_KS" \
    -storetype PKCS12 \
    -storepass:env YAIME_PLAY_UPLOAD_PASS \
    -keypass:env YAIME_PLAY_UPLOAD_PASS \
    "$OUTPUT_AAB" \
    "$UPLOAD_ALIAS"

echo "==> Verifying AAB upload signature..."
VERIFY_OUT="$("$JARSIGNER_BIN" -verify -verbose -certs "$OUTPUT_AAB" 2>&1)"
if ! grep -q "jar verified." <<<"$VERIFY_OUT"; then
    echo "$VERIFY_OUT" >&2
    echo "Error: AAB jarsigner verification failed." >&2
    exit 1
fi
echo "AAB upload signature verified cleanly: $OUTPUT_AAB"
