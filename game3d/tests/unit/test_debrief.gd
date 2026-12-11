## The evening debrief (Debrief, ReviewLines, ChronicleComic): every line of it is a decision the captain made —
## an order of the exchange's session review — with what came of it, and the field guide's mistakes stand under the
## order that earned them. Numbers are the server's, words in ru and en, never advice; the page keeps ≤ 4 frames and
## one short balloon per mistake. Also the hall's word at the risky moment (a buy with no Anchor).
extends GutTest

const ADVICE := ["купи", "продай", "покупай", "продавай", "стоит купить", "buy now", "you should", "sell now",
	"should sell", "recommend"]
const KEYS := ["REV_DECISIONS", "DEB_BUY", "DEB_BUY_R", "DEB_SELL", "DEB_SELL_R", "DEB_UNFILLED_BUY", "DEB_UNFILLED_SELL",
	"DEC_BUY", "DEC_SELL", "DEC_UNFILLED_BUY", "DEC_UNFILLED_SELL", "HALL_NUDGE_NO_ANCHOR"]


func _tr(lang: String) -> Callable:
	var t: Translation = Locale.load_catalogue(Locale.CATALOGUE)[lang]
	return func(k: String) -> String:
		var m := str(t.get_message(k))
		return m if not m.is_empty() else k


func _entry(id: int, at: int, ins: String, side: String, filled: int, result: int, rx100: Variant = null) -> Dictionary:
	return {"orderId": id, "instrument": ins, "side": side, "placedAt": at, "qty": maxi(filled, 3), "filledQty": filled,
		"avgPrice": 10117 if filled > 0 else null, "markPrice": 9980, "fees": 10, "result": result, "resultRx100": rx100, "note": null}


func _mistake(code: String, ins: String, at: int) -> Dictionary:
	return {"code": code, "instrument": ins, "at": at, "detail": "held=6 covered=0 price=9990 avgCost=10117 added=1"}


## A day: a planned buy of SILK, a whim buy of FORGE, an averaging-down buy of SILK, an order that did not fill, a sale.
func _review() -> Dictionary:
	var entries := [
		_entry(1, 1000, "SILK-SPARK", "BUY", 5, -685, -62),
		_entry(4, 4000, "FORGE-SPARK", "SELL", 2, 120),
		_entry(2, 2000, "FORGE-SPARK", "BUY", 1, -40),
		_entry(3, 3000, "SILK-SPARK", "BUY", 1, -12),
		_entry(5, 3500, "SILK-SPARK", "BUY", 0, 0),
	]
	var mistakes := [
		_mistake("B3_NO_REASON", "FORGE-SPARK", 2000),
		_mistake("B6_AVERAGING_DOWN", "SILK-SPARK", 3050),  # stamped with the fill, after the order was placed
		_mistake("B7_NO_EXIT_PLAN", "SILK-SPARK", 9000),  # stamped with the end of the period
	]
	return {"from": 0, "to": 9000, "currency": "SPARK", "entries": entries, "byMood": [], "byMarketState": [],
		"orders": 5, "annotated": 2, "wins": 1, "result": -617, "expectancyRx100": -62, "mistakes": mistakes}


func _facts() -> SessionFacts:
	var log := DayLog.new()
	log.append("DAY_START", 0, {"capital": 1000000, "basket": 10000})
	log.append("PLAN", 10, {"instrument": "SILK-SPARK", "entry": 10117, "stop": 9915, "qty": 5, "risk": 1109})
	log.append("FILL", 20, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10117, "qty": 5, "fee": 10, "spread": 5})
	log.append("BASKET", 40, {"price": 10100})
	return SessionFacts.from_events(log.events)


func _ids(decisions: Array) -> Array:
	return decisions.map(func(d: Dictionary) -> int: return int(d["entry"]["orderId"]))


func _codes(d: Dictionary) -> Array:
	return (d["mistakes"] as Array).map(func(m: Dictionary) -> String: return str(m["code"]))


func test_decisions_are_the_orders_in_time_order() -> void:
	var d: Dictionary = Debrief.decisions(_review())
	assert_eq(_ids(d["decisions"]), [1, 2, 3, 5, 4])
	assert_eq(d["orphans"], [])


