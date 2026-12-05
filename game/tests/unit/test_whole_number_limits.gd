extends GutTest

# One whole-number rule for book levels and trades (MarketStream.whole_int): besides a fractional part, inf and a
# float too large for an int64 (≥ 2^63) are malformed too. int() would turn them into INT64_MIN, a negative price
# on the Ladder (AUTO-20261202-3, issues #265 and #266).


func _snapshot_json(bad_price: String) -> Dictionary:
	return JSON.parse_string('{"instrument":"SILK-SPARK","bids":[{"price":%s,"qty":3,"orders":1},' % bad_price
		+ '{"price":10100,"qty":2,"orders":1}],"asks":[{"price":10200,"qty":1,"orders":1},'
		+ '{"price":%s,"qty":4,"orders":1}],"lastPrice":%s,"ts":1}' % [bad_price, bad_price])


func _trade(price: Variant, id := 1) -> Dictionary:
	return {"tradeId": id, "instrument": "SILK-SPARK", "price": price, "qty": 1, "ts": 1, "aggressorSide": "BUY"}


func test_inf_price_level_is_dropped_others_stay() -> void:
	var b := BookModel.from_snapshot(_snapshot_json("1e400"))
	assert_eq(b.bids.size(), 1)
	assert_eq(b.best_bid(), 10100)
	assert_eq(b.asks.size(), 1)
	assert_eq(b.best_ask(), 10200)


func test_too_large_price_level_is_dropped_others_stay() -> void:
	var b := BookModel.from_snapshot(_snapshot_json("1e19"))
	assert_eq(b.bids.size(), 1)
	assert_eq(b.best_bid(), 10100)
	assert_eq(b.asks.size(), 1)
	assert_eq(b.best_ask(), 10200)


func test_no_level_has_a_non_positive_price() -> void:
	for bad: String in ["1e400", "-1e400", "1e19", "9.3e18"]:
		var b := BookModel.from_snapshot(_snapshot_json(bad))
		for l: Dictionary in b.bids + b.asks:
			assert_gt(l["price"], 0, "price from %s" % bad)


func test_inf_last_price_reads_as_absent() -> void:
	assert_eq(BookModel.from_snapshot(_snapshot_json("1e400")).last_price, -1)


func test_too_large_last_price_reads_as_absent() -> void:
	assert_eq(BookModel.from_snapshot(_snapshot_json("1e19")).last_price, -1)


func test_trade_with_inf_or_too_large_price_is_dropped() -> void:
	var raw: Array = JSON.parse_string('[{"tradeId":1,"price":1e400,"qty":1,"aggressorSide":"BUY"},'
		+ '{"tradeId":2,"price":1e19,"qty":1,"aggressorSide":"BUY"},'
		+ '{"tradeId":3,"price":10150,"qty":1e400,"aggressorSide":"SELL"},'
		+ '{"tradeId":4,"price":10150,"qty":2,"aggressorSide":"SELL"}]')
	var out := MarketStream.valid_trades(raw)
	assert_eq(out.size(), 1)
	assert_eq(out[0]["tradeId"], 4)


func test_whole_int_rule() -> void:
	assert_true(MarketStream.whole_int(10150))
	assert_true(MarketStream.whole_int(10150.0))
	assert_true(MarketStream.whole_int(-5.0))
	assert_true(MarketStream.whole_int(9.0e18))
	assert_false(MarketStream.whole_int(10150.5))
	assert_false(MarketStream.whole_int(INF))
	assert_false(MarketStream.whole_int(-INF))
	assert_false(MarketStream.whole_int(NAN))
	assert_false(MarketStream.whole_int(1e19))
	assert_false(MarketStream.whole_int(-1e19))
	assert_false(MarketStream.whole_int("10150"))
	assert_false(MarketStream.whole_int(null))
	assert_false(MarketStream.whole_int(_trade(1)))
