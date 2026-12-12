## ADR-0023: how the SessionFacts fold gives fills to voyages — the latest plan for the instrument takes the fill;
## partial fills sum into one voyage; a stop that filled in part leaves the rest open; a fill without a plan still
## costs; expectancy skips voyages without a risk; wins are closed voyages in profit.
extends GutTest


func _start() -> DayLog:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	return dl


func test_fills_after_a_second_plan_belong_to_the_second_voyage() -> void:
	var dl := _start()
	# voyage 1: SILK 100.00 → 101.00, risk 200.00
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10100, "qty": 100, "fee": 0, "spread": 0}, "f2")
	# voyage 2: SILK again, 102.00 → 101.00 with fees, risk 100.00
	dl.append("PLAN", 4, {"instrument": "SILK-SPARK", "entry": 10200, "stop": 10000, "qty": 50, "risk": 10000})
	dl.append("FILL", 5, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10200, "qty": 50, "fee": 10, "spread": 5}, "f3")
	dl.append("FILL", 6, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10100, "qty": 50, "fee": 10, "spread": 5}, "f4")
	var f := SessionFacts.from_events(dl.events)
	var t := f.traded()
	assert_eq(t.size(), 2)
	assert_eq(t[0]["n"], 1)
	assert_eq(t[0]["pnl"], 10000, "the first voyage keeps only its own fills")
	assert_eq(t[0]["fees"], 0)
	assert_eq(t[0]["r_x100"], 50)
	assert_eq(t[1]["n"], 2)
	# −510 000 − 10 + 505 000 − 10 = −5 020 → −5 020 × 100 / 10 000 = −50.2 → −50
	assert_eq(t[1]["pnl"], -5020)
	assert_eq(t[1]["fees"], 20)
	assert_eq(t[1]["spread"], 10)
	assert_eq(t[1]["r_x100"], -50)
	assert_eq(f.pnl, 4980)
	assert_eq(f.expectancy_x100, 0)
	assert_eq(f.wins, 1)


func test_three_buys_and_two_sells_are_one_voyage() -> void:
	var dl := _start()
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 30, "fee": 30, "spread": 15}, "b1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10010, "qty": 30, "fee": 30, "spread": 15}, "b2")
	dl.append("FILL", 4, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10020, "qty": 40, "fee": 40, "spread": 20}, "b3")
	dl.append("FILL", 5, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10300, "qty": 60, "fee": 60, "spread": 30}, "s1")
	dl.append("FILL", 6, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10200, "qty": 40, "fee": 40, "spread": 20}, "s2")
	var f := SessionFacts.from_events(dl.events)
	var t := f.traded()
	assert_eq(t.size(), 1, "one plan, five fills: one voyage")
	assert_eq(t[0]["qty"], 0)
	assert_false(t[0]["open"])
	assert_eq(t[0]["fees"], 200)
	assert_eq(t[0]["spread"], 100)
	# bought 300 000 + 300 300 + 400 800 = 1 001 100; sold 618 000 + 408 000 = 1 026 000; fees 200 → 24 700
	assert_eq(t[0]["pnl"], 24700)
	assert_eq(t[0]["r_x100"], 123)  # 123.5 → 123 (toward zero)
	assert_eq(f.fees, 200)
	assert_eq(f.spread, 100)
	assert_eq(f.costs(), 300)
	assert_eq(f.wins, 1)


func test_a_stop_that_filled_in_part_leaves_the_rest_open() -> void:
	var dl := _start()
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f1")
	dl.append("ANCHOR", 3, {"instrument": "SILK-SPARK", "trigger": 9800, "limit": 9750, "qty": 100})
	dl.append("STOP_FIRED", 4, {"instrument": "SILK-SPARK", "trigger": 9800, "limit": 9750, "trade": 9790, "qty": 100, "filled": 40})
	dl.append("FILL", 5, {"instrument": "SILK-SPARK", "side": "SELL", "price": 9790, "qty": 40, "fee": 0, "spread": 0}, "f2")
	dl.append("MARK", 6, {"instrument": "SILK-SPARK", "price": 9700})
	var f := SessionFacts.from_events(dl.events)
	var t := f.traded()
	assert_eq(t.size(), 1)
	assert_true(t[0]["open"], "60 still aboard")
	assert_eq(t[0]["qty"], 60)
	assert_eq(t[0]["mark"], 9700, "the rest is valued at the last MARK")
	# −1 000 000 + 391 600 + 60 × 9 700 = −26 400 → −1.32 R
	assert_eq(t[0]["pnl"], -26400)
	assert_eq(t[0]["r_x100"], -132)
	assert_eq(f.stops_fired, 1)
	assert_eq(f.gaps.size(), 1)
	assert_eq(f.gaps[0]["filled"], 40)
	assert_false(f.gaps[0]["through"], "the trade was above the limit")
	assert_eq(f.wins, 0)


