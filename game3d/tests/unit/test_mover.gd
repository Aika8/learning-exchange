## Walking: the Mover speeds up and slows down, climbs a stair, stops at a wall; the Walker's gait keeps a planted
## foot still on the ground.
extends GutTest

const DT := 1.0 / 60.0

var _room: Node3D
var _body: CharacterBody3D


func before_each() -> void:
	_room = Node3D.new()
	add_child_autofree(_room)
	Solid.box(_room, Vector3(40, 1, 40), Vector3(0, -0.5, 0))
	_body = CharacterBody3D.new()
	Mover.capsule(_body)
	Mover.setup(_body)
	_room.add_child(_body)
	_body.position = Vector3(0, 0.02, 0)
	await wait_physics_frames(2)
	for i in 5:
		Mover.step(_body, Vector3.ZERO, DT)


func _walk(dir: Vector3, frames: int, speed: float = Mover.WALK) -> void:
	for i in frames:
		Mover.step(_body, dir, DT, speed)


func test_speeds_up_and_slows_down() -> void:
	_walk(Vector3.FORWARD, 1)
	assert_between(_body.velocity.length(), 0.1, 1.0, "the first step is not full speed")
	_walk(Vector3.FORWARD, 40)
	assert_almost_eq(_body.velocity.length(), Mover.WALK, 0.05)
	_walk(Vector3.FORWARD, 40, Mover.RUN)
	assert_almost_eq(_body.velocity.length(), Mover.RUN, 0.05)
	_walk(Vector3.ZERO, 3)
	assert_gt(_body.velocity.length(), 1.0, "does not stop dead")
	_walk(Vector3.ZERO, 30)
	assert_almost_eq(_body.velocity.length(), 0.0, 0.01)
	assert_almost_eq(_body.position.y, 0.0, 0.05, "stays on the floor")


func test_climbs_stairs_and_comes_down() -> void:
	for i in 4:  # four steps of 0.3 m
		Solid.box(_room, Vector3(4, 0.3, 4), Vector3(0, 0.15 + i * 0.3, -4.0 - i * 0.6))
	await wait_physics_frames(2)
	_walk(Vector3.FORWARD, 70)
	assert_almost_eq(_body.position.y, 1.2, 0.06, "on the top step")
	_walk(Vector3.BACK, 80)
	assert_almost_eq(_body.position.y, 0.0, 0.06, "back down, without flying off the edge")
	assert_true(_body.is_on_floor())


func test_a_wall_is_not_a_stair() -> void:
	Solid.box(_room, Vector3(6, 1.2, 1), Vector3(0, 0.6, -3.0))
	await wait_physics_frames(2)
	_walk(Vector3.FORWARD, 90)
	assert_almost_eq(_body.position.y, 0.0, 0.05, "did not climb a 1.2 m wall")
	assert_gt(_body.position.z, -2.5 - Mover.RADIUS + 0.35, "stopped at the wall")


func test_walks_up_a_slope_but_not_a_cliff() -> void:
	var ramp := Solid.box(_room, Vector3(4, 0.4, 8), Vector3(0, 1.0, -6.0))
	ramp.rotation.x = deg_to_rad(25)
	await wait_physics_frames(2)
	_walk(Vector3.FORWARD, 100)
	assert_gt(_body.position.y, 1.0, "walked up 25 degrees")


func test_a_planted_foot_does_not_slide() -> void:
	# an adult's and a child's leg, from a stroll to the captain's run: the cycle is always one the leg can reach
	for leg: float in [0.85, 0.5]:
		for speed: float in [1.4, 2.5, Mover.WALK, Mover.RUN]:
			var cycle := Walker.gait(speed, leg)
			var half := speed * cycle.y * cycle.x * 0.5  # what Walker._pose uses
			assert_lte(half, Walker.REACH * leg + 0.0001, "%.1f m/s on a %.2f m leg: the foot stays within reach" % [speed, leg])
			var a := Walker.foot_cycle(0.1 * cycle.y, cycle.y)
			var b := Walker.foot_cycle(0.6 * cycle.y, cycle.y)
			var foot_speed := (a.x - b.x) * half / (0.5 * cycle.y * cycle.x)
			assert_almost_eq(foot_speed, speed, 0.001, "on the ground the foot goes back as fast as the body goes forward")
			assert_eq(a.y, 0.0)
			assert_gte(cycle.y, Walker.MIN_STANCE, "the foot is on the ground long enough to carry the body")
	assert_eq(Walker.gait(1.4, 0.85), Vector2(Walker.period(1.4), Walker.stance(1.4)), "a stroll keeps its easy cycle")
	# a child strolls with the villagers (Villager.PACE): quicker steps on short legs, still a walk
	var child := Walker.gait(Villager.PACE, 0.585)
	assert_gt(child.y, 0.5, "a child's stroll has both feet down part of the time: it is not a run")
	assert_between(2.0 / child.x, 1.8, 3.0, "at a child's quick step, not a flutter")
	assert_lt(Walker.gait(Mover.RUN, 0.86).y, 0.5, "the captain's run has a moment in the air")
	assert_lt(2.0 / Walker.gait(Mover.RUN, 0.86).x, 5.0, "at a runner's cadence")
	assert_true(is_finite(Walker.gait(0.0, 0.85).x) and is_finite(Walker.gait(3.0, 0.0).x), "no cycle is ever endless or empty")
	assert_gt(Walker.stance(1.4), 0.5, "walking: both feet down part of the time")
	assert_lt(Walker.stance(7.0), 0.5, "running: a moment in the air")
	assert_gt(Walker.foot_cycle(0.8, 0.6).y, 0.5, "the swinging foot is lifted")
	assert_lt(Walker.period(7.0), Walker.period(1.4), "a run has a quicker cadence")


## The whole gait on a built person, not only its formula: the body moves at a steady speed and, while the leg
## carries the body (the middle of its time on the ground), the ankle stays where it was put down. At heel strike
## and push-off the straight leg cannot reach the ground point and the ankle lifts off it: the gait has no foot roll
## (measured over the whole time on the ground the ankle still drifts 4–13 cm; the middle is what this holds).
func test_the_planted_ankle_stays_put_in_the_world() -> void:
	for role: String in ["captain", "child"]:
		for speed: float in [1.5, 2.5, Mover.WALK, Mover.RUN]:
			var p := Proc.figure(Color("8a6a4a"), Color("2a3550"), role, role)
			add_child_autofree(p)
			var walker := Walker.attach(p)
			var sk: Skeleton3D = p.find_children("*", "Skeleton3D", true, false)[0]
			var foot := sk.find_bone("foot_l")
			var dt := 1.0 / 120.0
			for i in 240:  # the gait settles on the speed
				walker.step(dt, speed)
			var worst := 0.0
			var down := false
			var put := 0.0
			var z := 0.0
			for i in 480:
				walker.step(dt, speed)
				z += speed * dt
				p.position.z = z  # people face +z
				var cycle := Walker.gait(speed, walker._leg_len)
				var planted := walker._phase > 0.2 * cycle.y and walker._phase < 0.8 * cycle.y
				var at := (p.global_transform * (Solid._relative(p, sk) * sk.get_bone_global_pose(foot).origin)).z
				if planted and not down:
					put = at
				if planted:
					worst = maxf(worst, absf(at - put))
				down = planted
			assert_lt(worst, 0.03, "%s at %.1f m/s: the planted ankle slid %.3f m" % [role, speed, worst])
