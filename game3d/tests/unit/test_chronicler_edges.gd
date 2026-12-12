## Chronicler at the edges (LE-217): every kind of typed argument rendered in ru and en — zero without a sign, signs
## on signed values only, a huge amount, an empty or unknown dictionary that falls back to str() — and the template on
## an empty day and on a day with only an open voyage.
extends GutTest

const BIG := 1099511627776  # 2^40 minor units


func _id() -> Callable:
	return func(k: String) -> String: return k


func _tr(lang: String) -> Callable:
	var t: Translation = Locale.load_catalogue(Locale.CATALOGUE)[lang]
	return func(k: String) -> String:
		var m := str(t.get_message(k))
		return m if not m.is_empty() else k


func _arg(a: Variant, lang: String) -> String:
	return Chronicler.arg_text(a, _id(), lang)


func _keys(lines: Array) -> Array:
	return lines.map(func(l: Dictionary) -> String: return l["key"])


func test_signed_money_zero_has_no_plus() -> void:
	assert_eq(_arg({"d": 0}, "ru"), "0,00 ✦")
	assert_eq(_arg({"d": 0}, "en"), "0.00 ✦")


func test_signed_money_carries_its_sign() -> void:
	assert_eq(_arg({"d": 150}, "ru"), "+1,50 ✦")
	assert_eq(_arg({"d": -150}, "ru"), "−1,50 ✦")
	assert_eq(_arg({"d": 150}, "en"), "+1.50 ✦")
	assert_eq(_arg({"d": -150}, "en"), "−1.50 ✦")


func test_r_signs_and_zero() -> void:
	assert_eq(_arg({"r": -100}, "ru"), "−1,00 R")
	assert_eq(_arg({"r": 250}, "ru"), "+2,50 R")
	assert_eq(_arg({"r": -100}, "en"), "−1.00 R")
	assert_eq(_arg({"r": 250}, "en"), "+2.50 R")
	assert_eq(_arg({"r": 0}, "en"), "0.00 R")


func test_dbps_signs_and_zero() -> void:
	assert_eq(_arg({"dbps": 25}, "ru"), "+0,25%")
	assert_eq(_arg({"dbps": -25}, "ru"), "−0,25%")
	assert_eq(_arg({"dbps": 0}, "ru"), "0,00%")
	assert_eq(_arg({"dbps": 25}, "en"), "+0.25%")
	assert_eq(_arg({"dbps": -25}, "en"), "−0.25%")
	assert_eq(_arg({"dbps": 0}, "en"), "0.00%")


func test_bps_bounds_have_no_sign() -> void:
	assert_eq(_arg({"bps": 0}, "ru"), "0,00%")
	assert_eq(_arg({"bps": 10000}, "ru"), "100,00%")
	assert_eq(_arg({"bps": 0}, "en"), "0.00%")
	assert_eq(_arg({"bps": 10000}, "en"), "100.00%")


func test_two_to_the_forty_minor_units() -> void:
	assert_eq(_arg({"m": BIG}, "ru"), "10 995 116 277,76 ✦")
	assert_eq(_arg({"m": BIG}, "en"), "10,995,116,277.76 ✦")
	assert_eq(_arg({"d": BIG}, "en"), "+10,995,116,277.76 ✦")
	assert_eq(_arg({"d": -BIG}, "ru"), "−10 995 116 277,76 ✦")
	assert_eq(_arg({"p": BIG}, "en"), "10,995,116,277.76")


func test_price_and_money_have_no_plus() -> void:
	assert_eq(_arg({"p": 10050}, "ru"), "100,50")
	assert_eq(_arg({"p": 10050}, "en"), "100.50")
	assert_eq(_arg({"m": 0}, "en"), "0.00 ✦")


func test_scale_is_honoured_for_money_and_price() -> void:
	assert_eq(Chronicler.arg_text({"m": 12345}, _id(), "en", 3), "12.345 ✦")
	assert_eq(Chronicler.arg_text({"p": 12345}, _id(), "ru", 0), "12 345")


