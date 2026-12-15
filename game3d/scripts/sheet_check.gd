## The look checks that need a picture (docs/design/look-check.md). Not used in normal play; they need a visible,
## uncovered window (macOS does not draw a covered one: the pictures would be stale), so they cannot run in CI.
##  `--sheet-check=<dir> --role=<role>` / `--island=<id>`: the concept sheet next to the game's render of the same
##    thing, labelled, with the colours used under it (off-palette ones crossed): <dir>/<role or island>.png.
##  `--golden=<dir>`: a few key views, one per island, compared with tests/golden/ within a tolerance; exits 1 when one
##    differs. `--golden-update` writes the new pictures into tests/golden/ instead (after a look change was approved).
##  `--look-known=<file>`: no window needed — writes what the machine checks flag now (data/look/known.json's shape).
class_name SheetCheck
extends RefCounted

const GOLDEN_DIR := "res://tests/golden"
const GOLDEN_SIZE := Vector2i(384, 216)  ## the pictures are kept small: they are compared, not looked at
const MEAN_MAX := 0.006  ## a view passes when its mean channel difference is under this … (two runs: ≤ 0.0008)
const OVER_MAX := 0.008  ## … and fewer than this share of its pixels differ by more than LookCheck.image_diff's step
## (two runs: ≤ 0.24 %; 0.8 % of the 384×216 picture is about a 120×70 px patch of a 1280×720 view)
## The key views: one per island, the place most of its sheet shows (names from Audit.VIEWS).
const GOLDEN := {"harbour": "view-square", "silk": "view-silk", "amber": "view-amber-square", "shorts": "view-shorts-street",
	"crypto": "view-crypto-street", "index": "view-index-canal", "race": "view-race-avenue", "pyramid": "view-pyramid-avenue"}
## The views `--sheet-check --island=` puts next to the island's sheet (Audit.VIEWS names), and the island whose scene
## holds them: the ship stands at Spark Harbour's pier; an island not listed shows its first three views.
const SHEET_VIEWS := {"harbour": ["harbour", ["view-square", "view-houses", "view-wharf"]],
	"ship": ["harbour", ["view-ship", "view-ship-stern", "view-ship-bow"]]}
## Which island a role is drawn on (its technique), by the start of its name; the rest live on Spark Harbour.
const ROLE_ISLAND := {"noir_": "shorts", "crypto_": "crypto", "toy_": "pyramid", "pyr_": "pyramid", "deco_": "race", "oil_": "index"}
const PAPER := Color("f6edd9")
const INK := Color("1b1a1f")
const OFF := Color("d0302a")


static func island_of(role: String) -> String:
	for prefix: String in ROLE_ISLAND:
		if role.begins_with(prefix):
			return ROLE_ISLAND[prefix]
	return "harbour"


## `--look-known=<file>`: every finding of the machine checks now, as data/look/known.json holds them.
static func known(tree: SceneTree) -> void:
	var out := LookCheck.findings(tree.root)
	var f := FileAccess.open(Session.arg("look-known"), FileAccess.WRITE)
	f.store_string(JSON.stringify(out, " ", true) + "\n")
	f.close()
	print("look: findings written to ", Session.arg("look-known"))
	tree.quit()


## Takes the island's people, the captain and the monkey out of the picture: only the place (and what we put there).
static func _empty(scene: Node3D) -> void:
	scene.set_process(false)
	for n in scene.find_children("*", "Villager", true, false) + scene.find_children("*", "Monkey", true, false):
		(n as Node3D).visible = false
		n.process_mode = Node.PROCESS_MODE_DISABLED
	for n in scene.find_children("Keeper_*", "", true, false) + scene.find_children("Bot_*", "", true, false):
		if n is Node3D:
			(n as Node3D).visible = false
	var captain := scene.get("_captain") as Node3D
	if captain != null:
		captain.visible = false
		captain.process_mode = Node.PROCESS_MODE_DISABLED


static func _open(tree: SceneTree, island: String) -> Node3D:
	Game.island = island
	Game.attuned = island
	tree.change_scene_to_file("res://scenes/harbour.tscn")
	await Session.wait(3.0)
	var scene := tree.current_scene as Node3D
	_empty(scene)
	await Session.wait(0.3)
	return scene


