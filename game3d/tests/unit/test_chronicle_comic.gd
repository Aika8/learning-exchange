## The evening chronicle as a comic page (ChronicleComic): the mapping from the day's facts and the exchange's
## session review to 2–4 panels — the result, one balloon per mistake with its field-guide name, the basket; words in
## ru and en, numbers as the facts give them, no advice.
extends GutTest

const ADVICE := ["купи", "продай", "покупай", "продавай", "стоит купить", "buy now", "you should", "sell now", "recommend"]


func _tr(lang: String) -> Callable:
	var t: Translation = Locale.load_catalogue(Locale.CATALOGUE)[lang]
	return func(k: String) -> String:
		var m := str(t.get_message(k))
		return m if not m.is_empty() else k


func _day(trades: bool) -> SessionFacts:
	var log := DayLog.new()
	log.append("DAY_START", 0, {"capital": 1000000, "basket": 10000})
	if trades:
		log.append("PLAN", 10, {"instrument": "FORGE-SPARK", "entry": 10000, "stop": 9500, "qty": 10, "risk": 5000})
		log.append("FILL", 20, {"instrument": "FORGE-SPARK", "side": "BUY", "price": 10000, "qty": 10, "fee": 100, "spread": 50})
		log.append("MARK", 30, {"instrument": "FORGE-SPARK", "price": 9800})
	log.append("BASKET", 40, {"price": 10100})
	return SessionFacts.from_events(log.events)


func _review(codes: Array) -> Dictionary:
	var m := []
	for c: String in codes:
		m.append({"code": c, "instrument": "FORGE-SPARK", "at": 1, "detail": "held=11 covered=10 qty=30 median=10 loss=-2500 riseBps=600 first=100 last=106"})
	return {"orders": 2, "annotated": 1, "wins": 0, "result": -2100, "expectancyRx100": -40, "mistakes": m}


func _all_text(panels: Array) -> PackedStringArray:
	var out := PackedStringArray()
	for p: Dictionary in panels:
		for l: Array in p["lines"]:
			out.append(str(l[1]))
	return out


func test_a_quiet_day_is_two_panels() -> void:
	var p := ChronicleComic.panels(_day(false), {}, _tr("en"), "en")
	assert_eq(p.size(), 2)
	assert_eq(p[0]["caption"], "CHR_INTRO")
	assert_eq(p[-1]["caption"], "CHR_DISCLAIMER", "the no-advice line closes the page")
	assert_string_contains(_all_text(p)[0], "No trades today")


func test_the_result_and_the_basket_say_the_facts_numbers() -> void:
	var f := _day(true)
	var p := ChronicleComic.panels(f, {}, _tr("en"), "en")
	var text := _all_text(p)
	assert_string_contains(text[0], Chronicler.arg_text({"d": f.pnl}, _tr("en"), "en"))
	assert_string_contains(text[-1], Chronicler.arg_text({"dbps": f.basket_bps()}, _tr("en"), "en"))
	assert_eq(p[0]["lines"][0][2], "worried", "a losing day: the Chronicler looks worried")


func test_each_mistake_is_one_balloon_with_its_field_guide_name() -> void:
	var p := ChronicleComic.panels(_day(true), _review(["B7_NO_EXIT_PLAN", "B6_AVERAGING_DOWN"]), _tr("en"), "en")
	assert_eq(p.size(), 4, "the result, a frame per mistake, the basket")
	assert_eq(p[1]["lines"].size(), 1)
	assert_string_contains(str(p[1]["lines"][0][1]), "No exit plan")
	assert_string_contains(str(p[1]["lines"][0][1]), "FORGE-SPARK", "short: the name and the instrument")
	assert_lt(str(p[1]["lines"][0][1]).length(), 70, "a short balloon")
	assert_string_contains(str(p[2]["lines"][0][1]), "Averaging down")