func test_t_goes_through_the_translate_callable() -> void:
	var seen: Array = []
	var t := func(k: String) -> String:
		seen.append(k)
		return "<" + k + ">"
	assert_eq(Chronicler.arg_text({"t": "QUEST_OUTCOME_OTHER"}, t, "ru"), "<QUEST_OUTCOME_OTHER>")
	assert_eq(seen, ["QUEST_OUTCOME_OTHER"])
	for lang: String in ["ru", "en"]:
		var real := _tr(lang).call("CHR_INTRO") as String
		assert_eq(Chronicler.arg_text({"t": "CHR_INTRO"}, _tr(lang), lang), real)
		assert_ne(real, "CHR_INTRO", "%s has a text for the key" % lang)


func test_plain_int_and_string_pass_through() -> void:
	for lang: String in ["ru", "en"]:
		assert_eq(_arg(7, lang), "7")
		assert_eq(_arg(-3, lang), "-3")
		assert_eq(_arg("FORGE-SPARK", lang), "FORGE-SPARK")
		assert_eq(_arg("", lang), "")


func test_empty_and_unknown_dictionaries_fall_back_to_str() -> void:
	for lang: String in ["ru", "en"]:
		assert_eq(_arg({}, lang), str({}))
		assert_eq(_arg({"x": 1}, lang), str({"x": 1}))


func test_render_without_args_returns_the_format_untouched() -> void:
	var t := func(k: String) -> String: return {"K": "100% sure, %s stays"}.get(k, k)
	assert_eq(Chronicler.render(Chronicler.line("K"), t, "en"), "100% sure, %s stays")


func test_render_with_args_fills_every_placeholder() -> void:
	var t := func(k: String) -> String: return {"K": "%s|%s|%s|%s|%s"}.get(k, k)
	var l := Chronicler.line("K", [3, "WIND", {"d": 0}, {"r": -100}, {"t": "X"}])
	assert_eq(Chronicler.render(l, t, "ru"), "3|WIND|0,00 ✦|−1,00 R|X")
	assert_eq(Chronicler.render(l, t, "en"), "3|WIND|0.00 ✦|−1.00 R|X")


func test_empty_facts_give_intro_no_trades_disclaimer() -> void:
	var lines := Chronicler.Template.new().review(SessionFacts.new())
	assert_eq(_keys(lines), ["CHR_INTRO", "CHR_NO_TRADES", "CHR_DISCLAIMER"])
	for l: Dictionary in lines:
		assert_eq(l["args"], [])


func _open_day() -> SessionFacts:
	var log := DayLog.new()
	log.append("DAY_START", 0, {"capital": 1000000})
	log.append("PLAN", 10, {"instrument": "FORGE-SPARK", "entry": 10000, "stop": 9500, "qty": 10, "risk": 5000})
	log.append("FILL", 20, {"instrument": "FORGE-SPARK", "side": "BUY", "price": 10000, "qty": 10, "fee": 100, "spread": 50})
	log.append("MARK", 30, {"instrument": "FORGE-SPARK", "price": 9800})
	return SessionFacts.from_events(log.events)


func test_only_an_open_voyage_is_told_open_and_costs_are_listed() -> void:
	var lines := Chronicler.Template.new().review(_open_day())
	var keys := _keys(lines)
	assert_has(keys, "CHR_VOYAGE_OPEN")
	assert_does_not_have(keys, "CHR_VOYAGE")
	assert_does_not_have(keys, "CHR_NO_TRADES")
	assert_has(keys, "CHR_COSTS")
	var costs: Dictionary = lines[keys.find("CHR_COSTS")]
	assert_eq(costs["args"], [{"d": -100}, {"d": -50}, {"d": -150}])
	for lang: String in ["ru", "en"]:
		for l: Dictionary in lines:
			var text := Chronicler.render(l, _tr(lang), lang)
			assert_false(text.contains("%s"), "%s %s: %s" % [lang, l["key"], text])
	assert_string_contains(Chronicler.render(costs, _tr("ru"), "ru"), "−1,50 ✦")
	assert_string_contains(Chronicler.render(costs, _tr("en"), "en"), "−1.50 ✦")
