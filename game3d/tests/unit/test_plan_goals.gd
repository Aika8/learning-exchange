## Mara's refusals become goals, and each goal's fix removes the refusal it answers (LE-206).
extends GutTest

const ENTRIES := [1000, 10000, 100000]
const QTYS := [0, 1, 1000000000]
const CAPITALS := [1000000, 10000000, 1000000000]
const ATRS := [0, 150]


func _check_keys_in_source() -> Array[String]:
	var src := FileAccess.get_file_as_string("res://scripts/core/voyage_plan.gd")
	var start := src.find("func check()")
	assert_gt(start, -1, "voyage_plan.gd has check()")
	var end := src.find("\nfunc ", start + 1)
	var sfunc := src.find("\nstatic func ", start + 1)
	if end == -1 or (sfunc != -1 and sfunc < end):
		end = sfunc
	var body := src.substr(start, end - start if end != -1 else -1)
	var out: Array[String] = []
	for m in RegEx.create_from_string("\"(MARA_[A-Z0-9_]+)\"").search_all(body):
		if not out.has(m.get_string(1)):
			out.append(m.get_string(1))
	return out


func _plans() -> Array[VoyagePlan]:
	var out: Array[VoyagePlan] = []
	for entry: int in ENTRIES:
		@warning_ignore("integer_division")
		for stop: int in [0, entry, entry + entry / 10, entry - entry / 50]:  # missing, at, above, below
			for qty: int in QTYS:
				for capital: int in CAPITALS:
					var p := VoyagePlan.new()
					p.entry = entry
					p.stop = stop
					p.qty = qty
					p.capital = capital
					out.append(p)
	return out


func test_every_refusal_of_check_has_a_goal() -> void:
	var keys := _check_keys_in_source()
	assert_eq(keys.size(), 5, "check() refusals found: %s" % [keys])
	for k in keys:
		var g := PlanGoals.for_check(k)
		assert_false(g.is_empty(), "no goal for " + k)
		assert_eq(g.get("hint_key"), "GOAL_" + str(g.get("id")))
		assert_has(PlanGoals.Id.keys(), g.get("id"))


func test_places() -> void:
	assert_eq(PlanGoals.for_check("MARA_NO_CAPITAL"), {"id": "RECOVER", "hint_key": "GOAL_RECOVER", "place": "ferry", "action": Goals.NONE})
	for k in ["MARA_NO_ANCHOR", "MARA_ANCHOR_ABOVE", "MARA_NO_QTY", "MARA_TOO_MUCH_RISK"]:
		assert_eq(PlanGoals.for_check(k)["place"], "mara", k)
		assert_has(Goals.PLACES, PlanGoals.for_check(k)["place"])


func test_recover_has_no_fix() -> void:
	var p := VoyagePlan.new()
	p.entry = 10000
	p.qty = 3
	var f := PlanGoals.fix(p, 100, "MARA_NO_CAPITAL")
	assert_ne(f, p)
	assert_eq(f.to_dict(), p.to_dict())


func test_fix_removes_the_refusal_and_keeps_the_original() -> void:
	var fixed := 0
	var skipped := 0
	for p in _plans():
		for atr: int in ATRS:
			for k in p.check():
				if k == "MARA_NO_CAPITAL":
					continue
				var before := p.to_dict()
				var f := PlanGoals.fix(p, atr, k)
				assert_eq(p.to_dict(), before, "fix mutated the plan")
				if f.max_qty() < 1:
					skipped += 1
					continue
				fixed += 1
				assert_false(f.check().has(k), "%s still refused after fix of %s (atr %d)" % [k, before, atr])
				_assert_fix_value(p, f, atr, k)
	assert_gt(fixed, 50)
	gut.p("plan goals: %d fixes checked, %d skipped (fixed plan's max_qty < 1)" % [fixed, skipped])


## The value of the fix, not only that the refusal is gone: the Anchor goes where Mara puts it, the size is her largest.
func _assert_fix_value(p: VoyagePlan, f: VoyagePlan, atr: int, k: String) -> void:
	match k:
		"MARA_NO_ANCHOR", "MARA_ANCHOR_ABOVE":
			assert_eq(f.stop, VoyagePlan.suggest_stop(p.entry, atr), "%s: stop for entry %d, atr %d" % [k, p.entry, atr])
			assert_eq(f.qty, p.qty, k + ": an Anchor fix keeps the size")
		"MARA_NO_QTY", "MARA_TOO_MUCH_RISK":
			assert_eq(f.qty, f.max_qty(), k + ": size is Mara's largest")
			assert_eq(f.stop, p.stop, k + ": a size fix keeps the Anchor")


func test_anchor_fix_follows_atr() -> void:
	var p := VoyagePlan.new()
	p.entry = 10000
	p.qty = 1
	p.capital = 10000000
	assert_ne(VoyagePlan.suggest_stop(10000, 150), VoyagePlan.suggest_stop(10000, 0), "ATR stop differs from the 2% stop")
	for k in ["MARA_NO_ANCHOR", "MARA_ANCHOR_ABOVE"]:
		assert_eq(PlanGoals.fix(p, 150, k).stop, 9700, k + " with atr 150")
		assert_eq(PlanGoals.fix(p, 0, k).stop, 9800, k + " with atr 0")
