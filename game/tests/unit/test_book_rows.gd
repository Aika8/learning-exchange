extends GutTest

# BookModel.rows: the Ladder's rows as data (asks padded on top, bids padded below, share = qty / max).


func _book(bids: Array, asks: Array) -> BookModel:
	var m := BookModel.new()
	for l: Array in bids:
		m.bids.append({"price": l[0], "qty": l[1], "orders": 1})
	for l: Array in asks:
		m.asks.append({"price": l[0], "qty": l[1], "orders": 2})
	return m


func _prices(rows: Array) -> Array:
	var out := []
	for r: Dictionary in rows:
		out.append(r.get("price", 0))
	return out


func test_three_asks_padded_on_top_highest_first() -> void:
	var rows := _book([], [[10200, 9], [10203, 4], [10206, 12]]).rows(10)
	var asks: Array = rows["asks"]
	assert_eq(asks.size(), 10)
	for i in 7:
		assert_eq(asks[i], {}, "slot %d is empty" % i)
	assert_eq(_prices(asks.slice(7)), [10206, 10203, 10200], "best ask last, next to the spread")
	assert_eq(asks[9]["orders"], 2)


func test_bids_best_first_lowest_last_then_empty() -> void:
	var rows := _book([[10180, 8], [10176, 5], [10170, 1]], []).rows(10)
	var bids: Array = rows["bids"]
	assert_eq(bids.size(), 10)
	assert_eq(_prices(bids.slice(0, 3)), [10180, 10176, 10170])
	for i in range(3, 10):
		assert_eq(bids[i], {}, "slot %d is empty" % i)


func test_empty_book_gives_only_empty_rows() -> void:
	var rows := BookModel.new().rows(10)
	assert_eq(rows["asks"].size(), 10)
	assert_eq(rows["bids"].size(), 10)
	for r: Dictionary in rows["asks"] + rows["bids"]:
		assert_eq(r, {})


func test_more_levels_than_depth_keeps_only_the_best() -> void:
	var b := _book([[105, 1], [104, 1], [103, 1], [102, 1], [101, 1]], [[106, 1], [107, 1], [108, 1], [109, 1], [110, 1]])
	var rows := b.rows(3)
	assert_eq(_prices(rows["asks"]), [108, 107, 106])
	assert_eq(_prices(rows["bids"]), [105, 104, 103])


func test_largest_level_has_full_share_others_less() -> void:
	var rows := _book([[100, 5], [99, 20]], [[101, 10]]).rows(4)
	var bids: Array = rows["bids"]
	var asks: Array = rows["asks"]
	assert_eq(bids[1]["share"], 1.0, "the largest level, on either side, fills the bar")
	assert_almost_eq(float(bids[0]["share"]), 0.25, 0.0001)
	assert_almost_eq(float(asks[3]["share"]), 0.5, 0.0001)
	assert_typeof(bids[0]["share"], TYPE_FLOAT)


func test_largest_counts_only_shown_levels() -> void:
	var rows := _book([[100, 4], [99, 2], [98, 100]], []).rows(2)
	assert_eq(rows["bids"][0]["share"], 1.0)
	assert_almost_eq(float(rows["bids"][1]["share"]), 0.5, 0.0001)


func test_zero_quantities_do_not_divide_by_zero() -> void:
	var rows := _book([[100, 0], [99, 0]], []).rows(5)
	assert_eq(rows["bids"][0]["share"], 0.0)
	assert_eq(rows["bids"][1]["share"], 0.0)
	assert_eq(rows["asks"].size(), 5)
