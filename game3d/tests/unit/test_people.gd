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
		assert_almost_eq(slide, 0.0, 0.25, "%.2f m/s: a foot on the ground slides at %.2f m/s" % [speed, slide])
		assert_between(floor_y, -0.03, 0.06, "%.2f m/s: the feet neither sink into the ground nor hang over it" % speed)


## Step by step: from the moment a foot comes down to the moment it leaves the ground, how far it ends from where
## it landed. A median over frames can hide a foot that creeps one way and back; a stance cannot.
func test_every_step_ends_where_it_landed() -> void:
	for speed: float in [Villager.PACE, Mover.WALK, Mover.RUN]:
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
		for i in 600:
			w.step(dt, speed)
			if i > 300:
				floor_y = minf(floor_y, minf((low.call("l") as Vector3).y, (low.call("r") as Vector3).y))
		var z := 0.0
		var landed := {}  # side → where its stance began
		var worst := 0.0
		var total := 0.0
		var stances := 0
		for i in 960:
			w.step(dt, speed)
			z += speed * dt
			p.position.z = z
			for side: String in ["l", "r"]:
				var now: Vector3 = low.call(side)
				var down := now.y < floor_y + 0.02
				if down and not landed.has(side):
					landed[side] = now
				elif down:
					landed[side + "_at"] = now
				elif landed.has(side):
					if landed.has(side + "_at"):
						var moved := absf((landed[side + "_at"] as Vector3).z - (landed[side] as Vector3).z)
						worst = maxf(worst, moved)
						total += moved
						stances += 1
					landed.erase(side)
					landed.erase(side + "_at")
		assert_gt(stances, 6, "%.1f m/s: he takes steps" % speed)
		gut.p("%.1f m/s: %d steps; a foot ends %.3f m from where it landed on average, %.3f m at worst" % [speed, stances, total / maxf(1.0, stances), worst])
		assert_lt(worst, 0.07 if speed < 2.0 else 0.035, "%.1f m/s: a foot ended %.3f m from where it landed" % [speed, worst])


func test_each_gait_is_one_clip_timed_to_the_ground() -> void:
	var walk := 1.0
	var jog := 6.0
	var run := 9.5
	assert_eq(Actor.mix(0.0, walk, jog, run), Vector2(0.0, 1.0), "standing is the idle")
	assert_eq(Actor.mix(1.5, walk, jog, run), Vector2(1.0, 1.5), "a stroll is the walk clip, quicker")
	assert_eq(Actor.mix(4.2, walk, jog, run), Vector2(2.0, 4.2 / jog), "the captain's pace is the jog clip, a little slower")
	assert_eq(Actor.mix(10.0, walk, jog, run), Vector2(3.0, 10.0 / run), "faster than the run clip: the run, quicker")
	assert_eq(Actor.mix(7.0, walk, jog, run), Vector2(2.0, 7.0 / jog), "the captain's run is the jog clip, quicker")
	var between := Actor.mix(8.2, walk, jog, run)
	assert_between(between.x, 2.01, 2.99, "only in a short band are the jog and the run mixed")
	var before := 0.0
	for k in 110:  # no jump of the clips anywhere as the speed rises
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


## A turn on the spot, as he makes it to face somebody: a foot that is down stays on its spot, the feet step round.
func test_turning_on_the_spot_his_feet_step_round_and_do_not_twist() -> void:
	for half_turn: float in [PI, -1.6]:
		var made := _captain()
		var p: Node3D = made[0]
		var w: Actor = made[1]
		var sk: Skeleton3D = made[2]
		var dt := 1.0 / 60.0
		for i in 60:
			w.step(dt, 0.0)
		var floor_y := minf(_world(p, sk, "foot_l").y, _world(p, sk, "foot_r").y)
		var last := {"foot_l": _world(p, sk, "foot_l"), "foot_r": _world(p, sk, "foot_r")}
		var slid := {"foot_l": 0.0, "foot_r": 0.0}
		var lifted := {"foot_l": 0.0, "foot_r": 0.0}
		for i in 300:
			var was := p.rotation.y
			p.rotation.y = Walker.turned(was, half_turn, dt)
			w.step(dt, 0.0, angle_difference(was, p.rotation.y) / dt)
			for foot: String in last:
				var now := _world(p, sk, foot)
				var before: Vector3 = last[foot]
				if now.y < floor_y + 0.008 and before.y < floor_y + 0.008:
					slid[foot] += Vector2(now.x - before.x, now.z - before.z).length()
				lifted[foot] = maxf(lifted[foot], now.y - floor_y)
				last[foot] = now
		assert_almost_eq(angle_difference(p.rotation.y, half_turn), 0.0, 0.01)
		for foot: String in slid:
			gut.p("a turn of %.1f rad: %s slid %.3f m on the ground, lifted %.3f m" % [half_turn, foot, slid[foot], lifted[foot]])
			assert_lt(slid[foot], 0.06, "%s slid %.3f m on the ground in a turn of %.1f rad" % [foot, slid[foot], half_turn])
			assert_gt(lifted[foot], 0.03, "%s stepped round" % foot)


