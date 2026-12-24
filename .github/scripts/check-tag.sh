#!/usr/bin/env bash
# Decides whether a tag may be signed. Run from the repository root, without secrets.
# Reads TAG and SHA from the environment; the tag name is untrusted, so it is only ever
# used quoted, and is not printed before its format is known to be safe.
# Optional: MAIN_REF (default origin/main), GITHUB_OUTPUT, NOTES_FILE.
set -euo pipefail
export LC_ALL=C

fail() { echo "::error::$*"; exit 1; }

number='(0|[1-9][0-9]*)'
format="^v($number\\.$number\\.$number)(-rc\\.[1-9][0-9]*)?\$"
[[ "${TAG:-}" =~ $format ]] || fail "Tag must be exactly vX.Y.Z or vX.Y.Z-rc.N"
base=${BASH_REMATCH[1]}
suffix=${BASH_REMATCH[5]}

version=$(tr -d '[:space:]' < VERSION)
[[ "$base" == "$version" ]] || fail "Tag $TAG does not match the version in VERSION ($version)"

git merge-base --is-ancestor "${SHA:?SHA is required}" "${MAIN_REF:-origin/main}" ||
  fail "The tagged commit is not on main"

# The entry is everything between "## X.Y.Z ..." and the next "## " heading.
notes=$(awk -v v="$base" '/^## / { inside = ($2 == v); next } inside' CHANGELOG.md)
[[ "$notes" =~ [^[:space:]] ]] || fail "CHANGELOG.md has no entry for $base"

prerelease=false
[[ -z "$suffix" ]] || prerelease=true
if [[ -n "${NOTES_FILE:-}" ]]; then printf '%s\n' "$notes" > "$NOTES_FILE"; fi
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  printf 'suffix=%s\nprerelease=%s\n' "$suffix" "$prerelease" >> "$GITHUB_OUTPUT"
fi
echo "OK: $TAG (version $base$suffix, prerelease $prerelease)"
