## Trees built in code as trees, not as a ball or cones on a stick: a tapering trunk with a bend and forks, a crown
## of several leaf masses of different size and shade (lighter above, darker below), or the drooping tiers of a
## conifer. Each tree is two meshes (Trunk: the stem a walker can bump into; Crown: boughs and leaves overhead, a conifer's skirts one each,
## so colliders made from the meshes follow what is seen) drawn with the one wind material, so the crown sways and every
## mass bobs on its own (`shaders/foliage.gdshader`, `Wind`). Colours are vertex colours of the island's palette.
## Every tree is its own shape from its own seed; the same seed builds the same tree.
class_name Foliage
extends RefCounted

const SHADER := "res://shaders/foliage.gdshader"


## A leafy tree: `height` of the trunk to where the crown sits, `spread` the crown's radius, `leaves` the crown's
## colours from the masses underneath to the ones on top (one colour = a crown of one colour; only colours of the
## island's palette, never a blend), `bark` the trunk. `clipped` keeps the crown a tidy ball (a town tree).
static func leafy(seed_value: int, height: float, spread: float, leaves: Array[Color], bark: Color, trunk: float = 0.2, clipped: bool = false) -> Node3D:
	var rng := RandomNumberGenerator.new()
	rng.seed = seed_value
	var top := height + spread * 1.5
	var t := Node3D.new()
	var lean := Vector3(rng.randf_range(-0.12, 0.12), 0, rng.randf_range(-0.12, 0.12)) * (0.4 if clipped else 1.0)
	var heart := Vector3(lean.x * height, height + spread * 0.55, lean.z * height)
	# trunk: three rings with a bend, then two or three boughs into the crown
	var st := _begin()
	var spine: Array[Vector3] = [Vector3.ZERO, Vector3(lean.x * height * 0.3 + rng.randf_range(-0.06, 0.06), height * 0.45, lean.z * height * 0.3 + rng.randf_range(-0.06, 0.06)), Vector3(lean.x * height, height * 0.92, lean.z * height)]
	_limb(st, spine, [trunk * 1.25, trunk * 0.9, trunk * 0.7], bark, top, 6)
	var boughs := 2 if clipped else rng.randi_range(2, 3)
	var turn := rng.randf() * TAU
	var masses: Array[Array] = []  # [centre, radius]
	var boughs_at: Array[Array] = []  # the boughs are drawn with the crown: the Trunk mesh is the stem a walker meets
	for i in boughs:
		var a := turn + TAU * i / boughs + rng.randf_range(-0.4, 0.4)
		var reach := spread * (0.35 if clipped else rng.randf_range(0.5, 0.8))
		var tip := heart + Vector3(cos(a) * reach, rng.randf_range(-0.25, 0.15) * spread, sin(a) * reach)
		boughs_at.append([spine[2] - Vector3(0, height * 0.12, 0), spine[2].lerp(tip, 0.55) + Vector3(0, 0.1, 0), tip])
		masses.append([tip, spread * (0.62 if clipped else rng.randf_range(0.5, 0.68))])
	t.add_child(_end(st, "Trunk"))
	# crown: the heart, a mass on each bough, a cap, and small ones filling the gaps
	masses.append([heart, spread * (0.95 if clipped else 0.8)])
	masses.append([heart + Vector3(rng.randf_range(-0.2, 0.2), 0.55, rng.randf_range(-0.2, 0.2)) * spread, spread * (0.6 if clipped else rng.randf_range(0.45, 0.6))])
	if not clipped:
		for i in rng.randi_range(1, 3):
			var a := rng.randf() * TAU
			masses.append([heart + Vector3(cos(a) * spread * 0.75, rng.randf_range(-0.1, 0.45) * spread, sin(a) * spread * 0.75), spread * rng.randf_range(0.32, 0.45)])
	st = _begin()
	for bough: Array in boughs_at:
		_limb(st, bough, [trunk * 0.5, trunk * 0.36, trunk * 0.22], bark, top, 5)
	var low := heart.y - spread * 0.5
	var high := heart.y + spread * 0.9
	for m: Array in masses:
		var c: Vector3 = m[0]
		var lit := clampf((c.y - low) / maxf(0.01, high - low), 0.0, 1.0)
		_mass(st, rng, c, float(m[1]), leaves[clampi(int(lit * leaves.size()), 0, leaves.size() - 1)], top, 0.84 if clipped else rng.randf_range(0.7, 0.86))
	t.add_child(_end(st, "Crown"))
	t.set_meta("trunk", [trunk * 1.25, height])
	return t


