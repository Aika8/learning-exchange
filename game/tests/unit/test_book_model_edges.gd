extends GutTest

# Malformed book levels are skipped, never crash the snapshot (AUTO-20261128-12).


func _snapshot(bids: Array, asks: Array) -> Dictionary:
	return {"instrument": "SILK-SPARK", "bids": bids, "asks": asks, "lastPrice": null, "ts": 1}


func test_level_without_qty_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot(
		[{"price": 10000.0, "orders": 1.0}, {"price": 9900.0, "qty": 4.0, "orders": 2.0}], []))
	assert_eq(b.bids.size(), 1)
	assert_eq(b.best_bid(), 9900)
	assert_eq(b.bids[0]["qty"], 4)


func test_level_with_a_string_price_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot(
		[], [{"price": "10200", "qty": 9.0, "orders": 1.0}, {"price": 10300.0, "qty": 2.0, "orders": 1.0}]))
	assert_eq(b.asks.size(), 1)
	assert_eq(b.best_ask(), 10300)


func test_non_dictionary_and_null_fields_are_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot(
		[7, "x", null, {"price": 10000.0, "qty": null, "orders": 1.0}, {"price": 9800.0, "qty": 1.0}], []))
	assert_eq(b.bids.size(), 0)
	assert_eq(b.spread(), -1)


func test_valid_levels_keep_int_conversion() -> void:
	var b := BookModel.from_snapshot(_snapshot(
		[{"price": 9900.0, "qty": 5.0, "orders": 2.0}], [{"price": 10100, "qty": 3, "orders": 1}]))
	assert_typeof(b.bids[0]["price"], TYPE_INT)
	assert_typeof(b.asks[0]["qty"], TYPE_INT)
	assert_eq(b.spread(), 200)
