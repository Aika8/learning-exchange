## The comic panels rendered in the engine (ADR-0045): `godot --path game3d --resolution 1920x1080 --always-on-top --
## --comic=res://art/comic [--only=<talk>] [--panel=<talk>/<page>-<n>] [--island=<id>]` (`make comic-panels`).
## For each panel of data/talks.json: the talk's island built as in play, the strollers, keepers and the captain
## taken away, the panel's cast built again in their costumes where the speaker stands, a camera by the panel's shot
## (ComicShot), the comic post-effect over the island's technique, and — for a close-up of somebody with an expression
## sheet — Aika's drawn face cut-out laid over the place. Writes <dir>/<talk>/<page>-<panel>.jpg (no text in it) and
## where each mouth is to <dir>/tails.json, which ComicPage reads for the balloons' tails. Needs a visible window.
## Not used in normal play.
class_name ComicRender
extends RefCounted

const SCENE := "res://scenes/harbour.tscn"
const POST := "res://shaders/comic_panel.gdshader"
## The node that stands where a talk happens, when it is not a stroller (harbour.gd names them).
const KEEPERS := {"mara_first": "Mara", "olva_consensus": "Olva", "olva_last": "Olva", "olva_wait": "Olva",
	"chronicler_day": "Chronicler", "keeper_first": "PostKeeper", "crypto_miner": "Miner"}
const PEOPLE_NAMES := ["Mara", "Olva", "Chronicler", "PostKeeper", "Miner"]
const SAMPLE := {"eps": "1,25", "revenue": "48 000,00", "season": "3", "consensus": "1,10"}  ## words in the slots, as audit --talk
## A painted card or oval fades into the place at its edges instead of standing in a box.
const FEATHER := "shader_type canvas_item;
void fragment() {
	vec4 c = texture(TEXTURE, UV);
	vec2 d = (UV - vec2(0.5, 0.46)) * vec2(2.0, 1.85);
	float edge = 1.0 - smoothstep(0.62, 1.0, length(d));
	COLOR = vec4(c.rgb, c.a * edge * smoothstep(0.0, 0.06, 1.0 - UV.y + 0.06));
}"
static var _feather_shader: Shader


static func _feather() -> Shader:
	if _feather_shader == null:
		_feather_shader = Shader.new()
		_feather_shader.code = FEATHER
	return _feather_shader


## Where the drawn faces of a panel stand (frame pixels), so that no balloon covers a face: the balloons are laid out
## as the page lays them (ComicFrame.setup) in every language the talk is shown in; a face a balloon reaches first
## steps down a little (at most DROP of the frame), then is drawn smaller, its lower edge where it was (not below
## SHRINK). What still touches is printed.
const DROP := 0.1
const SHRINK := 0.65
static func _place_faces(page: ComicPage, panel: Dictionary, cast: Dictionary, who: Array, face_of: Dictionary, first: String, shot: String, frame: Vector2) -> Dictionary:
	var drop := {}
	var scale := {}
	var places := {}
	for attempt in 8:
		places.clear()
		var tails := {}
		for i in who.size():
			var w: String = who[i]
			if not face_of.has(w):
				continue
			var face := str(cast[w].get("face", ""))
			var at := ComicShot.cutout_rect(frame, who.size(), i, ComicFaces.aspect(face), w == first or first.is_empty(), shot, ComicFaces.kind(face))
			at.position.y += float(drop.get(w, 0.0))
			var k := float(scale.get(w, 1.0))
			at = Rect2(Vector2(at.get_center().x - at.size.x * k * 0.5, at.end.y - at.size.y * k), at.size * k)
			places[w] = at
			tails[w] = ComicShot.share(Vector2(at.get_center().x, at.position.y + at.size.y * ComicFaces.mouth(face)), frame)
		var p := panel.duplicate()
		p["tail"] = tails
		var balloons := _balloons(page, p, cast, frame)
		var moved := false
		for w: String in places:
			var face := str(cast[w].get("face", ""))
			var at: Rect2 = places[w]
			var head := ComicShot.face_box(at, ComicFaces.mouth(face))
			var low := ComicShot.balloons_over(balloons, head)
			if low <= head.position.y:
				continue
			var need := low - head.position.y + 4.0
			var may := frame.y * DROP - float(drop.get(w, 0.0))
			if may > 1.0:
				drop[w] = float(drop.get(w, 0.0)) + minf(need, may)
				moved = true
			elif float(scale.get(w, 1.0)) > SHRINK + 0.001:
				var k := float(scale.get(w, 1.0))
				scale[w] = maxf(SHRINK, k * (at.end.y - low - 4.0) / maxf(at.end.y - at.position.y, 1.0))
				moved = true
			elif attempt > 0:
				print("comic: WARNING %s: a balloon still touches %s" % [page.id, w])
		if not moved:
			break
	return places


