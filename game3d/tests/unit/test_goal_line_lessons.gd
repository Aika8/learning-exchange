## AUTO-20261212-2: a lesson goal's "What next?" line names the lesson (LessonGoals has `lesson`, no `to`), never
## GOAL_SAIL_FREE — in ru and en, no `%s` left.
extends GutTest

var _words := {}  ## locale → [Translation of strings.csv]


func before_all() -> void:
	var game := Locale.load_catalogue(Locale.CATALOGUE)
	for locale: String in Locale.LOCALES:
		_words[locale] = [game[locale]]


func _translate(locale: String) -> Callable:
	return func(key: String) -> String:
		for t: Translation in _words[locale]:
			var text := str(t.get_message(key))
			if not text.is_empty() and text != key:
				return text
		return key


func test_every_lesson_goal_names_the_lesson() -> void:
	var seen: Array = []
	for lesson: String in Lessons.ALL:
		var goal := LessonGoals.next(seen)
		assert_eq(goal.get("lesson"), lesson)
		for locale: String in Locale.LOCALES:
			var tr := _translate(locale)
			var line := GoalLine.text(goal, tr)
			var title := str(tr.call(Lessons.title_key(lesson)))
			var at := "%s %s: %s" % [locale, lesson, line]
			assert_ne(title, Lessons.title_key(lesson), at + " — the lesson has no title")
			assert_false(line.contains("%s"), at + " has %s left")
			assert_false(line.begins_with("GOAL_"), at + " is a bare key")
			assert_string_contains(line, title)
			assert_ne(line, str(tr.call("GOAL_SAIL_FREE")), at + " is sail-free")
		seen.append(lesson)
	assert_eq(LessonGoals.next(seen), {})
