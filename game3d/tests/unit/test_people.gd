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
		assert_gt(float(a.get_meta("speed", 0.0)), 0.5, clip + " knows the pace it was animated at")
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


## In step with the ground: the foot that is lower (the one carrying the body) goes back under the body about as
## fast as the ground goes by — at the clips' own paces, between them (the blend) and beyond the run (sped up).
## This is the measure the clips' paces were baked with (tools/people/bake_clips.gd), taken on the posed skeleton;
## it does not find the moments of contact, so it bounds the slide of a whole step, not of each frame.
func test_walking_keeps_step_with_the_ground() -> void:
	for speed: float in [0.99, Villager.PACE, 3.43, Mover.WALK, Mover.RUN]:
		var made := _captain()
		var p: Node3D = made[0]
		var w: Actor = made[1]
		var sk: Skeleton3D = made[2]
		var dt := 1.0 / 120.0
		for i in 360:
			w.step(dt, speed)
		var last := [_world(p, sk, "foot_l"), _world(p, sk, "foot_r")]
		var back := 0.0
		var frames := 0
		var lift := 0.0
		for i in 600:
			w.step(dt, speed)
			var now := [_world(p, sk, "foot_l"), _world(p, sk, "foot_r")]
			var low := 0 if (now[0] as Vector3).y < (now[1] as Vector3).y else 1
			var went := (last[low] as Vector3).z - (now[low] as Vector3).z  # he faces +z: a carrying foot goes towards −z
			if went > 0.0:
				back += went
				frames += 1
			lift = maxf(lift, absf((now[0] as Vector3).y - (now[1] as Vector3).y))
			last = now
		var foot_speed := back / maxf(1.0, frames) / dt
		gut.p("%.2f m/s: the carrying foot goes back at %.2f m/s" % [speed, foot_speed])
		assert_gt(lift, 0.08, "%.1f m/s: the feet are lifted" % speed)
		assert_almost_eq(foot_speed, speed, 0.3 * speed, "%.1f m/s: the carrying foot keeps step with the ground" % speed)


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
