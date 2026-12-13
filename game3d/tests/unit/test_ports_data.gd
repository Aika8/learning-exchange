## LE-237: the port registry (`Ports`, ADR-0032) as data — every island has a name in both languages, a berth off its
## rock and inside the world, a landing point, and a "ship" spot to sail on from. Reads the data; changes nothing.
extends GutTest

const HARBOUR := preload("res://scripts/harbour.gd")
const STRINGS := "res://i18n/strings.csv"
const AMBER := "res://i18n/amber.csv"
const MIN_GAP := 20.0  ## no two berths closer than this, in metres
const LANDING_NEAR := 60.0  ## a landing lies this close to its own berth, in metres


## key -> {"ru": text, "en": text} from one CSV file.
func _rows(path: String) -> Dictionary:
	var rows := {}
	var f := FileAccess.open(path, FileAccess.READ)
	assert_not_null(f, path + " opens")
	if f == null:
		return rows
	var header := f.get_csv_line()
	var ru := header.find("ru")
	var en := header.find("en")
	assert_true(ru > 0 and en > 0, path + " has ru and en columns")
	while not f.eof_reached():
		var line := f.get_csv_line()
		if line.size() == 0 or line[0].strip_edges().is_empty():
			continue
		rows[line[0]] = {"ru": line[ru] if line.size() > ru else "", "en": line[en] if line.size() > en else ""}
	return rows


func _flat(v: Vector3) -> Vector2:
	return Vector2(v.x, v.z)


## The "ship" spots of each island, as the port scene picks them in `_spots()`.
func _spots_of(id: String) -> Dictionary:
	match id:
		"harbour":
			return HARBOUR.HARBOUR_SPOTS
		"silk":
			return HARBOUR.SILK_SPOTS
		"amber":
			return HARBOUR.amber_spots()
		"shorts":
			return HARBOUR.shorts_spots()
		"crypto":
			return HARBOUR.crypto_spots()
		"index":
			return HARBOUR.index_spots()
		"race":
			return HARBOUR.race_spots()
		"pyramid":
			return HARBOUR.pyramid_spots()
	return {}


func test_order_and_registry_hold_the_same_ids() -> void:
	var all := Ports.all()
	for id: String in Ports.ORDER:
		assert_has(all, id, "Ports.all() has " + id)
	for id: String in all.keys():
		assert_has(Ports.ORDER, id, "Ports.ORDER has " + id)
	assert_eq(all.size(), Ports.ORDER.size(), "no id twice in ORDER")


func test_every_island_has_a_name_in_russian_and_english() -> void:
	var strings := _rows(STRINGS)
	var amber := _rows(AMBER)
	for id: String in Ports.ORDER:
		var key: String = Ports.all()[id]["name"]
		var rows: Dictionary = amber if id == AmberCliff.ID else strings
		assert_has(rows, key, id + ": " + key + " is in " + (AMBER if id == AmberCliff.ID else STRINGS))
		if rows.has(key):
			assert_false(String(rows[key]["ru"]).strip_edges().is_empty(), key + " has ru text")
			assert_false(String(rows[key]["en"]).strip_edges().is_empty(), key + " has en text")


func test_every_berth_lies_off_its_rock_and_inside_the_world() -> void:
	for id: String in Ports.ORDER:
		var p: Dictionary = Ports.all()[id]
		var berth: Vector3 = p["berth"]
		var off := _flat(berth).distance_to(_flat(p["centre"]))
		assert_gt(off, float(p["radius"]), id + ": berth %.1f m from the centre, outside the radius %.1f" % [off, p["radius"]])
		var out := _flat(berth).distance_to(_flat(Ports.WORLD_CENTRE))
		assert_lt(out, Ports.WORLD_RADIUS, id + ": berth %.1f m out, within WORLD_RADIUS" % out)


func test_no_two_berths_are_closer_than_twenty_metres() -> void:
	for i in Ports.ORDER.size():
		for j in range(i + 1, Ports.ORDER.size()):
			var a: String = Ports.ORDER[i]
			var b: String = Ports.ORDER[j]
			var gap := Ports.berth(a).distance_to(Ports.berth(b))
			assert_gte(gap, MIN_GAP, "%s and %s berths %.1f m apart" % [a, b, gap])


func test_has_knows_the_registry_and_nothing_else() -> void:
	for id: String in Ports.ORDER:
		assert_true(Ports.has(id), id)
	assert_false(Ports.has("atlantis"))


## `Archipelago.spawn_point` answers every island: the six far isles by their own SPAWN, Silk Reach by its dock, and
## the harbour by the "pier" branch — so every port of ORDER is landable, none is excluded. The landing must lie near
## the island's own berth: an id without its own branch falls through to the home pier, hundreds of metres away.
func test_the_captain_can_land_on_every_island() -> void:
	for id: String in Ports.ORDER:
		var at: Array = Archipelago.spawn_point(id, "pier")
		assert_eq(at.size(), 2, id + ": [position, yaw]")
		if at.size() == 2:
			assert_true(at[0] is Vector3, id + ": a point to stand on")
			if at[0] is Vector3:
				var gap := _flat(at[0]).distance_to(_flat(Ports.berth(id)))
				assert_lt(gap, LANDING_NEAR, "%s: lands %.0f m from its own berth" % [id, gap])
	assert_eq(Archipelago.spawn_point("harbour", "pier")[0], Archipelago.PIER_END + Vector3(-6, 0.5, 0), "home lands at the pier")


func test_every_island_has_a_ship_spot_to_sail_on() -> void:
	for id: String in Ports.ORDER:
		var spots := _spots_of(id)
		assert_has(spots, "ship", id + " has a ship spot")
		if spots.has("ship"):
			assert_true(spots["ship"][0] is Vector3, id + ": the ship spot has a position")
