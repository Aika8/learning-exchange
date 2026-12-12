## LE-205: every refusal of GameFlow, on every island, names a goal that can be done there (or in Spark Harbour).
extends GutTest

const FLOW_SRC := "res://scripts/core/game_flow.gd"
const HARBOUR := preload("res://scripts/harbour.gd")

var _ru: Translation
var _en: Translation


func before_all() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	_ru = cat["ru"]
	_en = cat["en"]


## The refusal keys game_flow.gd can return, read from its source so a new key cannot be forgotten here.
func _refusal_keys() -> Array:
	var src := FileAccess.get_file_as_string(FLOW_SRC)
	var re := RegEx.create_from_string("return \"(FLOW_[A-Z0-9_]+)\"")
	var out := []
	for m in re.search_all(src):
		if not out.has(m.get_string(1)):
			out.append(m.get_string(1))
	return out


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


func _assert_text(key: String, where: String) -> void:
	for t: Translation in [_ru, _en]:
		var text := str(t.get_message(key))
		assert_ne(text, "", "%s: %s missing %s" % [where, t.locale, key])
		assert_ne(text, key, "%s: %s text is the key itself: %s" % [where, t.locale, key])


func test_source_has_refusal_keys() -> void:
	assert_gt(_refusal_keys().size(), 0)


func test_every_refusal_on_every_island_has_a_reachable_goal() -> void:
	var checked := 0
	for key: String in _refusal_keys():
		for island: String in Ports.ORDER:
			var spots := _spots(island)
			var g := IslandGoals.for_refusal(key, island)
			var where := "%s on %s → %s" % [key, island, g.get("id")]
			assert_false(str(g.get("id", "")).is_empty(), where + ": an id")
			assert_eq(g.get("hint_key"), "GOAL_" + str(g.get("id")), where)
			_assert_text(g["hint_key"], where)
			assert_true(g["island"] == "harbour" or spots.has(g["place"]), "%s at %s" % [where, g["place"]])
			var a := int(g["action"])
			assert_true(a == Goals.NONE or GameFlow.State.values().has(a), "%s action %d" % [where, a])
			checked += 1
	assert_eq(checked, _refusal_keys().size() * Ports.ORDER.size())


func test_in_the_harbour_it_is_goals_for_refusal() -> void:
	for key: String in _refusal_keys():
		var g := IslandGoals.for_refusal(key, "harbour")
		assert_eq(g.get("island"), "harbour", key)
		var rest := g.duplicate()
		rest.erase("island")
		assert_eq(rest, Goals.for_refusal(key), key)


func test_away_harbour_facts_sail_home() -> void:
	for island: String in Ports.ORDER:
		if island == "harbour":
			continue
		for key: String in ["FLOW_NEED_PROVISIONS", "FLOW_NEED_PLAN"]:
			var g := IslandGoals.for_refusal(key, island)
			assert_eq(g["id"], IslandGoals.SAIL_HOME, "%s on %s" % [key, island])
			assert_eq(g["place"], "ship")
			assert_eq(g["to"], "harbour")
			assert_eq(g["island"], island)
			assert_eq(g["action"], GameFlow.State.SAILING)


func test_away_no_same_is_the_islands_next_goal() -> void:
	for island: String in Ports.ORDER:
		if island == "harbour":
			continue
		var ctx := {"done": {}, "visits": {island: 1}}
		assert_eq(IslandGoals.for_refusal("FLOW_NO_SAME", island, ctx), IslandGoals.next(island, ctx), island)


func test_away_anchor_stays_in_the_harbour_exchange() -> void:
	var g := IslandGoals.for_refusal("FLOW_NEED_ANCHOR", "amber")
	assert_eq(g["id"], "SET_ANCHOR")
	assert_eq(g["island"], "harbour")
	assert_eq(g["place"], "exchange")
