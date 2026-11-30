extends GutTest

# Edge cases of the stream and REST parsing (LE-041): bad input is classified or dropped, never crashes.

const BIG := 5000000000  # > 2^31: minor units are 64-bit (int64 in api/openapi.yaml)


func test_malformed_json_is_unknown() -> void:
	for text: String in ["", "{", "[1,2", "null", "42", "[]", '{"data":{}}', '{"channel":7,"data":{}}']:
		var m := MarketStream.parse_message(text)
		assert_eq(m["kind"], "unknown", text)
		assert_null(m["data"], text)


func test_unknown_message_type_is_unknown_and_ignored() -> void:
	var m := MarketStream.parse_message('{"channel":"weather.today","data":{"wind":3}}')
	assert_eq(m["kind"], "unknown")
	watch_signals(MarketStream)
	MarketStream.dispatch(m)
	MarketStream.dispatch({})
	assert_signal_not_emitted(MarketStream, "book_received")
	assert_signal_not_emitted(MarketStream, "trades_received")
	assert_signal_not_emitted(MarketStream, "account_changed")


func test_book_snapshot_with_an_empty_side() -> void:
	var m := MarketStream.parse_message('{"channel":"market.SILK-SPARK.book","data":{"instrument":"SILK-SPARK",'
		+ '"bids":[],"asks":[{"price":10200,"qty":9,"orders":1}],"lastPrice":null,"ts":1}}')
	assert_eq(m["kind"], "book")
	var b := BookModel.from_snapshot(m["data"])
	assert_eq(b.bids.size(), 0)
	assert_eq(b.best_bid(), -1)
	assert_eq(b.best_ask(), 10200)
	assert_eq(b.spread(), -1)
	assert_eq(b.last_price, -1)


func test_book_message_without_snapshot_is_dropped() -> void:
	watch_signals(MarketStream)
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.book","data":null}'))
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.book"}'))
	assert_signal_not_emitted(MarketStream, "book_received")


func test_account_message_without_reasons_is_dropped() -> void:
	watch_signals(MarketStream)
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"account.acc-x","data":"oops"}'))
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"account.acc-x","data":{}}'))
	assert_signal_not_emitted(MarketStream, "account_changed")
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"account.acc-x","data":{"reasons":["TRADE"]}}'))
	assert_signal_emitted_with_parameters(MarketStream, "account_changed", [["TRADE"]])


func test_trade_with_zero_qty_or_negative_price_is_rejected() -> void:
	var raw: Variant = JSON.parse_string('[{"tradeId":1,"price":10200,"qty":0,"aggressorSide":"BUY","ts":1},'
		+ '{"tradeId":2,"price":-5,"qty":3,"aggressorSide":"SELL","ts":2},'
		+ '{"tradeId":3,"price":0,"qty":3,"aggressorSide":"SELL","ts":3},'
		+ '{"tradeId":4,"price":"10200","qty":3,"aggressorSide":"BUY","ts":4},'
		+ '"not a trade",'
		+ '{"tradeId":5,"price":10201,"qty":2,"aggressorSide":"BUY","ts":5}]')
	var ok := MarketStream.valid_trades(raw)
	assert_eq(ok.size(), 1)
	assert_eq(ok[0]["tradeId"], 5)
	assert_typeof(ok[0]["price"], TYPE_INT)


func test_trades_message_of_only_bad_trades_emits_nothing() -> void:
	watch_signals(MarketStream)
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.trades",'
		+ '"data":[{"tradeId":1,"price":10200,"qty":0,"aggressorSide":"BUY","ts":1}]}'))
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.trades","data":{"x":1}}'))
	assert_signal_not_emitted(MarketStream, "trades_received")


func test_trades_are_passed_on_with_int_fields() -> void:
	watch_signals(MarketStream)
	MarketStream.dispatch(MarketStream.parse_message('{"channel":"market.SILK-SPARK.trades",'
		+ '"data":[{"tradeId":9,"instrument":"SILK-SPARK","price":10200,"qty":4,"aggressorSide":"SELL","ts":1794679214553}]}'))
	assert_signal_emit_count(MarketStream, "trades_received", 1)
	var trades: Array = get_signal_parameters(MarketStream, "trades_received")[0]
	assert_eq(trades.size(), 1)
	assert_typeof(trades[0]["qty"], TYPE_INT)
	assert_eq(trades[0]["ts"], 1794679214553)


func test_numbers_bigger_than_2_pow_31_stay_exact() -> void:
	var b := BookModel.from_snapshot(JSON.parse_string('{"instrument":"X","bids":[{"price":%d,"qty":%d,"orders":1}],'
		% [BIG, BIG + 1] + '"asks":[{"price":%d,"qty":1,"orders":1}],"lastPrice":%d,"ts":0}' % [BIG + 7, BIG + 3]))
	assert_eq(b.best_bid(), BIG)
	assert_eq(b.bids[0]["qty"], BIG + 1)
	assert_eq(b.spread(), 7)
	assert_eq(b.last_price, BIG + 3)
	var t := MarketStream.valid_trades(JSON.parse_string('[{"tradeId":%d,"price":%d,"qty":%d,"aggressorSide":"BUY","ts":1}]'
		% [BIG, BIG + 11, BIG + 13]))
	assert_eq(t.size(), 1)
	assert_eq(t[0]["tradeId"], BIG)
	assert_eq(t[0]["price"], BIG + 11)
	assert_eq(t[0]["qty"], BIG + 13)


func test_rest_edges() -> void:
	var junk := ExchangeApi.parse_response(HTTPRequest.RESULT_SUCCESS, 500, "<html>oops</html>")
	assert_false(junk["ok"])
	assert_eq(junk["code"], "BAD_REQUEST")
	assert_null(junk["data"])
	assert_eq(ExchangeApi.parse_response(HTTPRequest.RESULT_SUCCESS, 400, '["x"]')["code"], "BAD_REQUEST")
	var empty := ExchangeApi.parse_response(HTTPRequest.RESULT_SUCCESS, 204, "")
	assert_true(empty["ok"])
	assert_null(empty["data"])
	var big := ExchangeApi.parse_response(HTTPRequest.RESULT_SUCCESS, 200, '{"balance":%d}' % BIG)
	assert_eq(int(big["data"]["balance"]), BIG)