func test_a_mistake_stands_under_the_order_that_earned_it() -> void:
	var by_id := {}
	for d: Dictionary in Debrief.decisions(_review())["decisions"]:
		by_id[int(d["entry"]["orderId"])] = _codes(d)
	assert_eq(by_id[2], ["B3_NO_REASON"], "the whim buy, placed at the mistake's time")
	assert_eq(by_id[3], ["B6_AVERAGING_DOWN", "B7_NO_EXIT_PLAN"], "cargo mistakes go to the latest filled buy before them")
	assert_eq(by_id[5], [], "an order that did not fill brought no cargo")
	assert_eq(by_id[1], [], "the planned buy earned none")
	assert_eq(by_id[4], [], "another instrument's mistakes are not its")


func test_a_mistake_with_no_order_is_kept_and_shown_in_the_margin() -> void:
	var r := _review()
	(r["mistakes"] as Array).append(_mistake("B9_IN_STORM", "GLASS-SPARK", 5000))
	assert_eq(Debrief.decisions(r)["orphans"].size(), 1)
	var keys: Array = ReviewLines.lines(r).map(func(l: Dictionary) -> String: return l["key"])
	assert_has(keys, "REV_MARGIN")
	assert_eq(keys[-1], "REV_B9_IN_STORM")


func test_the_line_is_the_decision_and_what_came_of_it() -> void:
	assert_eq(Debrief.line(_entry(1, 0, "SILK-SPARK", "BUY", 5, -685, -62)),
		Chronicler.line("DEB_BUY_R", [5, "SILK-SPARK", {"p": 10117}, {"p": 9980}, {"d": -685}, {"r": -62}]))
	assert_eq(Debrief.line(_entry(4, 0, "FORGE-SPARK", "SELL", 2, 120)),
		Chronicler.line("DEB_SELL", [2, "FORGE-SPARK", {"p": 10117}, {"p": 9980}, {"d": 120}]))
	assert_eq(Debrief.line(_entry(5, 0, "SILK-SPARK", "BUY", 0, 0)), Chronicler.line("DEB_UNFILLED_BUY", [3, "SILK-SPARK"]))
	assert_eq(Debrief.short(_entry(1, 0, "SILK-SPARK", "BUY", 5, -685, -62)), Chronicler.line("DEC_BUY", [5, "SILK-SPARK", {"d": -685}]))


func test_the_text_chronicle_is_the_debrief_with_notes_under_their_orders() -> void:
	var keys: Array = ReviewLines.lines(_review()).map(func(l: Dictionary) -> String: return l["key"])
	assert_eq(keys, ["REV_HEAD", "REV_RESULT", "REV_EXPECTANCY", "REV_DECISIONS",
		"DEB_BUY_R", "DEB_BUY", "REV_B3_NO_REASON", "DEB_BUY", "REV_B6_AVERAGING_DOWN", "REV_B7_NO_EXIT_PLAN",
		"DEB_UNFILLED_BUY", "DEB_SELL"])


func test_a_clean_day_of_orders_says_so_once() -> void:
	var r := _review()
	r["mistakes"] = []
	var keys: Array = ReviewLines.lines(r).map(func(l: Dictionary) -> String: return l["key"])
	assert_eq(keys.count("REV_CLEAN"), 1)
	assert_eq(keys[-1], "REV_CLEAN")
	assert_does_not_have(keys, "REV_MARGIN")


func test_a_busy_day_is_cut_with_a_count() -> void:
	var r := _review()
	var many := []
	for i in ReviewLines.MAX_DECISIONS + 3:
		many.append(_entry(10 + i, 100 * i, "SILK-SPARK", "BUY", 1, 5))
	r["entries"] = many
	r["mistakes"] = []
	var lines := ReviewLines.lines(r)
	var keys: Array = lines.map(func(l: Dictionary) -> String: return l["key"])
	assert_eq(keys.count("DEB_BUY"), ReviewLines.MAX_DECISIONS)
	assert_has(lines, Chronicler.line("REV_MORE", [3]))


func test_the_page_picks_decisions_with_mistakes_first_in_time_order() -> void:
	var picked := Debrief.pick(Debrief.decisions(_review())["decisions"], 2)
	assert_eq(_ids(picked), [2, 3])
	var r := _review()
	r["mistakes"] = []
	assert_eq(_ids(Debrief.pick(Debrief.decisions(r)["decisions"], 2)), [1, 4], "then the largest results, filled only")


