## Chronicler on random days (LE-235): for seeds 1..50 a random but valid day is written to a DayLog, folded with
## SessionFacts, reviewed with the template and every line rendered in ru and en. Each line's key (and each {t} key
## among its args) has a text in both languages, the args fill exactly the format's %s, and nothing is left bare.
extends GutTest

const SEEDS := 50
const INSTRUMENTS := ["FORGE-SPARK", "MILL-SPARK", "LOOM-SPARK", "IDX-SPARK"]
const OUTCOMES := [ReportSeason.RECORD_BUT_FELL, ReportSeason.BEAT_ROSE, ReportSeason.MISS_FELL, ReportSeason.OTHER]

var _cat: Dictionary = {}


func before_all() -> void:
	_cat = Locale.load_catalogue(Locale.CATALOGUE)


func _msg(lang: String, key: String) -> String:
	var t: Translation = _cat[lang]
	return str(t.get_message(key))


func _tr(lang: String) -> Callable:
	return func(k: String) -> String:
		var m := _msg(lang, k)
		return m if not m.is_empty() else k


## The %s placeholders of a format; a literal %% is not one.
static func _placeholders(fmt: String) -> int:
	return fmt.replace("%%", "").count("%s")


func _random_day(rng: RandomNumberGenerator) -> SessionFacts:
	var log := DayLog.new()
	var t := 0
	var basket := rng.randi_range(5000, 20000)
	log.append("DAY_START", t, {"capital": rng.randi_range(1, 100) * 100000, "basket": basket})
	for id: String in _pick_lessons(rng):
		t += 1
		log.append("LESSON", t, {"id": id})
	for _p in rng.randi_range(0, 4):
		t = _voyage(log, rng, t)
	for _s in rng.randi_range(0, 2):
		t += 1
		log.append("STORM", t, {})
	if rng.randf() < 0.7:
		t += 1
		log.append("BASKET", t, {"price": maxi(1, basket + rng.randi_range(-2000, 2000))})
	if rng.randf() < 0.4:
		var data := {"instrument": INSTRUMENTS[rng.randi_range(0, 2)],
			"surpriseBps": rng.randi_range(-3000, 3000), "gapBps": rng.randi_range(-1500, 1500)}
		if rng.randf() < 0.8:  # without an outcome the chronicler falls back to OTHER
			data["outcome"] = OUTCOMES[rng.randi_range(0, OUTCOMES.size() - 1)]
		t += 1
		log.append("REPORT", t, data)
	return SessionFacts.from_events(log.events)


func _pick_lessons(rng: RandomNumberGenerator) -> Array:
	var ids: Array = Lessons.ALL.keys()
	var out: Array = []
	for _i in rng.randi_range(0, 4):
		out.append(ids[rng.randi_range(0, ids.size() - 1)])  # repeats are allowed: the fold keeps one
	return out


