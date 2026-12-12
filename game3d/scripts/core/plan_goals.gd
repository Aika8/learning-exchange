## What to change when Mara refuses a voyage plan: each refusal key of VoyagePlan.check() maps to a goal in the shape
## of Goals ({id, hint_key, place, action}), and `fix` applies Mara's own suggestion to a copy of the plan.
## Pure: no nodes, no I/O; the plan passed in is never mutated.
class_name PlanGoals
extends RefCounted

## Goal ids; `id` in a goal is the name (Id.keys()). An enum, not string literals: test_i18n reads quoted
## "PLAN_…" strings in scripts as translation keys.
enum Id { PLACE_ANCHOR, ANCHOR_BELOW_ENTRY, CHOOSE_SIZE, SMALLER_SIZE, RECOVER }

## Refusal key of VoyagePlan.check() → goal id.
const BY_CHECK := {
	"MARA_NO_CAPITAL": Id.RECOVER,
	"MARA_NO_ANCHOR": Id.PLACE_ANCHOR,
	"MARA_ANCHOR_ABOVE": Id.ANCHOR_BELOW_ENTRY,
	"MARA_NO_QTY": Id.CHOOSE_SIZE,
	"MARA_TOO_MUCH_RISK": Id.SMALLER_SIZE,
}


## The goal for one refusal key. Plan fixes are done at Mara's table inside the PLAN state (action Goals.NONE);
## with no capital the plan cannot be fixed — the packet boat ("ferry") to Amber Cliff is the way to recover.
static func for_check(key: String) -> Dictionary:
	if not BY_CHECK.has(key):
		push_error("PlanGoals.for_check: unknown refusal %s" % key)
		return {}
	var goal: Id = BY_CHECK[key]
	var place := "ferry" if goal == Id.RECOVER else "mara"
	var id: String = Id.keys()[goal]
	return {"id": id, "hint_key": "GOAL_" + id, "place": place, "action": Goals.NONE}


## A copy of `plan` with Mara's suggestion for `key` applied: Anchor keys put the stop where Mara would
## (VoyagePlan.suggest_stop), size keys take the largest size within her 1% budget (max_qty). RECOVER and unknown
## keys return an unchanged copy.
static func fix(plan: VoyagePlan, atr: int, key: String) -> VoyagePlan:
	var out := VoyagePlan.from_dict(plan.to_dict())
	match BY_CHECK.get(key, -1):
		Id.PLACE_ANCHOR, Id.ANCHOR_BELOW_ENTRY:
			out.stop = VoyagePlan.suggest_stop(out.entry, atr)
		Id.CHOOSE_SIZE, Id.SMALLER_SIZE:
			out.qty = out.max_qty()
	return out