func test_the_page_is_four_frames_each_decision_then_one_mistake_balloon() -> void:
	for lang: String in ["ru", "en"]:
		var t := _tr(lang)
		var p := ChronicleComic.panels(_facts(), _review(), t, lang)
		assert_eq(p.size(), 4, lang)
		for i in [1, 2]:
			var lines: Array = p[i]["lines"]
			assert_between(lines.size(), 1, 2, "a decision and at most one mistake")
			assert_string_starts_with(str(lines[0][1]), str(t.call("DEC_BUY")).get_slice("%s", 0))
		assert_eq(str(p[1]["lines"][1][1]), str(t.call("CHC_B3_NO_REASON")) % "FORGE-SPARK")
		assert_eq(str(p[2]["lines"][1][1]), str(t.call("CHC_B6_AVERAGING_DOWN")) % "SILK-SPARK")
		var caption := str(p[3]["caption"])
		assert_string_starts_with(caption, Chronicler.render(Chronicler.line("CHC_MORE", [1]), t, lang), "B7 is counted")
		assert_string_ends_with(caption, str(t.call("CHR_DISCLAIMER")), "and the no-advice line stays")


func test_the_same_mistake_on_two_decisions_is_one_balloon() -> void:
	var r := _review()
	r["mistakes"] = [_mistake("B6_AVERAGING_DOWN", "SILK-SPARK", 3050), _mistake("B6_AVERAGING_DOWN", "SILK-SPARK", 3600)]
	var p := ChronicleComic.panels(_facts(), r, _tr("en"), "en")
	var b6 := 0
	for panel: Dictionary in p:
		for l: Array in panel["lines"]:
			if str(l[1]).begins_with("Averaging down"):
				b6 += 1
				assert_string_contains(str(l[1]), "×2")
	assert_eq(b6, 1)


func test_a_clean_day_on_the_page_says_so_after_the_decisions() -> void:
	var r := _review()
	r["mistakes"] = []
	var t := _tr("en")
	var p := ChronicleComic.panels(_facts(), r, t, "en")
	assert_eq(p.size(), 4)
	assert_eq(str(p[2]["lines"][-1][1]), str(t.call("CHC_CLEAN")))


func test_no_orders_in_the_review_keeps_the_old_page() -> void:
	var r := _review()
	r["entries"] = []
	var p := ChronicleComic.panels(_facts(), r, _tr("en"), "en")
	assert_lte(p.size(), 4)
	assert_string_starts_with(str(p[1]["lines"][0][1]), "A trade with no reason")


func test_words_in_both_languages_no_slots_no_advice() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	for lang: String in ["ru", "en"]:
		for k: String in KEYS:
			var text := str((cat[lang] as Translation).get_message(k))
			assert_ne(text, "", "%s %s" % [lang, k])
			for w: String in ADVICE:
				assert_false(text.to_lower().contains(w), "%s %s says «%s»" % [lang, k, w])
		var t := _tr(lang)
		var rendered := PackedStringArray()
		for l: Dictionary in ReviewLines.lines(_review()):
			rendered.append(Chronicler.render(l, t, lang))
		for p: Dictionary in ChronicleComic.panels(_facts(), _review(), t, lang):
			for l: Array in p["lines"]:
				rendered.append(str(l[1]))
		for text in rendered:
			assert_false(text.contains("%s") or text.begins_with("DEB_") or text.begins_with("DEC_"), text)


func test_cargo_with_no_anchor_is_the_one_exposed_fact() -> void:
	assert_true(GameFlow.exposed({"holding": true, "anchored": false}))
	assert_false(GameFlow.exposed({"holding": true, "anchored": true}))
	assert_false(GameFlow.exposed({"holding": false, "anchored": false}))
	var f := GameFlow.new()
	assert_eq(f.refusal(GameFlow.State.SAILING, {"holding": true}), "FLOW_NEED_ANCHOR", "the sailing guard reads it")


func test_every_frame_is_the_chronicler_alone_in_the_pages_shot() -> void:
	for p: Dictionary in ChronicleComic.panels(_facts(), _review(), _tr("en"), "en"):
		assert_eq(p["shot"], ChronicleComic.SHOT, "a close or two-shot leaves no room off the faces (test_balloons_apart)")
		assert_eq(p["cast"], [ChronicleComic.NARRATOR])


## Review of #388: a resting limit buy fills (B6, stamped with the fill) after the captain placed a sale.
func test_averaging_down_on_a_resting_buy_is_not_put_under_a_later_sale() -> void:
	var r := _review()
	r["entries"] = [_entry(1, 100, "X", "BUY", 10, -50), _entry(2, 150, "X", "SELL", 5, 10)]
	r["mistakes"] = [_mistake("B6_AVERAGING_DOWN", "X", 200)]
	var d: Array = Debrief.decisions(r)["decisions"]
	assert_eq(_codes(d[0]), ["B6_AVERAGING_DOWN"])
	assert_eq(_codes(d[1]), [])


