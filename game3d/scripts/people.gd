## The people who are real models: a role that has `people/<role>.glb` (built by tools/people/build_role.py from
## tools/people/roles.json) is that model, moved by `Actor` with the clips of `people/clips.res`. Until Aika has
## chosen how people are drawn (ADR-0048, Proposed) they show only with `-- --rigged`; without it every role is
## the figure built in code, as before.
class_name People
extends RefCounted

const DIR := "res://people/"

static var forced := -1  ## tests: 1 = on, 0 = off, −1 = by the command line


static func on() -> bool:
	return forced == 1 if forced >= 0 else "--rigged" in OS.get_cmdline_user_args()


## True when `role` is to be shown as its model.
static func has(role: String) -> bool:
	return on() and not role.is_empty() and ResourceLoader.exists(DIR + role + ".glb")


## The model of `role`: faces +z, feet at its origin, a Skeleton3D with the game's bone names under it.
static func build(role: String) -> Node3D:
	var person := (load(DIR + role + ".glb") as PackedScene).instantiate() as Node3D
	person.name = "Person"
	person.set_meta("rigged", role)
	for mi: MeshInstance3D in person.find_children("*", "MeshInstance3D", true, false):
		mi.extra_cull_margin = 0.5  # a pose reaches further than the mesh's box at rest
		for surface in mi.mesh.get_surface_count():
			var m := mi.mesh.surface_get_material(surface) as BaseMaterial3D
			if m != null and m.transparency != BaseMaterial3D.TRANSPARENCY_DISABLED:
				# nothing may be blended: the island's ink pass paints over it (today the models carry no textures at all)
				m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA_SCISSOR
				m.alpha_scissor_threshold = 0.5
	return person
