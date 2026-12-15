## People look at each other: `Walker.look` turns the head to a point as far as a neck goes, never the feet; turning
## on the spot steps instead of twisting the planted feet. On people built in code, as the game shows them.
extends GutTest


func _person(role: String = "sailor") -> Array:
	var p := Proc.figure(Color("8a6a4a"), Color("2a3550"), role, role)
	add_child_autofree(p)
	var w := Walker.attach(p)
	var sk: Skeleton3D = p.find_children("*", "Skeleton3D", true, false)[0]
	return [p, w, sk]


## Which way the face points in the world, flat: the head bone's turn carried over from its rest.
func _facing(p: Node3D, sk: Skeleton3D) -> Vector3:
	var head := sk.find_bone("head")
	var turn := sk.get_bone_global_pose(head).basis.orthonormalized() * sk.get_bone_global_rest(head).basis.orthonormalized().inverse()
	return (p.global_transform * Solid._relative(p, sk)).basis.orthonormalized() * (turn * Vector3.BACK)  # people face +z


func _settle(w: Walker, turning: float = 0.0) -> void:
	for i in 120:
		w.step(1.0 / 60.0, 0.0, turning)


func test_the_head_turns_to_a_point_at_the_side_and_the_feet_stay() -> void:
	var made := _person()
	var p: Node3D = made[0]
	var w: Walker = made[1]
	var sk: Skeleton3D = made[2]
	_settle(w)
	var foot := sk.get_bone_global_pose(sk.find_bone("foot_l")).origin
	assert_gt(_facing(p, sk).dot(Vector3.BACK), 0.98, "looks ahead to begin with")
	var at := w.head_world() + Vector3(2.0, 0.0, 2.0)  # 45 degrees to one side, at eye height
	w.look(at)
	_settle(w)
	var want := (at - w.head_world()).normalized()
	assert_gt(_facing(p, sk).dot(want), 0.97, "the face points at the point")
	assert_lt(sk.get_bone_global_pose(sk.find_bone("foot_l")).origin.distance_to(foot), 0.02, "the feet did not move")
	w.look(null)
	_settle(w)
	assert_gt(_facing(p, sk).dot(Vector3.BACK), 0.98, "and ahead again when there is nothing to look at")


func test_the_head_looks_up_and_down_a_little() -> void:
	var made := _person()
	var w: Walker = made[1]
	_settle(w)
	w.look(w.head_world() + Vector3(0, -0.6, 1.5))  # a child's face
	_settle(w)
	assert_lt(_facing(made[0], made[2]).y, -0.2, "looks down at somebody short")


func test_a_neck_has_limits() -> void:
	var made := _person()
	var p: Node3D = made[0]
	var w: Walker = made[1]
	var sk: Skeleton3D = made[2]
	_settle(w)
	w.look(w.head_world() + Vector3(3.0, 0.0, -0.6))  # well to the side and a little behind
	_settle(w)
	var f := _facing(p, sk)
	assert_gt(f.x, 0.5, "turns that way")
	assert_almost_eq(atan2(f.x, f.z), Walker.GAZE_YAW, 0.08, "as far as a neck goes, no further")
	w.look(w.head_world() + Vector3(0.2, 0.0, -3.0))  # right behind the back
	_settle(w)
	assert_gt(_facing(p, sk).dot(Vector3.BACK), 0.98, "nobody twists the head round to look behind")


func test_the_look_is_eased_not_snapped() -> void:
	var made := _person()
	var w: Walker = made[1]
	_settle(w)
	w.look(w.head_world() + Vector3(2.0, 0.0, 2.0))
	w.step(1.0 / 60.0, 0.0)
	var f := _facing(made[0], made[2])
	assert_between(atan2(f.x, f.z), 0.005, 0.2, "one frame turns the head a little, not all the way")


func test_every_role_built_in_code_can_look() -> void:
	for role: String in ["captain", "mara", "child", "noir_broker", "oil_merchant", "deco_aviator", "pyr_host", "crypto_trader"]:
		var made := _person(role)
		var w: Walker = made[1]
		_settle(w)
		w.look(w.head_world() + Vector3(2.0, 0.0, 2.0))
		_settle(w)
		assert_gt(_facing(made[0], made[2]).x, 0.5, role + " turns the head")


## A turn on the spot, as a stroller makes it to face the captain: while a foot is on the ground it stays where it
## is in the world (the body turns over it), and the feet come round one at a time in steps.
func test_turning_on_the_spot_steps_round_and_never_twists_a_planted_foot() -> void:
	for half_turn: float in [PI, PI / 2, -2.0, 0.3]:
		var made := _person()
		var p: Node3D = made[0]
		var w: Walker = made[1]
		var sk: Skeleton3D = made[2]
		_settle(w)
		var to_world := func(bone: String) -> Vector3:
			return p.global_transform * (Solid._relative(p, sk) * sk.get_bone_global_pose(sk.find_bone(bone)).origin)
		var floor_y: float = (to_world.call("foot_l") as Vector3).y
		var slid := {"foot_l": 0.0, "foot_r": 0.0}
		var lifted := {"foot_l": 0.0, "foot_r": 0.0}
		var last := {"foot_l": to_world.call("foot_l"), "foot_r": to_world.call("foot_r")}
		var behind := 0.0
		var dt := 1.0 / 60.0
		for i in 300:
			var was := p.rotation.y
			p.rotation.y = Walker.turned(was, half_turn, dt)
			w.step(dt, 0.0, angle_difference(was, p.rotation.y) / dt)
			for foot: String in slid:
				var at: Vector3 = to_world.call(foot)
				if at.y - floor_y < 0.003 and (last[foot] as Vector3).y - floor_y < 0.003:
					slid[foot] += Vector2(at.x - (last[foot] as Vector3).x, at.z - (last[foot] as Vector3).z).length()
				lifted[foot] = maxf(lifted[foot], at.y - floor_y)
				last[foot] = at
			behind = maxf(behind, maxf(absf(w._lag["l"]), absf(w._lag["r"])))
		assert_almost_eq(angle_difference(p.rotation.y, half_turn), 0.0, 0.01, "the body has turned %.1f rad" % half_turn)
		for foot: String in slid:
			assert_lt(slid[foot], 0.02, "%s slid %.3f m on the ground in a turn of %.1f rad" % [foot, slid[foot], half_turn])
			assert_gt(lifted[foot], 0.03, "%s stepped round" % foot)
		assert_lt(behind, 1.0, "no foot is left more than a good twist of the hip behind")
		assert_almost_eq(w._lag["l"], 0.0, 0.001, "both feet end under the body")
		assert_almost_eq(w._lag["r"], 0.0, 0.001)
		var rest_l: Vector3 = Solid._relative(p, sk) * sk.get_bone_global_rest(sk.find_bone("foot_l")).origin
		assert_lt(Vector2(rest_l.x, rest_l.z).distance_to(Vector2((p.global_transform.affine_inverse() * (last["foot_l"] as Vector3)).x, (p.global_transform.affine_inverse() * (last["foot_l"] as Vector3)).z)), 0.02, "where a standing person's foot is")


func test_walking_leaves_no_foot_behind() -> void:
	var made := _person()
	var w: Walker = made[1]
	_settle(w)
	for i in 30:
		w.step(1.0 / 60.0, 0.0, 2.0)
	for i in 60:
		w.step(1.0 / 60.0, Villager.PACE, 2.0)  # walks off, still turning: the gait places the feet now
	assert_almost_eq(w._lag["l"], 0.0, 0.01)
	assert_almost_eq(w._lag["r"], 0.0, 0.01)
