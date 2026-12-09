## The exchange's session review as lines of the evening chronicle (ReviewLines, chronicle.gd with_review):
## every mistake code of the contract has words in ru and en, the numbers come from `detail` unchanged, and the
## review never tells what to buy.
extends GutTest

const ADVICE := ["купи", "продай", "покупай", "продавай", "стоит купить", "buy now", "you should buy", "sell now",
	"should sell", "recommend"]


func _review(mistakes: Array, orders: int = 3) -> Dictionary:
	return {"from": 0, "to": 100, "currency": "SPARK", "entries": [], "byMood": [], "byMarketState": [],
		"orders": orders, "annotated": 2, "wins": 1, "result": -12345, "expectancyRx100": -40, "mistakes": mistakes}


func _keys(lines: Array) -> Array:
	return lines.map(func(l: Dictionary) -> String: return l["key"])


## The mistake codes of api/openapi.yaml ReviewMistake.code, read from the contract so a new one cannot be missed.
func _contract_codes() -> Array:
	var src := FileAccess.get_file_as_string(ProjectSettings.globalize_path("res://").path_join("../api/openapi.yaml"))
	var re := RegEx.create_from_string("enum: \\[(B1_[A-Z0-9_, ]+)\\]")
	var m := re.search(src)
	assert_not_null(m, "ReviewMistake.code enum not found in the contract")
	if m == null:
		return []
	var out := []
	for c in m.get_string(1).split(","):
		out.append(c.strip_edges())
	return out


func test_every_contract_code_has_its_own_words() -> void:
	var codes := _contract_codes()
	assert_gt(codes.size(), 5)
	for c: String in codes:
		assert_has(ReviewLines.KNOWN, c, c)
		assert_eq(ReviewLines.note({"code": c, "instrument": "X", "detail": ""})["key"], "REV_" + c)


func test_every_review_key_has_ru_and_en() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	var keys := ["REV_HEAD", "REV_RESULT", "REV_EXPECTANCY", "REV_CLEAN", "REV_MARGIN", "REV_MORE", "REV_OTHER"]
	for c: String in ReviewLines.KNOWN:
		keys.append("REV_" + c)
	for k: String in keys:
		for lang: String in ["ru", "en"]:
			var t := str((cat[lang] as Translation).get_message(k))
			assert_ne(t, "", "%s missing %s" % [lang, k])
			assert_ne(t, k, "%s text is the key %s" % [lang, k])


func test_the_review_never_advises() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	for c: String in ReviewLines.KNOWN + ["HEAD", "RESULT", "EXPECTANCY", "CLEAN", "MARGIN", "MORE"]:
		var k := "REV_" + c
		for lang: String in ["ru", "en"]:
			var t := str((cat[lang] as Translation).get_message(k)).to_lower()
			for w: String in ADVICE:
				assert_false(t.contains(w), "%s %s says «%s»" % [lang, k, w])


func test_detail_is_parsed_as_integers() -> void:
	assert_eq(ReviewLines.detail("first=10000 last=10600 riseBps=600"), {"first": 10000, "last": 10600, "riseBps": 600})
	assert_eq(ReviewLines.detail("qty=9 loss=-2500"), {"qty": 9, "loss": -2500})
	assert_eq(ReviewLines.detail(""), {})
	assert_eq(ReviewLines.detail("broken =x y=1"), {"y": 1})


func test_numbers_come_from_the_detail_unchanged() -> void:
	var b1 := ReviewLines.note({"code": "B1_CHASING_A_MOVE", "instrument": "WIND", "at": 5,
		"detail": "first=10000 last=10600 riseBps=600"})
	assert_eq(b1["args"], ["WIND", {"bps": 600}, {"p": 10000}, {"p": 10600}])
	var b7 := ReviewLines.note({"code": "B7_NO_EXIT_PLAN", "instrument": "FORGE-SPARK", "at": 9, "detail": "held=7 covered=6"})
	assert_eq(b7["args"], ["FORGE-SPARK", 7, 6])
	var b8 := ReviewLines.note({"code": "B8_SIZE_AFTER_LOSS", "instrument": "A", "at": 1,
		"detail": "qty=30 median=10 lossAgoMs=500 loss=-2500"})
	assert_eq(b8["args"], ["A", 30, 10, {"d": -2500}])


func test_an_unknown_code_is_still_shown() -> void:
	var l := ReviewLines.note({"code": "B11_SOMETHING_NEW", "instrument": "A", "detail": "x=1"})
	assert_eq(l["key"], "REV_OTHER")
	assert_eq(l["args"], ["A", "B11_SOMETHING_NEW"])


