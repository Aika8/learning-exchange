## The exchange's session review (`GET /session-review`, LE-056/057/300/324: the field guide's table B) as lines of the
## evening chronicle: the measures of the orders (how many, with a note, in profit, result, mean R), then the debrief —
## each order the captain placed with what came of it (Debrief) and under it a margin note per trading mistake it
## earned. A review without orders in it keeps the flat margin. Like the Chronicler, it computes no number: every figure comes from the server,
## only worded here (the contract says "the client words it"). It names what the captain did, never what to buy.
## Lines are Chronicler lines ({key, args}), rendered at display time so ru/en switch on the fly.
class_name ReviewLines
extends RefCounted

## At most this many margin notes; the rest are counted in one line, so a busy day does not bury the chronicle.
const MAX_NOTES := 6
## At most this many decisions in the debrief; beyond it only the clean ones are cut, and counted.
const MAX_DECISIONS := 8

## Mistake codes with their own wording; any other code gets REV_OTHER with the code itself.
const KNOWN := ["B1_CHASING_A_MOVE", "B2_BEFORE_REPORT", "B3_NO_REASON", "B4_WIDE_SPREAD", "B6_AVERAGING_DOWN",
	"B7_NO_EXIT_PLAN", "B8_SIZE_AFTER_LOSS", "B8_SIZE_AFTER_STREAK", "B9_IN_STORM", "B10_REVENGE"]


static func lines(review: Dictionary) -> Array[Dictionary]:
	var out: Array[Dictionary] = []
	if review.is_empty():
		return out
	var orders := int(review.get("orders", 0))
	out.append(Chronicler.line("REV_HEAD", [orders, int(review.get("annotated", 0)), int(review.get("wins", 0))]))
	if orders > 0:
		out.append(Chronicler.line("REV_RESULT", [{"d": int(review.get("result", 0))}]))
		if review.get("expectancyRx100") != null:
			out.append(Chronicler.line("REV_EXPECTANCY", [{"r": int(review["expectancyRx100"])}]))
	var mistakes: Array = review.get("mistakes", []) if review.get("mistakes") is Array else []
	var debrief := Debrief.decisions(review)
	var decided: Array = debrief["decisions"]
	if not decided.is_empty():
		# the debrief: each order the captain placed, what came of it, and under it the margin notes it earned
		out.append(Chronicler.line("REV_DECISIONS", [decided.size()]))
		var told := 0
		var hidden := 0  # only clean decisions are cut: every mistake keeps its line under its order
		for d: Dictionary in decided:
			if told >= MAX_DECISIONS and (d["mistakes"] as Array).is_empty():
				hidden += 1
				continue
			told += 1
			out.append(Debrief.line(d["entry"]))
			for m: Dictionary in d["mistakes"]:
				out.append(note(m))
		if hidden > 0:
			out.append(Chronicler.line("REV_MORE", [hidden]))
		mistakes = debrief["orphans"]
		if mistakes.is_empty():
			if decided.all(func(d: Dictionary) -> bool: return (d["mistakes"] as Array).is_empty()):
				out.append(Chronicler.line("REV_CLEAN"))
			return out
	elif mistakes.is_empty():
		if orders > 0:
			out.append(Chronicler.line("REV_CLEAN"))
		return out
	out.append(Chronicler.line("REV_MARGIN", [mistakes.size()]))
	for i in mini(mistakes.size(), MAX_NOTES):
		out.append(note(mistakes[i]))
	if mistakes.size() > MAX_NOTES:
		out.append(Chronicler.line("REV_MORE", [mistakes.size() - MAX_NOTES]))
	return out


## One margin note: the mistake's own words with the numbers of its `detail`. A loss is shown without its sign:
## the words already say "a loss of".
static func note(m: Dictionary) -> Dictionary:
	var code := str(m.get("code", ""))
	var what := str(m.get("instrument", ""))
	var d := detail(str(m.get("detail", "")))
	match code:
		"B1_CHASING_A_MOVE":
			return Chronicler.line("REV_" + code, [what, {"bps": d.get("riseBps", 0)}, {"p": d.get("first", 0)}, {"p": d.get("last", 0)}])
		"B2_BEFORE_REPORT":
			return Chronicler.line("REV_" + code, [what, d.get("daysBefore", 0)])
		"B4_WIDE_SPREAD":
			return Chronicler.line("REV_" + code, [what, {"p": d.get("spread", 0)}, {"p": d.get("median", 0)}])
		"B6_AVERAGING_DOWN":
			return Chronicler.line("REV_" + code, [what, {"p": d.get("price", 0)}, {"p": d.get("avgCost", 0)}, d.get("held", 0), d.get("added", 0)])
		"B7_NO_EXIT_PLAN":
			return Chronicler.line("REV_" + code, [what, d.get("held", 0), d.get("covered", 0)])
		"B8_SIZE_AFTER_LOSS":
			return Chronicler.line("REV_" + code, [what, d.get("qty", 0), d.get("median", 0), {"m": absi(int(d.get("loss", 0)))}])
		"B8_SIZE_AFTER_STREAK":
			return Chronicler.line("REV_" + code, [what, d.get("qty", 0), d.get("median", 0), d.get("streak", 0)])
		"B10_REVENGE":
			return Chronicler.line("REV_" + code, [what, {"m": absi(int(d.get("loss", 0)))}])
		"B3_NO_REASON", "B9_IN_STORM":
			return Chronicler.line("REV_" + code, [what])
	return Chronicler.line("REV_OTHER", [what, code])


## `detail` of a mistake: "key=value" pairs separated by spaces, integer values (api/openapi.yaml ReviewMistake).
static func detail(text: String) -> Dictionary:
	var out := {}
	for pair in text.split(" ", false):
		var kv := pair.split("=", true, 1)
		if kv.size() == 2 and kv[1].is_valid_int():
			out[kv[0]] = int(kv[1])
	return out
