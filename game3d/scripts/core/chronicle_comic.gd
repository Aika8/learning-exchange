## Pattern: Pure model + thin view — the evening chronicle told as a comic page: the Chronicler says the day's
## result, one short balloon per trading mistake the exchange's session review found (with its field-guide name),
## and how the day went against Бабушка Ветла's basket; the no-advice line is the last caption. Panels are data in
## the shape of data/talks.json (shot, cast, lines, mood, caption) with the words already in the game's language, so
## ComicFrame lays them out like any talk. Like the Chronicler it computes no number of its own: the figures come from
## SessionFacts and the server's review (ReviewLines reads their details). Nothing here says what to buy.
## See docs/adr/0023-game3d-day-loop-and-client-session-facts.md, docs/adr/0027-game3d-talk-as-comic-pages.md
class_name ChronicleComic
extends RefCounted

const MAX_MISTAKES := 4  ## margin notes on the page; the rest are counted, and all are under «All facts»
const PER_PANEL := 1  ## balloons in one frame: one mistake, one frame
const NARRATOR := "chronicler"
const LISTENER := "captain"


## The page: 2–6 panels (ChronicleComic.layout). `translate` is tr (a Callable), `locale` the game's language.
static func panels(f: SessionFacts, review: Dictionary, translate: Callable, locale: String) -> Array[Dictionary]:
	var out: Array[Dictionary] = []
	out.append(_result(f, translate, locale))
	var mistakes: Array = review.get("mistakes", []) if review.get("mistakes") is Array else []
	if not review.is_empty():
		if mistakes.is_empty():
			if int(review.get("orders", 0)) > 0:
				out.append(_panel("two", [_say("CHC_CLEAN", [], translate, locale, "happy")], {LISTENER: "happy"}))
		else:
			var shown := mini(mistakes.size(), MAX_MISTAKES)
			var lines: Array = []
			for i in shown:
				lines.append(_say("CHC_" + str(mistakes[i].get("code", "")), ReviewLines.note(mistakes[i])["args"], translate, locale, "worried",
					"CHC_OTHER"))
			if mistakes.size() > shown:
				lines[-1][1] = str(lines[-1][1]) + " " + Chronicler.render(Chronicler.line("CHC_MORE", [mistakes.size() - shown]), translate, locale)
			for i in range(0, lines.size(), PER_PANEL):  # the Chronicler alone and with the captain, in turn
				out.append(_panel("close" if i % 2 == 0 else "two", lines.slice(i, i + PER_PANEL), {LISTENER: "worried"}))
	out.append(_basket(f, translate, locale))
	return out


static func _result(f: SessionFacts, translate: Callable, locale: String) -> Dictionary:
	var traded := f.traded()
	if traded.is_empty():
		return _panel("close", [_say("CHC_NO_TRADES", [], translate, locale, "neutral")], {}, "CHR_INTRO")
	var feel := "happy" if f.pnl > 0 else ("worried" if f.pnl < 0 else "neutral")
	return _panel("close", [_say("CHC_RESULT", [traded.size(), {"d": f.pnl}, {"r": f.expectancy_x100}, {"d": -f.costs()}], translate, locale, feel)],
		{}, "CHR_INTRO")


static func _basket(f: SessionFacts, translate: Callable, locale: String) -> Dictionary:
	var line: Array
	if f.basket_start > 0:
		var ahead := f.basket_pnl() > f.pnl
		line = _say("CHC_BASKET_AHEAD" if ahead else "CHC_BASKET_BEHIND", [{"dbps": f.return_bps()}, {"dbps": f.basket_bps()}],
			translate, locale, "sly" if ahead else "neutral")
	else:
		line = _say("CHC_GOODNIGHT", [], translate, locale, "neutral")
	return _panel("two", [line], {LISTENER: "neutral"}, "CHR_DISCLAIMER")


## Where the frames of an `n`-frame page stand, in shares of the page: two columns, as many rows as it takes; an
## odd last frame takes the whole row.
static func layout(n: int) -> Array[Rect2]:
	var out: Array[Rect2] = []
	var rows := ceili(n / 2.0)
	for i in n:
		var row := i / 2
		var alone := i == n - 1 and n % 2 == 1
		out.append(Rect2(0.0 if alone or i % 2 == 0 else 0.5, float(row) / rows, 1.0 if alone else 0.5, 1.0 / rows))
	return out


## One balloon of the Chronicler: [who, the words in the game's language, emotion]. `fallback` when `key` has no text.
static func _say(key: String, args: Array, translate: Callable, locale: String, emotion: String, fallback: String = "") -> Array:
	var use := key
	if not fallback.is_empty() and str(translate.call(key)) == key:
		use = fallback
		args = [args[0] if not args.is_empty() else "", key.trim_prefix("CHC_")]
	return [NARRATOR, Chronicler.render(Chronicler.line(use, args), translate, locale), emotion]


static func _panel(shot: String, lines: Array, mood: Dictionary, caption: String = "") -> Dictionary:
	var p := {"shot": shot, "cast": [NARRATOR] if shot == "close" else [NARRATOR, LISTENER], "lines": lines, "mood": mood}
	if not caption.is_empty():
		p["caption"] = caption
	return p


## The day as the chart draws it: after each event of the day log, the captain's result and the basket's, both in
## bps of their start ([event time, you, basket]); the basket only once it has a price.
static func series(log: DayLog) -> Array:
	var out := []
	for n in range(1, log.size() + 1):
		var f := SessionFacts.from_events(log.upto(n))
		out.append([int(log.events[n - 1]["t"]), f.return_bps(), f.basket_bps() if f.basket_start > 0 else 0])
	return out
