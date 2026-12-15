## Pattern: Specification — what "follows the sheet" means, as checks a machine can run: every colour a role or an
## island uses is near a swatch of its sheets' palette; no balloon covers a drawn face; a key view did not change
## by more than a tolerance. Used by the tests (tests/unit/test_look_*.gd) and by `--sheet-check` / `--golden`
## (scripts/sheet_check.gd). The data: data/look/sheets.json (the palettes as written on the sheets), data/look/known.json
## (what the checks flagged when they were written: the follow-ups). See docs/design/look-check.md.
class_name LookCheck
extends RefCounted

const SHEETS_FILE := "res://data/look/sheets.json"
const KNOWN_FILE := "res://data/look/known.json"

static var _sheets: Dictionary = {}


## data/look/sheets.json, read once.
static func sheets() -> Dictionary:
	if _sheets.is_empty():
		var data: Variant = JSON.parse_string(FileAccess.get_file_as_string(SHEETS_FILE))
		_sheets = data if data is Dictionary else {}
	return _sheets


static func known() -> Dictionary:
	var data: Variant = JSON.parse_string(FileAccess.get_file_as_string(KNOWN_FILE))
	return data if data is Dictionary else {}


# ---------------------------------------------------------------- colours

## Every colour a built thing is painted with: hex → where (the first mesh and surface seen with it). Albedo of
## standard materials (times the vertex colours when they are the albedo), emission colours, and the colour
## uniforms of shader materials (stripes, flags). Labels and sprites are left out: they are words and pictures.
static func colours(root: Node) -> Dictionary:
	var out := {}
	var nodes: Array[Node] = [root]
	nodes.append_array(root.find_children("*", "MeshInstance3D", true, false))
	for n in nodes:
		var mi := n as MeshInstance3D
		if mi == null or mi.mesh == null or not mi.is_visible_in_tree():
			continue
		for s in mi.mesh.get_surface_count():
			var m := mi.get_active_material(s)
			var where := "%s#%d" % [root.get_path_to(mi), s]
			if m is BaseMaterial3D:
				var b := m as BaseMaterial3D
				if b.vertex_color_use_as_albedo and mi.mesh is ArrayMesh:
					var arrays := (mi.mesh as ArrayMesh).surface_get_arrays(s)
					var vc: Variant = arrays[Mesh.ARRAY_COLOR]
					if vc is PackedColorArray:
						for c: Color in vc as PackedColorArray:
							_add(out, c * b.albedo_color, where)
				else:
					_add(out, b.albedo_color, where)
				if b.emission_enabled:
					_add(out, b.emission, where + " glow")
			elif m is ShaderMaterial and (m as ShaderMaterial).shader != null:
				var sm := m as ShaderMaterial
				if sm.has_meta("vertex_colours") and mi.mesh is ArrayMesh:  # painted by its vertices (Wind.material)
					var painted: Variant = (mi.mesh as ArrayMesh).surface_get_arrays(s)[Mesh.ARRAY_COLOR]
					if painted is PackedColorArray:
						for c: Color in painted as PackedColorArray:
							_add(out, c, where)
				for u: Dictionary in sm.shader.get_shader_uniform_list():
					if int(u.get("hint", 0)) in [PROPERTY_HINT_COLOR_NO_ALPHA] or int(u.get("type", 0)) == TYPE_COLOR:
						var v: Variant = sm.get_shader_parameter(u["name"])
						if v == null:  # left at the shader's own default: that is the colour painted
							v = _default(sm.shader, str(u["name"]))
						if v is Color:
							_add(out, v, "%s %s" % [where, u["name"]])
						elif v is Vector3:
							_add(out, Color(v.x, v.y, v.z), "%s %s" % [where, u["name"]])
	return out


## A colour uniform's default as its shader's code writes it (`uniform vec3 name : source_color = vec3(r, g, b);`):
## the headless renderer compiles no shader, so the server has no defaults to give.
static func _default(shader: Shader, name: String) -> Variant:
	var re := RegEx.create_from_string("uniform\\s+vec[34]\\s+" + name + "\\s*:[^=;]*=\\s*vec[34]\\(([^)]*)\\)")
	var m := re.search(shader.code)
	if m == null:
		return null
	var n := m.get_string(1).split(",")
	if n.size() == 1:
		return Color(float(n[0]), float(n[0]), float(n[0]))
	return Color(float(n[0]), float(n[1]), float(n[2])) if n.size() >= 3 else null


