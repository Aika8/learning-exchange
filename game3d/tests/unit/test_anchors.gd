## Anchors.resting finds the Anchor (a STOP_LIMIT SELL still WAITING) that rests on the exchange overnight.
extends GutTest


func _c(id: int, created: int, over: Dictionary = {}) -> Dictionary:
	var d := {"conditionalId": id, "instrument": "FORGE", "kind": "STOP_LIMIT", "side": "SELL", "qty": 20,
		"triggerPrice": 24000, "limitPrice": 23750, "activationPrice": 0, "offset": 0, "protectiveSpread": 0,
		"state": "WAITING", "createdAt": created, "triggerTradePrice": null, "filledQty": 0}
	d.merge(over, true)
	return d


func test_finds_the_waiting_stop() -> void:
	var r := Anchors.resting([_c(7, 100)], "FORGE")
	assert_eq(r, {"id": 7, "instrument": "FORGE", "trigger": 24000, "limit": 23750, "qty": 20})


func test_returns_the_newest_of_several() -> void:
	var list := [_c(3, 100, {"qty": 5}), _c(9, 300, {"qty": 9}), _c(5, 200, {"qty": 7})]
	var r := Anchors.resting(list, "FORGE")
	assert_eq(r["id"], 9)
	assert_eq(r["qty"], 9)


func test_same_created_at_takes_the_larger_id() -> void:
	assert_eq(Anchors.resting([_c(4, 100), _c(6, 100), _c(5, 100)], "FORGE")["id"], 6)


func test_empty_list() -> void:
	assert_eq(Anchors.resting([], "FORGE"), {})


func test_another_instrument() -> void:
	assert_eq(Anchors.resting([_c(1, 100, {"instrument": "SILK"})], "FORGE"), {})


func test_a_buy_is_not_an_anchor() -> void:
	assert_eq(Anchors.resting([_c(1, 100, {"side": "BUY"})], "FORGE"), {})


func test_another_kind_is_not_an_anchor() -> void:
	assert_eq(Anchors.resting([_c(1, 100, {"kind": "STOP_MARKET"})], "FORGE"), {})


func test_states_other_than_waiting() -> void:
	for s: String in ["TRIGGERED", "SUBMITTED", "PARTIALLY_FILLED", "FILLED", "UNFILLED", "REJECTED", "CANCELLED"]:
		assert_eq(Anchors.resting([_c(1, 100, {"state": s})], "FORGE"), {}, s)


func test_a_newer_cancelled_does_not_hide_the_waiting_one() -> void:
	var r := Anchors.resting([_c(2, 100), _c(8, 900, {"state": "CANCELLED"})], "FORGE")
	assert_eq(r["id"], 2)


func test_malformed_entries_are_skipped() -> void:
	var missing := _c(11, 900)
	missing.erase("triggerPrice")
	var null_state := _c(12, 900, {"state": null})
	var null_created := _c(13, 900, {"createdAt": null})
	var list := [null, "junk", 42, {}, missing, null_state, null_created, _c(10, 100)]
	var r := Anchors.resting(list, "FORGE")
	assert_eq(r["id"], 10)
	assert_eq(Anchors.resting([null, {}, missing], "FORGE"), {})
