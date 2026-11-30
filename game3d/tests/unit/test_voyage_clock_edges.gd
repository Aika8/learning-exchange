## LE-044: edge cases of the voyage plan and the simulation clock.
extends GutTest

const DAY_MS := 86_400_000
const YEAR_DAYS := 365


func _plan() -> VoyagePlan:
	var p := VoyagePlan.new()
	p.entry = 10_000
	p.stop = 9_800
	p.capital = 1_000_000
	p.qty = p.max_qty()
	return p


# --- a voyage to the island the captain is on -------------------------------------------------------------------

func test_the_chart_never_offers_the_island_the_ship_lies_at() -> void:
	for here: String in Ports.ORDER:
		var chart := FlightChartPanel.new()
		add_child_autofree(chart)
		chart.offer(here)
		assert_null(chart.find_child("To_" + here, true, false), "no voyage from %s to itself" % here)
		for other: String in Ports.ORDER:
			if other != here:
				assert_not_null(chart.find_child("To_" + other, true, false), "%s → %s is offered" % [here, other])


# --- a plan across a day boundary -------------------------------------------------------------------------------

func test_a_plan_saved_at_evening_is_the_same_plan_next_morning() -> void:
	var evening := _plan()
	assert_true(evening.check().is_empty(), "the plan is approved before the day ends")
	# The save goes through JSON, which brings integers back as floats.
	var morning := VoyagePlan.from_dict(JSON.parse_string(JSON.stringify(evening.to_dict())))
	assert_eq(morning.to_dict(), evening.to_dict())
	assert_eq(morning.risk(), evening.risk())
	assert_eq(morning.max_qty(), evening.max_qty())
	assert_eq(morning.check(), evening.check())


func test_the_clock_rolls_over_midnight() -> void:
	var before_midnight := 20 * DAY_MS - 1000  # 23:59:59 of some day
	var c := SimClock.from_dict({"now": before_midnight, "paused": false, "speed": 60}, 0)
	assert_eq(SimClock.format_time(c.at(0)), "23:59:59")
	assert_eq(SimClock.format_time(c.at(1000)), "00:00:59", "one real second at ×60 is a sim minute")
	assert_gt(c.at(1000), before_midnight, "the new day is later, not earlier")
	assert_eq(c.at(1000) - before_midnight, 60_000)


# --- the ×60 clock paused and resumed ---------------------------------------------------------------------------

func test_pause_and_resume_at_x60_picks_up_where_it_stopped() -> void:
	var running := SimClock.from_dict({"now": 1_000_000, "paused": false, "speed": 60}, 0)
	var at_pause := running.at(5_000)
	assert_eq(at_pause, 1_000_000 + 300_000)
	# The server pushes the clock on every pause/speed change, with its own `now`.
	var paused := SimClock.from_dict({"now": at_pause, "paused": true, "speed": 60}, 5_000)
	assert_eq(paused.at(5_000), at_pause)
	assert_eq(paused.at(600_000), at_pause, "ten real minutes in pause add nothing")
	var resumed := SimClock.from_dict({"now": at_pause, "paused": false, "speed": 60}, 600_000)
	assert_eq(resumed.at(600_000), at_pause, "no jump at the moment of resuming")
	assert_eq(resumed.at(601_000), at_pause + 60_000)


# --- very long sessions do not drift ----------------------------------------------------------------------------

func test_a_year_at_x60_is_exactly_a_year() -> void:
	var start := 1_700_000_000_000
	var c := SimClock.from_dict({"now": start, "paused": false, "speed": 60}, 0)
	@warning_ignore("integer_division")
	var real_ms := YEAR_DAYS * DAY_MS / 60
	assert_eq(c.at(real_ms) - start, YEAR_DAYS * DAY_MS)
	assert_eq(SimClock.format_time(c.at(real_ms)), SimClock.format_time(start), "same time of day a year on")


func test_a_year_of_daily_pauses_does_not_drift() -> void:
	var start := 1_700_000_000_000
	var real := 0
	var c := SimClock.from_dict({"now": start, "paused": false, "speed": 60}, real)
	for day in YEAR_DAYS:
		@warning_ignore("integer_division")
		real += DAY_MS / 60  # one sim day of sailing
		c = SimClock.from_dict({"now": c.at(real), "paused": true, "speed": 60}, real)
		real += 3_600_000  # an hour in port with the clock paused
		c = SimClock.from_dict({"now": c.at(real), "paused": false, "speed": 60}, real)
	assert_eq(c.at(real) - start, YEAR_DAYS * DAY_MS, "365 days, not a millisecond more or less")


# --- time never goes backwards ----------------------------------------------------------------------------------

func test_time_never_goes_backwards() -> void:
	var c := SimClock.from_dict({"now": 50_000, "paused": false, "speed": 60}, 10_000)
	var last := c.at(0)
	assert_eq(last, 50_000, "a local clock before the receipt does not rewind the sim")
	for local in range(0, 200_000, 997):
		if local == 100_000 - 100_000 % 997:
			c = SimClock.from_dict({"now": c.at(local), "paused": true, "speed": 60}, local)
		if local == 150_000 - 150_000 % 997:
			c = SimClock.from_dict({"now": c.at(local), "paused": false, "speed": 7}, local)
		var t := c.at(local)
		assert_true(t >= last, "at %d: %d after %d" % [local, t, last])
		last = t
