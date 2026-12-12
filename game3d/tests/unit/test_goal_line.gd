## LE-212: the "What next?" line of every goal is ready to show — in ru and en, no `%s` left, never a bare key.
extends GutTest

const GOALS_TEST := preload("res://tests/unit/test_goals.gd")

var _words := {}  ## locale → [Translation of strings.csv, Translation of amber.csv]


func before_all() -> void:
	var game := Locale.load_catalogue(Locale.CATALOGUE)
	var amber := Locale.load_catalogue(IslandTongue.WORDS["fr"])  # AMB_TITLE: the game adds these to TranslationServer
	for locale: String in Locale.LOCALES:
		_words[locale] = [game[locale], amber[locale]]


func _translate(locale: String) -> Callable:
	return func(key: String) -> String:
		for t: Translation in _words[locale]:
			var text := str(t.get_message(key))
			if not text.is_empty() and text != key:
				return text
		return key


func _assert_line(goal: Dictionary, where: String) -> void:
	for locale: String in Locale.LOCALES:
		var line := GoalLine.text(goal, _translate(locale))
		var at := "%s %s %s" % [locale, where, goal.get("id")]
		assert_ne(line, "", at + " is empty")
		assert_false(line.contains("%s"), at + " has %s left: " + line)
		assert_false(line.begins_with("GOAL_"), at + " is a bare key: " + line)


func test_every_goal_of_goals_next() -> void:
	var goals_test: Node = GOALS_TEST.new()  # its contexts: every set of guard facts, day 1 and 2
	var contexts: Array = goals_test._contexts()
	goals_test.free()
	var checked := 0
	for state: int in GameFlow.State.values():
		for ctx: Dictionary in contexts:
			_assert_line(Goals.next(state, ctx), "%s %s" % [GameFlow.name_of(state), ctx])
			checked += 1
	assert_gt(checked, 0)


func test_every_chain_step_of_island_goals() -> void:
	for island: String in IslandGoals.CHAINS:
		var done := {}
		for spot: String in IslandGoals.CHAINS[island]:
			_assert_line(IslandGoals.next(island, {"done": done}), island)
			done[island + "/" + spot] = true
		_assert_line(IslandGoals.next(island, {"done": done}), island + " done")


func test_sail_on_to_every_island_and_to_none() -> void:
	for to: String in Ports.ORDER + [""]:
		var goal := {"id": IslandGoals.SAIL_ON, "hint_key": "GOAL_" + IslandGoals.SAIL_ON, "to": to}
		_assert_line(goal, "to '%s'" % to)


func test_sail_on_names_the_island() -> void:
	var goal := {"id": IslandGoals.SAIL_ON, "hint_key": "GOAL_SAIL_ON", "to": "amber"}
	assert_string_contains(GoalLine.text(goal, _translate("en")), "Amber Cliff")
	assert_string_contains(GoalLine.text(goal, _translate("ru")), "Янтарный Утёс")


func test_sail_on_to_none_is_sail_free() -> void:
	var goal := {"id": IslandGoals.SAIL_ON, "hint_key": "GOAL_SAIL_ON", "to": ""}
	var en := _translate("en")
	assert_eq(GoalLine.text(goal, en), en.call("GOAL_SAIL_FREE"))


func test_hint_without_placeholder_is_the_hint() -> void:
	var en := _translate("en")
	var goal := Goals.next(GameFlow.State.PORT, {})
	assert_eq(GoalLine.text(goal, en), en.call(goal["hint_key"]))


func test_empty_goal_is_empty() -> void:
	assert_eq(GoalLine.text({}, _translate("en")), "")