## One voyage: a plan, a buy, maybe an Anchor that fires (sometimes through a gap), maybe a sell, marks.
func _voyage(log: DayLog, rng: RandomNumberGenerator, t: int) -> int:
	var inst: String = INSTRUMENTS[rng.randi_range(0, INSTRUMENTS.size() - 1)]
	var entry := rng.randi_range(1000, 50000)
	@warning_ignore("integer_division")
	var stop := entry - rng.randi_range(1, entry / 10 + 1)
	var qty := rng.randi_range(1, 50)
	t += 1
	log.append("PLAN", t, {"instrument": inst, "entry": entry, "stop": stop, "qty": qty, "risk": (entry - stop) * qty})
	if rng.randf() < 0.2:
		return t  # planned, never traded
	t += 1
	log.append("FILL", t, {"instrument": inst, "side": "BUY", "price": entry, "qty": qty,
		"fee": rng.randi_range(0, 300), "spread": rng.randi_range(0, 200)})
	var held := qty
	if rng.randf() < 0.6:
		var limit := maxi(1, stop - rng.randi_range(0, 200))
		t += 1
		log.append("ANCHOR", t, {"instrument": inst, "trigger": stop, "limit": limit, "qty": qty})
		if rng.randf() < 0.5:
			var trade := maxi(1, stop - rng.randi_range(0, 600))  # equal: no slip; below limit: a gap through
			var filled := 0 if trade < limit else qty
			t += 1
			log.append("STOP_FIRED", t, {"instrument": inst, "trigger": stop, "limit": limit, "trade": trade,
				"qty": qty, "filled": filled})
			if filled > 0:
				t += 1
				log.append("FILL", t, {"instrument": inst, "side": "SELL", "price": trade, "qty": filled,
					"fee": rng.randi_range(0, 300), "spread": rng.randi_range(0, 200)})
				held -= filled
	for _m in rng.randi_range(0, 3):
		t += 1
		log.append("MARK", t, {"instrument": inst, "price": maxi(1, entry + rng.randi_range(-5000, 5000))})
	if held > 0 and rng.randf() < 0.6:
		var sold := rng.randi_range(1, held)
		t += 1
		log.append("FILL", t, {"instrument": inst, "side": "SELL", "price": maxi(1, entry + rng.randi_range(-3000, 3000)),
			"qty": sold, "fee": rng.randi_range(0, 300), "spread": rng.randi_range(0, 200)})
	return t


func _check_line(l: Dictionary, lang: String, seed_n: int) -> void:
	var key: String = l["key"]
	var where := "seed %d, %s, %s" % [seed_n, lang, key]
	var fmt := _msg(lang, key)
	assert_false(fmt.is_empty(), "%s: key has no text" % where)
	for a: Variant in l["args"]:
		if a is Dictionary and (a as Dictionary).has("t"):
			assert_false(_msg(lang, str(a["t"])).is_empty(), "%s: arg key %s has no text" % [where, a["t"]])
	var args: Array = l["args"]
	var wanted := _placeholders(fmt)
	assert_eq(args.size(), wanted, "%s: %d args for %d %%s" % [where, args.size(), wanted])
	if args.size() != wanted:
		return  # rendering would raise "not all arguments converted"
	var text := Chronicler.render(l, _tr(lang), lang)
	assert_ne(text, key, "%s: rendered as the bare key" % where)
	assert_false(text.replace("%%", "").contains("%s"), "%s: leftover %%s in %s" % [where, text])


func test_every_line_of_a_random_day_renders_whole_in_ru_and_en() -> void:
	for seed_n in range(1, SEEDS + 1):
		var rng := RandomNumberGenerator.new()
		rng.seed = seed_n
		var lines := Chronicler.Template.new().review(_random_day(rng))
		assert_true(lines.size() >= 2, "seed %d: review too short" % seed_n)
		assert_eq(lines.front()["key"], "CHR_INTRO", "seed %d: starts with CHR_INTRO" % seed_n)
		assert_eq(lines.back()["key"], "CHR_DISCLAIMER", "seed %d: ends with CHR_DISCLAIMER" % seed_n)
		for lang: String in Locale.LOCALES:
			for l: Dictionary in lines:
				_check_line(l, lang, seed_n)


## The random days really reach the branches the test is about, so a passing run says something.
func test_the_seeds_cover_every_kind_of_line() -> void:
	var seen: Dictionary = {}
	for seed_n in range(1, SEEDS + 1):
		var rng := RandomNumberGenerator.new()
		rng.seed = seed_n
		for l: Dictionary in Chronicler.Template.new().review(_random_day(rng)):
			seen[l["key"]] = true
	for key: String in ["CHR_NO_TRADES", "CHR_VOYAGE", "CHR_VOYAGE_OPEN", "CHR_EXPECTANCY", "CHR_COSTS", "CHR_SLIP",
			"CHR_GAP_THROUGH", "CHR_BASKET", "CHR_STORM", "CHR_REPORT", "CHR_LESSON"]:
		assert_true(seen.has(key), "no seed in 1..%d gave %s" % [SEEDS, key])
