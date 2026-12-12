## VoyagePlan's own rules at the edges: Mara's key order, budgets below one unit, fees stepping max_qty down, big
## numbers, rounding toward zero, the Anchor's limit price and JSON round trips (LE-220).
extends GutTest


func _plan(entry: int, stop: int, qty: int, capital: int) -> VoyagePlan:
	var p := VoyagePlan.new()
	p.entry = entry
	p.stop = stop
	p.qty = qty
	p.capital = capital
	return p


func test_check_lists_every_missing_field_in_order() -> void:
	var p := VoyagePlan.new()
	assert_eq(p.check(), ["MARA_NO_CAPITAL", "MARA_NO_ANCHOR", "MARA_NO_QTY"] as Array[String])


func test_check_missing_capital_and_qty_keep_their_order_around_the_anchor_above() -> void:
	var p := _plan(10000, 10000, 0, 0)
	assert_eq(p.check(), ["MARA_NO_CAPITAL", "MARA_ANCHOR_ABOVE", "MARA_NO_QTY"] as Array[String])


func test_stop_equal_to_entry_is_anchor_above() -> void:
	var p := _plan(10000, 10000, 10, 10000000)
	assert_eq(p.check(), ["MARA_ANCHOR_ABOVE"] as Array[String])
	assert_eq(p.risk(), 0)
	assert_eq(p.max_qty(), 0)


func test_budget_below_the_risk_of_one_unit() -> void:
	var p := _plan(10000, 9800, 1, 10000)  # budget 1.00; one unit risks 2.00 + fees
	assert_eq(p.budget(), 100)
	assert_eq(p.risk_for(1), 200 + 10 + 9)
	assert_eq(p.max_qty(), 0)
	assert_eq(p.check(), ["MARA_TOO_MUCH_RISK"] as Array[String])


func test_fees_step_max_qty_below_the_fee_free_size() -> void:
	var p := _plan(10000, 9800, 0, 10000000)  # budget 1 000.00
	@warning_ignore("integer_division")
	var fee_free := p.budget() / (p.entry - p.stop)
	assert_eq(fee_free, 500)
	assert_true(p.risk_for(fee_free) > p.budget(), "fees push the fee-free size over the budget")
	assert_eq(p.max_qty(), 454)
	assert_true(p.risk_for(454) <= p.budget())
	assert_true(p.risk_for(455) > p.budget())


func test_large_capital_and_entry_do_not_overflow() -> void:
	var entry := 1000000000
	var p := _plan(entry, VoyagePlan.suggest_stop(entry, 0), 0, 1 << 40)
	assert_eq(p.stop, 980000000)
	assert_eq(p.budget(), 10995116277)
	assert_eq(p.max_qty(), 500)
	p.qty = p.max_qty()
	assert_eq(p.risk(), 10990000000)
	assert_eq(p.risk_bps(), 99)  # 99.95 rounds toward zero
	assert_eq(p.check(), [] as Array[String])


func test_risk_bps_rounds_toward_zero() -> void:
	var p := _plan(10000, 9800, 1, 10000000)  # risk 219 of 10 000 000 = 0.219 bps
	assert_eq(p.risk_bps(), 0)
	p.qty = 100  # risk 21 980 = 21.98 bps
	assert_eq(p.risk_bps(), 21)
	p.capital = 0
	assert_eq(p.risk_bps(), 0)


func test_anchor_limit_for_a_narrow_stop_is_one_below() -> void:
	assert_eq(_plan(100, 98, 1, 1).anchor_limit(), 97)
	assert_eq(_plan(100, 97, 1, 1).anchor_limit(), 96)
	assert_eq(_plan(100, 99, 1, 1).anchor_limit(), 98)


func test_anchor_limit_never_below_one() -> void:
	assert_eq(_plan(3, 1, 1, 1).anchor_limit(), 1)
	assert_eq(_plan(100, 1, 1, 1).anchor_limit(), 1)
	assert_eq(_plan(5, 2, 1, 1).anchor_limit(), 1)


func test_suggest_stop_for_tiny_entries_is_at_least_one() -> void:
	assert_true(VoyagePlan.suggest_stop(1, 0) >= 1)
	assert_true(VoyagePlan.suggest_stop(49, 0) >= 1)
	assert_true(VoyagePlan.suggest_stop(1, 5) >= 1)
	assert_true(VoyagePlan.suggest_stop(49, 30) >= 1)


func test_from_dict_with_missing_keys_gives_defaults() -> void:
	var p := VoyagePlan.from_dict({})
	assert_eq(p.instrument, "SILK-SPARK")
	assert_eq(p.entry, 0)
	assert_eq(p.stop, 0)
	assert_eq(p.qty, 0)
	assert_eq(p.capital, 0)
	assert_eq(p.fee_bps, 10)


func test_from_dict_turns_strings_and_floats_into_integers() -> void:
	var p := VoyagePlan.from_dict({"entry": "10000", "stop": 9800.0, "qty": 400.0, "capital": "10000000", "feeBps": 10.0})
	assert_eq(typeof(p.entry), TYPE_INT)
	assert_eq(p.entry, 10000)
	assert_eq(p.stop, 9800)
	assert_eq(p.qty, 400)
	assert_eq(p.capital, 10000000)
	assert_eq(p.fee_bps, 10)


func test_from_dict_reads_parsed_json() -> void:
	var d: Dictionary = JSON.parse_string('{"instrument":"SILK-SPARK","entry":10000,"stop":9800,"qty":400,"capital":10000000,"feeBps":10}')
	var p := VoyagePlan.from_dict(d)
	assert_eq(typeof(p.qty), TYPE_INT)
	assert_eq(p.qty, 400)
	assert_eq(p.check(), [] as Array[String])


func test_to_dict_from_dict_round_trip_keeps_risk() -> void:
	var p := _plan(10000, 9800, 400, 10000000)
	p.fee_bps = 25
	var d: Dictionary = JSON.parse_string(JSON.stringify(p.to_dict()))
	var back := VoyagePlan.from_dict(d)
	assert_eq(back.risk(), p.risk())
	assert_eq(int(d["risk"]), p.risk())
	assert_eq(back.fee_bps, 25)
	assert_eq(back.to_dict(), p.to_dict())
