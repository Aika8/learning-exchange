extends GutTest

# Prices and quantities are integer minor units (Trade in api/openapi.yaml), so MarketStream.valid_trades drops a
# trade whose price or qty has a fractional part instead of truncating it; a whole float passes (AUTO-20261129-2).


func _trade(price: Variant, qty: Variant, id := 1) -> Dictionary:
	return {"tradeId": id, "instrument": "SILK-SPARK", "price": price, "qty": qty, "ts": 1, "aggressorSide": "BUY"}


func test_fractional_price_is_dropped() -> void:
	assert_eq(MarketStream.valid_trades([_trade(10150.5, 3)]).size(), 0)


func test_fractional_qty_is_dropped() -> void:
	assert_eq(MarketStream.valid_trades([_trade(10150, 1.5)]).size(), 0)


func test_whole_float_and_int_pass_as_int() -> void:
	var out := MarketStream.valid_trades([_trade(10150.0, 2.0), _trade(10150, 2)])
	assert_eq(out.size(), 2)
	for t: Dictionary in out:
		assert_typeof(t["price"], TYPE_INT)
		assert_typeof(t["qty"], TYPE_INT)
		assert_eq(t["price"], 10150)
		assert_eq(t["qty"], 2)


func test_fractional_drops_only_that_trade() -> void:
	var out := MarketStream.valid_trades([_trade(10100, 1, 1), _trade(10150.7, 1, 2), _trade(10200, 0.25, 3),
		_trade(10300, 4, 4)])
	assert_eq(out.size(), 2)
	assert_eq(out[0]["tradeId"], 1)
	assert_eq(out[1]["tradeId"], 4)


func test_message_from_json_with_fractional_price_emits_nothing() -> void:
	watch_signals(MarketStream)
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.trades","data":'
		+ '[{"tradeId":1,"instrument":"SILK-SPARK","price":10150.5,"qty":3,"ts":1,"aggressorSide":"BUY"}]}'))
	assert_signal_not_emitted(MarketStream, "trades_received")