## Review of #388: no exit plan (stamped with the end of the day) is about the buy that brought the cargo, not
## whatever order came last.
func test_no_exit_plan_is_put_under_the_buy_not_a_later_unfilled_order() -> void:
	var r := _review()
	r["entries"] = [_entry(1, 100, "X", "BUY", 10, -50), _entry(2, 500, "X", "BUY", 0, 0)]
	r["mistakes"] = [_mistake("B7_NO_EXIT_PLAN", "X", 9000)]
	var d: Array = Debrief.decisions(r)["decisions"]
	assert_eq(_codes(d[0]), ["B7_NO_EXIT_PLAN"])
	assert_eq(_codes(d[1]), [])


## Review of #388: an order mistake goes to the order placed at its time, not just any earlier one.
func test_an_order_mistake_goes_to_the_order_placed_at_its_time() -> void:
	var r := _review()
	r["entries"] = [_entry(1, 100, "X", "BUY", 10, -50), _entry(2, 300, "X", "BUY", 1, 0)]
	r["mistakes"] = [_mistake("B9_IN_STORM", "X", 100)]
	var d: Array = Debrief.decisions(r)["decisions"]
	assert_eq(_codes(d[0]), ["B9_IN_STORM"])


## Review of #388: a busy day cuts only clean decisions — a mistake late in the day keeps its line in «All facts».
func test_a_busy_day_never_cuts_a_decision_with_a_mistake() -> void:
	var r := _review()
	var many := []
	for i in ReviewLines.MAX_DECISIONS + 4:
		many.append(_entry(10 + i, 100 * (i + 1), "X", "BUY", 1, 5))
	r["entries"] = many
	r["mistakes"] = [_mistake("B9_IN_STORM", "X", 100 * (ReviewLines.MAX_DECISIONS + 4))]
	var lines := ReviewLines.lines(r)
	var keys: Array = lines.map(func(l: Dictionary) -> String: return l["key"])
	assert_has(keys, "REV_B9_IN_STORM")
	assert_eq(keys.count("DEB_BUY"), ReviewLines.MAX_DECISIONS + 1, "the late flawed one is told too")
	assert_has(lines, Chronicler.line("REV_MORE", [3]), "only the clean ones are counted away")


## Aika, 2026-12-10: «−0,05% … −0,05% — сегодня она впереди». Who is ahead is decided at the precision shown.
func test_the_basket_comparison_is_made_at_the_precision_shown() -> void:
	var t := _tr("ru")
	for c: Array in [[9995, 9995, 0, "CHC_BASKET_LEVEL"], [9995, 9990, 1, "CHC_BASKET_BEHIND"], [9990, 9995, -1, "CHC_BASKET_AHEAD"]]:
		var log := DayLog.new()
		log.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
		log.append("PLAN", 10, {"instrument": "X", "entry": 10000, "stop": 9000, "qty": 1000, "risk": 1})
		log.append("FILL", 20, {"instrument": "X", "side": "BUY", "price": 10000, "qty": 1000, "fee": 0, "spread": 0})
		log.append("MARK", 30, {"instrument": "X", "price": int(c[0])})
		log.append("BASKET", 40, {"price": int(c[1])})
		var f := SessionFacts.from_events(log.events)
		assert_eq(f.versus_basket(), int(c[2]), "you %d, basket %d" % [c[0], c[1]])
		var basket: Dictionary = ChronicleComic.panels(f, {}, t, "ru")[-1]
		var said := str(basket["lines"][0][1])
		assert_eq(said, Chronicler.render(Chronicler.line(c[3], [{"dbps": f.return_bps()}, {"dbps": f.basket_bps()}]), t, "ru"))
		var chr := Chronicler.Template.new().review(f).map(func(l: Dictionary) -> String: return l["key"])
		assert_has(chr, ["CHR_BASKET_AHEAD", "CHR_BASKET_LEVEL", "CHR_BASKET_BEHIND"][int(c[2]) + 1], "the text chronicle says the same")


## Same return in money but a different shown percentage never says «level», and equal percentages always do.
func test_level_means_equal_as_shown() -> void:
	var f := SessionFacts.new()
	f.capital = 10000000
	f.basket_start = 10000
	f.basket_end = 9995  # −0,05%
	f.pnl = -50001  # −0,50% of the capital
	assert_eq(f.versus_basket(), -1)
	f.pnl = -5000  # −0,05%: the basket's money is −5000 too
	assert_eq(f.versus_basket(), 0)
	f.pnl = -5400  # still −0,05% as shown (−5,4 bps → −5 bps)
	assert_eq(f.versus_basket(), 0, "the money differs, the shown % does not: level")