func test_he_leans_into_a_start_and_back_into_a_stop() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var sk: Skeleton3D = made[2]
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	var speed := 0.0
	var most := 0.0
	for i in 30:  # pushes off as Mover does: 22 m/s² up to his pace
		speed = minf(Mover.WALK, speed + Mover.ACCEL / 60.0)
		w.step(1.0 / 60.0, speed)
		most = maxf(most, w._lean)
	assert_gt(most, 0.05, "the body leans into the push-off")
	for i in 90:
		w.step(1.0 / 60.0, Mover.WALK)
	assert_almost_eq(w._lean, 0.0, 0.01, "and rides upright at a steady pace")
	var least := 0.0
	for i in 30:
		speed = maxf(0.0, speed - Mover.DECEL / 60.0)
		w.step(1.0 / 60.0, speed)
		least = minf(least, w._lean)
	assert_lt(least, -0.04, "and leans back as he brakes")
	for i in 90:
		w.step(1.0 / 60.0, 0.0)
	assert_almost_eq(w._lean, 0.0, 0.01)


func test_he_waves_and_points() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var sk: Skeleton3D = made[2]
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	var down := _world(p, sk, "hand_r")
	assert_lt(down.y, _world(p, sk, "spine_02").y, "his hand hangs by his side")
	w.wave()
	var high := 0.0
	var swing_lo := 9.0
	var swing_hi := -9.0
	for i in 80:
		w.step(1.0 / 60.0, 0.0)
		var hand := _world(p, sk, "hand_r")
		high = maxf(high, hand.y)
		if i > 30:
			swing_lo = minf(swing_lo, hand.x)
			swing_hi = maxf(swing_hi, hand.x)
	assert_gt(high, _world(p, sk, "head").y, "the hand goes up beside the head")
	assert_gt(swing_hi - swing_lo, 0.1, "and waves")
	for i in 120:
		w.step(1.0 / 60.0, 0.0)
	assert_lt(_world(p, sk, "hand_r").distance_to(down), 0.1, "then it is by his side again")
	var there := w.head_world() + Vector3(-1.5, -0.4, 4.0)  # something ahead, to his right, lower than his eyes
	w.point(there, 3.0)
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	var shoulder := _world(p, sk, "upperarm_r")
	var along := (_world(p, sk, "hand_r") - shoulder).normalized()
	assert_gt(along.dot((there - shoulder).normalized()), 0.995, "the arm points at the place, to a few degrees")
	assert_gt(_world(p, sk, "hand_r").distance_to(shoulder), 0.45, "held out straight")
	w.rest_arm()
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	assert_lt(_world(p, sk, "hand_r").distance_to(down), 0.1)


## The face moves where a face moves, on both sides: each mood shifts the lash line, the brow and the mouth on the
## person's left as on the right, a blink closes both eyes, and nothing below the neck stirs (a shape key attached
## to the wrong vertices warps a hand instead of an eyebrow).
func test_both_sides_of_the_face_move_and_nothing_else_does() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var sk: Skeleton3D = made[2]
	var face: MeshInstance3D = w._face
	var mesh := face.mesh as ArrayMesh
	var chin := (Solid._relative(p, sk) * sk.get_bone_global_rest(sk.find_bone("neck_01")).origin).y  # the foot of the neck
	var to_person := Solid._relative(p, face)
	for key: String in ["eyeBlinkLeft", "eyeBlinkRight", "browDownLeft", "browDownRight", "browOuterUpLeft", "browOuterUpRight",
			"mouthSmileLeft", "mouthSmileRight", "eyeWideLeft", "eyeWideRight", "jawOpen", "browInnerUp"]:
		var shape := -1
		for k in mesh.get_blend_shape_count():
			if str(mesh.get_blend_shape_name(k)) == key:
				shape = k
		assert_gt(shape, -1, key)
		var most := 0.0
		var on_left := 0.0
		var on_right := 0.0
		var below := 0.0
		var throat := 0.0
		for surface in mesh.get_surface_count():
			var rest: PackedVector3Array = mesh.surface_get_arrays(surface)[Mesh.ARRAY_VERTEX]
			var moved: PackedVector3Array = mesh.surface_get_blend_shape_arrays(surface)[shape][Mesh.ARRAY_VERTEX]
			for i in rest.size():
				var d := (moved[i] - rest[i]).length() * to_person.basis.get_scale().y
				if d < 0.0005:
					continue
				var at := to_person * rest[i]
				most = maxf(most, d)
				if at.y < chin - 0.12:
					below = maxf(below, d)
				elif at.y < chin:
					throat = maxf(throat, d)
				elif at.x > 0.0:
					on_left = maxf(on_left, d)  # +x is the person's left
				else:
					on_right = maxf(on_right, d)
		assert_gt(most, 0.002, key + " moves the face by millimetres")
		assert_lt(below, 0.0005, key + " moves nothing below the collar bones (%.1f mm)" % (below * 1000.0))
		assert_lt(throat, 0.006, key + " hardly moves the throat (%.1f mm)" % (throat * 1000.0))
		if key.ends_with("Left"):
			assert_gt(on_left, on_right, key + " is on his left")
		elif key.ends_with("Right"):
			assert_gt(on_right, on_left, key + " is on his right")
		else:
			assert_almost_eq(on_left, on_right, 0.35 * maxf(on_left, on_right), key + " moves both sides alike")


