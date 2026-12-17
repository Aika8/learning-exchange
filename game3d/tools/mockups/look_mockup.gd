## Mock-ups of the look directions Aika chooses between (docs/demo/G3D-look-directions.md, ADR drafts 0046/0047).
## Not used in play and not a decision: pictures only. Needs a visible window, like every picture run.
##  `--mockup=<dir> --part=people`: Mara and the captain on the wharf, at play distance and close, in each direction
##    of the people (now / A rigged bodies / B paper cut-outs from the sheets / C code bodies painted from the sheets).
##  `--mockup=<dir> --part=comic`: the panels of `mara_first` in each comic direction (now / lit / drawn / both),
##    the camera exactly as ComicRender's, written as <dir>/comic/<variant>/<page>-<panel>.jpg.
class_name LookMockup
extends RefCounted

const SHEET_MARA := "res://../docs/design/concepts/03-mara.jpg"
const SHEET_CAPTAIN := "res://../docs/design/concepts/01-captain.jpg"
## Where each view of a figure stands on its sheet (pixels of the 1800×1013 sheet): front, side, back.
const CROPS := {
	"mara": {"front": Rect2i(55, 90, 370, 780), "side": Rect2i(455, 90, 265, 780), "back": Rect2i(730, 95, 295, 775)},
	"captain": {"front": Rect2i(120, 95, 330, 770), "side": Rect2i(480, 95, 200, 770), "back": Rect2i(700, 95, 300, 770)},
}
const HEIGHT := {"mara": 1.74, "captain": 1.86}  ## metres from the soles to the hat's top, as the code bodies stand


static func run(tree: SceneTree) -> void:
	var dir := Session.arg("mockup")
	DirAccess.make_dir_recursive_absolute(dir)
	if Session.arg("part") == "comic":
		await comic(tree, dir)
	else:
		await people(tree, dir)
	tree.quit()


# ------------------------------------------------------------------------------------------------ people

static func people(tree: SceneTree, dir: String) -> void:
	Game.island = "harbour"
	tree.change_scene_to_file("res://scenes/harbour.tscn")
	await Session.wait(2.5)
	var scene := tree.current_scene as Node3D
	SheetCheck._empty(scene)
	for n in scene.find_children("Mara", "", true, false):
		(n as Node3D).visible = false
	var mara_at := Archipelago.MARA_POS
	var face := Vector3(-1, 0, 0)  # Mara looks west along the wharf (harbour.gd turns her by -PI/2)
	var cap_at := mara_at + face * 1.7 + Vector3(0, 0, 0.5)
	var only := Session.arg("only").split(",", false)
	for variant: String in ["now", "a", "b", "c"]:
		if not only.is_empty() and not variant in only:
			continue
		var made: Array[Node3D] = []
		var m := _person(variant, "mara", scene)
		var c := _person(variant, "captain", scene)
		if m == null or c == null:
			print("mockup: people ", variant, ": not built")
			continue
		made.append_array([m, c])
		m.global_position = mara_at
		c.global_position = cap_at
		_face(m, cap_at - mara_at)
		_face(c, mara_at - cap_at)
		# play distance: the captain's own camera (captain.gd: arm 9 m, pitch -0.32, fov 60) behind his shoulder
		var behind := (cap_at - mara_at).normalized()
		var game_cam := cap_at + behind.rotated(Vector3.UP, 0.5) * 9.0 * cos(0.32) + Vector3(0, 1.5 + 9.0 * sin(0.32), 0)
		await _shot(scene, made, game_cam, (mara_at + cap_at) * 0.5 + Vector3(0, 1.0, 0), 60.0, dir.path_join("people-%s-game.png" % variant))
		# close: both seen from the side of the wharf, head and shoulders height
		var side := Vector3.UP.cross(behind).normalized()
		var mid := (mara_at + cap_at) * 0.5
		await _shot(scene, made, mid - side * 3.0 + Vector3(0, 1.45, 0), mid + Vector3(0, 1.15, 0), 42.0, dir.path_join("people-%s-close.png" % variant))
		# Mara alone, face and hat
		await _shot(scene, made, mara_at + (cap_at - mara_at).normalized().rotated(Vector3.UP, -0.35) * 1.5 + Vector3(0, 1.6, 0), mara_at + Vector3(0, 1.45, 0), 32.0, dir.path_join("people-%s-mara.png" % variant))
		for n in made:
			n.queue_free()
		await tree.process_frame


