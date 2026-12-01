#!/usr/bin/env bash
# Starts a throwaway exchange (`make dev PORT=8091 JOURNAL=memory`), runs a scenario against it, and always stops it
# again (`make stop PORT=8091`). Never touches Aika's 8080.
#   scripts/scenarios/run-local.sh [SCENARIO]      SCENARIO = a script name in this folder, default newcomer
#   SCENARIO_PORT, SCENARIO_WAIT_SECONDS to override.
# scripts/smoke/run-local.sh has the same lifecycle but always runs smoke.sh and lives outside this task's paths;
# extracting a shared "start, run, stop" helper is a tech-debt item (docs/backlog/tech-debt/2026-12-01-LE-050-1.md).
set -uo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../.." && pwd)"
scenario="${1:-newcomer}"
port="${SCENARIO_PORT:-8091}"
wait_s="${SCENARIO_WAIT_SECONDS:-240}"
fail() { echo "scenario: FAIL — $*" >&2; exit 1; }
[[ -x "$here/$scenario.sh" && "$scenario" != run-local ]] || fail "no scenario '$scenario' in $here"
[[ "$port" == 8080 ]] && fail "refusing to use port 8080"
cd "$root" || exit 1
# One run per port (the lock is closed for `make dev`, so a Gradle daemon never inherits it), and the port must be
# free before anything starts: otherwise we would test, and then stop, someone else's server.
exec 9>"${TMPDIR:-/tmp}/learning-exchange-scenario-$port.lock" || fail "cannot open the lock"
flock -n 9 || fail "another scenario run already uses port $port"
scripts/exchange-procs.sh check "$port" >&2 || fail "port $port is busy; not starting"
curl -s -o /dev/null --max-time 2 "http://localhost:$port/" && fail "something already answers on port $port; not starting"
log="$(mktemp -t scenario-dev.XXXXXX.log)"

make -s dev PORT="$port" JOURNAL=memory >"$log" 2>&1 9>&- &
dev_pid=$!
started() { grep -q 'Started ExchangeApplication' "$log"; }
cleanup() {
  started && make -s stop PORT="$port" >/dev/null 2>&1   # only the server this run started
  kill "$dev_pid" 2>/dev/null || true
  wait "$dev_pid" 2>/dev/null || true
  if curl -s -o /dev/null --max-time 2 "http://localhost:$port/"; then
    echo "scenario: WARNING — something still answers on port $port" >&2
  else
    echo "scenario: port $port is free again"
  fi
}
trap cleanup EXIT
trap 'exit 1' INT TERM

echo "scenario: starting the exchange on port $port (log $log)"
up() { started && curl -sf "http://localhost:$port/api/v1/health" >/dev/null; }
for ((i = 0; i < wait_s; i += 2)); do
  up && break
  kill -0 "$dev_pid" 2>/dev/null || { echo "make dev exited; last lines of $log:" >&2; tail -20 "$log" >&2; fail "no server"; }
  sleep 2
done
up || { tail -20 "$log" >&2; fail "no health from this run's server after ${wait_s}s"; }

"$here/$scenario.sh" "http://localhost:$port"
