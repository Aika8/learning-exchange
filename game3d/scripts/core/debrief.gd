## Pattern: Pure model — the evening debrief: the day's decisions the captain actually made, each with what came of it.
## A decision is one order of the exchange's session review (`entries`: side, filled qty, average price, the last price
## it is measured against, result, R), with the field guide's mistakes that belong to it. The server stamps most
## mistakes with the placing time of the order that made them: those go under the order placed on their instrument at
## exactly that time. Averaging down (stamped with the fill) and a missing exit plan (stamped with the end of the
## period) are about the cargo: they go under the latest filled buy on the instrument at or before that time. The
## contract carries no order id, so a resting limit buy that fills after a later buy was placed can land under that later buy.
## Like ReviewLines it computes no number: every figure is the server's, only worded ("you did X → this happened").
## It describes what the captain did, never what to buy. See docs/adr/0023-game3d-day-loop-and-client-session-facts.md
class_name Debrief
extends RefCounted

## Mistakes about the cargo in the hold rather than one order's placing: they belong to the buy that brought it.
const CARGO := ["B6_AVERAGING_DOWN", "B7_NO_EXIT_PLAN"]


## The review's orders in time order, each {entry, mistakes: [ReviewMistake…]}; mistakes no order claims (none in
## the contract today) are left in `orphans`.
static func decisions(review: Dictionary) -> Dictionary:
	var entries: Array = review.get("entries", []) if review.get("entries") is Array else []
	var sorted := entries.duplicate()
	sorted.sort_custom(func(a: Dictionary, b: Dictionary) -> bool: return int(a.get("placedAt", 0)) < int(b.get("placedAt", 0)))
	var out := []
	for e: Dictionary in sorted:
		out.append({"entry": e, "mistakes": []})
	var orphans := []
	var mistakes: Array = review.get("mistakes", []) if review.get("mistakes") is Array else []
	for m: Dictionary in mistakes:
		var owner := _owner(out, m)
		if owner < 0:
			orphans.append(m)
		else:
			(out[owner]["mistakes"] as Array).append(m)
	return {"decisions": out, "orphans": orphans}


## The decision a mistake belongs to (index into `decided`), −1 for none.
static func _owner(decided: Array, m: Dictionary) -> int:
	var ins := str(m.get("instrument", ""))
	var at := int(m.get("at", 0))
	var cargo := CARGO.has(str(m.get("code", "")))
	var latest := -1
	for i in decided.size():
		var e: Dictionary = decided[i]["entry"]
		if str(e.get("instrument", "")) != ins or int(e.get("placedAt", 0)) > at:
			continue
		if cargo:
			if str(e.get("side", "")) == "BUY" and int(e.get("filledQty", 0)) > 0:
				latest = i
		elif int(e.get("placedAt", 0)) == at:
			return i
	return latest


## "You did X → this happened" as a Chronicler line: a filled order with its price, the last price it is measured
## against and its result (in R when it had a planned risk); an order that did not fill says only that.
static func line(entry: Dictionary) -> Dictionary:
	var what := str(entry.get("instrument", ""))
	var filled := int(entry.get("filledQty", 0))
	var side := str(entry.get("side", "BUY"))
	if filled <= 0:
		return Chronicler.line("DEB_UNFILLED_" + side, [int(entry.get("qty", 0)), what])
	var args := [filled, what, {"p": int(entry.get("avgPrice", 0))}, {"p": int(entry.get("markPrice", entry.get("avgPrice", 0)))},
		{"d": int(entry.get("result", 0))}]
	if entry.get("resultRx100") != null:
		args.append({"r": int(entry["resultRx100"])})
		return Chronicler.line("DEB_" + side + "_R", args)
	return Chronicler.line("DEB_" + side, args)


## The short form for a balloon: the same decision without the prices.
static func short(entry: Dictionary) -> Dictionary:
	var what := str(entry.get("instrument", ""))
	var filled := int(entry.get("filledQty", 0))
	var side := str(entry.get("side", "BUY"))
	if filled <= 0:
		return Chronicler.line("DEC_UNFILLED_" + side, [int(entry.get("qty", 0)), what])
	return Chronicler.line("DEC_" + side, [filled, what, {"d": int(entry.get("result", 0))}])


## The decisions the page has room for (`n`): those with mistakes first, in time order; then the filled ones with the
## largest result either way. Returned in time order, so the page reads as the day went.
static func pick(decisions: Array, n: int) -> Array:
	var flawed := decisions.filter(func(d: Dictionary) -> bool: return not (d["mistakes"] as Array).is_empty())
	var chosen := flawed.slice(0, n)
	if chosen.size() < n:
		var rest := decisions.filter(func(d: Dictionary) -> bool:
			return (d["mistakes"] as Array).is_empty() and int(d["entry"].get("filledQty", 0)) > 0)
		rest.sort_custom(func(a: Dictionary, b: Dictionary) -> bool:
			return absi(int(a["entry"].get("result", 0))) > absi(int(b["entry"].get("result", 0))))
		chosen.append_array(rest.slice(0, n - chosen.size()))
	chosen.sort_custom(func(a: Dictionary, b: Dictionary) -> bool:
		return int(a["entry"].get("placedAt", 0)) < int(b["entry"].get("placedAt", 0)))
	return chosen