static func _add(out: Dictionary, c: Color, where: String) -> void:
	var hex := c.to_html(false)
	if not out.has(hex):
		out[hex] = where


## CIE L*a*b* of an sRGB colour (D65).
static func lab(c: Color) -> Vector3:
	var lin := func(v: float) -> float: return pow((v + 0.055) / 1.055, 2.4) if v > 0.04045 else v / 12.92
	var r: float = lin.call(c.r)
	var g: float = lin.call(c.g)
	var b: float = lin.call(c.b)
	var x := (r * 0.4124 + g * 0.3576 + b * 0.1805) / 0.95047
	var y := r * 0.2126 + g * 0.7152 + b * 0.0722
	var z := (r * 0.0193 + g * 0.1192 + b * 0.9505) / 1.08883
	var f := func(t: float) -> float: return pow(t, 1.0 / 3.0) if t > 0.008856 else 7.787 * t + 16.0 / 116.0
	var fx: float = f.call(x)
	var fy: float = f.call(y)
	var fz: float = f.call(z)
	return Vector3(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))


## The distance between two colours as the eye sees it (CIE76 ΔE: about 2.3 is "just noticeable").
static func delta_e(a: Color, b: Color) -> float:
	return lab(a).distance_to(lab(b))


## The swatches of `scope` (a role, or an island as `island:<id>`): the palettes of its sheets, as written.
static func palette(scope: String) -> Array[String]:
	var data := sheets()
	var table: Dictionary = data.get("islands", {}) if scope.begins_with("island:") else data.get("roles", {})
	var out: Array[String] = []
	for sheet: String in table.get(scope.trim_prefix("island:"), []):
		for hex: String in (data.get("sheets", {}) as Dictionary).get(sheet, {}).get("palette", []):
			if not hex in out:
				out.append(hex)
	return out


## Whether `scope`'s sheets allow every grey between black and white (noir: "black, white and one red").
static func greys(scope: String) -> bool:
	var data := sheets()
	var table: Dictionary = data.get("islands", {}) if scope.begins_with("island:") else data.get("roles", {})
	for sheet: String in table.get(scope.trim_prefix("island:"), []):
		if bool((data.get("sheets", {}) as Dictionary).get(sheet, {}).get("greys", false)):
			return true
	return false


## Colours of `used` (hex → where) that are not near any swatch of `scope`'s palette and not an exception:
## hex → {where, nearest, de, shades} — a colour within ΔE 4 of one already found is one finding with it: it carries
## `same_as` (that colour) and is left out of `findings` (see `representatives`). Sorted by hex.
static func off_palette(scope: String, used: Dictionary, exceptions: Array[String] = []) -> Dictionary:
	var swatches := palette(scope)
	var tolerance := float(sheets().get("tolerance_de", 12.0))
	var grey_ok := greys(scope)
	var out := {}
	var keys := used.keys()
	keys.sort()
	for hex: String in keys:
		var c := Color(hex)
		if exceptions.any(func(e: String) -> bool: return delta_e(c, Color(e)) < 4.0):  # an exception and its jittered shades
			continue
		if grey_ok and absf(lab(c).y) < 4.0 and absf(lab(c).z) < 4.0:
			continue
		var best := INF
		var near := ""
		for s: String in swatches:
			var d := delta_e(c, Color(s))
			if d < best:
				best = d
				near = s
		if best > tolerance:
			var same := ""  # one shade jittered into many (island grass, rock) is one finding
			for k: String in out:
				if not out[k].has("same_as") and delta_e(c, Color(k)) < 4.0:
					same = k
					break
			if same.is_empty():
				out[hex] = {"where": used[hex], "nearest": near, "de": snappedf(best, 0.1), "shades": 1}
			else:
				out[same]["shades"] = int(out[same]["shades"]) + 1
				out[hex] = {"where": used[hex], "nearest": near, "de": snappedf(best, 0.1), "same_as": same}
	return out


## The findings of off_palette without the shades that belong to another one.
static func representatives(off: Dictionary) -> Array[String]:
	var out: Array[String] = []
	for k: String in off:
		if not off[k].has("same_as"):
			out.append(k)
	return out


## The colours `scope` paints with (built under `parent` for a moment): hex → where.
static func used(scope: String, parent: Node) -> Dictionary:
	var n := build(scope)
	if n == null:
		return {}
	parent.add_child(n)
	var out := colours(n)
	if scope.begins_with("island:"):
		out.merge(style_colours(scope.trim_prefix("island:")))
	n.free()
	return out


