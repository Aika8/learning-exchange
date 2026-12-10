#!/usr/bin/env bash
# Start the game for an agent's Godot MCP session (godot-mcp-runtime, attach mode) out of Aika's way:
# a small window in the bottom-right corner, never on top, focus handed straight back, its own exchange.
# Measured on her Mac and explained in game3d/README.md («Agents: Godot MCP»).
#
#   game3d/tools/agent_game.sh start [--port 8093] [--size 640x360] [--fps 30] [--front]
#   game3d/tools/agent_game.sh stop | status
#
# start waits until the MCP server has injected its McpBridge autoload into project.godot (call run_project with
# attach: true before or right after this), then launches Godot and returns. --front skips the focus guard.
set -euo pipefail

HERE="$(cd "$(dirname "$0")/.." && pwd)"          # game3d/ of this checkout
STATE="$HERE/.mcp"                                 # git-ignored; the MCP server keeps its files here too
PIDFILE="$STATE/agent_game.pid"
LOG="$STATE/agent_game.log"

port=8093; size=640x360; fps=30; guard=1
cmd="${1:-}"; shift || true
while [ $# -gt 0 ]; do
	case "$1" in
		--port) port="$2"; shift 2 ;;
		--size) size="$2"; shift 2 ;;
		--fps) fps="$2"; shift 2 ;;
		--front) guard=0; shift ;;
		*) echo "agent_game: unknown option $1" >&2; exit 2 ;;
	esac
done

our_pid() {
	[ -f "$PIDFILE" ] || return 1
	local pid; pid="$(cat "$PIDFILE")"
	# Only a Godot started for this checkout counts: never another session's or Aika's own game.
	ps -o command= -p "$pid" 2>/dev/null | grep -qF -- "--path $HERE " && echo "$pid"
}

front_pid() { lsappinfo info -only pid "$(lsappinfo front)" 2>/dev/null | sed -n 's/.*"pid"=\([0-9]*\).*/\1/p'; }

case "$cmd" in
start)
	[ "$(uname)" = Darwin ] || { echo "agent_game: macOS only; elsewhere run_project spawns the game itself" >&2; exit 2; }
	if pid="$(our_pid)"; then echo "agent_game: already running (pid $pid)"; exit 0; fi
	if [ "$port" = 8080 ]; then echo "agent_game: 8080 is Aika's exchange; use your own port" >&2; exit 2; fi
	curl -sf -o /dev/null "http://localhost:$port/api/v1/instruments" \
		|| echo "agent_game: warning: no exchange answers on $port (make dev PORT=$port JOURNAL=memory)" >&2
	godot_bin="$(command -v godot || true)"
	app="${GODOT_APP:-}"
	if [ -z "$app" ] && [ -n "$godot_bin" ]; then
		real="$(readlink "$godot_bin" || echo "$godot_bin")"
		app="${real%/Contents/MacOS/*}"
	fi
	[ -d "$app" ] || app=/Applications/Godot.app
	[ -d "$app" ] || { echo "agent_game: Godot.app not found (set GODOT_APP)" >&2; exit 2; }

	# The bridge is read at startup only, so wait for run_project {attach: true} to inject it. A bridge left by a
	# hard-killed server has an old port and token baked in: only a script written in the last 30 s, or later, counts
	# (run_project may inject a moment before this script starts).
	mkdir -p "$STATE"; marker="$STATE/agent_game.start"; touch -t "$(date -v-30S +%Y%m%d%H%M.%S)" "$marker"
	fresh_bridge() {
		grep -q '^McpBridge=' "$HERE/project.godot" \
			&& [ -n "$(find "$STATE/godot-runtime/bridge" -name '*.gd' -newer "$marker" 2>/dev/null | head -1)" ]
	}
	for _ in $(seq 1 600); do fresh_bridge && break; sleep 0.1; done
	fresh_bridge || { echo "agent_game: no fresh McpBridge after 60 s; call run_project with attach: true" >&2; exit 1; }

	w="${size%x*}"; h="${size#*x}"
	# Bottom-right corner of the main screen's visible area, in points, origin top-left (Godot's --position).
	read -r sw sh vx vy vw vh < <(osascript -l JavaScript -e 'ObjC.import("AppKit"); var s=$.NSScreen.mainScreen;
		var f=s.frame, v=s.visibleFrame; [f.size.width,f.size.height,v.origin.x,v.origin.y,v.size.width,v.size.height].join(" ")')
	x=$(( ${vx%.*} + ${vw%.*} - w - 8 )); y=$(( ${sh%.*} - ${vy%.*} - h - 8 ))

	front_before="$(front_pid)"
	# -g: do not bring Godot forward; -n: a new instance even if Aika's game is open.
	open -g -n -a "$app" --stdout "$LOG" --stderr "$LOG" --args \
		--path "$HERE" --position "$x,$y" --resolution "$size" --max-fps "$fps" -- --agent --server="http://localhost:$port"
	pid=""
	for _ in $(seq 1 100); do
		pid="$(pgrep -nf -- "--path $HERE --position" || true)"; [ -n "$pid" ] && break; sleep 0.1
	done
	[ -n "$pid" ] || { echo "agent_game: Godot did not start; see $LOG" >&2; exit 1; }
	echo "$pid" > "$PIDFILE"
	# Godot 4.7 calls activateIgnoringOtherApps when it shows its main window (platform/macos, show_window), so
	# -g alone does not keep it in the background. For 20 s, whenever our Godot is in front, give the focus back.
	if [ "$guard" = 1 ] && [ -n "$front_before" ] && [ "$front_before" != "$pid" ]; then
		handed=0
		for _ in $(seq 1 200); do
			if [ "$(front_pid)" = "$pid" ]; then
				# Activate by pid: Aika's own Godot shares the bundle id with ours.
				osascript -l JavaScript -e "ObjC.import('AppKit');
					\$.NSRunningApplication.runningApplicationWithProcessIdentifier($front_before).activateWithOptions(0)" >/dev/null
				handed=$((handed + 1))
			fi
			sleep 0.1
		done
		[ "$handed" -gt 0 ] && echo "agent_game: Godot took the focus $handed time(s); handed back"
	fi
	echo "agent_game: pid $pid, ${size} at $x,$y, max ${fps} fps, exchange :$port, log $LOG"
	;;
stop)
	if pid="$(our_pid)"; then kill "$pid"; rm -f "$PIDFILE"; echo "agent_game: stopped pid $pid"
	else rm -f "$PIDFILE"; echo "agent_game: nothing of ours running"; fi
	;;
status)
	if pid="$(our_pid)"; then echo "agent_game: running, pid $pid"; else echo "agent_game: not running"; exit 1; fi
	;;
*)
	sed -n '2,10p' "$0"; exit 2 ;;
esac
