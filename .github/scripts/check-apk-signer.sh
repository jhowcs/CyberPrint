#!/usr/bin/env bash
# Verifies that an APK passes apksigner verification and that every reported
# signer certificate SHA-256 matches the public iOrder Print release fingerprint.
# Accepts both legacy ("Signer #N certificate SHA-256 digest: <hex>") and
# build-tools 37+ ("V2 Signer: certificate SHA-256 digest: <hex>") formats.
set -euo pipefail
export LC_ALL=C

EXPECTED_SHA256="5987fafdaad790f7b272def50abbc7059771ac8de54951e8b26b980a2ab8d1ec"

print_cert_lines() {
  local raw="$1"
  local shown
  shown=$(printf '%s\n' "$raw" | grep -iE 'certificate|signer' || true)
  if [[ -n "$shown" ]]; then
    echo "apksigner certificate output:" >&2
    printf '%s\n' "$shown" >&2
  fi
}

fail() {
  echo "::error::$*"
  exit 1
}

apksigner="${1:?Usage: check-apk-signer.sh <apksigner> <apk>}"
apk="${2:?Usage: check-apk-signer.sh <apksigner> <apk>}"

[[ -f "$apk" ]] || fail "APK not found: $apk"

if ! certs=$("$apksigner" verify --print-certs "$apk"); then
  print_cert_lines "$certs"
  fail "apksigner verification failed for $apk"
fi

re_legacy='^Signer #[0-9]+ certificate SHA-256 digest: ([0-9a-fA-F]{64})$'
re_scheme='^V[0-9]+(\.[0-9]+)? Signer(:| #[0-9]+)? certificate SHA-256 digest: ([0-9a-fA-F]{64})$'
re_plain='^Signer: certificate SHA-256 digest: ([0-9a-fA-F]{64})$'

matched=0
declare -a unique_digests=()
declare -A seen_digests=()

while IFS= read -r line; do
  line="${line%$'\r'}"
  if [[ "$line" =~ [Cc][Ee][Rr][Tt][Ii][Ff][Ii][Cc][Aa][Tt][Ee][[:space:]]+[Ss][Hh][Aa]-256[[:space:]]+[Dd][Ii][Gg][Ee][Ss][Tt]: ]]; then
    digest=""
    if [[ "$line" =~ $re_legacy ]]; then
      digest="${BASH_REMATCH[1]}"
    elif [[ "$line" =~ $re_scheme ]]; then
      digest="${BASH_REMATCH[3]}"
    elif [[ "$line" =~ $re_plain ]]; then
      digest="${BASH_REMATCH[1]}"
    else
      print_cert_lines "$certs"
      fail "Unrecognised APK signer certificate line: $line"
    fi
    digest="${digest,,}"
    matched=$((matched + 1))
    if [[ -z "${seen_digests[$digest]+x}" ]]; then
      seen_digests[$digest]=1
      unique_digests+=("$digest")
    fi
  fi
done <<< "$certs"

if [[ $matched -eq 0 ]]; then
  print_cert_lines "$certs"
  fail "Expected at least 1 APK signer certificate SHA-256 line, found 0"
fi

if [[ ${#unique_digests[@]} -ne 1 ]]; then
  print_cert_lines "$certs"
  fail "Expected exactly 1 unique APK signer, found ${#unique_digests[@]} (${unique_digests[*]})"
fi

if [[ "${unique_digests[0]}" != "$EXPECTED_SHA256" ]]; then
  print_cert_lines "$certs"
  fail "Unexpected APK signing certificate SHA-256: ${unique_digests[0]} (expected $EXPECTED_SHA256)"
fi

echo "OK: APK signer certificate SHA-256 verified: ${unique_digests[0]} (${matched} signer line(s))"