## A conifer: a straight trunk and a skirt for each colour of `leaves` (lowest first) that droops, each with a
## ragged hem, the top one a point.
static func conifer(seed_value: int, height: float, leaves: Array[Color], bark: Color) -> Node3D:
	var rng := RandomNumberGenerator.new()
	rng.seed = seed_value
	var t := Node3D.new()
	var lean := Vector3(rng.randf_range(-0.05, 0.05), 0, rng.randf_range(-0.05, 0.05))
	var st := _begin()
	_limb(st, [Vector3.ZERO, lean * height * 0.5 + Vector3(0, height * 0.5, 0), lean * height + Vector3(0, height * 0.96, 0)], [0.24, 0.16, 0.05], bark, height, 6)
	t.add_child(_end(st, "Trunk"))
	var bare := height * 0.2
	var tiers := leaves.size()
	for k in tiers:  # a mesh a tier: a collider made from it is that skirt, not a hull over all of them
		st = _begin()
		var f := float(k) / tiers
		var hem_y := lerpf(bare, height * 0.78, f)
		var tip_y := height if k == tiers - 1 else minf(height, hem_y + height * lerpf(0.42, 0.3, f))
		var r := height * lerpf(0.4, 0.14, f) * rng.randf_range(0.9, 1.1)
		_skirt(st, rng, lean * hem_y + Vector3(0, hem_y, 0), lean * tip_y + Vector3(0, tip_y, 0), r, leaves[k], height)
		t.add_child(_end(st, "Crown%d" % k))
	t.set_meta("trunk", [0.24, height * 0.5])
	return t


static func _begin() -> SurfaceTool:
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	return st


static func _end(st: SurfaceTool, name: String) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	mi.name = name
	mi.mesh = st.commit()
	mi.material_override = Wind.material(SHADER)
	mi.extra_cull_margin = 0.7  # the sway carries the top further than the mesh's own box in a storm
	return mi


## How much a point at height `y` of a tree `top` tall follows the wind: the foot stands, the top goes furthest.
static func _follow(y: float, top: float) -> float:
	return clampf(y / maxf(0.01, top), 0.0, 1.0)


## A limb through `spine` (three points) with the radii at each, `sides` round, closed at the tip.
static func _limb(st: SurfaceTool, spine: Array, radii: Array, colour: Color, top: float, sides: int) -> void:
	var rings: Array[PackedVector3Array] = []
	for i in spine.size():
		var p: Vector3 = spine[i]
		var along: Vector3 = ((spine[mini(i + 1, spine.size() - 1)] as Vector3) - (spine[maxi(i - 1, 0)] as Vector3)).normalized()
		var u := along.cross(Vector3.RIGHT if absf(along.x) < 0.9 else Vector3.FORWARD).normalized()
		var v := along.cross(u)
		var ring := PackedVector3Array()
		for s in sides:
			var a := TAU * s / sides
			ring.append(p + (u * cos(a) + v * sin(a)) * float(radii[i]))
		rings.append(ring)
	for i in rings.size() - 1:
		for s in sides:
			var n := (s + 1) % sides
			_quad(st, rings[i][s], rings[i][n], rings[i + 1][n], rings[i + 1][s], spine[i], spine[i + 1], colour, top, 0.0)
	var last: Vector3 = spine[-1]
	for s in sides:
		_tri(st, rings[-1][s], rings[-1][(s + 1) % sides], last, last, last, last, colour, top, 0.0, true)


