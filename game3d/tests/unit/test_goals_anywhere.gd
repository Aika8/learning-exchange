## LE-204: IslandGoals.anywhere — one entry point for the next goal on every island, from every flow state.
extends GutTest

const S := GameFlow.State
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


func _all_done() -> Dictionary:
	var done := {}
	for island: String in IslandGoals.CHAINS:
		for spot: String in IslandGoals.CHAINS[island]:
			done[island + "/" + spot] = true
	return done


## The 32 guard-fact combinations of test_goals.gd × day 1/2 × done none/all, on `island`.
func _contexts(island: String) -> Array:
	var out := []
	for bits in range(32):
		for day: int in [1, 2]:
			for done: Dictionary in [{}, _all_done()]:
				out.append({"cushion": bits & 1 != 0, "approved": bits & 2 != 0, "holding": bits & 4 != 0,
					"anchored": bits & 8 != 0, "traded_today": bits & 16 != 0, "day": day,
					"island": island, "done": done, "visits": {island: 1}})
	return out


## Away from Spark Harbour the flow is only ever PORT (arrival) or SAILING (leaving).
func _states(island: String) -> Array:
	return S.values() if island == "harbour" else [S.PORT, S.SAILING]


func _flow_at(state: int) -> GameFlow:
	var f := GameFlow.new()
	f.state = state as GameFlow.State
	return f


func test_never_stuck_on_any_island() -> void:
	var checked := 0
	for island: String in Ports.ORDER:
		var spots := _spots(island)
		for state: int in _states(island):
			for ctx: Dictionary in _contexts(island):
				var g := IslandGoals.anywhere(state, ctx)
				var where := "%s %s %s" % [island, GameFlow.name_of(state), ctx]
				assert_false(str(g.get("id", "")).is_empty(), where + ": a goal")
				assert_has(Ports.ORDER, g.get("island"), where + ": island")
				assert_true(g.has("to"), where + ": to")
				assert_eq(g.get("hint_key"), "GOAL_" + str(g.get("id")), where)
				if int(g["action"]) != Goals.NONE:
					assert_eq(_flow_at(state).refusal(g["action"], ctx), "", "%s → %s" % [where, g["id"]])
				if g["island"] == island:
					assert_has(spots, g["place"], "%s → %s at %s" % [where, g["id"], g["place"]])
				checked += 1
	assert_eq(checked, (S.size() + 2 * (Ports.ORDER.size() - 1)) * 128)


## The known gap (DECISIONS.md LE-204): cargo without an Anchor away from Spark Harbour — sailing is refused and there
## is no Exchange hall, yet the goal still points at the hall of Spark Harbour.
func test_cargo_without_anchor_away_points_at_the_harbour_hall() -> void:
	for island: String in Ports.ORDER:
		if island == "harbour":
			continue
		var ctx := {"cushion": true, "approved": true, "holding": true, "anchored": false, "day": 2,
			"island": island, "done": {}, "visits": {island: 1}}
		var g := IslandGoals.anywhere(S.PORT, ctx)
		assert_eq(g["id"], "SET_ANCHOR", island)
		assert_eq(g["island"], "harbour", island)


func test_harbour_explore_becomes_the_harbour_chain() -> void:
	var ctx := {"cushion": true, "approved": true, "day": 2, "done": {}, "visits": {}}
	var g := IslandGoals.anywhere(S.PORT, ctx)
	assert_eq(g, IslandGoals.next("harbour", ctx))
	assert_eq(g["island"], "harbour")


func test_harbour_day_goals_stay_as_goals_next() -> void:
	var g := IslandGoals.anywhere(S.PORT, {"day": 1})
	assert_eq(g["id"], "BUY_PROVISIONS")
	assert_eq(g["island"], "harbour")
	assert_eq(g["place"], "provisions")


func test_away_with_harbour_errands_due_sails_home() -> void:
	for island: String in Ports.ORDER:
		if island == "harbour":
			continue
		var g := IslandGoals.anywhere(S.PORT, {"day": 1, "island": island, "visits": {island: 1}})
		assert_eq(g["id"], IslandGoals.SAIL_HOME, island)
		assert_eq(g["hint_key"], "GOAL_SAIL_HOME")
		assert_eq(g["island"], island)
		assert_eq(g["place"], "ship")
		assert_eq(g["action"], S.SAILING)
		assert_eq(g["to"], "harbour")


func test_away_with_nothing_due_walks_the_island_chain() -> void:
	for island: String in Ports.ORDER:
		if island == "harbour":
			continue
		var ctx := {"cushion": true, "approved": true, "day": 2, "island": island, "done": {}, "visits": {island: 1}}
		assert_eq(IslandGoals.anywhere(S.PORT, ctx), IslandGoals.next(island, ctx), island)


func test_sail_home_has_words() -> void:
	assert_ne(tr("GOAL_SAIL_HOME"), "GOAL_SAIL_HOME")
