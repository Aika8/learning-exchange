extends GutTest
## LE-231: Money.parse reads what Money.format writes, in both languages.


func test_parse_reads_format_in_ru_and_en() -> void:
	for loc: String in ["ru", "en"]:
		for scale: int in [0, 2, 4]:
			for minor: int in [1, 99, 100, 10050, 1234567, 1000000000000000]:
				var text := Money.format(minor, scale, loc)
				assert_eq(Money.parse(text, scale, loc), minor, "%s scale %d: %s" % [loc, scale, text])


func test_en_comma_is_a_group_separator() -> void:
	assert_eq(Money.parse("12,345.67", 2, "en"), 1234567)
	assert_eq(Money.parse("1,234.5", 2, "en"), 123450)
	assert_eq(Money.parse("1234.5", 2, "en"), 123450, "groups are optional")
	assert_eq(Money.parse("1,5", 2, "en"), -1, "a comma is never the decimal point in en")
	assert_eq(Money.parse("1,23,456", 0, "en"), -1, "misplaced groups")
	assert_eq(Money.parse("1234,567", 0, "en"), -1, "a group of more than three digits before a comma")
	assert_eq(Money.parse(",123", 0, "en"), -1)
	assert_eq(Money.parse("1,234,", 0, "en"), -1)


func test_ru_and_default_unchanged() -> void:
	for loc: String in ["ru", ""]:
		assert_eq(Money.parse("100,50", 2, loc), 10050)
		assert_eq(Money.parse("100.5", 2, loc), 10050)
		assert_eq(Money.parse("1 000", 0, loc), 1000)
	assert_eq(Money.parse("1,5", 2), 150, "no locale: a comma is still the decimal point")
