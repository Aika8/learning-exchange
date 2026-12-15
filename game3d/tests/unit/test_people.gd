## The modelled people (People, Actor): a role with a model is that model only when asked for (`--rigged`) until
## ADR-0048 is accepted; the model is what the game needs of a person; clips move it in step with the ground; it
## looks, talks, gestures and shows the comic's moods on its face. On the real files in `people/`.
extends GutTest


func before_each() -> void:
	People.forced = 1


func after_each() -> void:
	People.forced = -1


func _captain() -> Array:
	var p := Proc.figure(Color("2f5d8a"), Color("8a5a3c"), "sailor", "captain")
	add_child_autofree(p)
	return [p, Walker.attach(p), p.find_children("*", "Skeleton3D", true, false)[0]]


func _world(p: Node3D, sk: Skeleton3D, bone: String) -> Vector3:
	return p.global_transform * (Solid._relative(p, sk) * sk.get_bone_global_pose(sk.find_bone(bone)).origin)


func test_without_the_switch_everybody_is_the_figure_built_in_code() -> void:
	People.forced = -1
	assert_false(People.on(), "off by default until Aika has chosen (ADR-0048)")
	var p := Proc.figure(Color("2f5d8a"), Color("8a5a3c"), "sailor", "captain")
	add_child_autofree(p)
	assert_false(p.has_meta("rigged"))
	assert_false(Walker.attach(p) is Actor)
	People.forced = 1
	assert_false(People.has("no_such_role"), "a role without a model stays the figure built in code")


func test_the_captain_is_a_model_the_game_can_use_as_a_person() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var sk: Skeleton3D = made[2]
	assert_eq(str(p.get_meta("rigged")), "captain")
	assert_true(made[1] is Actor, "moved by clips")
	for bone: String in ["pelvis", "head", "spine_02", "neck_01", "thigh_l", "calf_l", "foot_l", "hand_l", "index_01_l", "thumb_03_r"]:
		assert_gt(sk.find_bone(bone), -1, "has the bone " + bone)
	var box := AABB()
	var tris := 0
	for mi: MeshInstance3D in p.find_children("*", "MeshInstance3D", true, false):
		var b := Solid._relative(p, mi) * mi.get_aabb()
		box = b if box.size == Vector3.ZERO else box.merge(b)
		for s in mi.mesh.get_surface_count():
			tris += mi.mesh.surface_get_array_index_len(s) / 3
			var m := mi.mesh.surface_get_material(s) as BaseMaterial3D
			assert_ne(m.transparency, BaseMaterial3D.TRANSPARENCY_ALPHA, "%s: nothing blended, or the island's ink pass paints over it" % mi.name)
	assert_between(box.size.y, 1.7, 2.0, "a grown man with a hat on")
	assert_almost_eq(box.position.y, 0.0, 0.03, "his feet are at his origin")
	assert_lt(maxf(box.size.x, box.size.z) * 0.5, 0.75, "inside the column the island's wind redraws (0.75 m)")
	assert_lt(tris, 40000, "within the budget of a person")
	assert_gt(_world(p, sk, "head").y, _world(p, sk, "pelvis").y + 0.5)
	var toes := _world(p, sk, "ball_l") - _world(p, sk, "foot_l")
	assert_gt(toes.z, 0.05, "he faces +z, as every person in the game")


func test_the_captain_wears_only_the_colours_of_his_sheet() -> void:
	var roles: Dictionary = JSON.parse_string(FileAccess.get_file_as_string("res://tools/people/roles.json"))
	var allowed := {}
	for c: String in (roles["captain"]["colours"] as Dictionary).values():
		allowed[Color(c).to_html(false)] = true
	var made := _captain()
	for mi: MeshInstance3D in (made[0] as Node3D).find_children("*", "MeshInstance3D", true, false):
		for s in mi.mesh.get_surface_count():
			var m := mi.mesh.surface_get_material(s) as BaseMaterial3D
			if m.albedo_texture == null:
				assert_true(allowed.has(m.albedo_color.to_html(false)), "%s paints #%s, not a colour of tools/people/roles.json" % [mi.name, m.albedo_color.to_html(false)])


