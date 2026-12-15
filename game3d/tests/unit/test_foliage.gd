## Trees built in code (Foliage) and the wind they sway in (Wind): a tree is a stem and a crown of its own shape,
## painted only with the colours it was given, standing still at the foot and moving most at the top.
extends GutTest

const LEAF := Color("8fbf5e")
const BARK := Color("5e3b28")


func after_each() -> void:
	Wind.still = false
	Wind.blow(Wind.CALM)


func _arrays(tree: Node3D, part: String) -> Array:
	var mi: MeshInstance3D = tree.get_node(part)
	return (mi.mesh as ArrayMesh).surface_get_arrays(0)


func test_a_leafy_tree_is_a_stem_and_a_crown_of_several_masses() -> void:
	var t := Foliage.leafy(7, 2.5, 1.4, [LEAF], BARK)
	autofree(t)
	assert_eq(t.get_child_count(), 2, "two meshes: the stem a walker meets, the crown overhead")
	var trunk := (t.get_node("Trunk") as MeshInstance3D).get_aabb()
	var crown := (t.get_node("Crown") as MeshInstance3D).get_aabb()
	assert_lt(trunk.size.x, 0.9, "the stem is slender: its collider is not a hull over the boughs")
	assert_almost_eq(trunk.position.y, 0.0, 0.05, "and stands on the ground")
	assert_gt(crown.position.y, 1.5, "the crown and its boughs are above a walker's head")
	assert_gt(crown.size.x, 2.0, "a crown as wide as asked")
	assert_between(crown.end.y, 3.5, 5.0, "as tall as a tree of that trunk")
	var verts: PackedVector3Array = _arrays(t, "Crown")[Mesh.ARRAY_VERTEX]
	assert_gt(verts.size(), 600, "several masses of leaves, not one ball")


func test_the_same_seed_builds_the_same_tree_and_another_seed_another() -> void:
	var a := Foliage.leafy(7, 2.5, 1.4, [LEAF], BARK)
	var b := Foliage.leafy(7, 2.5, 1.4, [LEAF], BARK)
	var c := Foliage.leafy(8, 2.5, 1.4, [LEAF], BARK)
	autofree(a)
	autofree(b)
	autofree(c)
	assert_eq(_arrays(a, "Crown")[Mesh.ARRAY_VERTEX], _arrays(b, "Crown")[Mesh.ARRAY_VERTEX])
	assert_ne(_arrays(a, "Crown")[Mesh.ARRAY_VERTEX], _arrays(c, "Crown")[Mesh.ARRAY_VERTEX], "no two trees alike")


func test_a_tree_is_painted_only_with_the_colours_it_was_given() -> void:
	var shades: Array[Color] = [Color("5f6a3a"), Color("6f7a44"), Color("7f8a4e")]
	for tree: Node3D in [Foliage.leafy(3, 3.0, 1.6, shades, BARK), Foliage.conifer(3, 4.0, shades, BARK)]:
		autofree(tree)
		var seen := {}
		for mi: MeshInstance3D in tree.find_children("*", "MeshInstance3D", true, false):
			for c: Color in (mi.mesh as ArrayMesh).surface_get_arrays(0)[Mesh.ARRAY_COLOR] as PackedColorArray:
				seen[c.to_html(false)] = true
		var allowed := {BARK.to_html(false): true}
		for s in shades:
			allowed[s.to_html(false)] = true
		for hex: String in seen:
			assert_true(allowed.has(hex), "#%s is not a colour the tree was given (no blends, no rounding)" % hex)
		assert_eq(seen.size(), allowed.size(), "and every shade is used")


func test_the_foot_stands_and_the_top_follows_the_wind() -> void:
	for tree: Node3D in [Foliage.leafy(5, 2.5, 1.4, [LEAF], BARK), Foliage.conifer(5, 4.0, [LEAF, LEAF, LEAF], BARK)]:
		autofree(tree)
		var lowest := 1.0
		var highest := 0.0
		for mi: MeshInstance3D in tree.find_children("*", "MeshInstance3D", true, false):
			var arrays := (mi.mesh as ArrayMesh).surface_get_arrays(0)
			var verts: PackedVector3Array = arrays[Mesh.ARRAY_VERTEX]
			var uvs: PackedVector2Array = arrays[Mesh.ARRAY_TEX_UV]
			for i in verts.size():
				if verts[i].y < 0.05:
					lowest = minf(lowest, uvs[i].x)
					assert_lt(uvs[i].x, 0.05, "a vertex on the ground does not move")
				highest = maxf(highest, uvs[i].x)
		assert_gt(highest, 0.9, "the top moves most")