## A picture from `from` looking at `at`, once a frame has really been drawn.
static var undrawn := false  ## set when a picture was taken from a window the OS did not draw (stale)


static func _take(scene: Node3D, from: Vector3, at: Vector3, fov: float = 55.0) -> Image:
	var cam := Camera3D.new()
	cam.fov = fov
	scene.add_child(cam)
	cam.position = from
	cam.look_at(at)
	cam.current = true
	for c in scene.find_children("*", "CanvasLayer", true, false):
		(c as CanvasLayer).visible = false
	await Session.wait(0.4)
	var drawn := [false]
	RenderingServer.frame_post_draw.connect(func() -> void: drawn[0] = true, CONNECT_ONE_SHOT)
	for i in 600:
		if drawn[0]:
			break
		await Session.wait(0.05)
	if not drawn[0]:
		undrawn = true
		push_warning("look: the window is not drawn (covered?) — this picture is stale")
	var img := scene.get_viewport().get_texture().get_image()
	cam.queue_free()
	return img


## `--sheet-check=<dir> --role=<role>|--island=<id>`.
static func run(tree: SceneTree) -> void:
	var dir := Session.arg("sheet-check")
	DirAccess.make_dir_recursive_absolute(dir)
	var role := Session.arg("role")
	var island := Session.arg("island")
	var data := LookCheck.sheets()
	var renders: Array = []  # [label, Image]
	var scope := role
	var name := role
	if not role.is_empty():
		if not (data.get("roles", {}) as Dictionary).has(role):
			printerr("look: no sheet for role '%s' in data/look/sheets.json" % role)
			tree.quit(2)
			return
		var scene: Node3D = await _open(tree, island_of(role))
		var at: Vector3 = Archipelago.spawn_point(Game.island, "pier")[0] + Vector3(0, -0.5, 0)
		var body := Costume.stand_in(role, LookCheck.tint(role))
		scene.add_child(body)
		body.global_position = at
		body.rotation.y = 0.0  # faces +z
		if body.find_children("*", "Skeleton3D", true, false).size() > 0:
			Walker.attach(body).step(0.016, 0.0)
		var mid := at + Vector3(0, 0.95, 0)
		for side: Array in [["front", Vector3(0, 0.1, 3.6)], ["side", Vector3(3.6, 0.1, 0)], ["back", Vector3(0, 0.1, -3.6)]]:
			var img: Image = await _take(scene, mid + side[1], mid, 38.0)
			var w := int(img.get_height() * 0.62)  # the figure's own column, like the sheet's front / side / back
			renders.append([side[0], img.get_region(Rect2i((img.get_width() - w) / 2, 0, w, img.get_height()))])
	elif not island.is_empty():
		if not (data.get("islands", {}) as Dictionary).has(island):
			printerr("look: no sheet for island '%s' in data/look/sheets.json (%s)" % [island, ", ".join((data.get("islands", {}) as Dictionary).keys())])
			tree.quit(2)
			return
		scope = "island:" + island
		name = island
		var place: String = SHEET_VIEWS.get(island, [island, []])[0]
		var wanted: Array = SHEET_VIEWS.get(island, [island, []])[1]
		var scene: Node3D = await _open(tree, place)
		for v: Array in Audit.VIEWS.get(place, []):
			if (wanted.is_empty() and renders.size() < 3) or str(v[0]) in wanted:
				renders.append([str(v[0]), await _take(scene, v[1], v[2])])
	else:
		printerr("look: --sheet-check needs --role=<role> or --island=<id>")
		tree.quit(2)
		return
	for r: Array in renders:
		(r[1] as Image).save_png(dir.path_join("%s-%s.png" % [name, r[0]]))
	var body_colours := {}
	var built := LookCheck.build(scope)
	if built != null:
		tree.root.add_child(built)
		body_colours = LookCheck.colours(built)
		if scope.begins_with("island:"):
			body_colours.merge(LookCheck.style_colours(island))
		built.queue_free()
	var off := LookCheck.off_palette(scope, body_colours, LookCheck.exceptions(scope))
	var out := await _compose(tree, scope, name, renders, body_colours, off)
	out.save_png(dir.path_join(name + ".png"))
	print("look: ", dir.path_join(name + ".png"), " — ", LookCheck.representatives(off).size(), " colour(s) off the palette")
	if undrawn:
		printerr("look: the window was not drawn while the pictures were taken: they are stale, do not use them")
	tree.quit(1 if undrawn else 0)


