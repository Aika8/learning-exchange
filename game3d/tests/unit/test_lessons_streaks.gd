## Field guide A13: streaks happen to coins — a run of losses is ordinary noise.
extends GutTest


func test_three_flips_run_of_two_by_hand() -> void:
	# LLW, LLL, WLL of the 8 sequences: 3 / 8 = 37.5%.
	assert_eq(Lessons.streak_chance_bps(3, 2), 3750)


func test_small_values_by_hand() -> void:
	assert_eq(Lessons.streak_chance_bps(1, 1), 5000, "one toss, one loss: half")
	assert_eq(Lessons.streak_chance_bps(4, 4), 625, "LLLL is 1 of 16")
	assert_eq(Lessons.streak_chance_bps(2, 1), 7500, "any loss in two tosses: 3 of 4")


func test_twenty_flips_four_losses_in_a_row_is_about_half() -> void:
	# 501239 of 1048576 sequences = 47.80…%
	assert_eq(Lessons.streak_chance_bps(20, 4), 4780)


func test_edges() -> void:
	assert_eq(Lessons.streak_chance_bps(10, 11), 0, "a run longer than the tosses never happens")
	assert_eq(Lessons.streak_chance_bps(10, 0), 10000, "a run of zero is always there")
	assert_eq(Lessons.streak_chance_bps(0, 0), 10000)
	assert_eq(Lessons.streak_chance_bps(0, 1), 0)
	assert_eq(Lessons.streak_chance_bps(10, 10), 9, "1 of 1024 = 9.76 bps, rounded down")


func test_no_overflow_at_49_and_60_flips() -> void:
	# 462141494460815 / 2^49 = 82.09…%; × 10000 first would still fit at 49, not above.
	assert_eq(Lessons.streak_chance_bps(49, 4), 8209)
	assert_eq(Lessons.streak_chance_bps(49, 10), 199)
	# 1015330883447120871 / 2^60 = 88.06…%: here part × 10000 would overflow int64.
	assert_eq(Lessons.streak_chance_bps(60, 4), 8806)
	assert_eq(Lessons.streak_chance_bps(60, 20), 0, "about 0.02 bps rounds down to 0")


func test_longer_series_hold_longer_runs() -> void:
	assert_gt(Lessons.streak_chance_bps(40, 4), Lessons.streak_chance_bps(20, 4))
	assert_lt(Lessons.streak_chance_bps(20, 5), Lessons.streak_chance_bps(20, 4))


func test_longest_run() -> void:
	assert_eq(Lessons.longest_run([]), 0)
	assert_eq(Lessons.longest_run([100, 50]), 0, "no losses")
	assert_eq(Lessons.longest_run([-1, -2, 5, -3, -4, -5, 0, -6]), 3)
	assert_eq(Lessons.longest_run([-1, 0, -1]), 1, "a zero is not a loss and breaks the run")
	assert_eq(Lessons.longest_run([-10, -10, -10, -10]), 4)
