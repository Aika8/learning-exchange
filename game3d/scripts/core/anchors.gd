## Finds the Anchor that still rests on the exchange (ADR-0008: the exchange keeps a stop overnight), so a new day can
## keep it instead of forgetting it. `game.gd start_day` should use it to restore `anchor_id` and `anchor`.
## Reads the ConditionalOrder shape of api/openapi.yaml; prices are quote minor units.
class_name Anchors
extends RefCounted

const _KEYS := ["conditionalId", "instrument", "kind", "side", "qty", "triggerPrice", "limitPrice", "state", "createdAt"]


## The newest STOP_LIMIT SELL on `instrument` still WAITING, as {id, instrument, trigger, limit, qty} (the keys
## `drop_anchor` stores in `anchor`, plus `id`), or {} when there is none. Malformed entries are skipped.
static func resting(conditionals: Array, instrument: String) -> Dictionary:
	var best: Dictionary = {}
	for x: Variant in conditionals:
		if not _valid(x):
			continue
		var d: Dictionary = x
		if str(d["instrument"]) != instrument or str(d["kind"]) != "STOP_LIMIT" or str(d["side"]) != "SELL" \
				or str(d["state"]) != "WAITING":
			continue
		if best.is_empty() or _newer(d, best):
			best = d
	if best.is_empty():
		return {}
	return {"id": int(best["conditionalId"]), "instrument": str(best["instrument"]), "trigger": int(best["triggerPrice"]),
		"limit": int(best["limitPrice"]), "qty": int(best["qty"])}


static func _valid(x: Variant) -> bool:
	if not (x is Dictionary):
		return false
	var d: Dictionary = x
	for k: String in _KEYS:
		if not d.has(k) or d[k] == null:
			return false
	for k: String in ["conditionalId", "qty", "triggerPrice", "limitPrice", "createdAt"]:
		if not (d[k] is int or d[k] is float):
			return false
	return true


## Newer by createdAt; on a tie the larger conditionalId (created later by the same exchange).
static func _newer(a: Dictionary, b: Dictionary) -> bool:
	if int(a["createdAt"]) != int(b["createdAt"]):
		return int(a["createdAt"]) > int(b["createdAt"])
	return int(a["conditionalId"]) > int(b["conditionalId"])
