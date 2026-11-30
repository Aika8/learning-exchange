extends GutTest
## AUTO-20261128-14: price × qty (and the fee on it) must not wrap int64 in the 2D order form.


func _draft(side: String, price: String, qty: String, fee_bps: int = 0) -> OrderDraft:
	var d := OrderDraft.new()
	d.side = side
	d.type = "LIMIT"
	d.price_text = price
	d.qty_text = qty
	d.fee_bps = fee_bps
	return d


func test_huge_notional_is_invalid() -> void:
	var d := _draft("BUY", "99999999.99", "999999999999999999")
	assert_eq(d.invalid_reason(), "too_large")
	assert_eq(d.notional(), -1, "no notional, so no fee preview")
	assert_true(d.to_request().is_empty())


func test_huge_notional_is_invalid_for_sell_too() -> void:
	assert_eq(_draft("SELL", "99999999.99", "999999999999999999").invalid_reason(), "too_large")


func test_huge_notional_does_not_pass_balance_check() -> void:
	var d := _draft("BUY", "99999999.99", "999999999999999999")
	d.available = 1000
	assert_false(d.is_valid())


func test_notional_at_the_limit_is_valid() -> void:
	# 922 × 10003657306783921 = 9223372036854775162, 645 below int64 max: price 9.22 × that qty fits.
	var d := _draft("BUY", "9.22", "10003657306783921")
	assert_eq(d.invalid_reason(), "")
	assert_eq(d.notional(), 9223372036854775162)


func test_fee_that_would_overflow_is_invalid() -> void:
	# The notional fits, but notional × fee_bps does not (the engine's Math.multiplyExact).
	assert_eq(_draft("BUY", "9.22", "10003657306783921", 25).invalid_reason(), "too_large")


func test_notional_plus_fee_that_would_overflow_is_invalid() -> void:
	# notional × 1 fits, but notional + fee leaves int64 (the engine's Math.addExact).
	assert_eq(_draft("BUY", "9.22", "10003657306783921", 1).invalid_reason(), "too_large")


func test_big_but_fitting_order_keeps_its_fee() -> void:
	var d := _draft("BUY", "1000.00", "1000000000", 25)
	assert_eq(d.invalid_reason(), "")
	assert_eq(d.notional(), 100000000000000)
	assert_eq(Money.fee(d.notional(), 25), 250000000000)


func test_fee_does_not_wrap_near_the_limit() -> void:
	# Old formula: 9223372036854775806 × 25 wraps to a negative number.
	assert_eq(Money.fee(9223372036854775806, 25), 23058430092136939)
	assert_eq(Money.fee(12345, 25), 30, "same rounding down as before")