## What every machine check flags now, in data/look/known.json's shape.
static func findings(parent: Node) -> Dictionary:
	var palettes := {}
	for scope in scopes():
		var off := off_palette(scope, used(scope, parent), exceptions(scope))
		if not off.is_empty():
			palettes[scope] = representatives(off)
	var art := covered_faces(true)
	return {"palette": palettes, "balloons": art["covered"], "stale": art["stale"], "balloons_without_art": covered_faces(false)["covered"]}


## Palette exceptions written in DECISIONS.md for `scope`: lines `- palette exception: <scope> #<hex> — why`.
## An exception also covers the shades within ΔE 4 of it (one jittered colour of grass or rock is many hexes).
static func exceptions(scope: String) -> Array[String]:
	return exceptions_in(FileAccess.get_file_as_string(ProjectSettings.globalize_path("res://").path_join("../DECISIONS.md")), scope)


static func exceptions_in(text: String, scope: String) -> Array[String]:
	var out: Array[String] = []
	var re := RegEx.create_from_string("(?m)^- palette exception: (\\S+) #([0-9a-fA-F]{6})\\b")
	for m in re.search_all(text):
		if m.get_string(1) == scope:
			out.append(m.get_string(2).to_lower())
	return out


## The roles and islands sheets.json maps to sheets, as scopes.
static func scopes() -> Array[String]:
	var out: Array[String] = []
	for r: String in sheets().get("roles", {}):
		out.append(r)
	for i: String in sheets().get("islands", {}):
		out.append("island:" + i)
	return out


## Builds what `scope` paints, off screen: a role's figure (as the game dresses it) or an island's town.
static func build(scope: String) -> Node3D:
	if not scope.begins_with("island:"):
		return Costume.stand_in(scope, tint(scope))
	match scope.trim_prefix("island:"):
		"harbour":
			return Archipelago._spark_harbour(true)
		"silk":
			return Archipelago._silk_reach()
		"amber":
			return AmberCliff.build(true)
		"shorts":
			return ShortIsle.build(true)
		"crypto":
			return CryptoIsle.build(true)
		"index":
			return IndexIsle.build(true)
		"race":
			return RaceIsle.build(true)
		"pyramid":
			return PyramidIsle.build(true, 0)
		"ship":
			return Wayfarer.build(false)
	return null


## The coat a role is first dressed with in data/talks.json (its tint), white when no talk casts it.
static func tint(role: String) -> Color:
	var cast := ComicScript.read().cast
	for id: String in cast:
		if str(cast[id].get("role", "")) == role:
			return Color(str(cast[id].get("coat", "ffffff")))
	return Color.WHITE


## An island's technique colours (IslandStyle row: the line, the paper, the ramp, the wind) as hex → where.
static func style_colours(island: String) -> Dictionary:
	var out := {}
	var row := IslandStyle.of(island)
	for k: String in ["ink", "paper", "accent"]:
		if row.get(k) is Color:
			_add(out, row[k], "IslandStyle.%s.%s" % [island, k])
	if row.get("technique") != "ink":  # the ink technique does not read its ramp
		for c: Color in row.get("ramp", []):
			if c != Color.WHITE and c != Color.BLACK:  # placeholders the shader does not use
				_add(out, c, "IslandStyle.%s.ramp" % island)
	return out


# ---------------------------------------------------------------- balloons and faces

## Every place where a balloon covers a drawn face on a comic panel. A face is ComicShot.face_box of the portrait as
## it stands: where the panel renderer put it (ComicRender._place_faces) when the panel has its picture in art/comic,
## else where the page stands it (ComicFrame.setup); `use_art` false checks every panel as the page draws it without
## pictures (delete art/comic and that is the game). Returns {covered: ["talk/page-panel who", …], stale: […] — the
## picture's mouths (art/comic/tails.json) are not where the renderer would put the faces now, checked: faces looked at}.
## Balloons are laid out in every language the talk is shown in.
static func covered_faces(use_art: bool = true) -> Dictionary:
	var out := {"covered": [] as Array[String], "stale": [] as Array[String], "checked": 0}
	var data := ComicScript.read()
	var was := Locale.current()
	for id: String in data.talks:
		var page := ComicPage.new()
		page.script_data = data
		page.id = id
		page.speak = data.tongue(id)
		page._vars = ComicRender.SAMPLE
		var pages: Array = data.talks[id]["pages"]
		for p in pages.size():
			var panels: Array = pages[p]["panels"]
			var n := mini(panels.size(), 4)
			for i in n:
				_panel_faces(out, page, data.cast, panels[i], id, p, i, n, use_art)
		page.free()
	TranslationServer.set_locale(was)
	return out


