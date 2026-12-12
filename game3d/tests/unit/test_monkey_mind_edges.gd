## ADR-0036: edge cases of MonkeyMind, the ship monkey's pure model — the same seed gives the same monkey, odd rigs
## (no perches, one perch, a perch index out of range), a zero step and a huge step, and ashore she settles near
## the captain once he stops. Nothing here looks at how she is drawn.
extends GutTest

const STEP := 1.0 / 60.0


func _rig() -> Array[Vector3]:
	var perches: Array[Vector3] = [
		Vector3(0, 1, -2), Vector3(0, 3, -1), Vector3(0.5, 5, 0), Vector3(-0.5, 4, 1.5), Vector3(0, 2, 2.5)]
	return perches


func _trace(seed_value: int, steps: int) -> Array:
	var mind := MonkeyMind.new(seed_value)
	var perches := _rig()
	mind.position = perches[0]
	var out: Array = []
	for i in steps:
		mind.aboard(STEP, perches)
		out.append([mind.position, mind.pose, mind.perch, mind.yaw, mind.running])
	return out


func _assert_finite(mind: MonkeyMind, why: String) -> void:
	assert_false(is_nan(mind.yaw) or is_inf(mind.yaw), why + ": yaw is a number")
	for k in 3:
		assert_false(is_nan(mind.position[k]) or is_inf(mind.position[k]), why + ": position is a number")


func test_same_seed_same_steps_same_monkey() -> void:
	var a := _trace(11, 2000)
	var b := _trace(11, 2000)
	assert_eq(a.size(), 2000)
	assert_eq(a, b, "the same seed fed the same steps: the same positions, poses and perches")


func test_different_seed_differs() -> void:
	assert_ne(_trace(11, 2000), _trace(12, 2000), "another seed: another monkey")


func test_no_perches_changes_nothing() -> void:
	var mind := MonkeyMind.new(4)
	mind.position = Vector3(1, 2, 3)
	mind.yaw = 0.5
	mind.perch = 3
	var empty: Array[Vector3] = []
	for i in 600:
		mind.aboard(STEP, empty)
	assert_eq(mind.position, Vector3(1, 2, 3))
	assert_eq(mind.yaw, 0.5)
	assert_eq(mind.perch, 3)
	assert_eq(mind.pose, "sit")
	assert_false(mind.running)


func test_one_perch_she_sits_there_and_never_runs() -> void:
	var mind := MonkeyMind.new(9)
	var one: Array[Vector3] = [Vector3(0, 4, 0)]
	mind.position = one[0]
	for i in 60 * 60:
		mind.aboard(STEP, one)
		assert_false(mind.running, "one perch: nowhere to run")
		assert_eq(mind.perch, 0)
		assert_eq(mind.position, one[0])
		assert_true(mind.pose in ["sit", "scope"])


func test_zero_delta_moves_nothing() -> void:
	var perches := _rig()
	var mind := MonkeyMind.new(2)
	mind.position = Vector3(3, 0, 0)  # off the rig: she would run
	for i in 100:
		mind.aboard(0.0, perches)
	assert_eq(mind.position, Vector3(3, 0, 0), "aboard, a zero step moves nothing")
	var sitting := MonkeyMind.new(2)
	sitting.position = perches[2]
	sitting.perch = 2
	for i in 1000:  # far past her 2 s wait, had a zero step counted as some time
		sitting.aboard(0.0, perches)
	assert_eq(sitting.position, perches[2])
	assert_eq(sitting.perch, 2, "time does not pass, so she does not move on")
	var ashore := MonkeyMind.new()
	ashore.position = Vector3(10, 0.5, 0)  # far from the captain and above the ground
	for i in 100:
		ashore.ashore(0.0, Vector3.ZERO, 0.0)
	assert_eq(ashore.position, Vector3(10, 0.5, 0), "ashore, a zero step moves nothing")


func test_a_huge_step_ends_on_a_perch_not_past_it() -> void:
	var perches := _rig()
	var mind := MonkeyMind.new(6)
	mind.position = Vector3(2, 0, 5)
	for i in 20:
		mind.aboard(60.0, perches)
		var nearest := INF
		for p in perches:
			nearest = minf(nearest, mind.position.distance_to(p))
		assert_lt(nearest, 0.03, "after a 60 s step she is on a perch, step %d" % i)
		_assert_finite(mind, "huge step")


func test_perch_out_of_range_is_clamped() -> void:
	var perches := _rig()
	var high := MonkeyMind.new()
	high.perch = perches.size() * 20 - 2  # a wrap-around would land on size - 2, the clamp on size - 1
	high.aboard(STEP, perches)
	assert_eq(high.perch, perches.size() - 1)
	var low := MonkeyMind.new()
	low.perch = -3  # a wrap-around would land on size - 3, the clamp on 0
	low.aboard(STEP, perches)
	assert_eq(low.perch, 0)
	var one: Array[Vector3] = [Vector3(0, 4, 0)]
	var single := MonkeyMind.new()
	single.perch = 7
	single.aboard(STEP, one)
	assert_eq(single.perch, 0)


func test_ashore_she_settles_near_him_within_ten_seconds_of_his_stop() -> void:
	for start: Vector3 in [Vector3.ZERO, Vector3(-8, 0, 3), Vector3(0, 2, -6)]:
		var mind := MonkeyMind.new()
		mind.position = start
		var captain := Vector3(1, 0, 0)
		for i in 60 * 5:  # he walks 3 m a second for five seconds, turning a little
			captain += Vector3(3.0 * STEP, 0, 0.5 * STEP)
			mind.ashore(STEP, captain, PI / 2)
		for i in 60 * 10:
			mind.ashore(STEP, captain, PI / 2)
		# She sits down once nearer than NEAR and gets up only past FAR, so when he stops she may be anywhere in
		# between (she sat while he was still within FAR): below FAR, and beside him rather than under his feet.
		var away := Vector2(mind.position.x - captain.x, mind.position.z - captain.z).length()
		assert_false(mind.running, "from %s: he stands, so she sits" % start)
		assert_lt(away, MonkeyMind.FAR, "from %s: not far from him" % start)
		assert_gt(away, 0.4, "from %s: not under his feet" % start)
		assert_almost_eq(mind.position.y, captain.y, 0.05, "from %s: down on his level" % start)


func test_yaw_and_position_never_nan() -> void:
	var mind := MonkeyMind.new(1)
	var same: Array[Vector3] = [Vector3.ZERO, Vector3.ZERO, Vector3(0, 1, 0)]  # two perches on one spot, one straight up
	for i in 60 * 30:
		mind.aboard(STEP, same)
		_assert_finite(mind, "aboard on odd perches")
	var ashore := MonkeyMind.new(1)
	for heading: float in [0.0, -PI, 1e6, -1e6, TAU * 3.0]:
		for i in 120:
			ashore.ashore(STEP, ashore.position, heading)  # the captain stands right on her
			_assert_finite(ashore, "ashore, heading %s" % heading)
		ashore.ashore(STEP, Vector3(0, 5, 0), heading)  # straight above her
		_assert_finite(ashore, "captain above")
		ashore.ashore(1000.0, Vector3(50, 0, 50), heading)
		_assert_finite(ashore, "huge step ashore")