## The comparison sheet: the concept sheet (or its crop) on the left, the renders on the right, both labelled; under
## them the sheet's palette and the colours the game paints with, an off-palette colour crossed in red.
static func _compose(tree: SceneTree, scope: String, name: String, renders: Array, used: Dictionary, off: Dictionary) -> Image:
	var data := LookCheck.sheets()
	var table: Dictionary = data["islands"] if scope.begins_with("island:") else data["roles"]
	var sheet_file: String = table[name][0]
	var crop: Array = (data.get("crops", {}) as Dictionary).get(name, [0.0, 0.0, 1.0, 1.0])
	var src := Image.load_from_file(ProjectSettings.globalize_path("res://").path_join("../docs/design/concepts/" + sheet_file))
	var r := Rect2i(Vector2i(int(crop[0] * src.get_width()), int(crop[1] * src.get_height())), Vector2i(int(crop[2] * src.get_width()), int(crop[3] * src.get_height())))
	var sheet := src.get_region(r)
	var area := tree.root.get_visible_rect().size
	var layer := CanvasLayer.new()
	layer.layer = 128
	tree.root.add_child(layer)
	var back := ColorRect.new()
	back.color = PAPER
	back.size = area
	layer.add_child(back)
	var top := 44.0
	var bottom := 132.0
	var half := Vector2(area.x * 0.5 - 24, area.y - top - bottom)
	_label(layer, "SHEET  %s%s" % [sheet_file, "" if crop == [0.0, 0.0, 1.0, 1.0] else "  (crop %s)" % [crop]], Vector2(16, 10))
	_picture(layer, ImageTexture.create_from_image(sheet), Rect2(Vector2(16, top), half))
	_label(layer, "GAME  %s  (%s)" % [name, ", ".join(renders.map(func(x: Array) -> String: return str(x[0])))], Vector2(area.x * 0.5 + 8, 10))
	var each := Vector2((half.x - 8.0 * (renders.size() - 1)) / renders.size(), half.y)
	if scope.begins_with("island:"):  # views: the first large, the others under it
		each = Vector2(half.x, half.y * 0.62)
	for k in renders.size():
		var img: Image = renders[k][1]
		var box := Rect2(Vector2(area.x * 0.5 + 8 + k * (each.x + 8), top), each)
		if scope.begins_with("island:") and k > 0:
			var small := Vector2((half.x - 8) * 0.5, half.y - each.y - 8)
			box = Rect2(Vector2(area.x * 0.5 + 8 + (k - 1) * (small.x + 8), top + each.y + 8), small)
		_picture(layer, ImageTexture.create_from_image(img), box)
		_label(layer, str(renders[k][0]), box.position + Vector2(6, 4))
	var y := area.y - bottom + 10
	_label(layer, "sheet palette", Vector2(16, y))
	var x := 140.0
	for hex: String in LookCheck.palette(scope):
		_swatch(layer, Color(hex), Vector2(x, y), false)
		x += 30
	var hexes := used.keys()
	hexes.sort_custom(func(a: String, b: String) -> bool: return LookCheck.lab(Color(a)).x < LookCheck.lab(Color(b)).x)
	_label(layer, "game colours (%d, %d off: crossed)" % [hexes.size(), off.size()], Vector2(16, y + 40))
	x = 16.0
	var row := y + 64
	for hex: String in hexes:
		if x > area.x - 30:
			x = 16.0
			row += 26
			if row > area.y - 20:
				break
		_swatch(layer, Color(hex), Vector2(x, row), off.has(hex))
		x += 26
	var drawn := [0]
	var count := func() -> void: drawn[0] += 1
	RenderingServer.frame_post_draw.connect(count)
	for i in 400:  # three drawn frames, but never hang on a window the OS stopped drawing
		if drawn[0] >= 3:
			break
		await Session.wait(0.05)
	RenderingServer.frame_post_draw.disconnect(count)
	if drawn[0] < 3:
		undrawn = true
		push_warning("look: the window is not drawn (covered?) — the comparison is stale")
	var out := tree.root.get_texture().get_image()
	layer.queue_free()
	return out


