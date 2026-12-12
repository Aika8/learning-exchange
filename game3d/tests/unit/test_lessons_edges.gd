## The small sums behind the lessons at their edges: zero rates, deflation, an empty Ladder, a crossed book.
extends GutTest


func test_debt_with_no_periods_or_no_rate_is_the_principal() -> void:
	assert_eq(Lessons.debt_after(100000, 2400, 12, 0), 100000, "no periods: the principal back")
	assert_eq(Lessons.debt_after(100000, 0, 12, 36), 100000, "no rate: the principal back")


func test_compound_edges() -> void:
	assert_eq(Lessons.compound(100000, 1400, 0), 100000, "no years: the principal back")
	var big := 1 << 40
	var v := Lessons.compound(big, 1400, 10)
	assert_eq(v, 4076132941600, "2^40 for 10 years at 14%, each year rounded down: no overflow")
	assert_gt(v, big * 3)


func test_years_to_double_edges() -> void:
	assert_eq(Lessons.years_to_double_x10(0), 0, "no rate never doubles: 0")
	assert_eq(Lessons.years_to_double_x10(-500), 0, "a negative rate never doubles: 0")
	assert_eq(Lessons.years_to_double_x10(1), 72000, "1 bp: 7200.0 years")
	assert_eq(Lessons.years_to_double_x10(7200), 10, "72%: 1.0 year")


func test_fog_edges() -> void:
	assert_eq(Lessons.after_fog(10000000, 0, 5), 10000000, "no inflation: the coins buy the same")
	var deflation := Lessons.after_fog(10000000, -500, 5)
	assert_eq(deflation, 12923551, "−5% a year for 5 years: the coins buy more")
	assert_gt(deflation, 10000000)
	assert_eq(Lessons.after_fog(10000000, -10000, 1), -1, "prices fall to nothing: no finite answer")
	assert_eq(Lessons.after_fog(10000000, -12000, 3), -1)
	assert_eq(Lessons.after_fog(10000000, -10000, 0), 10000000, "no years pass: still today's coins")


func test_real_rate_can_be_negative() -> void:
	assert_eq(Lessons.real_rate_bps(500, 1100), -600)
	assert_eq(Lessons.real_rate_bps(-200, 300), -500)


func test_walk_book_with_no_levels() -> void:
	var r := Lessons.walk_book([], 10)
	assert_eq(r, {"filled": 0, "notional": 0, "worst": 0, "at_best": 0, "cost": 0})


func test_walk_book_zero_and_negative_qty_fill_nothing() -> void:
	var levels := [[100, 5], [99, 5]]
	var zero := {"filled": 0, "notional": 0, "worst": 0, "at_best": 0, "cost": 0}
	assert_eq(Lessons.walk_book(levels, 0), zero)
	assert_eq(Lessons.walk_book(levels, -3), zero, "a negative qty is treated as 0")


func test_walk_book_past_the_whole_ladder() -> void:
	var levels := [[100, 5], [99, 5], [95, 2]]
	var r := Lessons.walk_book(levels, 50)
	assert_eq(r["filled"], 12, "only what the Ladder holds")
	assert_lt(r["filled"], 50)
	assert_eq(r["worst"], 95, "the last level")
	assert_eq(r["notional"], 500 + 495 + 190)
	assert_eq(r["at_best"], 1200)
	assert_eq(r["cost"], 15)


func test_spread_edges() -> void:
	assert_eq(Lessons.spread(0, 101), {"abs": 0, "bps": 0}, "no bid: no spread")
	assert_eq(Lessons.spread(100, 0), {"abs": 0, "bps": 0}, "no ask: no spread")
	assert_eq(Lessons.spread(100, 100), {"abs": 0, "bps": 0}, "bid = ask: zero")


func test_crossed_book_spread_is_negative() -> void:
	# DECISIONS.md, LE-219: a crossed book (bid > ask) reports the negative spread as it is.
	assert_eq(Lessons.spread(102, 100), {"abs": -2, "bps": -198})
