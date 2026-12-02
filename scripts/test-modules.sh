#!/usr/bin/env bash
# รัน unit test ตาม module
#   scripts/test-modules.sh                 -> ทุก module
#   scripts/test-modules.sh event ticketing -> เฉพาะ module ที่ระบุ
#   scripts/test-modules.sh core            -> test ของ common, config, db (นอก modules/)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BASE=com/eventsky/app
cd "$ROOT/backend"

if [ $# -eq 0 ]; then
  exec bash ./mvnw -B -q test
fi

patterns=()
for m in "$@"; do
  if [ "$m" = core ]; then
    patterns+=("$BASE/common/**/*Test" "$BASE/config/**/*Test" "$BASE/db/**/*Test" "$BASE/*Tests")
  else
    patterns+=("$BASE/modules/$m/**/*Test")
  fi
done
IFS=,; tests="${patterns[*]}"; unset IFS
echo ">> unit test: $*"
exec bash ./mvnw -B -q test -Dtest="$tests" -Dsurefire.failIfNoSpecifiedTests=false