func test_measures_then_margin_notes() -> void:
	var lines := ReviewLines.lines(_review([{"code": "B7_NO_EXIT_PLAN", "instrument": "A", "at": 1, "detail": "held=2 covered=1"}]))
	assert_eq(_keys(lines), ["REV_HEAD", "REV_RESULT", "REV_EXPECTANCY", "REV_MARGIN", "REV_B7_NO_EXIT_PLAN"])
	assert_eq(lines[0]["args"], [3, 2, 1])
	assert_eq(lines[1]["args"], [{"d": -12345}])
	assert_eq(lines[2]["args"], [{"r": -40}])


func test_a_clean_day_says_so_and_no_orders_says_little() -> void:
	assert_eq(_keys(ReviewLines.lines(_review([]))), ["REV_HEAD", "REV_RESULT", "REV_EXPECTANCY", "REV_CLEAN"])
	var none := _review([], 0)
	none["expectancyRx100"] = null
	assert_eq(_keys(ReviewLines.lines(none)), ["REV_HEAD"])
	assert_eq(ReviewLines.lines({}), [])


func test_no_expectancy_without_planned_risk() -> void:
	var r := _review([])
	r["expectancyRx100"] = null
	assert_false(_keys(ReviewLines.lines(r)).has("REV_EXPECTANCY"))


func test_a_busy_day_is_cut_with_a_count() -> void:
	var many := []
	for i in ReviewLines.MAX_NOTES + 3:
		many.append({"code": "B3_NO_REASON", "instrument": "A", "at": i, "detail": ""})
	var lines := ReviewLines.lines(_review(many))
	assert_eq(_keys(lines).count("REV_B3_NO_REASON"), ReviewLines.MAX_NOTES)
	assert_eq(lines[-1], Chronicler.line("REV_MORE", [3]))
	assert_eq(lines[3], Chronicler.line("REV_MARGIN", [ReviewLines.MAX_NOTES + 3]))


func test_the_review_goes_before_the_disclaimer() -> void:
	var day: Array[Dictionary] = [Chronicler.line("CHR_INTRO"), Chronicler.line("CHR_NO_TRADES"), Chronicler.line("CHR_DISCLAIMER")]
	var out: Array = load("res://scripts/chronicle.gd").with_review(day, _review([]))
	var keys := _keys(out)
	assert_eq(keys[0], "CHR_INTRO")
	assert_eq(keys[-1], "CHR_DISCLAIMER")
	assert_true(keys.has("REV_HEAD"))
	assert_eq(_keys(load("res://scripts/chronicle.gd").with_review(day, {})), ["CHR_INTRO", "CHR_NO_TRADES", "CHR_DISCLAIMER"])


func test_rendered_lines_have_no_leftover_placeholders() -> void:
	var lines := ReviewLines.lines(_review([
		{"code": "B1_CHASING_A_MOVE", "instrument": "A", "detail": "first=1 last=2 riseBps=600"},
		{"code": "B2_BEFORE_REPORT", "instrument": "A", "detail": "daysBefore=1"},
		{"code": "B3_NO_REASON", "instrument": "A", "detail": ""},
		{"code": "B4_WIDE_SPREAD", "instrument": "A", "detail": "spread=40 median=10"},
		{"code": "B6_AVERAGING_DOWN", "instrument": "A", "detail": "price=90 avgCost=100 held=5 added=5"},
		{"code": "B7_NO_EXIT_PLAN", "instrument": "A", "detail": "held=2 covered=0"},
	]))
	lines.append_array(ReviewLines.lines(_review([
		{"code": "B8_SIZE_AFTER_LOSS", "instrument": "A", "detail": "qty=3 median=1 loss=-5"},
		{"code": "B8_SIZE_AFTER_STREAK", "instrument": "A", "detail": "qty=3 median=1 streak=4"},
		{"code": "B9_IN_STORM", "instrument": "A", "detail": "stormSince=1"},
		{"code": "B10_REVENGE", "instrument": "A", "detail": "loss=-5"},
		{"code": "B99", "instrument": "A", "detail": ""},
	])))
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	for lang: String in ["ru", "en"]:
		var t: Translation = cat[lang]
		var tr_fn := func(k: String) -> String: return str(t.get_message(k))
		for l: Dictionary in lines:
			var text := Chronicler.render(l, tr_fn, lang)
			assert_false(text.contains("%s"), "%s %s: %s" % [lang, l["key"], text])
			assert_false(text.begins_with("REV_"), "%s untranslated %s" % [lang, l["key"]])