func test_the_clips_the_game_plays_are_there() -> void:
	for clip: String in ["idle", "walk", "jog", "run", "talk", "nod", "no", "interact", "pick_up", "sit_down", "sit", "stand_up", "walk_carry"]:
		assert_true(Actor.CLIPS.has_animation(clip), clip)
	for clip: String in ["walk", "jog", "run"]:
		var a := Actor.CLIPS.get_animation(clip)
		assert_gt(float(a.get_meta("speed", 0.0)), 0.9, clip + " knows the pace it was animated at")
		assert_eq(a.loop_mode, Animation.LOOP_LINEAR, clip + " loops")
	assert_lt(float(Actor.CLIPS.get_animation("walk").get_meta("speed")), float(Actor.CLIPS.get_animation("jog").get_meta("speed")))
	assert_eq(Actor.CLIPS.get_animation("nod").loop_mode, Animation.LOOP_NONE)


func test_standing_he_breathes_but_his_feet_stay() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var sk: Skeleton3D = made[2]
	for i in 30:
		w.step(1.0 / 60.0, 0.0)
	var foot := _world(p, sk, "foot_l")
	var hand := _world(p, sk, "hand_l")
	var moved := 0.0
	var drift := 0.0
	for i in 120:
		w.step(1.0 / 60.0, 0.0)
		moved = maxf(moved, _world(p, sk, "hand_l").distance_to(hand))
		drift = maxf(drift, _world(p, sk, "foot_l").distance_to(foot))
	assert_gt(moved, 0.003, "the idle is alive")
	assert_lt(drift, 0.03, "but he stands where he stands")
	assert_lt(_world(p, sk, "hand_l").y, _world(p, sk, "spine_02").y, "arms down, not held out as at rest")


## In step with the ground, measured where it shows: the body is moved over the ground at its speed, and while a
## foot is down (its lowest point, ankle or ball, within 3 cm of the lowest it ever gets) that point's speed over
## the ground should be nothing. The paces of the game: a stroller, the walk clip's own, the captain's walk and run.
func test_a_foot_on_the_ground_stays_on_its_spot() -> void:
	for speed: float in [0.98, Villager.PACE, Mover.WALK, Mover.RUN]:
		var made := _captain()
		var p: Node3D = made[0]
		var w: Actor = made[1]
		var sk: Skeleton3D = made[2]
		var dt := 1.0 / 120.0
		var low := func(side: String) -> Vector3:
			var ankle := _world(p, sk, "foot_" + side)
			var ball := _world(p, sk, "ball_" + side)
			return ankle if ankle.y < ball.y else ball
		var floor_y := 9.0
		for i in 600:  # settles on the speed; then the lowest a foot gets is where the ground is
			w.step(dt, speed)
			if i > 300:
				floor_y = minf(floor_y, minf((low.call("l") as Vector3).y, (low.call("r") as Vector3).y))
		var z := 0.0
		var last := {"l": low.call("l"), "r": low.call("r")}
		var over_ground: Array[float] = []
		for i in 720:
			w.step(dt, speed)
			z += speed * dt
			p.position.z = z
			for side: String in last:
				var now: Vector3 = low.call(side)
				var was: Vector3 = last[side]
				if now.y < floor_y + 0.03 and was.y < floor_y + 0.03:
					over_ground.append((now.z - was.z) / dt)
				last[side] = now
		over_ground.sort()
		assert_gt(over_ground.size(), 40, "%.2f m/s: the feet come down" % speed)
		var slide: float = over_ground[over_ground.size() / 2] if not over_ground.is_empty() else 99.0
		gut.p("%.2f m/s: a foot on the ground moves over it at %.2f m/s (median of %d frames); the lowest a foot gets: %.3f m" % [speed, slide, over_ground.size(), floor_y])
		assert_almost_eq(slide, 0.0, 0.2 * speed + 0.1, "%.2f m/s: a foot on the ground slides at %.2f m/s" % [speed, slide])
		assert_between(floor_y, -0.03, 0.06, "%.2f m/s: the feet neither sink into the ground nor hang over it" % speed)


