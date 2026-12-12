## The line "What next?" shows for a goal (intent/04-guide-the-player.md item 2): the goal's hint, with the island
## to sail to filled in. Pure: the words come from `translate` (key → text), so the game passes
## TranslationServer.translate and a test passes a catalogue. A goal is a dictionary of Goals or IslandGoals.
class_name GoalLine
extends RefCounted


## "" for an empty goal. A hint with `%s` gets the translated title of `goal.to` (Ports.all()[to].name); an empty or
## missing `to` there means every island is seen, and the line is GOAL_SAIL_FREE instead (DECISIONS.md, LE-203).
static func text(goal: Dictionary, translate: Callable) -> String:
	if goal.is_empty():
		return ""
	var hint: String = str(translate.call(str(goal.get("hint_key", ""))))
	if not hint.contains("%s"):
		return hint
	var to: String = str(goal.get("to", ""))
	if to.is_empty():
		return str(translate.call("GOAL_SAIL_FREE"))
	var ports := Ports.all()
	if not ports.has(to):
		push_error("GoalLine.text: unknown island %s" % to)
		return str(translate.call("GOAL_SAIL_FREE"))
	return hint % str(translate.call(str(ports[to]["name"])))
