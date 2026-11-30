## ADR-0023: edge cases of the SessionFacts fold — an empty day, a day of only losses, a day where no order filled,
## folding in two halves, and money past 32 bits.
extends GutTest


func _losing_day() -> DayLog:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	# voyage 1: SILK 100.00 → 99.00, risk 200.00
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": 9900, "qty": 100, "fee": 0, "spread": 0}, "f2")
	# voyage 2: FORGE 250.00 → 247.00 with fees, risk 200.00
	dl.append("PLAN", 4, {"instrument": "FORGE-SPARK", "entry": 25000, "stop": 24000, "qty": 20, "risk": 20000})
	dl.append("FILL", 5, {"instrument": "FORGE-SPARK", "side": "BUY", "price": 25000, "qty": 20, "fee": 50, "spread": 10}, "f3")
	dl.append("FILL", 6, {"instrument": "FORGE-SPARK", "side": "SELL", "price": 24700, "qty": 20, "fee": 50, "spread": 10}, "f4")
	dl.append("BASKET", 7, {"price": 9950})
	return dl


func test_empty_day_is_all_zero() -> void:
	var f := SessionFacts.from_events([] as Array[Dictionary])
	assert_eq(f.traded().size(), 0)
	assert_eq(f.pnl, 0)
	assert_eq(f.wins, 0)
	assert_eq(f.expectancy_x100, 0, "no voyage with a risk: no division by zero")
	assert_eq(f.costs(), 0)
	assert_eq(f.return_bps(), 0, "capital 0: no division by zero")
	assert_eq(f.basket_bps(), 0, "basket 0: no division by zero")
	assert_eq(f.basket_pnl(), 0)
	assert_eq(f.lessons.size(), 0)


func test_day_start_alone_is_zero_with_capital() -> void:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	var f := SessionFacts.from_events(dl.events)
	assert_eq(f.capital, 10000000)
	assert_eq(f.pnl, 0)
	assert_eq(f.return_bps(), 0)
	assert_eq(f.basket_bps(), 0, "basket did not move")


func test_day_of_only_losses() -> void:
	var f := SessionFacts.from_events(_losing_day().events)
	var t := f.traded()
	assert_eq(t.size(), 2)
	assert_eq(t[0]["pnl"], -10000)  # −1 000 000 + 990 000
	assert_eq(t[0]["r_x100"], -50)
	# −500 000 − 50 + 494 000 − 50 = −6 100 → −6 100 × 100 / 20 000 = −30.5 → −30 (toward zero)
	assert_eq(t[1]["pnl"], -6100)
	assert_eq(t[1]["r_x100"], -30)
	assert_eq(f.wins, 0)
	assert_eq(f.pnl, -16100)
	assert_eq(f.expectancy_x100, -40)
	assert_true(f.return_bps() < 0)
	assert_eq(f.return_bps(), -16)  # −16 100 × 10 000 / 10 000 000 = −16.1 → −16
	assert_eq(f.basket_bps(), -50)
	assert_eq(f.basket_pnl(), -50000)


func test_orders_that_never_filled_are_not_voyages() -> void:
	# A plan and its Anchor were placed, then taken back: nothing filled, so nothing traded.
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("ANCHOR", 2, {"instrument": "SILK-SPARK", "trigger": 9800, "limit": 9750, "qty": 100})
	dl.append("PLAN", 3, {"instrument": "FORGE-SPARK", "entry": 25000, "stop": 24000, "qty": 20, "risk": 20000})
	dl.append("MARK", 4, {"instrument": "SILK-SPARK", "price": 9000})
	var f := SessionFacts.from_events(dl.events)
	assert_eq(f.voyages.size(), 2, "the plans are kept")
	assert_eq(f.traded().size(), 0)
	assert_eq(f.pnl, 0, "a mark moving against a plan that never filled costs nothing")
	assert_eq(f.wins, 0)
	assert_eq(f.expectancy_x100, 0, "planned, never traded: not counted in R")
	assert_eq(f.costs(), 0)
	assert_false(f.voyages[0]["open"])


func test_folding_in_two_halves_gives_the_same_facts() -> void:
	var dl := _losing_day()
	var all := SessionFacts.from_events(dl.events)
	for cut in range(dl.size() + 1):
		var f := SessionFacts.from_events(dl.upto(cut))
		for e in dl.events.slice(cut):
			f.apply(e)
		f._finish()
		assert_eq(f.pnl, all.pnl, "cut at %d" % cut)
		assert_eq(f.expectancy_x100, all.expectancy_x100, "cut at %d" % cut)
		assert_eq(f.wins, all.wins, "cut at %d" % cut)
		assert_eq(f.costs(), all.costs(), "cut at %d" % cut)
		assert_eq(f.basket_bps(), all.basket_bps(), "cut at %d" % cut)
		assert_eq(f.traded(), all.traded(), "cut at %d" % cut)


func test_same_log_same_facts() -> void:
	var dl := _losing_day()
	var a := SessionFacts.from_events(dl.events)
	var b := SessionFacts.from_events(DayLog.from_json(dl.to_json()).events)
	assert_eq(b.voyages, a.voyages)
	assert_eq(b.pnl, a.pnl)
	assert_eq(b.expectancy_x100, a.expectancy_x100)
	assert_eq(b.return_bps(), a.return_bps())


func test_money_past_32_bits_stays_exact() -> void:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 1000000000000000, "basket": 5000000000})
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 5000000000, "stop": 4999000000, "qty": 100000,
		"risk": 100000000000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 5000000000, "qty": 100000,
		"fee": 3000000000, "spread": 2500000000}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": 5000500000, "qty": 100000,
		"fee": 3000000000, "spread": 2500000000}, "f2")
	dl.append("BASKET", 4, {"price": 5050000000})
	var f := SessionFacts.from_events(DayLog.from_json(dl.to_json()).events)
	# 500 000 × 100 000 = 50 000 000 000 gained, minus 6 000 000 000 fees
	assert_eq(f.pnl, 44000000000)
	assert_eq(f.fees, 6000000000)
	assert_eq(f.costs(), 11000000000)
	assert_eq(f.traded()[0]["r_x100"], 44)  # 44e9 × 100 / 1e11 = 44
	assert_eq(f.basket_bps(), 100)
	assert_eq(f.basket_pnl(), 10000000000000)