## The balloon rects of a panel as the page lays them, in every language it can be shown in (frame pixels).
static func _balloons(page: ComicPage, panel: Dictionary, cast: Dictionary, frame: Vector2) -> Array[Rect2]:
	var out: Array[Rect2] = []
	var langs := ["ru", "en"] if page.speak.is_empty() else [Locale.current()]
	var was := Locale.current()
	for lang: String in langs:
		TranslationServer.set_locale(lang)
		var f := ComicFrame.new()
		f.size = frame
		f.setup(page, panel, cast, {}, 0, [], ImageTexture.new())
		for b: Dictionary in f.balloons:
			out.append(b["rect"])
		if not f.caption.is_empty():
			out.append(Rect2(0, 0, frame.x, 12.0 + f._text_size(f.caption, frame.x - 60).y + 2 * ComicFrame.PAD.y + 10))
		f.free()
	TranslationServer.set_locale(was)
	return out


static func run(tree: SceneTree) -> void:
	var dir := Session.arg("comic")
	if dir == "1" or dir.is_empty():
		dir = "res://art/comic"
	var data := ComicScript.read()
	var only := Session.arg("only").split(",", false)  # one talk or several, comma-separated
	var one := Session.arg("panel")  # talk/page-panel, counted from 1
	var by_island: Dictionary = {}
	for id: String in data.talks:
		if not only.is_empty() and not id in only:
			continue
		if not one.is_empty() and not one.begins_with(id + "/"):
			continue
		var island: String = ComicShot.ISLAND.get(str(data.talks[id].get("backdrop", "")), "harbour")
		if not Session.arg("island").is_empty() and island != Session.arg("island"):
			continue
		if not by_island.has(island):
			by_island[island] = []
		(by_island[island] as Array).append(id)
	var tails_file := dir.path_join("tails.json")
	var tails: Dictionary = {}
	if FileAccess.file_exists(tails_file):
		var old: Variant = JSON.parse_string(FileAccess.get_file_as_string(tails_file))
		if old is Dictionary:
			tails = old
	var written := 0
	var failed: Array[String] = []
	for island: String in by_island:
		Game.island = island
		Game.attuned = island
		tree.change_scene_to_file(SCENE)
		await Session.wait(3.0)
		var scene := tree.current_scene as Node3D
		var anchors := _clear(scene)
		await scene.get_tree().physics_frame
		await scene.get_tree().physics_frame
		for id: String in by_island[island]:
			var talk: Dictionary = data.talks[id]
			var anchor: Dictionary = anchors.get(id, {})
			if anchor.is_empty():
				failed.append("%s: nobody stands where it happens" % id)
				continue
			var page := ComicPage.new()  # not shown: it words the balloons, to keep them off the faces
			page.script_data = data
			page.id = id
			page.speak = data.tongue(id)
			page._vars = SAMPLE
			var pages: Array = talk["pages"]
			for p in pages.size():
				var panels: Array = pages[p]["panels"]
				var n := mini(panels.size(), 4)
				for i in n:
					var key := ComicShot.key(id, p, i)
					if not one.is_empty() and one != key:
						continue
					var r: Dictionary = await _panel(scene, page, data.cast, panels[i], n, i, anchor, island)
					if r.is_empty():
						failed.append(key + ": no clear camera")
						continue
					var file := dir.path_join(key + ".jpg")
					DirAccess.make_dir_recursive_absolute(ProjectSettings.globalize_path(file.get_base_dir()))
					(r["image"] as Image).save_jpg(ProjectSettings.globalize_path(file), 0.88)
					tails[key] = r["tails"]
					written += 1
					print("comic: ", key, " ", panels[i].get("shot", "two"), " → ", file)
			page.free()
	var keys := tails.keys()
	keys.sort()
	var sorted := {}
	for k: String in keys:
		sorted[k] = tails[k]
	var f := FileAccess.open(ProjectSettings.globalize_path(tails_file), FileAccess.WRITE)
	f.store_string(JSON.stringify(sorted, "\t", false) + "\n")
	f.close()
	print("comic: %d panels written; %d not: %s" % [written, failed.size(), "; ".join(failed)])
	tree.quit()


