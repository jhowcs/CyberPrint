#!/usr/bin/env bash
# Automated tests for .github/scripts/check-apk-signer.sh (runs without secrets).
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
SCRIPT="${CHECK_APK_SIGNER_SCRIPT:-$REPO_ROOT/.github/scripts/check-apk-signer.sh}"
GOOD="5987fafdaad790f7b272def50abbc7059771ac8de54951e8b26b980a2ab8d1ec"
OTHER="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
fake_apk="$tmp/app.apk"
printf 'fake-apk' > "$fake_apk"

pass_count=0

run_case() {
  local expect="$1" label="$2" exit_code="$3" output="$4"
  local stub="$tmp/apksigner-stub"
  cat > "$stub" <<EOF
#!/usr/bin/env bash
cat <<'OUT'
$output
OUT
exit $exit_code
EOF
  chmod +x "$stub"

  local out rc=0
  out=$(bash "$SCRIPT" "$stub" "$fake_apk" 2>&1) || rc=$?
  if [[ "$expect" == "pass" ]]; then
    if [[ $rc -ne 0 ]]; then
      echo "FAIL [$label]: expected pass, got exit $rc"
      echo "$out"
      exit 1
    fi
  else
    if [[ $rc -eq 0 ]]; then
      echo "FAIL [$label]: expected failure, got pass"
      echo "$out"
      exit 1
    fi
  fi
  pass_count=$((pass_count + 1))
  printf 'pass %-4s %-38s %s\n' "($expect)" "$label" "$(printf '%s\n' "$out" | tail -n 1)"
}

# 1. Old build-tools 34-36 format
run_case pass "old format (Signer #1)" 0 \
"Signer #1 certificate DN: CN=iOrder Print, O=iOrder, C=BR
Signer #1 certificate SHA-256 digest: $GOOD
Signer #1 certificate SHA-1 digest: 5e375e498bbef8f16a9da4d0223d2f00bfca3960"

# 2. New build-tools 37+ V2 format
run_case pass "new format (V2 Signer:)" 0 \
"V2 Signer: certificate DN: CN=iOrder Print, O=iOrder, C=BR
V2 Signer: certificate SHA-256 digest: $GOOD
V2 Signer: certificate SHA-1 digest: 5e375e498bbef8f16a9da4d0223d2f00bfca3960"

# 3. V2 + V3 with the same certificate (one unique signer across two schemes)
run_case pass "V2 + V3 same certificate" 0 \
"V2 Signer: certificate DN: CN=iOrder Print, O=iOrder, C=BR
V2 Signer: certificate SHA-256 digest: $GOOD
V3.0 Signer certificate DN: CN=iOrder Print, O=iOrder, C=BR
V3.0 Signer certificate SHA-256 digest: $GOOD"

# 4. Uppercase hex accepted
run_case pass "uppercase hex digest" 0 \
"V2 Signer: certificate SHA-256 digest: ${GOOD^^}"

# 5. Wrong certificate (old format)
run_case fail "wrong cert (old format)" 0 \
"Signer #1 certificate DN: CN=Other
Signer #1 certificate SHA-256 digest: $OTHER"

# 6. Wrong certificate (new format)
run_case fail "wrong cert (V2 format)" 0 \
"V2 Signer: certificate DN: CN=Other
V2 Signer: certificate SHA-256 digest: $OTHER"

# 7. Two different certificates (old format)
run_case fail "two different certs (Signer #1/#2)" 0 \
"Signer #1 certificate SHA-256 digest: $GOOD
Signer #2 certificate SHA-256 digest: $OTHER"

# 8. Two different certificates (V2 + V3)
run_case fail "two different certs (V2 + V3)" 0 \
"V2 Signer: certificate SHA-256 digest: $GOOD
V3.0 Signer certificate SHA-256 digest: $OTHER"

# 9. No signer lines
run_case fail "no signer lines" 0 \
"Verifies
Number of signers: 0"

# 10. Unrecognised signer line (must not blindly grep for GOOD)
run_case fail "unrecognised signer prefix" 0 \
"Mystery Signer: certificate SHA-256 digest: $GOOD"

# 11. Malformed digest (not 64 hex chars)
run_case fail "malformed digest" 0 \
"V2 Signer: certificate SHA-256 digest: $GOOD-extra"

# 12. Fingerprint only in DN (not a real digest line)
run_case fail "fingerprint only in DN" 0 \
"V2 Signer: certificate DN: CN=$GOOD"

# 13. apksigner exits non-zero even when printing expected fingerprint
run_case fail "apksigner verification failure" 1 \
"DOES NOT VERIFY
V2 Signer: certificate SHA-256 digest: $GOOD"

echo "All $pass_count APK signer checks behaved as expected"
