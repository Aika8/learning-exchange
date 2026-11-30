extends GutTest

# A trade must carry aggressorSide BUY or SELL (Trade in api/openapi.yaml); the tape (ladder.gd) reads it
# unchecked, so MarketStream.valid_trades drops any trade without it (AUTO-20261128-11).


func _trade(side: Variant, with_side := true) -> Dictionary:
	var t := {"tradeId": 1, "instrument": "SILK-SPARK", "price": 10100, "qty": 3, "ts": 1}
	if with_side:
		t["aggressorSide"] = side
	return t


func test_buy_and_sell_pass() -> void:
	var out := MarketStream.valid_trades([_trade("BUY"), _trade("SELL")])
	assert_eq(out.size(), 2)
	assert_eq(out[0]["aggressorSide"], "BUY")
	assert_eq(out[1]["aggressorSide"], "SELL")


func test_trade_without_side_is_dropped() -> void:
	assert_eq(MarketStream.valid_trades([_trade(null, false)]).size(), 0)


func test_trade_with_other_side_is_dropped() -> void:
	for side: Variant in [null, "", "buy", "HOLD", 1, ["BUY"]]:
		assert_eq(MarketStream.valid_trades([_trade(side)]).size(), 0, str(side))


func test_bad_side_drops_only_that_trade() -> void:
	var out := MarketStream.valid_trades([_trade("SELL"), _trade("SIDEWAYS"), _trade(null, false), _trade("BUY")])
	assert_eq(out.size(), 2)
	assert_eq(out[0]["aggressorSide"], "SELL")
	assert_eq(out[1]["aggressorSide"], "BUY")


func test_message_with_only_bad_sides_emits_nothing() -> void:
	watch_signals(MarketStream)
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.trades","data":'
		+ '[{"tradeId":1,"instrument":"SILK-SPARK","price":10100,"qty":3,"ts":1}]}'))
	assert_signal_not_emitted(MarketStream, "trades_received")
