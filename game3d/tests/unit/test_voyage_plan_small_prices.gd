## Mara never refuses her own Anchor: for every entry ≥ 2 the suggested stop sits under it (AUTO-20261211-2).
extends GutTest


func _plan(entry: int, stop: int) -> VoyagePlan:
	var p := VoyagePlan.new()
	p.entry = entry
	p.stop = stop
	p.qty = 1
	p.capital = 10000000
	return p


func test_suggested_stop_is_under_the_entry_for_small_prices() -> void:
	for entry in range(2, 120):
		for atr in [0, 1, 3, 1000]:
			var stop := VoyagePlan.suggest_stop(entry, atr)
			assert_lt(stop, entry, "stop under entry %d, atr %d" % [entry, atr])
			assert_gte(stop, 1, "stop never below 1 for entry %d, atr %d" % [entry, atr])
			assert_does_not_have(_plan(entry, stop).check(), "MARA_ANCHOR_ABOVE", "Mara accepts her own Anchor for entry %d, atr %d" % [entry, atr])


func test_small_prices_without_atr() -> void:
	assert_eq(VoyagePlan.suggest_stop(2, 0), 1)
	assert_eq(VoyagePlan.suggest_stop(49, 0), 48)
	assert_eq(VoyagePlan.suggest_stop(50, 0), 49)
	assert_eq(VoyagePlan.suggest_stop(1, 0), 1, "floor at 1")
	assert_eq(VoyagePlan.suggest_stop(10000, 0), 9800, "2% for ordinary prices")