static func _face(n: Node3D, toward: Vector3) -> void:
	n.rotation.y = atan2(toward.x, toward.z)


static func _person(variant: String, who: String, scene: Node3D) -> Node3D:
	match variant:
		"now":
			var f := Costume.stand_in(who)
			scene.add_child(f)
			Walker.attach(f).step(0.016, 0.0)
			return f
		"a":  # a rigged, openly licensed body (MakeHuman, CC0 exports already in assets/) in our costume
			var p := "res://assets/models/people/%s.glb" % ("sailor" if who == "captain" else "trader")
			if not ResourceLoader.exists(p):
				return null
			var body := (load(p) as PackedScene).instantiate() as Node3D
			Costume.dress(body, who)
			var holder := Node3D.new()
			holder.add_child(body)
			scene.add_child(holder)
			return holder
		"b":
			return _paper(who, scene)
		"c":
			var f := Costume.stand_in(who)
			scene.add_child(f)
			Walker.attach(f).step(0.016, 0.0)
			_paint(f, who)
			return f
	return null


## B: the figure is the sheet's own drawing on a card that turns to the camera; which drawing (front, side, back)
## follows where the camera stands — a puppet would add the Skeleton2D limbs.
static func _paper(who: String, scene: Node3D) -> Node3D:
	var root := Node3D.new()
	root.set_meta("paper", who)
	var s := Sprite3D.new()
	s.name = "Card"
	s.billboard = BaseMaterial3D.BILLBOARD_FIXED_Y
	s.alpha_cut = SpriteBase3D.ALPHA_CUT_DISCARD
	s.shaded = false
	s.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS
	root.add_child(s)
	var blob := MeshInstance3D.new()  # the contact shadow a card does not cast by itself
	var disc := CylinderMesh.new()
	disc.top_radius = 0.34
	disc.bottom_radius = 0.34
	disc.height = 0.005
	blob.mesh = disc
	var bm := StandardMaterial3D.new()
	bm.albedo_color = Color(0.1, 0.07, 0.06, 0.35)
	bm.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	bm.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	blob.material_override = bm
	blob.position.y = 0.02
	blob.scale = Vector3(1.0, 1.0, 0.55)
	root.add_child(blob)
	scene.add_child(root)
	return root


## Chooses the drawing of each paper figure for a camera at `cam`.
static func _turn_papers(made: Array[Node3D], cam: Vector3) -> void:
	for n in made:
		if not n.has_meta("paper"):
			continue
		var who: String = n.get_meta("paper")
		var fwd := n.global_basis.z
		var to_cam := (cam - n.global_position)
		to_cam.y = 0
		to_cam = to_cam.normalized()
		var d := fwd.dot(to_cam)
		var view := "front" if d > 0.45 else ("back" if d < -0.45 else "side")
		var s := n.get_node("Card") as Sprite3D
		var tex := _cut(who, view)
		s.texture = tex
		s.pixel_size = HEIGHT[who] / float(tex.get_height())
		s.offset = Vector2(0, tex.get_height() * 0.5)
		# the sheet's side view looks right: mirror it when the figure faces left on the screen
		var right := (-to_cam).cross(Vector3.UP)  # the camera's right on the ground
		s.flip_h = view == "side" and fwd.dot(right) < 0.0


static var _cuts := {}


