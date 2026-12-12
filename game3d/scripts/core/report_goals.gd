## The next thing to do in a Forge report season (intent/04-guide-the-player.md item 4: goals like "the Forge reports in
## two days"), read from ReportSeason.Phase and two facts. Pure, like Goals: same input, same goal.
## A goal has the shape of Goals: {id, hint_key: "GOAL_" + id, place, action: Goals.NONE}; `place` is a key of
## harbour.gd HARBOUR_SPOTS. An empty dictionary means the season asks nothing of the captain now.
class_name ReportGoals
extends RefCounted

## Goal ids; `id` in a goal is the name. An enum, not string literals: test_i18n reads quoted "REPORT_…" strings in
## scripts as translation keys (LE-202/LE-206).
enum Id { HEAR_OLVA, REPORT_NIGHT_ANCHOR, REPORT_NIGHT_WAIT, READ_REPORT }

static var IDS: Array = Id.keys()

const _P := ReportSeason.Phase


## ctx: heard_olva (heard Olva Quill this season), holding_forge (the captain holds Forge shares). Missing = false.
static func next(phase: int, ctx: Dictionary) -> Dictionary:
	var heard: bool = ctx.get("heard_olva", false)
	var holding: bool = ctx.get("holding_forge", false)
	match phase:
		_P.WAITING:
			return {}
		_P.CONSENSUS:
			return {} if heard else _goal(Id.HEAR_OLVA, "olva")
		_P.NIGHT:
			return _goal(Id.REPORT_NIGHT_ANCHOR, "exchange") if holding else _goal(Id.REPORT_NIGHT_WAIT, "olva")
		_P.OPENED:
			return _goal(Id.READ_REPORT, "chronicler")
	push_error("ReportGoals.next: unknown phase %d" % phase)
	return {}


static func _goal(goal: Id, place: String) -> Dictionary:
	var id: String = Id.keys()[goal]
	return {"id": id, "hint_key": "GOAL_" + id, "place": place, "action": Goals.NONE}