func test_a_conifer_has_a_skirt_for_each_shade_each_its_own_mesh() -> void:
	var t := Foliage.conifer(2, 4.0, [LEAF, LEAF.lightened(0.06), LEAF.lightened(0.12)], BARK)
	autofree(t)
	assert_eq(t.get_child_count(), 4, "the stem and three skirts")
	var below := -1.0
	for k in 3:
		var box := (t.get_node("Crown%d" % k) as MeshInstance3D).get_aabb()
		assert_gt(box.position.y, below, "each skirt sits higher than the one under it")
		below = box.position.y
	assert_almost_eq((t.get_node("Crown2") as MeshInstance3D).get_aabb().end.y, 4.0, 0.2, "the top one is the point")


func test_every_tree_shares_the_one_wind_material_and_the_wind_reaches_it() -> void:
	var a := Foliage.leafy(1, 2.5, 1.4, [LEAF], BARK)
	var b := Foliage.conifer(1, 4.0, [LEAF], BARK)
	autofree(a)
	autofree(b)
	var m := (a.get_node("Crown") as MeshInstance3D).material_override as ShaderMaterial
	assert_same(m, (b.get_node("Trunk") as MeshInstance3D).material_override, "one material for every tree")
	Wind.blow(Wind.STORM, Vector3(0, 0, 1))
	assert_almost_eq(m.get_shader_parameter("wind") as Vector3, Vector3(0, 0, Wind.STORM), Vector3.ONE * 0.001)
	Wind.still = true
	Wind.blow(Wind.CALM)
	assert_eq(m.get_shader_parameter("wind"), Vector3.ZERO, "pictures that are compared hold still")


func test_a_storm_blows_harder_than_a_calm_day() -> void:
	var root := Node3D.new()
	add_child_autofree(root)
	Archipelago.weather(root, 1.0)
	assert_almost_eq(Wind.strength, Wind.STORM, 0.001)
	Archipelago.weather(root, 0.0)
	assert_almost_eq(Wind.strength, Wind.CALM, 0.001)


func test_the_islands_trees_are_these_trees() -> void:
	var rng := RandomNumberGenerator.new()
	rng.seed = 4
	for t: Node3D in [Proc.round_tree(rng), Proc.tree(rng), IndexIsle.linden(Vector3.ZERO, 2)]:
		autofree(t)
		assert_not_null(t.get_node_or_null("Trunk"))
		assert_gt(t.find_children("Crown*", "MeshInstance3D", true, false).size(), 0)


func test_a_conifer_is_as_tall_and_as_wide_as_the_cones_it_replaced() -> void:
	var rng := RandomNumberGenerator.new()
	for seed_value in 6:
		rng.seed = seed_value
		var twin := RandomNumberGenerator.new()
		twin.seed = seed_value
		var h := twin.randf_range(2.2, 4.0)
		var t := Proc.tree(rng)
		autofree(t)
		var box := AABB()
		for mi: MeshInstance3D in t.find_children("*", "MeshInstance3D", true, false):
			box = box.merge(mi.get_aabb()) if box.size != Vector3.ZERO else mi.get_aabb()
		assert_almost_eq(box.end.y, h * 1.06, 0.05, "as tall as before")
		assert_between(maxf(box.size.x, box.size.z) * 0.5, h * 0.3, h * 0.52, "its skirts reach about as far as the widest cone did (0.42 h)")
		twin.randf()  # the second draw of the old tree: its green
		assert_eq(rng.randf(), twin.randf(), "and it took two draws from the shared generator, as ever")


func test_ashore_the_wind_is_calm_whatever_the_voyage_was() -> void:
	Wind.blow(Wind.STORM)
	var scene: Node3D = (load("res://scenes/harbour.tscn") as PackedScene).instantiate()
	add_child_autofree(scene)
	assert_almost_eq(Wind.strength, Wind.CALM, 0.001)