## The figure cut out of its sheet's paper: the paper reached from the crop's border is taken away, and only the
## biggest piece is kept (labels and arrows go).
static func _cut(who: String, view: String) -> ImageTexture:
	var key := who + view
	if _cuts.has(key):
		return _cuts[key]
	var img := _sheet_image(who).get_region(CROPS[who][view])
	img.convert(Image.FORMAT_RGBA8)
	var w := img.get_width()
	var h := img.get_height()
	var paper := Color(0, 0, 0)
	var k := 0
	for x in range(0, w, 7):  # the paper's colour: the crop's top row and sides
		paper += img.get_pixel(x, 2)
		k += 1
	paper /= k
	var bg := PackedByteArray()
	bg.resize(w * h)
	var stack: Array[int] = []
	for x in w:
		stack.append(x)
		stack.append(x + (h - 1) * w)
	for y in h:
		stack.append(y * w)
		stack.append(w - 1 + y * w)
	while not stack.is_empty():
		var i: int = stack.pop_back()
		if bg[i] != 0:
			continue
		var c := img.get_pixel(i % w, i / w)
		if _dist(c, paper) > 0.13:
			continue
		bg[i] = 1
		var x := i % w
		var y := i / w
		if x > 0: stack.append(i - 1)
		if x < w - 1: stack.append(i + 1)
		if y > 0: stack.append(i - w)
		if y < h - 1: stack.append(i + w)
	# the biggest piece of what is left
	var label := PackedInt32Array()
	label.resize(w * h)
	var sizes := {}
	var next := 1
	for i0 in w * h:
		if bg[i0] != 0 or label[i0] != 0:
			continue
		var n := 0
		var st: Array[int] = [i0]
		label[i0] = next
		while not st.is_empty():
			var i: int = st.pop_back()
			n += 1
			var x := i % w
			var y := i / w
			for d: Vector2i in [Vector2i(-1, 0), Vector2i(1, 0), Vector2i(0, -1), Vector2i(0, 1), Vector2i(-1, -1), Vector2i(1, 1), Vector2i(-1, 1), Vector2i(1, -1)]:
				var xx := x + d.x
				var yy := y + d.y
				if xx < 0 or yy < 0 or xx >= w or yy >= h:
					continue
				var j := xx + yy * w
				if bg[j] == 0 and label[j] == 0:
					label[j] = next
					st.append(j)
		sizes[next] = n
		next += 1
	var best := 0
	var most := 0
	for l: int in sizes:
		if sizes[l] > most:
			most = sizes[l]
			best = l
	var top := h
	var bottom := 0
	var left := w
	var right := 0
	for i in w * h:
		var x := i % w
		var y := i / w
		if label[i] == best:
			top = mini(top, y)
			bottom = maxi(bottom, y)
			left = mini(left, x)
			right = maxi(right, x)
		else:
			var c := img.get_pixel(x, y)
			c.a = 0.0
			img.set_pixel(x, y, c)
	var out := img.get_region(Rect2i(left, top, right - left + 1, bottom - top + 1))
	out.generate_mipmaps()
	var tex := ImageTexture.create_from_image(out)
	_cuts[key] = tex
	return tex


static var _sheets := {}


static func _sheet_image(who: String) -> Image:
	if not _sheets.has(who):
		var p := ProjectSettings.globalize_path(SHEET_MARA if who == "mara" else SHEET_CAPTAIN)
		var img := Image.new()
		img.load(p)
		_sheets[who] = img
	return _sheets[who]


static func _dist(a: Color, b: Color) -> float:
	return Vector3(a.r - b.r, a.g - b.g, a.b - b.b).length()


## C: the code body, its surfaces painted from the sheet's front, side and back drawings, projected along the body's
## own axes; where the drawing has paper the costume's flat colour stays.
const PAINT := "shader_type spatial;
render_mode cull_disabled;
uniform sampler2D front : source_color, filter_linear_mipmap;
uniform sampler2D back : source_color, filter_linear_mipmap;
uniform sampler2D side : source_color, filter_linear_mipmap;
uniform vec4 fallback : source_color = vec4(1.0);
uniform float height = 1.8;
uniform float front_w = 0.8;  // metres the front drawing spans across
uniform float side_w = 0.6;
varying vec3 obj;
varying vec3 onrm;
void vertex() {
	obj = VERTEX;
	onrm = NORMAL;
}
vec4 pick(sampler2D t, vec2 uv) {
	if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec4(0.0);
	return texture(t, uv);
}
void fragment() {
	float v = 1.0 - obj.y / height;
	vec4 f = pick(front, vec2(obj.x / front_w + 0.5, v));
	vec4 b = pick(back, vec2(-obj.x / front_w + 0.5, v));
	vec4 s = pick(side, vec2(obj.z / side_w + 0.5, v));
	vec3 n = normalize(onrm);
	float wf = pow(max(n.z, 0.0), 6.0);  // the nearest drawing wins: blending three drawings muddies them
	float wb = pow(max(-n.z, 0.0), 6.0);
	float ws = pow(abs(n.x), 6.0);
	float sum = wf + wb + ws + 1e-4;
	vec4 c = (f * wf + b * wb + s * ws) / sum;
	ALBEDO = mix(fallback.rgb, c.rgb, smoothstep(0.2, 0.8, c.a));
	ROUGHNESS = 0.95;
}"
static var _paint_shader: Shader


