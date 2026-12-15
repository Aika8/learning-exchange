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


func test_turning_on_the_spot_lifts_the_feet() -> void:
	var made := _person()
	var w: Walker = made[1]
	var sk: Skeleton3D = made[2]
	_settle(w)
	var foot := sk.find_bone("foot_l")
	var ground := sk.get_bone_global_pose(foot).origin.y
	var highest := 0.0
	for i in 90:
		w.step(1.0 / 60.0, 0.0, 2.0)
		highest = maxf(highest, sk.get_bone_global_pose(foot).origin.y - ground)
	assert_gt(highest, 0.02, "the foot is lifted while the body turns")
	_settle(w)
	assert_almost_eq(sk.get_bone_global_pose(foot).origin.y, ground, 0.01, "and stands again when the turn is over")