## Takes away everybody the island put there and returns where each talk happens: talk id → {pos, facing}.
static func _clear(scene: Node3D) -> Dictionary:
	var anchors := {}
	scene.set_process(false)  # the place stands still: no prompts, no strollers' lists, no captain to follow
	scene.set_physics_process(false)
	scene.set_process_input(false)
	scene.set_process_unhandled_input(false)
	for v: Villager in scene.find_children("*", "Villager", true, false):
		var role: String = v.role if not v.role.is_empty() else {"oldman": "townsman"}.get(v.who, v.who)
		anchors[str(v.get_meta("talk", "stroll_" + role))] = {"pos": v.home, "facing": Vector3.ZERO}
		_take(v)
	for id: String in ComicScript.read().talks:
		var name: String = KEEPERS.get(id, "Bot_" + id if id.begins_with("bot_") else "Keeper_" + id.get_slice("_", 1))
		var n := scene.find_child(name, true, false) as Node3D
		if n != null:
			anchors[id] = {"pos": n.global_position, "facing": n.global_basis.z}
	for name: String in PEOPLE_NAMES:
		var n := scene.find_child(name, true, false)
		if n != null:
			_take(n)
	for n in scene.find_children("Keeper_*", "", true, false) + scene.find_children("Bot_*", "", true, false):
		_take(n)
	for n in scene.find_children("*", "Monkey", true, false):
		(n as Node3D).visible = false
		n.process_mode = Node.PROCESS_MODE_DISABLED
	var captain := scene.get("_captain") as Node3D
	if captain != null:
		captain.set("controlled", false)
		captain.global_position += Vector3(0, -400, 0)  # out of every ray and every picture
		captain.process_mode = Node.PROCESS_MODE_DISABLED
	return anchors


static func _take(n: Node) -> void:
	var solid: Variant = n.get_meta("solid") if n.has_meta("solid") else null
	if solid is Node:
		(solid as Node).queue_free()
	n.queue_free()