static func _paint(f: Node3D, who: String) -> void:
	if _paint_shader == null:
		_paint_shader = Shader.new()
		_paint_shader.code = PAINT
	var front := _cut(who, "front")
	var back := _cut(who, "back")
	var side := _cut(who, "side")
	var hgt: float = HEIGHT[who]
	var box := AABB()
	var started := false
	for v: VisualInstance3D in f.find_children("*", "VisualInstance3D", true, false):
		var b := v.get_aabb()
		box = b if not started else box.merge(b)
		started = true
	if started:
		hgt = box.end.y  # the drawing spans the built figure from the soles to the hat's top
	for mi: MeshInstance3D in f.find_children("*", "MeshInstance3D", true, false):
		for s in mi.mesh.get_surface_count():
			var old := mi.get_active_material(s)
			var m := ShaderMaterial.new()
			m.shader = _paint_shader
			m.set_shader_parameter("front", front)
			m.set_shader_parameter("back", back)
			m.set_shader_parameter("side", side)
			m.set_shader_parameter("fallback", (old as BaseMaterial3D).albedo_color if old is BaseMaterial3D else Color.GRAY)
			m.set_shader_parameter("height", hgt)
			m.set_shader_parameter("front_w", hgt * float(front.get_width()) / float(front.get_height()))
			m.set_shader_parameter("side_w", hgt * float(side.get_width()) / float(side.get_height()))
			mi.set_surface_override_material(s, m)


static func _shot(scene: Node3D, made: Array[Node3D], from: Vector3, at: Vector3, fov: float, path: String) -> void:
	_turn_papers(made, from)
	var cam := Camera3D.new()
	cam.fov = fov
	scene.add_child(cam)
	cam.global_position = from
	cam.look_at(at)
	cam.current = true
	for c in scene.find_children("*", "CanvasLayer", true, false):
		(c as CanvasLayer).visible = false
	await Session.wait(0.4)
	await _drawn(3)
	scene.get_viewport().get_texture().get_image().save_png(path)
	print("mockup: ", path)
	cam.queue_free()


# ------------------------------------------------------------------------------------------------ comic

## The comic directions: "now" as ComicRender draws it; "lit" — the cut-out toned by the place's light, with a cast
## shadow and a rim of the key light (under the comic filter it lost its own line: tried, ugly); "drawn" — a much stronger ink-and-flat-colour pass
## over the place so the 3D look goes; "both".
const VARIANTS := {
	"now": {"under": false, "grade": false, "strong": false},
	"lit": {"under": false, "grade": true, "strong": false},
	"drawn": {"under": false, "grade": false, "strong": true},
	"both": {"under": false, "grade": true, "strong": true},
	"layout": {"under": false, "grade": true, "strong": true},  # direction 3: the panels of LAYOUT's shapes
}
## Direction 3: each panel's frame (page pixels of the 1240×780 page) — an establishing band, then medium and close.
## The page itself is drawn by tools/mockups/page_layout.html over these pictures.
const LAYOUT := {"1-1": Vector2i(1240, 330), "1-2": Vector2i(560, 436), "1-3": Vector2i(700, 436),
	"2-1": Vector2i(470, 780), "2-2": Vector2i(756, 300), "2-3": Vector2i(756, 466)}
const STRONG := {"steps": 3.0, "line": 1.3, "line_width": 1.7, "dots": 0.8, "hatch": 0.8, "paper_light": 0.55, "saturation": 0.95, "grain": 0.05}
const TALK := "mara_first"

