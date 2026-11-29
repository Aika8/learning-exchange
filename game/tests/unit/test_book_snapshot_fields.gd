extends GutTest

# A malformed `ts` or `lastPrice` in a book snapshot is treated as absent, not as an error (AUTO-20261128-13).


func _snap(extra: Dictionary) -> Dictionary:
	var d := {"instrument": "SILK-SPARK", "bids": [], "asks": []}
	d.merge(extra, true)
	return d


func test_null_ts_falls_back_to_zero() -> void:
	var m := BookModel.from_snapshot(_snap({"ts": null, "lastPrice": 10180}))
	assert_eq(m.ts, 0)
	assert_eq(m.last_price, 10180, "a valid lastPrice still counts")


func test_dictionary_last_price_is_no_trades() -> void:
	var m := BookModel.from_snapshot(_snap({"lastPrice": {}, "ts": 7}))
	assert_eq(m.last_price, -1)
	assert_eq(m.ts, 7, "a valid ts still counts")


func test_string_last_price_is_no_trades() -> void:
	var m := BookModel.from_snapshot(_snap({"lastPrice": "x", "ts": 3.0}))
	assert_eq(m.last_price, -1)
	assert_eq(m.ts, 3)


func test_string_ts_falls_back_to_zero() -> void:
	assert_eq(BookModel.from_snapshot(_snap({"ts": "soon"})).ts, 0)


func test_json_float_numbers_become_ints() -> void:
	var m := BookModel.from_snapshot(JSON.parse_string('{"bids":[],"asks":[],"lastPrice":10200,"ts":42}'))
	assert_eq(m.last_price, 10200)
	assert_eq(m.ts, 42)