static func _panel_faces(out: Dictionary, page: ComicPage, cast: Dictionary, panel: Dictionary, id: String, p: int, i: int, n: int, use_art: bool) -> void:
	var key := ComicShot.key(id, p, i)
	var shot := str(panel.get("shot", "two"))
	var who: Array = panel.get("cast", [])
	var lines: Array = panel.get("lines", [])
	var first := str(lines[0][0]) if not lines.is_empty() else (str(who[0]) if not who.is_empty() else "")
	if use_art and ComicPage.art(id, p, i) != null:  # the people are in the picture: drawn faces only in medium and close shots of one or two
		if not shot in ComicShot.FACES_SHOTS or who.size() > 2:
			return
		var face_of := {}
		for w: String in who:
			var face := str(cast[w].get("face", ""))
			if ComicFaces.has(face) and ComicFaces.texture(face, "neutral") != null:
				face_of[w] = true
		if face_of.is_empty():
			return
		var frame := Vector2(ComicShot.render_size(n, i)) / ComicShot.SCALE  # as the renderer measures it
		var places: Dictionary = ComicRender._place_faces(page, panel, cast, who, face_of, first, shot, frame)
		var tails: Dictionary = panel.get("tail", ComicPage.art_tails(id, p, i))
		var shown := panel.duplicate()
		shown["tail"] = tails
		for w: String in places:
			var at: Rect2 = places[w]
			var mouth := ComicShot.share(Vector2(at.get_center().x, at.position.y + at.size.y * ComicFaces.mouth(str(cast[w].get("face", "")))), frame)
			if tails.has(w) and Vector2(float(tails[w][0]), float(tails[w][1])).distance_to(Vector2(mouth[0], mouth[1])) > 0.02:
				(out["stale"] as Array).append("%s %s" % [key, w])
		var balloons := ComicRender._balloons(page, shown, cast, frame)  # every language the talk is shown in
		for w: String in places:
			out["checked"] = int(out["checked"]) + 1
			var head := ComicShot.face_box(places[w], ComicFaces.mouth(str(cast[w].get("face", ""))))
			for b: Rect2 in balloons:
				if b.intersects(head):
					(out["covered"] as Array).append("%s %s" % [key, w])
					break
		return
	var hit := {}
	for lang: String in (["ru", "en"] if page.speak.is_empty() else [page.speak]):  # no picture: the page stands the portraits itself
		TranslationServer.set_locale(lang)
		var f := ComicFrame.new()
		f.size = ComicShot.frame_size(n, i)
		f.setup(page, panel, cast, {}, 0, [])
		for w: String in f.actors:
			var a: Dictionary = f.actors[w]
			if a.get("node") is TextureRect:  # a drawn portrait; the stand-in doodle has no face to cover
				out["checked"] = int(out["checked"]) + 1
				var head := ComicShot.face_box(a["rect"], ComicFaces.mouth(str(a.get("face", ""))))
				for b: Dictionary in f.balloons:
					if (b["rect"] as Rect2).intersects(head):
						hit["%s %s" % [key, w]] = true
						break
		f.free()
	(out["covered"] as Array).append_array(hit.keys())


# ---------------------------------------------------------------- pictures

## How far apart two pictures are: {mean: the mean channel difference 0…1, over: the share of pixels where some
## channel differs by more than `step`}. Both are brought to the size of `a` first.
static func image_diff(a: Image, b: Image, step: float = 0.12) -> Dictionary:
	var x := a.duplicate() as Image
	var y := b.duplicate() as Image
	x.convert(Image.FORMAT_RGB8)
	y.convert(Image.FORMAT_RGB8)
	if y.get_size() != x.get_size():
		y.resize(x.get_width(), x.get_height(), Image.INTERPOLATE_BILINEAR)
	var total := 0.0
	var over := 0
	var w := x.get_width()
	var h := x.get_height()
	for j in h:
		for i in w:
			var p := x.get_pixel(i, j)
			var q := y.get_pixel(i, j)
			var d := maxf(absf(p.r - q.r), maxf(absf(p.g - q.g), absf(p.b - q.b)))
			total += (absf(p.r - q.r) + absf(p.g - q.g) + absf(p.b - q.b)) / 3.0
			if d > step:
				over += 1
	return {"mean": total / float(w * h), "over": float(over) / float(w * h)}