func test_many_mistakes_show_two_and_count_the_rest() -> void:
	var codes := ["B1_CHASING_A_MOVE", "B3_NO_REASON", "B4_WIDE_SPREAD", "B7_NO_EXIT_PLAN", "B9_IN_STORM", "B10_REVENGE"]
	var p := ChronicleComic.panels(_day(true), _review(codes), _tr("ru"), "ru")
	assert_eq(p.size(), 4, "never more than four frames, as any talk's page")
	for panel: Dictionary in p:
		assert_eq((panel["lines"] as Array).size(), 1, "one balloon a frame")
	assert_string_contains(str(p[2]["lines"][0][1]), "4", "…and 4 more")


func test_the_same_mistake_twice_is_one_balloon() -> void:
	var p := ChronicleComic.panels(_day(true), _review(["B6_AVERAGING_DOWN", "B6_AVERAGING_DOWN", "B3_NO_REASON"]), _tr("en"), "en")
	assert_eq(p.size(), 4)
	assert_string_contains(str(p[1]["lines"][0][1]), "×2")
	assert_string_contains(str(p[2]["lines"][0][1]), "no reason")
	assert_eq(ChronicleComic.group([{"code": "A", "instrument": "X"}, {"code": "A", "instrument": "Y"}, {"code": "A", "instrument": "X"}]),
		[{"code": "A", "instrument": "X", "count": 2}, {"code": "A", "instrument": "Y", "count": 1}])


func test_a_clean_journal_and_an_unknown_code() -> void:
	assert_string_contains(_all_text(ChronicleComic.panels(_day(true), _review([]), _tr("en"), "en"))[1], "Not one mistake")
	var p := ChronicleComic.panels(_day(true), _review(["B99_NEW"]), _tr("en"), "en")
	assert_eq(str(p[1]["lines"][0][1]), "FORGE-SPARK: B99_NEW.")


func test_every_contract_code_has_a_short_balloon_in_both_languages() -> void:
	for lang: String in ["ru", "en"]:
		var t := _tr(lang)
		for code: String in ReviewLines.KNOWN:
			assert_ne(str(t.call("CHC_" + code)), "CHC_" + code, "%s: no %s" % [lang, code])


func test_no_leftover_slots_no_keys_no_advice() -> void:
	for lang: String in ["ru", "en"]:
		var p := ChronicleComic.panels(_day(true), _review(ReviewLines.KNOWN.slice(0, 4)), _tr(lang), lang)
		p.append_array(ChronicleComic.panels(_day(true), _review(ReviewLines.KNOWN.slice(4)), _tr(lang), lang))
		for text: String in _all_text(p):
			assert_false(text.contains("%s"), text)
			assert_false(text.begins_with("CHC_"), text)
			for w: String in ADVICE:
				assert_false(text.to_lower().contains(w), "%s says «%s»" % [text, w])


func test_the_cast_and_shots_are_ones_the_page_knows() -> void:
	var cast := ComicScript.read().cast
	for p: Dictionary in ChronicleComic.panels(_day(true), _review(["B7_NO_EXIT_PLAN"]), _tr("en"), "en"):
		assert_has(ComicShot.SHOTS, str(p["shot"]))
		for who: String in p["cast"]:
			assert_true(cast.has(who), who)
		for l: Array in p["lines"]:
			assert_has(p["cast"], l[0], "the speaker is in the frame")


func test_the_series_follows_the_day() -> void:
	var log := DayLog.new()
	log.append("DAY_START", 0, {"capital": 1000000, "basket": 10000})
	log.append("BASKET", 5, {"price": 10200})
	var s := ChronicleComic.series(log)
	assert_eq(s.size(), 2)
	assert_eq(s[0], [0, 0, 0])
	assert_eq(s[1], [5, 0, 200], "the basket is up 2% and the captain did nothing")


func test_the_page_layout_fills_the_sheet_without_overlaps() -> void:
	for n in range(1, 5):
		var l := ChronicleComic.layout(n)
		assert_eq(l.size(), n)
		var area := 0.0
		for i in n:
			area += l[i].get_area()
			for j in range(i + 1, n):
				assert_false(l[i].grow(-0.001).intersects(l[j].grow(-0.001)), "%d frames: %d and %d overlap" % [n, i, j])
		assert_almost_eq(area, 1.0, 0.001, "%d frames fill the page" % n)
