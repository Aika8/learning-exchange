## LE-202: IslandGoals — a chain of things to do on every island, then sail on to an island not yet seen.
extends GutTest

const HARBOUR := preload("res://scripts/harbour.gd")


func _spots(island: String) -> Dictionary:
	match island:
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
	fail_test("no spots for island " + island)
	return {}


func test_every_island_has_a_chain() -> void:
	for island: String in Ports.ORDER:
		assert_true(IslandGoals.CHAINS.has(island), island + " has a chain")
		assert_gt(IslandGoals.CHAINS.get(island, []).size(), 0, island + " chain is not empty")
	assert_eq(IslandGoals.CHAINS.size(), Ports.ORDER.size(), "no chain for an island outside Ports.ORDER")


func test_every_place_is_a_spot_of_its_island() -> void:
	for island: String in Ports.ORDER:
		var spots := _spots(island)
		assert_has(spots, "ship", island + " has a ship spot")
		for spot: String in IslandGoals.CHAINS[island]:
			assert_has(spots, spot, "%s/%s is a spot of %s" % [island, spot, island])


func test_chain_walks_to_sail_on_in_len_steps() -> void:
	for island: String in Ports.ORDER:
		var done := {}
		var ctx := {"done": done, "visits": {island: 1}}
		var steps := 0
		var g := IslandGoals.next(island, ctx)
		while g["id"] != IslandGoals.SAIL_ON and steps <= 20:
			assert_eq(g["island"], island)
			assert_eq(g["action"], Goals.NONE)
			assert_eq(g["to"], "")
			assert_eq(g["hint_key"], "GOAL_" + str(g["id"]))
			assert_eq(g["id"], "ISLE_%s_%s" % [island.to_upper(), str(g["place"]).to_upper()])
			done[island + "/" + str(g["place"])] = true
			steps += 1
			g = IslandGoals.next(island, ctx)
		assert_eq(steps, IslandGoals.CHAINS[island].size(), island + " chain length")
		assert_eq(g["place"], "ship")
		assert_eq(g["action"], GameFlow.State.SAILING)
		assert_eq(g["hint_key"], "GOAL_SAIL_ON")


func test_first_goal_is_first_spot_of_chain() -> void:
	for island: String in Ports.ORDER:
		var g := IslandGoals.next(island, {})
		assert_eq(g["place"], IslandGoals.CHAINS[island][0], island)


func _all_done(island: String) -> Dictionary:
	var done := {}
	for spot: String in IslandGoals.CHAINS[island]:
		done[island + "/" + spot] = true
	return done


## Every subset of visited islands: `to` is never the current island, is unvisited, is the first such after the
## current one in Ports.ORDER, and is "" only when every island was visited.
func test_sail_on_target() -> void:
	var n := Ports.ORDER.size()
	for island: String in Ports.ORDER:
		var at := Ports.ORDER.find(island)
		for mask in range(1 << n):
			var visits := {}
			for i in range(n):
				if mask & (1 << i):
					visits[Ports.ORDER[i]] = 1
			visits[island] = 1  # the captain stands there
			var g := IslandGoals.next(island, {"done": _all_done(island), "visits": visits})
			assert_eq(g["id"], IslandGoals.SAIL_ON)
			var to: String = g["to"]
			assert_ne(to, island)
			if visits.size() == n:
				assert_eq(to, "", "all visited")
				continue
			assert_ne(to, "", "some island unvisited: %s" % [visits])
			assert_false(visits.has(to), to + " is unvisited")
			for k in range(1, Ports.ORDER.find(to) - at + (n if Ports.ORDER.find(to) < at else 0)):
				assert_true(visits.has(Ports.ORDER[(at + k) % n]), "nothing unvisited before " + to)


func test_current_island_counts_as_visited() -> void:
	var visits := {}
	for id: String in Ports.ORDER:
		visits[id] = 1
	visits.erase("amber")
	var g := IslandGoals.next("amber", {"done": _all_done("amber"), "visits": visits})
	assert_eq(g["to"], "")


func test_unknown_island() -> void:
	var g := IslandGoals.next("atlantis", {})
	assert_push_error("unknown island")
	assert_eq(g["id"], IslandGoals.SAIL_ON)
	assert_eq(g["to"], "harbour")
	assert_eq(g["place"], "ship")
	assert_eq(g["action"], GameFlow.State.SAILING)