func test_a_fill_without_a_plan_still_costs() -> void:
	# DECISIONS.md (LE-225): a fill for an instrument with no plan is not a voyage, but its fee and spread count.
	var dl := _start()
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "FORGE-SPARK", "side": "BUY", "price": 25000, "qty": 10, "fee": 25, "spread": 5}, "f1")
	var f := SessionFacts.from_events(dl.events)
	assert_eq(f.voyages.size(), 1, "no voyage appears for FORGE")
	assert_eq(f.traded().size(), 0, "the SILK plan did not take the FORGE fill")
	assert_eq(f.voyages[0]["fees"], 0)
	assert_eq(f.fees, 25)
	assert_eq(f.spread, 5)
	assert_eq(f.costs(), 30)
	assert_eq(f.pnl, 0, "the day's result is over voyages")


func test_expectancy_ignores_voyages_without_a_risk() -> void:
	var dl := _start()
	# voyage 1: risk 0 (a plan without a stop distance), +100.00
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 10000, "qty": 100, "risk": 0})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10100, "qty": 100, "fee": 0, "spread": 0}, "f2")
	# voyage 2: risk 200.00, −100.00 → −0.5 R
	dl.append("PLAN", 4, {"instrument": "FORGE-SPARK", "entry": 25000, "stop": 24000, "qty": 20, "risk": 20000})
	dl.append("FILL", 5, {"instrument": "FORGE-SPARK", "side": "BUY", "price": 25000, "qty": 20, "fee": 0, "spread": 0}, "f3")
	dl.append("FILL", 6, {"instrument": "FORGE-SPARK", "side": "SELL", "price": 24500, "qty": 20, "fee": 0, "spread": 0}, "f4")
	var f := SessionFacts.from_events(dl.events)
	var t := f.traded()
	assert_eq(t.size(), 2)
	assert_eq(t[0]["r_x100"], 0, "no risk, no R")
	assert_eq(t[1]["r_x100"], -50)
	assert_eq(f.expectancy_x100, -50, "the mean is over the one voyage with a risk")
	assert_eq(f.pnl, 0)
	assert_eq(f.wins, 1, "the riskless voyage still closed in profit")


func test_wins_count_only_closed_voyages_in_profit() -> void:
	var dl := _start()
	# voyage 1: closed in profit
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10200, "qty": 100, "fee": 0, "spread": 0}, "f2")
	# voyage 2: still open, marked in profit — not a win yet
	dl.append("PLAN", 4, {"instrument": "FORGE-SPARK", "entry": 25000, "stop": 24000, "qty": 20, "risk": 20000})
	dl.append("FILL", 5, {"instrument": "FORGE-SPARK", "side": "BUY", "price": 25000, "qty": 20, "fee": 0, "spread": 0}, "f3")
	dl.append("MARK", 6, {"instrument": "FORGE-SPARK", "price": 26000})
	# voyage 3: closed at a loss — not a win
	dl.append("PLAN", 7, {"instrument": "AMBER-SPARK", "entry": 5000, "stop": 4900, "qty": 10, "risk": 1000})
	dl.append("FILL", 8, {"instrument": "AMBER-SPARK", "side": "BUY", "price": 5000, "qty": 10, "fee": 0, "spread": 0}, "f4")
	dl.append("FILL", 9, {"instrument": "AMBER-SPARK", "side": "SELL", "price": 4990, "qty": 10, "fee": 0, "spread": 0}, "f5")
	var f := SessionFacts.from_events(dl.events)
	var t := f.traded()
	assert_eq(t.size(), 3)
	assert_true(t[1]["open"])
	assert_eq(t[1]["pnl"], 20000, "the open voyage is marked in profit")
	assert_eq(f.wins, 1, "only the closed voyage in profit is a win")
