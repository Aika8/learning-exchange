## Pattern: Event Sourcing (client-side) — one game day as an append-only list of events. The evening review and the
## replay are folds over it (SessionFacts). Money facts are copied from the exchange, keyed so a re-sync adds nothing
## twice (Idempotency key). See docs/adr/0023-game3d-day-loop-and-client-session-facts.md
class_name DayLog
extends RefCounted

## Event kinds. Data fields per kind are documented in SessionFacts.apply().
const KINDS := [
	"DAY_START", "STATE", "LESSON", "PLAN", "FILL", "ANCHOR", "STOP_FIRED", "MARK", "BASKET",
	"VOYAGE_START", "VOYAGE_END", "STORM", "REPORT", "NOTE",
]

var day := 1
var events: Array[Dictionary] = []
var _keys: Dictionary = {}


## Appends an event at sim time `t`. A non-empty `key` already seen makes it a no-op; returns whether it was added.
func append(kind: String, t: int, data: Dictionary = {}, key: String = "") -> bool:
	assert(kind in KINDS, "unknown day-out kind " + kind)
	if not key.is_empty():
		if _keys.has(key):
			return false
		_keys[key] = true
	events.append({"seq": events.size() + 1, "t": t, "kind": kind, "key": key, "data": data})
	return true


func size() -> int:
	return events.size()


## The first `n` events (the replay's cursor).
func upto(n: int) -> Array[Dictionary]:
	return events.slice(0, clampi(n, 0, events.size()))


func last_of(kind: String) -> Dictionary:
	for i in range(events.size() - 1, -1, -1):
		if events[i]["kind"] == kind:
			return events[i]
	return {}


## Money and time survive the round trip exactly only up to 2^53 (9 007 199 254 740 992 minor units): JSON numbers
## are doubles, and from_json turns whole floats back into ints.
func to_json() -> String:
	return JSON.stringify({"day": day, "events": events})


## Loads a saved log. Never crashes on a bad save: text that is not a JSON object, or whose `events` is not an Array,
## gives an empty log of day 1; an event without `kind` or `t`, or of a kind this build does not know (an old save),
## is skipped. Keys are re-registered, so a reloaded log still refuses a key it had before the save.
static func from_json(text: String) -> DayLog:
	var out := DayLog.new()
	var json := JSON.new()
	if json.parse(text) != OK or not json.data is Dictionary:
		return out
	var parsed: Dictionary = json.data
	var saved_day: Variant = parsed.get("day", 1)
	if saved_day is float or saved_day is int:
		out.day = int(saved_day)
	var saved_events: Variant = parsed.get("events", [])
	if not saved_events is Array:
		return out
	for e: Variant in saved_events:
		if not e is Dictionary:
			continue
		var d: Dictionary = e
		var t: Variant = d.get("t")
		if not d.get("kind") is String or not (t is float or t is int) or not d["kind"] in KINDS:
			continue
		var data: Variant = d.get("data", {})
		# JSON numbers come back as floats; money and time are ints again here
		out.append(d["kind"], int(t), _ints(data) if data is Dictionary else {}, str(d.get("key", "")))
	return out


static func _ints(v: Variant) -> Variant:
	if v is float and v == floorf(v):
		return int(v)
	if v is Dictionary:
		var out: Dictionary = {}
		for k: Variant in v:
			out[k] = _ints(v[k])
		return out
	if v is Array:
		var a: Array = []
		for x: Variant in v:
			a.append(_ints(x))
		return a
	return v
