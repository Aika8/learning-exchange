extends GutTest

# Prices and quantities are integer minor units (BookLevel in api/openapi.yaml), so BookModel drops a level whose
# price or qty is fractional or not positive instead of truncating it, and reads a fractional lastPrice as absent;
# a whole float still becomes an int (AUTO-20261201-2).


func _snapshot(bids: Array, asks: Array, last_price: Variant = null) -> Dictionary:
	return {"instrument": "SILK-SPARK", "bids": bids, "asks": asks, "lastPrice": last_price, "ts": 1}


func _level(price: Variant, qty: Variant, orders: Variant = 1) -> Dictionary:
	return {"price": price, "qty": qty, "orders": orders}


func test_fractional_price_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot([_level(10150.5, 3)], []))
	assert_eq(b.bids.size(), 0)


func test_fractional_qty_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot([], [_level(10150, 1.5)]))
	assert_eq(b.asks.size(), 0)


func test_zero_or_negative_qty_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot([_level(9900, 0), _level(9800, -3)], [_level(10100, 0.0)]))
	assert_eq(b.bids.size(), 0)
	assert_eq(b.asks.size(), 0)
	assert_eq(b.spread(), -1)


func test_zero_price_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot([_level(0, 4)], [_level(0.0, 2.0)]))
	assert_eq(b.bids.size(), 0)
	assert_eq(b.asks.size(), 0)


func test_fractional_orders_is_dropped() -> void:
	var b := BookModel.from_snapshot(_snapshot([_level(9900, 4, 1.5)], []))
	assert_eq(b.bids.size(), 0)


func test_whole_float_becomes_int() -> void:
	var b := BookModel.from_snapshot(_snapshot([_level(9900.0, 5.0, 2.0)], []))
	assert_eq(b.bids.size(), 1)
	assert_typeof(b.bids[0]["price"], TYPE_INT)
	assert_eq(b.bids[0]["price"], 9900)
	assert_eq(b.bids[0]["qty"], 5)
	assert_eq(b.bids[0]["orders"], 2)


func test_other_levels_of_the_snapshot_stay() -> void:
	var b := BookModel.from_snapshot(_snapshot(
		[_level(10000, 2), _level(9950.5, 1), _level(9900, 0), _level(9850, 7)],
		[_level(10100, 1.5), _level(10200, 3), _level(0, 1), _level(10300, -3)]))
	assert_eq(b.bids.size(), 2)
	assert_eq(b.bids[0]["price"], 10000)
	assert_eq(b.bids[1]["price"], 9850)
	assert_eq(b.asks.size(), 1)
	assert_eq(b.best_ask(), 10200)
	assert_eq(b.max_qty(10), 7)


func test_fractional_last_price_reads_as_absent() -> void:
	assert_eq(BookModel.from_snapshot(_snapshot([], [], 10150.5)).last_price, -1)


func test_whole_float_last_price_reads_as_int() -> void:
	var b := BookModel.from_snapshot(_snapshot([], [], 10150.0))
	assert_typeof(b.last_price, TYPE_INT)
	assert_eq(b.last_price, 10150)


func test_snapshot_from_json_drops_fractional_level() -> void:
	var data: Variant = JSON.parse_string('{"instrument":"SILK-SPARK","bids":[{"price":10150.5,"qty":3,"orders":1},'
		+ '{"price":10100,"qty":2,"orders":1}],"asks":[],"lastPrice":10150.5,"ts":1}')
	var b := BookModel.from_snapshot(data)
	assert_eq(b.bids.size(), 1)
	assert_eq(b.best_bid(), 10100)
	assert_eq(b.last_price, -1)