## The face is painted: one small picture on the front of the head, in the sheet's colours, with the brows, the
## lid lines, the nose and the mouth in it; everything else on him is flat colour.
func test_his_face_is_painted_and_nothing_else_is() -> void:
	var made := _captain()
	var pictures: Array[Texture2D] = []
	for mi: MeshInstance3D in (made[0] as Node3D).find_children("*", "MeshInstance3D", true, false):
		for s in mi.mesh.get_surface_count():
			var m := mi.mesh.surface_get_material(s) as BaseMaterial3D
			if m.albedo_texture != null:
				pictures.append(m.albedo_texture)
				assert_string_contains(str(m.resource_name) + str(mi.name), "face", "only the face has a picture")
	assert_eq(pictures.size(), 1, "one painted face")
	var img := pictures[0].get_image()
	if img.is_compressed():
		img.decompress()
	assert_lte(img.get_width(), 1024)
	var skin := 0
	var dark := 0
	var brown := 0
	for y in range(0, img.get_height(), 4):
		for x in range(0, img.get_width(), 4):
			var c := img.get_pixel(x, y)
			if c.v < 0.25:
				dark += 1  # the pen: lids, nostril
			elif c.r > 0.2 and c.r < 0.55 and c.g < 0.4 and c.b < 0.3:
				brown += 1  # the brows
			elif c.r > 0.85 and c.g > 0.6:
				skin += 1
	assert_gt(skin, 40000, "mostly the sheet's skin")
	assert_gt(brown, 300, "with eyebrows drawn on it")
	assert_gt(dark, 60, "and the pen's lines")


## A blink closes the eyes he has: with the lids shut, the skin over each eye lies in front of the eyeball (his eyes
## are grown for the comic's look; an eyeball that stands proud of the shut lid would stare through a blink).
func test_a_blink_closes_over_the_eyeballs() -> void:
	var made := _captain()
	var p: Node3D = made[0]
	var w: Actor = made[1]
	var face: MeshInstance3D = w._face
	var mesh := face.mesh as ArrayMesh
	var balls: MeshInstance3D = null
	for mi: MeshInstance3D in p.find_children("*", "MeshInstance3D", true, false):
		if "eyes" in str(mi.name):
			balls = mi
	assert_not_null(balls, "he has eyes")
	var box := Solid._relative(p, balls) * balls.get_aabb()
	var front := box.end.z  # he faces +z
	var to_person := Solid._relative(p, face)
	for side: Array in [["eyeBlinkLeft", 1.0], ["eyeBlinkRight", -1.0]]:
		var shape := -1
		for k in mesh.get_blend_shape_count():
			if str(mesh.get_blend_shape_name(k)) == side[0]:
				shape = k
		var eye_x := float(side[1]) * (box.size.x * 0.5 - box.size.z * 0.5)  # the middle of that eyeball
		var depths: Array[float] = []
		for surface in mesh.get_surface_count():
			var rest: PackedVector3Array = mesh.surface_get_arrays(surface)[Mesh.ARRAY_VERTEX]
			var shut: PackedVector3Array = mesh.surface_get_blend_shape_arrays(surface)[shape][Mesh.ARRAY_VERTEX]
			for i in rest.size():
				var a := to_person * rest[i]
				var b := to_person * shut[i]
				if a.distance_to(b) > 0.004 and absf(b.x - eye_x) < box.size.z * 0.3 and absf(b.y - box.get_center().y) < box.size.y * 0.3:
					depths.append(b.z)
		assert_gt(depths.size(), 3, "%s moves the lid over the middle of the eye" % side[0])
		depths.sort()
		var lid: float = depths[depths.size() / 2] if not depths.is_empty() else -9.0
		gut.p("%s: the shut lid lies %.1f mm in front of the eyeball" % [side[0], (lid - front) * 1000.0])
		assert_gt(lid, front - 0.0005, "%s: the eyeball stands %.1f mm in front of the shut lid" % [side[0], (front - lid) * 1000.0])


func test_a_blink_shuts_surprised_eyes_too() -> void:
	var made := _captain()
	var w: Actor = made[1]
	w.emote("surprised")
	for i in 90:
		w.step(1.0 / 60.0, 0.0)
	assert_gt(w.face_value("eyeWideLeft"), 1.0, "surprised: the eyes are wide")
	var least := 9.0
	var shut := 0.0
	for i in 600:
		w.step(1.0 / 60.0, 0.0)
		if w.face_value("eyeBlinkLeft") > 0.9:
			least = minf(least, w.face_value("eyeWideLeft"))
			shut = maxf(shut, w.face_value("eyeBlinkRight"))
	assert_gt(shut, 0.9, "he blinks while surprised")
	assert_lt(least, 0.35, "and the blink lets go of the wide eyes while the lids are down")
	for i in 60:
		w.step(1.0 / 60.0, 0.0)
	assert_gt(w.face_value("eyeWideLeft"), 0.8, "then they are wide again")
