extends GutTest

# Edge cases of the book model, the order draft and money formatting (LE-042).

const ONE_SIDED := """{"instrument":"SILK-SPARK","bids":[{"price":10180,"qty":8,"orders":1}],"asks":[],
"lastPrice":null,"ts":1}"""


func _book() -> BookModel:
	return BookModel.from_snapshot(JSON.parse_string(ONE_SIDED))


func _draft(side: String, type: String, price: String, qty: String, available: int) -> OrderDraft:
	var d := OrderDraft.new()
	d.side = side
	d.type = type
	d.price_text = price
	d.qty_text = qty
	d.available = available
	return d


func test_spread_with_one_side_empty() -> void:
	var b := _book()
	assert_eq(b.best_ask(), -1)
	assert_eq(b.spread(), -1, "no asks: no spread")
	assert_eq(b.last_price, -1)
	var only_asks := BookModel.from_snapshot({"bids": [], "asks": [{"price": 10200, "qty": 1, "orders": 1}]})
	assert_eq(only_asks.best_bid(), -1)
	assert_eq(only_asks.spread(), -1, "no bids: no spread")
	var empty := BookModel.from_snapshot({})
	assert_eq(empty.spread(), -1)
	assert_eq(empty.asks_top_down(5), [])
	assert_eq(empty.max_qty(5), 1, "depth bars never divide by zero")


func test_level_update_to_zero_removes_the_level() -> void:
	var b := _book()
	b.apply_level("BUY", 10180, 0)
	assert_true(b.bids.is_empty())
	assert_eq(b.best_bid(), -1)
	b.apply_level("SELL", 10300, 0)
	assert_true(b.asks.is_empty(), "removing a level that is not there changes nothing")


func test_level_update_keeps_sides_sorted() -> void:
	var b := _book()
	b.apply_level("BUY", 10190, 2)
	b.apply_level("BUY", 10170, 3)
	b.apply_level("SELL", 10210, 4)
	b.apply_level("SELL", 10200, 5)
	b.apply_level("BUY", 10180, 6)
	assert_eq(b.bids.map(func(l: Dictionary) -> int: return l["price"]), [10190, 10180, 10170])
	assert_eq(b.bids[1]["qty"], 6, "an existing level is replaced, not duplicated")
	assert_eq(b.asks.map(func(l: Dictionary) -> int: return l["price"]), [10200, 10210])
	assert_eq(b.spread(), 10)
	b.apply_level("SELL", 10200, 0)
	assert_eq(b.best_ask(), 10210)


func test_sell_above_base_balance_is_invalid_with_reason() -> void:
	var d := _draft("SELL", "LIMIT", "102.00", "6", 5)
	assert_false(d.is_valid())
	assert_eq(d.invalid_reason(), "balance")
	assert_true(d.to_request().is_empty())
	assert_eq(d.notional(), -1)
	d.qty_text = "5"
	assert_eq(d.invalid_reason(), "", "exactly the balance is allowed")


func test_buy_above_quote_balance_counts_the_fee() -> void:
	var d := _draft("BUY", "LIMIT", "100.00", "3", 30000)
	assert_eq(d.invalid_reason(), "")
	d.fee_bps = 10  # 30 000 × 10 / 10 000 = 30 on top
	assert_eq(d.invalid_reason(), "balance")
	d.available = 30030
	assert_eq(d.invalid_reason(), "")


func test_other_reasons_and_unknown_balance() -> void:
	assert_eq(_draft("BUY", "LIMIT", "100", "0", 5).invalid_reason(), "qty")
	assert_eq(_draft("BUY", "LIMIT", "", "1", 5).invalid_reason(), "price")
	assert_eq(_draft("SELL", "LIMIT", "1", "999", -1).invalid_reason(), "", "unknown balance: no check")
	assert_eq(_draft("BUY", "MARKET", "", "999", 0).invalid_reason(), "", "a market buy's cost is unknown before matching")
	assert_eq(_draft("SELL", "MARKET", "", "2", 1).invalid_reason(), "balance")


# Expected strings copied from clients/web/src/money.test.ts, plus 0 and a large value by the same rule.
func test_money_format_matches_web_client() -> void:
	assert_eq(Money.format(1234567, 2, "en"), "12,345.67")
	assert_eq(Money.format(5, 2, "en"), "0.05")
	assert_eq(Money.format(-10050, 2, "en"), "−100.50")
	assert_eq(Money.format(1000, 0, "en"), "1,000")
	assert_eq(Money.format(0, 2, "en"), "0.00")
	assert_eq(Money.format(0, 0, "en"), "0")
	assert_eq(Money.format(-5, 2, "en"), "−0.05")
	assert_eq(Money.format(900719925474099, 2, "en"), "9,007,199,254,740.99", "largest safe integer in JS / 10")
	assert_eq(Money.format(9007199254740991, 0, "en"), "9,007,199,254,740,991")
