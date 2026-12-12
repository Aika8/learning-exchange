## Where each lesson of Lessons.ALL is taught, so "you have not seen this lesson yet" can be a goal
## (intent/04-guide-the-player.md). Pure: no scene, no Game state — the caller passes the lessons already seen.
## A goal has the shape of Goals ({id, hint_key, place, action}) plus `lesson` and `island`.
class_name LessonGoals
extends RefCounted

## lesson id → [island (Game.island), spot]. A spot is a key of that island's spots in harbour.gd (HARBOUR_SPOTS for
## "harbour", SILK_SPOTS for "silk"). Lessons met outside the port scene point at the spot that leads there:
## the exchange hall's (SPREAD, FEES, ANCHOR — hall.gd) at "exchange", the voyage's (STORM — voyage.gd) at "ship",
## the evening chronicle (CHRONICLE — chronicle.gd) at "chronicler". RISK is met when Mara approves the plan
## (game.gd approve) → "mara"; ANCHOR when the Anchor is dropped from the hall (game.gd drop_anchor) → "exchange";
## SURPRISE and GAP come with the Forge report season that Olva explains → "olva".
const PLACES := {
	"DEBT": ["harbour", "debt"],
	"CUSHION": ["harbour", "provisions"],
	"GARDEN": ["harbour", "garden"],
	"FOG": ["harbour", "fog"],
	"RISK": ["harbour", "mara"],
	"SPREAD": ["harbour", "exchange"],
	"FEES": ["harbour", "exchange"],
	"LIQUIDITY": ["silk", "post"],
	"STORM": ["harbour", "ship"],
	"ANCHOR": ["harbour", "exchange"],
	"GAP": ["harbour", "olva"],
	"CONSENSUS": ["harbour", "olva"],
	"SURPRISE": ["harbour", "olva"],
	"CHRONICLE": ["harbour", "chronicler"],
}

const ID := "LEARN"


## seen: lesson ids already met. The first lesson in Lessons.ALL order not in `seen`, as a goal; {} when all are seen.
static func next(seen: Array) -> Dictionary:
	for lesson: String in Lessons.ALL:
		if lesson in seen:
			continue
		var at: Array = PLACES[lesson]
		return {"id": ID, "hint_key": "GOAL_" + ID, "lesson": lesson, "island": at[0], "place": at[1],
			"action": Goals.NONE}
	return {}