func test_each_gait_is_one_clip_timed_to_the_ground() -> void:
	var walk := 1.0
	var jog := 5.5
	var run := 8.4
	assert_eq(Actor.mix(0.0, walk, jog, run), Vector2(0.0, 1.0), "standing is the idle")
	assert_eq(Actor.mix(1.5, walk, jog, run), Vector2(1.0, 1.5), "a stroll is the walk clip, quicker")
	assert_eq(Actor.mix(4.2, walk, jog, run), Vector2(2.0, 4.2 / jog), "the captain's pace is the jog clip, a little slower")
	assert_eq(Actor.mix(9.0, walk, jog, run), Vector2(3.0, 9.0 / run), "faster than the run clip: the run, quicker")
	assert_eq(Actor.mix(7.0, walk, jog, run), Vector2(2.0, 7.0 / jog), "the captain's run is the jog clip, quicker")
	var between := Actor.mix(7.5, walk, jog, run)
	assert_between(between.x, 2.01, 2.99, "only in a short band are the jog and the run mixed")
	var before := 0.0
	for k in 90:  # no jump of the clips anywhere as the speed rises
		var g := Actor.mix(k * 0.1, walk, jog, run)
		assert_between(g.y, 0.5, 2.3, "%.1f m/s plays at a rate a body can move at" % (k * 0.1))
		assert_gte(g.x, before, "the gait only goes up with the speed")
		before = g.x


func test_he_looks_at_somebody_and_ahead_again() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var sk: Skeleton3D = made[2]
	var facing := func() -> Vector3:
		var head := sk.find_bone("head")
		return (p.global_transform * Solid._relative(p, sk)).basis.orthonormalized() * (sk.get_bone_global_pose(head).basis.orthonormalized() * sk.get_bone_global_rest(head).basis.orthonormalized().inverse() * Vector3.BACK)
	for i in 90:
		w.step(1.0 / 60.0, 0.0)
	var ahead: Vector3 = facing.call()
	w.look(w.head_world() + Vector3(2.0, 0.0, 2.0))
	for i in 120:
		w.step(1.0 / 60.0, 0.0)
	var turned: Vector3 = facing.call()
	assert_gt(turned.x - ahead.x, 0.4, "the head turned to that side")
	w.look(null)
	for i in 120:
		w.step(1.0 / 60.0, 0.0)
	assert_lt(absf((facing.call() as Vector3).x - ahead.x), 0.15, "and back")


func test_his_face_shows_the_comics_moods_and_blinks() -> void:
	var made := _captain()
	var w: Actor = made[1]
	for mood: String in ComicFaces.EMOTIONS:
		assert_true(Actor.MOODS.has(mood), "the comic's mood '%s' has a face" % mood)
	w.emote("surprised")
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	assert_gt(w.face_value("eyeWideLeft"), 0.8)
	assert_gt(w.face_value("jawOpen"), 0.2)
	w.emote("angry")
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	assert_lt(w.face_value("eyeWideLeft"), 0.1, "one mood leaves as the next comes")
	assert_gt(w.face_value("browDownLeft"), 0.8)
	w.emote("neutral")
	var shut := 0.0
	for i in 600:
		w.step(1.0 / 60.0, 0.0)
		shut = maxf(shut, w.face_value("eyeBlinkLeft"))
	assert_gt(shut, 0.8, "he blinks")
	assert_lt(w.face_value("browDownLeft"), 0.05)


func test_talking_moves_the_hands_and_a_gesture_plays_once() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var sk: Skeleton3D = made[2]
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	var quiet := _world(p, sk, "hand_r")
	var feet := _world(p, sk, "foot_r")
	w.talk(true)
	var reach := 0.0
	for i in 180:
		w.step(1.0 / 60.0, 0.0)
		reach = maxf(reach, _world(p, sk, "hand_r").distance_to(quiet))
	assert_gt(reach, 0.1, "the hands talk")
	assert_lt(_world(p, sk, "foot_r").distance_to(feet), 0.05, "the legs stand: only the upper body talks")
	w.talk(false)
	assert_true(w.gesture("nod"))
	assert_false(w.gesture("no_such_clip"))
	for i in 400:
		w.step(1.0 / 60.0, 0.0)
	assert_lt(_world(p, sk, "hand_r").distance_to(quiet), 0.08, "after the gesture he stands as before")
