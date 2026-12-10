#!/usr/bin/env bash
# The scripted playtest (game3d/scripts/playtest.gd): plays one game day against a local exchange and fails loudly.
#   game3d/tools/playtest.sh [OUT_DIR]          — env: SCENARIO=day|refusals|all (default all), PORT (default 8091),
#                                                 HEADLESS=1 (no window, no screenshots: CI), LIMIT (seconds, 600),
#                                                 REUSE=1 (play on an exchange already running on PORT)
# Starts its own exchange on PORT with an in-memory journal (economy seed 42, a fresh market every run) and stops it;
# refuses when something already answers on PORT (REUSE=1 to play on it). Never plays on 8080: that is Aika's exchange.
# Exit code: the playtest's (0 = the day was played to the end).
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
out="${1:-$root/build/playtest}"
port="${PORT:-8091}"
scenario="${SCENARIO:-all}"
[[ "$scenario" == all ]] && scenario="day refusals"
limit="${LIMIT:-600}"
if [[ "$port" == 8080 ]]; then
  echo "playtest: never on 8080 (Aika's exchange); use another PORT" >&2; exit 2
fi
command -v godot >/dev/null || { echo "playtest: godot is not on PATH" >&2; exit 2; }
mkdir -p "$out"
out="$(cd "$out" && pwd)"

started=""
cleanup() {
  if [[ -n "$started" ]]; then
    (cd "$root" && make -s stop PORT="$port") || true
    # still building (a timeout or Ctrl-C during the first build): stop make and Gradle's client, so the build is
    # cancelled and no exchange comes up later with nobody to stop it
    pkill -TERM -P "$started" 2>/dev/null || true
    kill -TERM "$started" 2>/dev/null || true
  fi
}
trap cleanup EXIT

# A fresh exchange every run: another session's server on this port would mix its orders into the day (2026-12-10).
# REUSE=1 plays on whatever answers there (e.g. a server you started yourself for a quicker loop).
if curl -fsS "http://localhost:$port/api/v1/clock" >/dev/null 2>&1 && [[ "${REUSE:-}" != 1 ]]; then
  echo "playtest: something already answers on $port; the playtest wants a fresh exchange of its own." >&2
  echo "  'make ps' lists the servers; use another PORT=…, or REUSE=1 to play on it anyway." >&2
  exit 2
fi
if ! curl -fsS "http://localhost:$port/api/v1/clock" >/dev/null 2>&1; then
  echo "playtest: starting an exchange on $port (JOURNAL=memory), log: $out/exchange.log"
  (cd "$root" && exec make -s dev PORT="$port" JOURNAL=memory) >"$out/exchange.log" 2>&1 &
  started=$!
  for _ in $(seq 1 600); do  # a first build of the backend takes minutes
    curl -fsS "http://localhost:$port/api/v1/clock" >/dev/null 2>&1 && break
    sleep 1
  done
  curl -fsS "http://localhost:$port/api/v1/clock" >/dev/null || { echo "playtest: the exchange did not start" >&2; tail -30 "$out/exchange.log" >&2; exit 2; }
fi

cd "$root/game3d"
godot --headless --path . --import >/dev/null 2>&1 || true
display=()
[[ "${HEADLESS:-}" == 1 ]] && display=(--headless)
code=0
for sc in $scenario; do
  dir="$out/$sc"
  rm -rf "$dir"; mkdir -p "$dir"
  # --fixed-fps: game time advances 1/60 s a frame whatever the machine does, so walking and flying are the same
  # every run; perl's alarm is a hard stop for a game that hangs (macOS has no `timeout`).
  set +e
  perl -e 'alarm shift; exec @ARGV' "$limit" godot ${display[@]+"${display[@]}"} --path . --fixed-fps 60 --resolution 1600x900 -- \
    --playtest="$dir" --scenario="$sc" --server="http://localhost:$port" >"$dir/godot.log" 2>&1
  c=$?
  set -e
  grep -E "^(PASS|FAIL|     |FINDING|PLAYTEST|playtest)" "$dir/godot.log" || true
  if [[ $c == 142 ]]; then
    echo "playtest: $sc gave no result after ${limit}s: the game hung" | tee -a "$dir/playtest.log"
  fi
  # Errors the playtest's own logger could not see (before it started, at exit) are failures too; the engine's
  # leak report at exit is not about the game.
  if [[ $c == 0 ]] && grep -E "^(SCRIPT )?ERROR" "$dir/godot.log" | grep -vq "leaked at exit"; then
    echo "playtest: $sc: script errors in godot.log" | tee -a "$dir/playtest.log"; c=1
  fi
  [[ $c == 0 ]] || code=$c
done
exit "$code"
