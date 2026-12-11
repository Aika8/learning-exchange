## LE-211: every lesson of Lessons.ALL has a place where it is taught, and LessonGoals.next walks them in order.
extends GutTest

const HARBOUR := preload("res://scripts/harbour.gd")


## The spots of an island the way harbour.gd picks them. The hall's lessons use "exchange" and the voyage's "ship":
## those scenes are entered from these harbour spots, they have no spots of their own.
func _spots(island: String) -> Dictionary:
	match island:
		"harbour":
			return HARBOUR.HARBOUR_SPOTS
		"silk":
			return HARBOUR.SILK_SPOTS
	return {}


func test_places_cover_exactly_the_lessons() -> void:
	assert_eq(LessonGoals.PLACES.size(), Lessons.ALL.size())
	for id: String in Lessons.ALL:
		assert_has(LessonGoals.PLACES, id, "no place for lesson " + id)
	for id: String in LessonGoals.PLACES:
		assert_has(Lessons.ALL, id, "place for unknown lesson " + id)


func test_every_place_is_a_spot_of_its_island() -> void:
	for id: String in LessonGoals.PLACES:
		var at: Array = LessonGoals.PLACES[id]
		assert_eq(at.size(), 2, id)
		var spots := _spots(at[0])
		assert_false(spots.is_empty(), "%s: unknown island %s" % [id, at[0]])
		assert_has(spots, at[1], "%s: %s is not a spot of %s" % [id, at[1], at[0]])


func test_next_walks_every_lesson_once_then_nothing() -> void:
	var seen: Array = []
	var order: Array = Lessons.ALL.keys()
	for i in order.size():
		var g := LessonGoals.next(seen)
		assert_eq(g.get("lesson"), order[i])
		assert_eq(g.get("id"), "LEARN")
		assert_eq(g.get("hint_key"), "GOAL_LEARN")
		assert_eq(g.get("island"), LessonGoals.PLACES[order[i]][0])
		assert_eq(g.get("place"), LessonGoals.PLACES[order[i]][1])
		assert_eq(g.get("action"), Goals.NONE)
		assert_does_not_have(seen, g["lesson"])
		seen.append(g["lesson"])
	assert_eq(LessonGoals.next(seen), {})


func test_next_skips_seen_lessons_out_of_order() -> void:
	var order: Array = Lessons.ALL.keys()
	assert_eq(LessonGoals.next([order[0], order[2]]).get("lesson"), order[1])
	assert_eq(LessonGoals.next(order.slice(1)).get("lesson"), order[0])


func test_goal_learn_has_one_placeholder_in_both_languages() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	for loc in ["ru", "en"]:
		var text := str((cat[loc] as Translation).get_message("GOAL_LEARN"))
		assert_ne(text, "", loc)
		assert_eq(text.count("%s"), 1, loc)
		assert_ne(text % "x", "", loc)
