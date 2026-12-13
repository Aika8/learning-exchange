## ADR-0023: a voyage that was traded is told by its fills, not by its money — one bought and sold at the same price
## with no fee ends at cash 0 and qty 0, yet it sailed: it stays in traded() and pulls the expectancy toward 0 R.
extends GutTest


func _start() -> DayLog:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	return dl


func test_a_level_voyage_is_traded_and_counts_zero_r() -> void:
	var dl := _start()
	# voyage 1: SILK 100.00 → 100.00, no fee: cash 0, qty 0
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f2")
	# voyage 2: AMBER 100.00 → 99.00 on 100, risk 200.00: −100.00 = −0.5 R
	dl.append("PLAN", 4, {"instrument": "AMBER-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("FILL", 5, {"instrument": "AMBER-SPARK", "side": "BUY", "price": 10000, "qty": 100, "fee": 0, "spread": 0}, "f3")
	dl.append("FILL", 6, {"instrument": "AMBER-SPARK", "side": "SELL", "price": 9900, "qty": 100, "fee": 0, "spread": 0}, "f4")
	var f := SessionFacts.from_events(dl.events)
	var t := f.traded()
	assert_eq(t.size(), 2, "the level voyage sailed")
	assert_eq(t[0]["n"], 1)
	assert_eq(t[0]["pnl"], 0)
	assert_eq(t[0]["r_x100"], 0)
	assert_false(t[0]["open"])
	assert_eq(t[1]["r_x100"], -50)
	assert_eq(f.expectancy_x100, -25, "(0 − 50) / 2")
	assert_eq(f.pnl, -10000)
	assert_eq(f.wins, 0, "level is not a win")


func test_a_plan_never_filled_stays_out() -> void:
	var dl := _start()
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": 100, "risk": 20000})
	dl.append("MARK", 2, {"instrument": "SILK-SPARK", "price": 10100})
	var f := SessionFacts.from_events(dl.events)
	assert_eq(f.traded().size(), 0)
	assert_eq(f.expectancy_x100, 0)
	assert_eq(f.pnl, 0)
