#!/usr/bin/env bash
# The full check suite, run in the background after a deploy (docs/plans/2026-12-13-fast-deploy-gate.md).
#   dev/background-check.sh start     start it detached and print where the results go
#   dev/background-check.sh run DIR   what the detached process runs
#   dev/background-check.sh status    the latest result
# The unit tests run as shards, one container run each. The Gradle cache is shared and a run holds its lock, so a deploy that
# starts meanwhile waits for one shard, not for the whole suite (there is no disk for a second cache).
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
OUT=artifacts/background-check
SHARDS=${SHARDS:-8}
case "${1:-}" in
  -h|--help) sed -n 2,9p "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
  start)
    mkdir -p "$OUT"
    dir="$OUT/$(date -u +%Y%m%dT%H%M%SZ)"; mkdir -p "$dir"
    version=$(grep -E '^version_code=' version.properties | cut -d= -f2)
    printf '{"version_code": "%s", "commit": "%s", "dir": "%s", "status": "running"}\n' "$version" "$(git rev-parse --short HEAD)" "$dir" > "$OUT/latest.json"
    setsid nohup bash "$0" run "$dir" > "$dir/run.log" 2>&1 < /dev/null &
    echo "background check started: $dir (task check:status)" ;;
  run)
    dir=$2; failed=0; : > "$dir/failures.txt"
    mapfile -t classes < <(find launcher/app/src/test -name '*Test.java' | sed 's#.*/##; s#\.java$##' | sort)
    for ((s = 0; s < SHARDS; s++)); do
      args=(); for ((i = s; i < ${#classes[@]}; i += SHARDS)); do args+=(--tests "com.gathin.tvhome.${classes[$i]}"); done
      [ ${#args[@]} -gt 0 ] || continue
      echo "== shard $((s + 1))/$SHARDS: ${#args[@]} arguments"
      if ! dev/container.sh run ./gradlew --no-daemon :app:testDebugUnitTest "${args[@]}" > "$dir/shard-$s.log" 2>&1; then
        failed=1; grep -E "FAILED" "$dir/shard-$s.log" | sed 's/^/  /' >> "$dir/failures.txt" || true
      fi
    done
    echo "== lint"
    dev/container.sh run ./gradlew --no-daemon :app:lintDebug > "$dir/lint.log" 2>&1 || { failed=1; echo "  lint failed" >> "$dir/failures.txt"; }
    status=$([ $failed = 0 ] && echo passed || echo failed)
    python3 - "$OUT/latest.json" "$status" "$dir/failures.txt" <<'PY'
import json,sys
p,status,f=sys.argv[1:4]
d=json.load(open(p));d['status']=status;d['failures']=[l.strip() for l in open(f) if l.strip()]
json.dump(d,open(p,'w'))
PY
    echo "RESULT: $status" ;;
  status) cat "$OUT/latest.json" 2>/dev/null || echo "no background check has run" ;;
  *) echo "Usage: dev/background-check.sh start | run DIR | status" >&2; exit 2 ;;
esac