## One panel: returns {image, tails} or {} when no camera could see the people.
static func _panel(scene: Node3D, page: ComicPage, cast: Dictionary, panel: Dictionary, count: int, index: int, anchor: Dictionary, island: String) -> Dictionary:
	var shot := str(panel.get("shot", "two"))
	var who: Array = panel.get("cast", [])
	var size := ComicShot.render_size(count, index)
	var aspect := float(size.x) / float(size.y)
	var lines: Array = panel.get("lines", [])
	var mood: Dictionary = (panel.get("mood", {}) as Dictionary).duplicate()
	for l: Array in lines:
		if not mood.has(l[0]):
			mood[l[0]] = str(l[2]) if l.size() > 2 else "neutral"
	var first := str(lines[0][0]) if not lines.is_empty() else (str(who[0]) if not who.is_empty() else "")
	# at medium and close range everybody with a drawn portrait is that portrait laid over the place; who has none is 3D
	var drawn: Array = Session.arg("faces").split(",", false) if not Session.arg("faces").is_empty() else ComicShot.FACES_SHOTS
	var face_of := {}  # who → true when they are drawn in this panel
	if shot in drawn and who.size() <= 2:
		for w: String in who:
			var face := str(cast[w].get("face", ""))
			if People.has(str(cast[w].get("role", ""))):
				continue  # a modelled person has a face of its own: it plays the line's mood itself (`-- --rigged`)
			if ComicFaces.has(face) and ComicFaces.texture(face, "neutral") != null:
				face_of[w] = true
	var faces := not face_of.is_empty()
	var space := scene.get_world_3d().direct_space_state
	var ground := _ground(space, anchor["pos"])
	var dist := ComicShot.distance(shot, aspect)
	var rig := ComicShot.rig(shot)
	var mid := ground
	var toward := Vector3.ZERO
	var best := -1
	for t: Vector3 in ComicShot.tries(anchor["facing"]):  # the first way from which every head and body is seen
		var seen := _seen(space, mid, t, dist, float(rig["height"]), who.size(), shot, aspect)
		if seen > best:
			best = seen
			toward = t
		if seen == 1 + 2 * who.size():
			break
	if best < 1:  # not even the middle is seen from any way
		toward = Vector3.ZERO
	if toward == Vector3.ZERO:  # nowhere clear at full distance: the first way, as close as the wall lets it
		toward = ComicShot.tries(anchor["facing"])[0]
		var hit := space.intersect_ray(PhysicsRayQueryParameters3D.create(mid + Vector3(0, 1.4, 0), mid + toward * dist + Vector3(0, float(rig["height"]), 0)))
		var room := ((hit["position"] as Vector3) - mid).length() - 0.4 if not hit.is_empty() else dist
		if room < 1.2:
			return {}
		dist = room
	var right := Vector3.UP.cross(toward).normalized()
	var spots := ComicShot.stand(who.size(), mid, right, toward, shot, aspect)
	var bodies: Array[Node3D] = []
	var heads: Array[Vector3] = []
	for i in who.size():
		var at: Vector3 = spots[i]["pos"]
		at.y = _ground(space, at).y
		if face_of.has(who[i]):
			heads.append(at + Vector3(0, 1.62, 0))
			continue
		var body := _figure(cast[who[i]])
		scene.add_child(body)
		body.global_position = at
		body.rotation.y = float(spots[i]["yaw"])
		var w := Walker.attach(body)
		w.step(0.016, 0.0)
		if w is Actor:  # the line's mood on the face, the speaker's hands talking; settled before the picture
			var actor := w as Actor
			actor.emote(str(mood.get(who[i], "neutral")))
			actor.talk(who[i] == first and not lines.is_empty())
			if who.size() == 2:
				actor.look((spots[1 - i]["pos"] as Vector3) + Vector3(0, 1.55, 0))
			for k in 45:
				actor.step(1.0 / 30.0, 0.0)
		bodies.append(body)
		heads.append(_mouth(body))
	if not bodies.is_empty():
		Session.hero = bodies[-1]
	var view := SubViewport.new()
	view.size = size
	view.render_target_update_mode = SubViewport.UPDATE_ALWAYS
	view.msaa_3d = Viewport.MSAA_4X
	scene.add_child(view)
	var cam := Camera3D.new()
	cam.fov = float(rig["fov"])
	cam.far = 4000.0
	view.add_child(cam)
	cam.current = true
	cam.global_position = mid + toward * dist + Vector3(0, float(rig["height"]), 0)
	# aim: the heads' middle where the shot wants it — a few corrections through the projection
	var centre := Vector3.ZERO
	for h in heads:
		centre += h
	centre /= maxf(1.0, heads.size())
	# behind drawn faces the camera looks a little down: the place, not only the sky, fills the frame
	var want := Vector2(ComicShot.slot(1, 0) if heads.size() == 1 else 0.5, ComicShot.FACES_HEAD_Y if faces and bodies.is_empty() else float(rig["head_y"])) * Vector2(size)
	var look := centre
	for k in 8:
		cam.look_at(look, Vector3.UP)
		var seen := cam.unproject_position(centre)
		var miss := (seen - want) / Vector2(size)
		if miss.length() < 0.004:
			break
		var depth := (centre - cam.global_position).length()
		var span := 2.0 * depth * tan(deg_to_rad(cam.fov) * 0.5)  # metres of the frame's height at the heads
		look += cam.global_basis.x * miss.x * span * aspect - Vector3.UP * miss.y * span  # screen y runs down
	cam.look_at(look, Vector3.UP)
	if shot == "close" or shot == "two":  # the people sharp, the place behind them soft, as a drawn panel would have it
		var a := CameraAttributesPractical.new()
		a.dof_blur_far_enabled = true
		a.dof_blur_far_distance = dist + (1.5 if faces else 2.5)
		a.dof_blur_far_transition = 6.0
		a.dof_blur_amount = 0.08
		cam.attributes = a
	if not Session.arg("debug").is_empty():
		print("comic: mid ", mid, " toward ", toward, " cam ", cam.global_position, " heads ", heads, " seen ", heads.map(func(h: Vector3) -> Vector2: return cam.unproject_position(h)))
	var post := ColorRect.new()
	post.size = Vector2(size)
	var m := ShaderMaterial.new()
	m.shader = load(POST)
	var style: Dictionary = IslandStyle.TABLE.get(island, IslandStyle.TABLE[IslandStyle.HOME])
	m.set_shader_parameter("ink", style["ink"])
	m.set_shader_parameter("paper", style["paper"])
	for k: String in ComicShot.POST[str(style["technique"])]:
		m.set_shader_parameter(k, ComicShot.POST[str(style["technique"])][k])
	post.material = m
	view.add_child(post)
	var tails := {}
	var frame := Vector2(size) / ComicShot.SCALE
	var places := {}  # who → the rect of their drawn face in the frame (frame pixels)
	if faces:
		places = _place_faces(page, panel, cast, who, face_of, first, shot, frame)
	for i in who.size():
		var w: String = who[i]
		if face_of.has(w):
			var face := str(cast[w].get("face", ""))
			var tex := ComicFaces.texture(face, str(mood.get(w, "neutral")))
			if tex == null:
				tex = ComicFaces.texture(face, "neutral")
			var at: Rect2 = places[w]
			var rect := Rect2(at.position * ComicShot.SCALE, at.size * ComicShot.SCALE)
			var t := TextureRect.new()
			t.texture = tex
			t.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
			t.stretch_mode = TextureRect.STRETCH_SCALE
			t.texture_filter = CanvasItem.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS
			t.flip_h = i == 1  # the sheets look right: the second faces the first
			t.position = rect.position
			t.size = rect.size
			if ComicFaces.kind(face) != "cut":  # a card or a painted oval melts into the place: no box, no frame
				var fm := ShaderMaterial.new()
				fm.shader = _feather()
				t.material = fm
			view.add_child(t)
			tails[w] = ComicShot.share(Vector2(at.get_center().x, at.position.y + at.size.y * ComicFaces.mouth(face)), frame)
		else:
			tails[w] = ComicShot.share(cam.unproject_position(heads[i]) / ComicShot.SCALE, frame)
	for k in 4:
		await RenderingServer.frame_post_draw
	var image := view.get_texture().get_image()
	view.queue_free()
	for b in bodies:
		b.queue_free()
	await scene.get_tree().process_frame
	return {"image": image, "tails": tails}


