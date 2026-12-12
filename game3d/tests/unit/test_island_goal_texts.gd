## LE-203: every goal IslandGoals can give has a hint text in ru and en, like Goals (test_goal_texts.gd).
extends GutTest

var _ru: Translation
var _en: Translation


func before_all() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	_ru = cat["ru"]
	_en = cat["en"]


func _assert_text(key: String) -> void:
	for t: Translation in [_ru, _en]:
		var text := str(t.get_message(key))
		assert_ne(text, "", t.locale + " missing " + key)
		assert_ne(text, key, t.locale + " text is the key itself: " + key)


func test_every_chain_spot_has_ru_and_en_text() -> void:
	assert_gt(IslandGoals.CHAINS.size(), 0)
	for island: String in IslandGoals.CHAINS:
		for spot: String in IslandGoals.CHAINS[island]:
			_assert_text("GOAL_ISLE_%s_%s" % [island.to_upper(), spot.to_upper()])


func test_hint_key_of_every_chain_step_has_text() -> void:
	for island: String in IslandGoals.CHAINS:
		var done := {}
		for spot: String in IslandGoals.CHAINS[island]:
			var g := IslandGoals.next(island, {"done": done})
			_assert_text(g["hint_key"])
			done[island + "/" + spot] = true
		_assert_text(IslandGoals.next(island, {"done": done})["hint_key"])


func test_sail_on_has_one_placeholder() -> void:
	_assert_text("GOAL_SAIL_ON")
	for t: Translation in [_ru, _en]:
		var text := str(t.get_message("GOAL_SAIL_ON"))
		assert_eq(text.count("%s"), 1, t.locale + " GOAL_SAIL_ON has exactly one %s")
		assert_eq(text.count("%"), 1, t.locale + " GOAL_SAIL_ON has no other % sign")
		assert_false((text % "X").is_empty(), t.locale + " GOAL_SAIL_ON formats")


func test_sail_free_exists() -> void:
	_assert_text("GOAL_SAIL_FREE")
