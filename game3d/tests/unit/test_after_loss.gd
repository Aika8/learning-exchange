## LE-209 (intent 03): after a losing day (pnl < 0) the goal is a day on Amber Cliff, not revenge trading.
extends GutTest


func _day(sell_price: int, qty: int = 100) -> SessionFacts:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": 10000, "stop": 9800, "qty": qty, "risk": 20000})
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10000, "qty": qty, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 3, {"instrument": "SILK-SPARK", "side": "SELL", "price": sell_price, "qty": qty, "fee": 0, "spread": 0}, "f2")
	return SessionFacts.from_events(dl.events)


func _losing() -> SessionFacts:
	return _day(9800)


func test_winning_flat_and_quiet_days_have_no_goal() -> void:
	assert_eq(AfterLoss.goal(_day(10300), {}), {})
	var flat := _day(10000)
	assert_eq(flat.pnl, 0)
	assert_eq(AfterLoss.goal(flat, {}), {})
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	assert_eq(AfterLoss.goal(SessionFacts.from_events(dl.events), {}), {})


func test_losing_day_in_the_harbour_takes_the_packet_boat() -> void:
	var f := _losing()
	assert_lt(f.pnl, 0)
	var ctx := {"island": "harbour", "cushion": true, "approved": true, "holding": false, "anchored": false}
	var g := AfterLoss.goal(f, ctx)
	assert_eq(g["id"], "REST_ON_AMBER")
	assert_eq(g["hint_key"], "GOAL_REST_ON_AMBER")
	assert_eq(g["island"], "harbour")
	assert_eq(g["place"], "ferry")
	assert_eq(g["to"], "amber")
	assert_eq(g["action"], GameFlow.State.SAILING)
	var flow := GameFlow.new()
	assert_eq(flow.state, GameFlow.State.PORT)
	assert_true(flow.can(g["action"], ctx), "PORT allows SAILING with that ctx")


func test_missing_island_counts_as_the_harbour() -> void:
	assert_eq(AfterLoss.goal(_losing(), {})["place"], "ferry")


func test_elsewhere_the_ship_sails_to_amber() -> void:
	var g := AfterLoss.goal(_losing(), {"island": "silk"})
	assert_eq(g["island"], "silk")
	assert_eq(g["place"], "ship")
	assert_eq(g["to"], "amber")


func test_cargo_without_an_anchor_comes_first() -> void:
	assert_eq(AfterLoss.goal(_losing(), {"holding": true, "anchored": false}), {})
	assert_eq(AfterLoss.goal(_losing(), {"holding": true, "anchored": true})["id"], "REST_ON_AMBER")


func test_on_amber_cliff_there_is_nothing_to_do() -> void:
	assert_eq(AfterLoss.goal(_losing(), {"island": "amber"}), {})


func test_a_huge_loss_works() -> void:
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": 10000000, "basket": 10000})
	# buy 2^20 at 2^20 + 1, sell at 1: a loss of 2^40 minor units
	var big := 1 << 20
	dl.append("PLAN", 1, {"instrument": "SILK-SPARK", "entry": big + 1, "stop": 1, "qty": big, "risk": 1 << 40})
	dl.append("FILL", 1, {"instrument": "SILK-SPARK", "side": "BUY", "price": big + 1, "qty": big, "fee": 0, "spread": 0}, "f1")
	dl.append("FILL", 2, {"instrument": "SILK-SPARK", "side": "SELL", "price": 1, "qty": big, "fee": 0, "spread": 0}, "f2")
	var f := SessionFacts.from_events(dl.events)
	assert_eq(f.pnl, -(1 << 40))
	assert_eq(AfterLoss.goal(f, {"island": "harbour"})["to"], "amber")
