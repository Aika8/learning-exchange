extends GutTest
## Money at the limits of 64 bits (LE-230). The minus sign in formatted output is U+2212 "−".

const INT64_MIN := -9223372036854775807 - 1
const INT64_MAX := 9223372036854775807


func test_format_scale_zero_negative() -> void:
	assert_eq(Money.format(-1000, 0, "en"), "−1,000")
	assert_eq(Money.format(-7, 0, "ru"), "−7")


func test_format_scale_four() -> void:
	assert_eq(Money.format(12345678, 4, "en"), "1,234.5678")
	assert_eq(Money.format(5, 4, "ru"), "0,0005")


func test_format_zero_in_both_locales() -> void:
	assert_eq(Money.format(0, 2, "ru"), "0,00")
	assert_eq(Money.format(0, 2, "en"), "0.00")
	assert_eq(Money.format(0, 0, "en"), "0")


func test_format_two_to_the_62() -> void:
	assert_eq(Money.format(1 << 62, 2, "en"), "46,116,860,184,273,879.04")
	assert_eq(Money.format(-(1 << 62), 2, "ru"), "−46 116 860 184 273 879,04")


func test_format_int64_extremes() -> void:
	assert_eq(Money.format(INT64_MAX, 2, "en"), "92,233,720,368,547,758.07")
	assert_eq(Money.format(INT64_MIN, 2, "en"), "−92,233,720,368,547,758.08", "absi would overflow here")
	assert_eq(Money.format(INT64_MIN, 0, "ru"), "−9 223 372 036 854 775 808")


func test_parse_leading_zeros_and_bare_point() -> void:
	assert_eq(Money.parse("007.50", 2), 750)
	assert_eq(Money.parse("5.", 2), 500)
	assert_eq(Money.parse(".5", 2), 50)
	assert_eq(Money.parse(",5", 2), 50)
	assert_eq(Money.parse(".", 2), -1)
	assert_eq(Money.parse("", 2), -1)


func test_parse_group_separators() -> void:
	assert_eq(Money.parse("1 000 000", 0), 1000000)
	assert_eq(Money.parse("1 000 000", 0), 1000000, "no-break space")
	assert_eq(Money.parse("1 000,50", 2), 100050, "narrow no-break space")


func test_parse_digit_limit() -> void:
	assert_eq(Money.parse("999999999999999999", 0), 999999999999999999, "18 digits fit")
	assert_eq(Money.parse("9999999999999999.99", 2), 999999999999999999, "18 digits with the fraction")
	assert_eq(Money.parse("1000000000000000000", 0), -1, "19 digits do not")
	assert_eq(Money.parse("99999999999999999.99", 2), -1, "19 digits with the fraction")
	assert_eq(Money.parse("000999999999999999999", 0), 999999999999999999, "leading zeros do not count")


func test_parse_sign_is_rejected() -> void:
	assert_eq(Money.parse("+5", 2), -1)
	assert_eq(Money.parse("−5", 2), -1)


func test_fee_zero_inputs() -> void:
	assert_eq(Money.fee(0, 10), 0)
	assert_eq(Money.fee(27000, 0), 0)
	assert_eq(Money.fee(0, 0), 0)


func test_fee_near_the_limit_does_not_wrap() -> void:
	# Engine: Math.multiplyExact(notional, feeBps) / 10_000, feeBps < 10 000. Exact values from integer arithmetic.
	assert_eq(Money.fee(1 << 62, 10), 4611686018427387)
	assert_eq(Money.fee(461168601842738, 9999), 461122484982553)
	assert_eq(Money.fee(922429446630140, 9999), 922337203685476)
	assert_eq(Money.fee(INT64_MAX, 9999), 9222449699651090329)