## One mass of leaves: a lumpy ball round `c`, flattened by `squash`, every vertex pushed in or out a little.
static func _mass(st: SurfaceTool, rng: RandomNumberGenerator, c: Vector3, r: float, colour: Color, top: float, squash: float) -> void:
	var rings := 5
	var segs := 8
	var phase := rng.randf()
	var turn := rng.randf() * TAU
	var grid: Array[PackedVector3Array] = []
	for i in rings + 1:
		var lat := PI * i / rings
		var row := PackedVector3Array()
		for s in segs:
			var lon := turn + TAU * (s + 0.5 * (i % 2)) / segs
			var bump := 1.0 if i == 0 or i == rings else rng.randf_range(0.84, 1.14)
			row.append(c + Vector3(sin(lat) * cos(lon), cos(lat) * squash, sin(lat) * sin(lon)) * r * bump)
		grid.append(row)
	for i in rings:
		for s in segs:
			var n := (s + 1) % segs
			if i == 0:
				_tri(st, grid[0][0], grid[1][n], grid[1][s], c, c, c, colour, top, phase, false)
			elif i == rings - 1:
				_tri(st, grid[i][s], grid[i][n], grid[rings][0], c, c, c, colour, top, phase, false)
			else:
				_quad(st, grid[i][s], grid[i][n], grid[i + 1][n], grid[i + 1][s], c, c, colour, top, phase)


## One tier of a conifer: a cone from a ragged, drooping hem round `hem` up to `tip`.
static func _skirt(st: SurfaceTool, rng: RandomNumberGenerator, hem: Vector3, tip: Vector3, r: float, colour: Color, top: float) -> void:
	var sides := 9
	var phase := rng.randf()
	var turn := rng.randf() * TAU
	var rim := PackedVector3Array()
	for s in sides:
		var a := turn + TAU * s / sides
		var out := r * rng.randf_range(0.82, 1.15)
		rim.append(hem + Vector3(cos(a) * out, -r * 0.1, sin(a) * out))  # ragged in outline, level in height: its hull is its shape
	var axis := hem.lerp(tip, 0.3)
	for s in sides:
		var n := (s + 1) % sides
		_tri(st, rim[s], tip, rim[n], axis, axis, axis, colour, top, phase, false)  # the outside
		_tri(st, rim[n], hem + Vector3(0, r * 0.12, 0), rim[s], axis + Vector3(0, r, 0), axis + Vector3(0, r, 0), axis + Vector3(0, r, 0), colour, top, phase, false)  # the underside


static func _quad(st: SurfaceTool, a: Vector3, b: Vector3, c: Vector3, d: Vector3, from_low: Vector3, from_high: Vector3, colour: Color, top: float, phase: float) -> void:
	_tri(st, a, c, b, from_low, from_high, from_low, colour, top, phase, false)
	_tri(st, a, d, c, from_low, from_high, from_high, colour, top, phase, false)


## A triangle whose normals point away from the given centres (round shading); wound to face outwards.
static func _tri(st: SurfaceTool, a: Vector3, b: Vector3, c: Vector3, ca: Vector3, cb: Vector3, cc: Vector3, colour: Color, top: float, phase: float, flat: bool) -> void:
	var face := (b - a).cross(c - a)
	var out := (a + b + c) / 3.0 - (ca + cb + cc) / 3.0
	var pts := [a, b, c]
	var centres := [ca, cb, cc]
	if face.dot(out) > 0.0 and not flat:  # Godot's front faces are clockwise: turn it so the face looks outwards
		pts = [a, c, b]
		centres = [ca, cc, cb]
	elif flat and face.y > 0.0:
		pts = [a, c, b]
	for i in 3:
		var p: Vector3 = pts[i]
		var n := Vector3.UP if flat else (p - (centres[i] as Vector3)).normalized()
		st.set_normal(n if n.length() > 0.5 else Vector3.UP)
		st.set_color(_exact(colour))
		st.set_uv(Vector2(_follow(p.y, top), phase))
		st.add_vertex(p)


## The colour as the mesh will keep it: vertex colours are stored in 8 bits and cut, not rounded, so a shade that
## is a blend would come out one step darker than the same colour on a material.
static func _exact(c: Color) -> Color:
	return Color((roundf(c.r * 255.0) + 0.25) / 255.0, (roundf(c.g * 255.0) + 0.25) / 255.0, (roundf(c.b * 255.0) + 0.25) / 255.0)
