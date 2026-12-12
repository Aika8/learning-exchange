## A refusal of the exchange (a Problem `code` of api/openapi.yaml, shown in the hall as ERR_<CODE>) turned into a
## goal the player can do (intent/04-guide-the-player.md), in the shape of Goals: {id, hint_key, place, action}.
## Only the codes the player can fix get a goal; the rest are bugs of the client or the server and get {}.
class_name ProblemGoals
extends RefCounted

## Goal ids; `id` in a goal is the name. An enum, like Goals.Id, so no quoted key-like strings live in the script.
enum Id { SMALLER_ORDER, LIMIT_ON_LADDER, CHECK_OPEN_ORDERS }

## Codes the player cannot fix by playing: a malformed request, an unknown thing, someone else's order, a network
## failure. UNAUTHORIZED is here too: there is no Spark Harbour spot that starts again from the main menu.
const NOT_PLAYER_FIXABLE := [
	"UNAUTHORIZED", "BAD_REQUEST", "INVALID_NAME", "INVALID_ORDER", "INVALID_AMOUNT", "UNKNOWN_INSTRUMENT",
	"UNKNOWN_ACCOUNT", "NOT_OWNER", "ACCOUNT_EXISTS", "LEVERAGE_NOT_ALLOWED", "UNKNOWN_POSITION", "UNKNOWN_DEPOSIT",
	"NETWORK",
]


## code: the Problem code without the ERR_ prefix (NETWORK for a failed connection). {} when the player cannot fix it.
static func for_code(code: String) -> Dictionary:
	match code:
		"INSUFFICIENT_FUNDS":
			return _goal(Id.SMALLER_ORDER)
		"NO_LIQUIDITY":
			return _goal(Id.LIMIT_ON_LADDER)
		"NOT_OPEN", "UNKNOWN_ORDER":
			return _goal(Id.CHECK_OPEN_ORDERS)
	return {}


static func _goal(goal: Id) -> Dictionary:
	var id: String = Id.keys()[goal]
	return {"id": id, "hint_key": "GOAL_" + id, "place": "exchange", "action": Goals.NONE}
