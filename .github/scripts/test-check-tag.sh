#!/usr/bin/env bash
# Tests check-tag.sh in a throwaway repository.
set -euo pipefail
check=$(cd "$(dirname "$0")" && pwd)/check-tag.sh
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cd "$work"
git init -q -b main .
commit() { git -c user.name=test -c user.email=test@example.invalid commit -q --allow-empty -m "$1"; }
echo 1.0.0 > VERSION
printf '# Changelog\n\n## 1.0.0 (not released yet)\n\n- First entry\n\n## 0.9.0\n\n- Old entry\n' > CHANGELOG.md
commit on-main
on_main=$(git rev-parse HEAD)
git switch -q -c side
commit not-on-main
off_main=$(git rev-parse HEAD)

failures=0
expect() { # expect <pass|fail> <tag> [sha]
  local result=pass
  TAG="$2" SHA="${3:-$on_main}" MAIN_REF=main GITHUB_OUTPUT="$work/out" NOTES_FILE="$work/notes" \
    bash "$check" > "$work/log" 2>&1 || result=fail
  printf '%-4s %-24q %s\n' "$result" "$2" "$(tail -1 "$work/log")"
  [[ "$result" == "$1" ]] || { echo "  expected $1"; failures=$((failures + 1)); }
}

: > out
expect pass v1.0.0
grep -qx 'suffix=' out && grep -qx 'prerelease=false' out || { echo "wrong outputs for v1.0.0"; failures=$((failures + 1)); }
grep -q 'First entry' notes && ! grep -q 'Old entry' notes || { echo "wrong release notes"; failures=$((failures + 1)); }
: > out
expect pass v1.0.0-rc.1
grep -qx 'suffix=-rc.1' out && grep -qx 'prerelease=true' out || { echo "wrong outputs for rc"; failures=$((failures + 1)); }
expect pass v1.0.0-rc.12

for tag in v1.1.0 1.0.0 v1.0 v1.0.0-beta v1.0.0-rc v1.0.0-rc.0 v1.0.0-rc.01 v01.0.0 v1.0.0.1 V1.0.0 ' v1.0.0' \
  'v1.0.0;echo${IFS}pwned' 'v1.0.0$(touch${IFS}pwned)' 'v1.0.0`id`' 'v1.0.0-rc.1&&id' $'v1.0.0\nv1.0.0' ''; do
  expect fail "$tag"
done
expect fail v1.0.0 "$off_main"
[[ ! -e pwned ]] || { echo "a tag was executed"; failures=$((failures + 1)); }

printf '# Changelog\n\n## 0.9.0\n\n- Old entry\n' > CHANGELOG.md
expect fail v1.0.0
printf '# Changelog\n\n## 1.0.0\n\n## 0.9.0\n\n- Old entry\n' > CHANGELOG.md
expect fail v1.0.0

[[ $failures -eq 0 ]] || { echo "$failures failed"; exit 1; }
echo "All tag checks behaved as expected"
