extends GutTest
## AUTO-20261213-1: the order form reads price and quantity the way the Ladder writes them.


func _draft(price: String, qty: String, locale := "") -> OrderDraft:
	var d := OrderDraft.new()
	d.price_text = price
	d.qty_text = qty
	d.price_scale = 2
	d.qty_scale = 0
	d.locale = locale
	return d


func test_en_grouped_price_is_valid() -> void:
	var d := _draft("1,234.50", "1", "en")
	assert_eq(d.price_minor(), 123450)
	assert_true(d.is_valid())


func test_en_grouped_qty() -> void:
	assert_eq(_draft("1", "1,000", "en").qty(), 1000)


func test_ru_price_with_and_without_space() -> void:
	assert_eq(_draft("1 234,50", "1", "ru").price_minor(), 123450)
	assert_eq(_draft("1234,50", "1", "ru").price_minor(), 123450)
	assert_true(_draft("1234,50", "1", "ru").is_valid())


func test_no_locale_reads_as_before() -> void:
	var d := _draft("1,234.50", "1")
	assert_eq(d.locale, "", "the default stays empty for game3d and old callers")
	assert_eq(d.price_minor(), -1)
	assert_eq(d.invalid_reason(), "price")
	assert_eq(_draft("1234,5", "1").price_minor(), 123450, "no locale: a comma is still the decimal point")


func test_en_comma_is_never_the_decimal_point() -> void:
	assert_eq(_draft("1,5", "1", "en").price_minor(), -1)


func test_ladder_prefill_parses_in_its_own_locale() -> void:
	for loc: String in ["ru", "en"]:
		var text := Money.format(123450, 2, loc).replace(" ", "")
		var d := _draft(text, "1", loc)
		assert_eq(d.price_minor(), 123450, "%s: %s" % [loc, text])
		assert_true(d.is_valid(), loc)