## A cut-out toned to the place: multiplied by the light colour, a little of the place's mean mixed in, the far side
## from the key light a step darker.
const GRADE := "shader_type canvas_item;
uniform vec4 light : source_color = vec4(1.0);
uniform vec4 place : source_color = vec4(0.5);
uniform float shade_side = 0.18;  // how much darker the side away from the light is
uniform float from_left = 1.0;  // 1: the key light comes from the left
void fragment() {
	vec4 c = texture(TEXTURE, UV);
	vec3 g = c.rgb * light.rgb;
	g = mix(g, g * (place.rgb / max(dot(place.rgb, vec3(0.333)), 0.05)), 0.22);
	float away = mix(UV.x, 1.0 - UV.x, from_left);
	g *= 1.0 - shade_side * smoothstep(0.35, 1.0, away);
	// a thin rim of the key light where the figure's edge faces the light
	vec2 to_light = vec2(from_left > 0.5 ? -1.0 : 1.0, -0.6);
	float outside = 1.0 - texture(TEXTURE, UV + to_light * TEXTURE_PIXEL_SIZE * 5.0).a;
	g = mix(g, light.rgb * 1.15, 0.55 * outside * step(0.6, c.a));
	COLOR = vec4(g, c.a);
}"
## The silhouette of a cut-out, blurred, in one colour: its shadow on the place or its rim of light.
const SILHOUETTE := "shader_type canvas_item;
uniform vec4 tint : source_color = vec4(0.0, 0.0, 0.0, 0.4);
uniform float blur = 6.0;
void fragment() {
	float a = 0.0;
	for (int i = -3; i <= 3; i++) {
		for (int j = -3; j <= 3; j++) {
			a += texture(TEXTURE, UV + vec2(float(i), float(j)) * TEXTURE_PIXEL_SIZE * blur).a;
		}
	}
	COLOR = vec4(tint.rgb, tint.a * a / 49.0);
}"
static var _shaders := {}


static func _shader(code: String) -> Shader:
	if not _shaders.has(code):
		var s := Shader.new()
		s.code = code
		_shaders[code] = s
	return _shaders[code]


static func comic(tree: SceneTree, dir: String) -> void:
	var data := ComicScript.read()
	Game.island = "harbour"
	Game.attuned = "harbour"
	tree.change_scene_to_file(ComicRender.SCENE)
	await Session.wait(3.0)
	var scene := tree.current_scene as Node3D
	var anchors := ComicRender._clear(scene)
	await tree.physics_frame
	await tree.physics_frame
	var anchor: Dictionary = anchors[TALK]
	var page := ComicPage.new()
	page.script_data = data
	page.id = TALK
	page.speak = data.tongue(TALK)
	page._vars = ComicRender.SAMPLE
	var pages: Array = data.talks[TALK]["pages"]
	var only := Session.arg("only").split(",", false)
	for variant: String in VARIANTS:
		if not only.is_empty() and not variant in only:
			continue
		var tails := {}
		for p in pages.size():
			var panels: Array = pages[p]["panels"]
			var n := mini(panels.size(), 4)
			for i in n:
				var how: Dictionary = VARIANTS[variant].duplicate()
				if variant == "layout":
					how["size"] = LAYOUT["%d-%d" % [p + 1, i + 1]] * int(ComicShot.SCALE)
				var r: Dictionary = await _panel(scene, page, data.cast, panels[i], n, i, anchor, how)
				if r.is_empty():
					continue
				tails["%d-%d" % [p + 1, i + 1]] = r["tails"]
				var file := dir.path_join("comic/%s/%d-%d.jpg" % [variant, p + 1, i + 1])
				DirAccess.make_dir_recursive_absolute(file.get_base_dir())
				(r["image"] as Image).save_jpg(file, 0.9)
				print("mockup: ", file)
		var tf := FileAccess.open(dir.path_join("comic/%s/tails.json" % variant), FileAccess.WRITE)
		tf.store_string(JSON.stringify(tails, "\t"))
		tf.close()
	page.free()


