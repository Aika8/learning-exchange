## Every goal of PlanGoals (Mara's refusals) has a hint text in ru and en, like Goals (test_goal_texts.gd).
extends GutTest


func test_every_plan_goal_has_ru_and_en_text() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	var ru: Translation = cat["ru"]
	var en: Translation = cat["en"]
	assert_gt(PlanGoals.Id.keys().size(), 0)
	for id: String in PlanGoals.Id.keys():
		var key := "GOAL_" + id
		for pair: Array in [["ru", ru], ["en", en]]:
			var text := str((pair[1] as Translation).get_message(key))
			assert_ne(text, "", "%s missing %s" % [pair[0], key])
			assert_ne(text, key, "%s text is the key itself: %s" % [pair[0], key])
			assert_false(text.contains("%s"), "%s text of %s has a placeholder" % [pair[0], key])


func test_for_check_hint_key_has_text() -> void:
	var en: Translation = Locale.load_catalogue(Locale.CATALOGUE)["en"]
	for check: String in PlanGoals.BY_CHECK:
		var key: String = PlanGoals.for_check(check)["hint_key"]
		assert_ne(str(en.get_message(key)), key, "hint_key of %s has no text" % check)