## How many of the lines of sight from the camera are clear: to the middle, and to each person's head and hips.
static func _seen(space: PhysicsDirectSpaceState3D, mid: Vector3, toward: Vector3, dist: float, height: float, people: int, shot: String, aspect: float) -> int:
	var cam := mid + toward * dist + Vector3(0, height, 0)
	var targets: Array[Vector3] = [mid + Vector3(0, 1.4, 0)]
	for s: Dictionary in ComicShot.stand(people, mid, Vector3.UP.cross(toward).normalized(), toward, shot, aspect):
		targets.append((s["pos"] as Vector3) + Vector3(0, 1.6, 0))
		targets.append((s["pos"] as Vector3) + Vector3(0, 0.9, 0))
	var n := 0
	for t in targets:
		if space.intersect_ray(PhysicsRayQueryParameters3D.create(cam, t)).is_empty():
			n += 1
		elif n == 0 and t == targets[0]:
			return 0  # the middle hidden: this way is no good at all
	return n


## A cast member built in their costume (Proc.figure), or a robot of the crypto island.
static func _figure(c: Dictionary) -> Node3D:
	var face := str(c.get("face", ""))
	if face.begins_with("bot_"):
		return CryptoIsle.bot(face)
	return Proc.figure(Color(str(c.get("coat", "8a6a4a"))), Color("2a3550"), str(c.get("who", "")), str(c.get("role", "")))


## Where a built person's mouth is: just below the head bone, or near the top of what they look like.
static func _mouth(body: Node3D) -> Vector3:
	for sk: Skeleton3D in body.find_children("*", "Skeleton3D", true, false):
		var i := sk.find_bone("head")
		if i >= 0:
			return sk.global_transform * (sk.get_bone_global_pose(i).origin + Vector3(0, -0.03, 0))
	var box := AABB()
	var started := false
	for v: VisualInstance3D in body.find_children("*", "VisualInstance3D", true, false):
		var b := v.global_transform * v.get_aabb()
		box = b if not started else box.merge(b)
		started = true
	return box.get_center() + Vector3(0, box.size.y * 0.3, 0) if started else body.global_position + Vector3(0, 1.6, 0)


## The ground under `at` (a ray down), or `at` itself over nothing.
static func _ground(space: PhysicsDirectSpaceState3D, at: Vector3) -> Vector3:
	var hit := space.intersect_ray(PhysicsRayQueryParameters3D.create(at + Vector3(0, 4, 0), at + Vector3(0, -6, 0)))
	return hit["position"] if not hit.is_empty() else at