## ComicRender._panel with the directions' switches (the camera, the stand and the faces' places are the same).
static func _panel(scene: Node3D, page: ComicPage, cast: Dictionary, panel: Dictionary, count: int, index: int, anchor: Dictionary, how: Dictionary) -> Dictionary:
	var island := "harbour"
	var shot := str(panel.get("shot", "two"))
	var who: Array = panel.get("cast", [])
	var size: Vector2i = how.get("size", ComicShot.render_size(count, index))
	var aspect := float(size.x) / float(size.y)
	var lines: Array = panel.get("lines", [])
	var mood: Dictionary = (panel.get("mood", {}) as Dictionary).duplicate()
	for l: Array in lines:
		if not mood.has(l[0]):
			mood[l[0]] = str(l[2]) if l.size() > 2 else "neutral"
	var first := str(lines[0][0]) if not lines.is_empty() else (str(who[0]) if not who.is_empty() else "")
	var face_of := {}
	if shot in ComicShot.FACES_SHOTS and who.size() <= 2:
		for w: String in who:
			var face := str(cast[w].get("face", ""))
			if ComicFaces.has(face) and ComicFaces.texture(face, "neutral") != null:
				face_of[w] = true
	var faces := not face_of.is_empty()
	var space := scene.get_world_3d().direct_space_state
	var mid := ComicRender._ground(space, anchor["pos"])
	var dist := ComicShot.distance(shot, aspect)
	var rig := ComicShot.rig(shot)
	var toward := Vector3.ZERO
	var best := -1
	for t: Vector3 in ComicShot.tries(anchor["facing"]):
		var seen := ComicRender._seen(space, mid, t, dist, float(rig["height"]), who.size(), shot, aspect)
		if seen > best:
			best = seen
			toward = t
		if seen == 1 + 2 * who.size():
			break
	if best < 1:
		toward = Vector3.ZERO
	if toward == Vector3.ZERO:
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
		at.y = ComicRender._ground(space, at).y
		if face_of.has(who[i]):
			heads.append(at + Vector3(0, 1.62, 0))
			continue
		var body := ComicRender._figure(cast[who[i]])
		scene.add_child(body)
		body.global_position = at
		body.rotation.y = float(spots[i]["yaw"])
		var wk := Walker.attach(body)
		wk.step(0.016, 0.0)
		bodies.append(body)
		heads.append(ComicRender._mouth(body))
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
	var centre := Vector3.ZERO
	for h in heads:
		centre += h
	centre /= maxf(1.0, heads.size())
	var want := Vector2(ComicShot.slot(1, 0) if heads.size() == 1 else 0.5, ComicShot.FACES_HEAD_Y if faces and bodies.is_empty() else float(rig["head_y"])) * Vector2(size)
	var look := centre
	for k in 8:
		cam.look_at(look, Vector3.UP)
		var seen := cam.unproject_position(centre)
		var miss := (seen - want) / Vector2(size)
		if miss.length() < 0.004:
			break
		var depth := (centre - cam.global_position).length()
		var span := 2.0 * depth * tan(deg_to_rad(cam.fov) * 0.5)
		look += cam.global_basis.x * miss.x * span * aspect - Vector3.UP * miss.y * span
	cam.look_at(look, Vector3.UP)
	if (shot == "close" or shot == "two") and not how["strong"]:  # a drawn panel has no lens blur
		var a := CameraAttributesPractical.new()
		a.dof_blur_far_enabled = true
		a.dof_blur_far_distance = dist + (1.5 if faces else 2.5)
		a.dof_blur_far_transition = 6.0
		a.dof_blur_amount = 0.08
		cam.attributes = a
	# the key light of the place, as the cut-out should be lit by it
	var sun_col := Color(1, 0.95, 0.85)
	var from_left := 1.0
	for l: DirectionalLight3D in scene.find_children("*", "DirectionalLight3D", true, false):
		if l.visible:
			sun_col = l.light_color
			var to_light := -l.global_basis.z  # light travels along -z; towards the light is +z
			from_left = 1.0 if to_light.dot(cam.global_basis.x) < 0.0 else 0.0
			break
	var place_col := Color(0.6, 0.5, 0.4)
	if how["grade"] and faces:  # the place's mean colour: one picture of it first
		await _drawn(3)
		var bg := view.get_texture().get_image()
		bg.resize(8, 8, Image.INTERPOLATE_BILINEAR)
		var sum := Color(0, 0, 0)
		for y in 8:
			for x in 8:
				sum += bg.get_pixel(x, y)
		place_col = sum / 64.0
	var post := ColorRect.new()
	post.size = Vector2(size)
	var m := ShaderMaterial.new()
	m.shader = load(ComicRender.POST)
	var style: Dictionary = IslandStyle.TABLE.get(island, IslandStyle.TABLE[IslandStyle.HOME])
	m.set_shader_parameter("ink", style["ink"])
	m.set_shader_parameter("paper", style["paper"])
	var params: Dictionary = ComicShot.POST[str(style["technique"])].duplicate()
	if how["strong"]:
		params.merge(STRONG, true)
	for k: String in params:
		m.set_shader_parameter(k, params[k])
	post.material = m
	var tails := {}
	var frame := Vector2(size) / ComicShot.SCALE
	var places := {}
	if faces:
		places = ComicRender._place_faces(page, panel, cast, who, face_of, first, shot, frame)
	if not how["under"]:
		view.add_child(post)
	for i in who.size():
		var w: String = who[i]
		if not face_of.has(w):
			continue
		var face := str(cast[w].get("face", ""))
		var tex := ComicFaces.texture(face, str(mood.get(w, "neutral")))
		if tex == null:
			tex = ComicFaces.texture(face, "neutral")
		var at: Rect2 = places[w]
		var rect := Rect2(at.position * ComicShot.SCALE, at.size * ComicShot.SCALE)
		if how["grade"]:
			var away := -1.0 if from_left > 0.5 else 1.0
			# the shadow the figure throws on the place behind, away from the light
			var sh := _layer(tex, rect, i == 1)
			sh.position += Vector2(away * rect.size.x * 0.07, rect.size.y * 0.03)
			var shm := ShaderMaterial.new()
			shm.shader = _shader(SILHOUETTE)
			shm.set_shader_parameter("tint", Color(style["ink"], 0.5))
			shm.set_shader_parameter("blur", 7.0)
			sh.material = shm
			view.add_child(sh)
		tails[w] = ComicShot.share(Vector2(at.get_center().x, at.position.y + at.size.y * ComicFaces.mouth(face)), frame)
		var t := _layer(tex, rect, i == 1)
		if how["grade"]:
			var gm := ShaderMaterial.new()
			gm.shader = _shader(GRADE)
			gm.set_shader_parameter("light", sun_col.lerp(Color.WHITE, 0.45))
			gm.set_shader_parameter("place", place_col)
			gm.set_shader_parameter("from_left", from_left if i == 0 else 1.0 - from_left)
			t.material = gm
		elif ComicFaces.kind(face) != "cut":
			var fm := ShaderMaterial.new()
			fm.shader = ComicRender._feather()
			t.material = fm
		view.add_child(t)
	if how["under"]:
		view.add_child(post)
	for i in who.size():
		if not face_of.has(who[i]):
			tails[who[i]] = ComicShot.share(cam.unproject_position(heads[i]) / ComicShot.SCALE, frame)
	await _drawn(4)
	var image := view.get_texture().get_image()
	view.queue_free()
	for b in bodies:
		b.queue_free()
	await scene.get_tree().process_frame
	return {"image": image, "tails": tails}


static func _layer(tex: Texture2D, rect: Rect2, flip: bool) -> TextureRect:
	var t := TextureRect.new()
	t.texture = tex
	t.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	t.stretch_mode = TextureRect.STRETCH_SCALE
	t.texture_filter = CanvasItem.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS
	t.flip_h = flip
	t.position = rect.position
	t.size = rect.size
	return t


## `n` frames drawn: waits for the engine's own, and draws them itself when the OS does not (a covered or hidden
## window is not drawn on macOS; the Godot MCP bridge does the same).
static func _drawn(n: int) -> void:
	for k in n:
		var drawn := [false]
		RenderingServer.frame_post_draw.connect(func() -> void: drawn[0] = true, CONNECT_ONE_SHOT)
		for i in 10:
			if drawn[0]:
				break
			await Engine.get_main_loop().process_frame
		if not drawn[0]:
			RenderingServer.force_draw(true, 1.0 / 60.0)