static func _label(layer: CanvasLayer, text: String, at: Vector2) -> void:
	var l := Label.new()
	l.text = text
	l.position = at
	l.add_theme_color_override("font_color", INK)
	l.add_theme_font_size_override("font_size", 18)
	layer.add_child(l)


## A picture fitted into `box`, keeping its proportions.
static func _picture(layer: CanvasLayer, tex: Texture2D, box: Rect2) -> void:
	var t := TextureRect.new()
	t.texture = tex
	t.expand_mode = TextureRect.EXPAND_IGNORE_SIZE
	t.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_CENTERED
	t.position = box.position
	t.size = box.size
	layer.add_child(t)


static func _swatch(layer: CanvasLayer, c: Color, at: Vector2, crossed: bool) -> void:
	var frame := ColorRect.new()
	frame.color = OFF if crossed else INK
	frame.position = at
	frame.size = Vector2(24, 24)
	layer.add_child(frame)
	var s := ColorRect.new()
	s.color = c
	s.position = Vector2(2, 2) if not crossed else Vector2(4, 4)
	s.size = Vector2(20, 20) if not crossed else Vector2(16, 16)
	frame.add_child(s)
	if crossed:
		var line := Line2D.new()
		line.points = PackedVector2Array([Vector2(0, 0), Vector2(24, 24)])
		line.width = 3
		line.default_color = OFF
		frame.add_child(line)


## `--golden=<dir>` (and `--golden-update`): the key views against tests/golden/.
static func golden(tree: SceneTree) -> void:
	var dir := Session.arg("golden")
	DirAccess.make_dir_recursive_absolute(dir)
	var update := not Session.arg("golden-update").is_empty()
	Wind.still = true  # compared pictures hold still: the sway would differ from run to run
	Wind.blow(0.0)
	var failed: Array[String] = []
	if not Session.arg("only").is_empty() and not GOLDEN.has(Session.arg("only")):
		printerr("golden: no key view for '%s' (%s)" % [Session.arg("only"), ", ".join(GOLDEN.keys())])
		tree.quit(2)
		return
	for island: String in GOLDEN:
		if not Session.arg("only").is_empty() and island != Session.arg("only"):
			continue
		var view: Array = []
		for v: Array in Audit.VIEWS[island]:
			if v[0] == GOLDEN[island]:
				view = v
		var scene: Node3D = await _open(tree, island)
		undrawn = false
		var img: Image = await _take(scene, view[1], view[2])
		if undrawn:  # a stale picture is never compared, and never becomes a golden one
			failed.append(str(view[0]) + ": the window was not drawn (covered?)")
			continue
		img.resize(GOLDEN_SIZE.x, GOLDEN_SIZE.y, Image.INTERPOLATE_LANCZOS)
		var file := "%s.png" % view[0]
		img.save_png(dir.path_join(file))
		var gold := ProjectSettings.globalize_path(GOLDEN_DIR).path_join(file)
		if update:
			DirAccess.make_dir_recursive_absolute(gold.get_base_dir())
			img.save_png(gold)
			print("golden: %s updated" % file)
			continue
		if not FileAccess.file_exists(gold):
			failed.append(file + ": no golden picture (run with --golden-update)")
			continue
		var d := LookCheck.image_diff(Image.load_from_file(gold), img)
		var ok := float(d["mean"]) <= MEAN_MAX and float(d["over"]) <= OVER_MAX
		print("golden: %-26s mean %.4f (max %.3f)  changed pixels %.2f%% (max %.1f%%)  %s" % [file, d["mean"], MEAN_MAX, float(d["over"]) * 100.0, OVER_MAX * 100.0, "ok" if ok else "CHANGED"])
		if not ok:
			failed.append(file)
	if not failed.is_empty():
		printerr("golden: changed — %s. Compare %s with %s; if the change is wanted and approved, run with --golden-update." % [", ".join(failed), dir, GOLDEN_DIR])
	tree.quit(1 if not failed.is_empty() else 0)
