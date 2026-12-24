#!/usr/bin/env bash
# Verifies that an APK passes apksigner verification and has exactly one signer
# whose certificate SHA-256 matches the public iOrder Print release fingerprint.
set -euo pipefail
export LC_ALL=C

EXPECTED_SHA256="5987fafdaad790f7b272def50abbc7059771ac8de54951e8b26b980a2ab8d1ec"

fail() { echo "::error::$*"; exit 1; }

apksigner="${1:?Usage: check-apk-signer.sh <apksigner> <apk>}"
apk="${2:?Usage: check-apk-signer.sh <apksigner> <apk>}"

[[ -f "$apk" ]] || fail "APK not found: $apk"

certs=$("$apksigner" verify --print-certs "$apk") || fail "apksigner verification failed for $apk"

mapfile -t digests < <(
  printf '%s\n' "$certs" |
    awk '/^Signer #[0-9]+ certificate SHA-256 digest: / { print tolower($NF) }'
)

if [[ ${#digests[@]} -ne 1 ]]; then
  fail "Expected exactly 1 APK signer, found ${#digests[@]}"
fi

if [[ "${digests[0]}" != "$EXPECTED_SHA256" ]]; then
  fail "Unexpected APK signing certificate SHA-256: ${digests[0]} (expected $EXPECTED_SHA256)"
fi

echo "Signer #1 certificate SHA-256 digest: ${digests[0]}"
