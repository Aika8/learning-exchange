## The one next thing to do on an island after day 1, where Goals (goals.gd) only says EXPLORE: each island has a
## chain of spots to visit in order, and when the chain is done the goal is to sail on to an island not yet seen.
## Pure, like Goals: the chain is read from `ctx`, never stored, so it cannot break the way a script could
## (intent/04-guide-the-player.md, "after the first day, goals widen into choices").
## A goal is {id, hint_key, island, place, action, to}: `place` is a spot of that island (harbour.gd *_spots()),
## `action` the GameFlow.State the goal leads to or Goals.NONE, `to` the island to sail to ("" when none).
class_name IslandGoals
extends RefCounted

## Island id (Ports.ORDER) → its spots in the order the captain should visit them. A draft order (DECISIONS.md).
const CHAINS := {
	"harbour": ["debt", "garden", "fog", "olva"],
	"silk": ["post"],
	"amber": ["change", "bank", "bakery", "cafe", "books", "lighthouse"],
	"shorts": ["exchange"],
	"crypto": ["bot_info", "bot_trader", "bot_miner"],
	"index": ["exchange", "stall"],
	"race": ["tower", "pit"],
	"pyramid": ["booth", "stairs"],
}

const SAIL_ON := "SAIL_ON"
const SAIL_HOME := "SAIL_HOME"


## ctx.done: "<island>/<spot>" → true for the spots already visited; ctx.visits: island → landings (like Game.visits).
## The island the captain stands on counts as visited even when ctx.visits has no landing for it yet.
static func next(island: String, ctx: Dictionary) -> Dictionary:
	var visits: Dictionary = ctx.get("visits", {})
	if not CHAINS.has(island):
		push_error("IslandGoals.next: unknown island %s" % island)
		return _goal(SAIL_ON, island, "ship", GameFlow.State.SAILING, "harbour")
	var done: Dictionary = ctx.get("done", {})
	for spot: String in CHAINS[island]:
		if not done.get(island + "/" + spot, false):
			return _goal("ISLE_%s_%s" % [island.to_upper(), spot.to_upper()], island, spot, Goals.NONE, "")
	return _goal(SAIL_ON, island, "ship", GameFlow.State.SAILING, _unvisited_after(island, visits))


## The first island after `island` in Ports.ORDER (wrapping) with no landings, or "" when every other one was visited.
static func _unvisited_after(island: String, visits: Dictionary) -> String:
	var at := Ports.ORDER.find(island)
	for i in range(1, Ports.ORDER.size()):
		var id: String = Ports.ORDER[(at + i) % Ports.ORDER.size()]
		if int(visits.get(id, 0)) <= 0:
			return id
	return ""


static func _goal(id: String, island: String, place: String, action: int, to: String) -> Dictionary:
	return {"id": id, "hint_key": "GOAL_" + id, "island": island, "place": place, "action": action, "to": to}


## The one entry point for the next goal wherever the captain stands (LE-204): Spark Harbour's day goals (Goals.next)
## and the island chains (next) joined, so no island and no flow state is left without a goal.
## ctx: the Goals.next context plus island (default "harbour"), done and visits (as in next()).
## Every result carries `island` (where its place is) and `to` ("" unless the goal sails somewhere).
static func anywhere(state: int, ctx: Dictionary) -> Dictionary:
	var island: String = ctx.get("island", "harbour")
	if GameFlow.exposed(ctx):
		# Cargo without an Anchor: only the Exchange hall of Spark Harbour sets one (a known gap, DECISIONS.md LE-204).
		return _with_island(Goals.next(state, ctx), "harbour")
	if island == "harbour":
		var g := Goals.next(state, ctx)
		if g["id"] == Goals.IDS[Goals.Id.EXPLORE]:
			return next("harbour", ctx)
		return _with_island(g, "harbour")
	# Away: arrival moves the flow to PORT (harbour.gd _ready), so other states only finish what they were doing.
	if state != GameFlow.State.PORT:
		return _with_island(Goals.next(state, ctx), island)
	if Goals.next(GameFlow.State.PORT, ctx)["id"] != Goals.IDS[Goals.Id.EXPLORE]:
		# Provisions, the plan, the first order or the chronicle are still due — all of them in Spark Harbour.
		return _goal(SAIL_HOME, island, "ship", GameFlow.State.SAILING, "harbour")
	return next(island, ctx)



## A Goals.next goal with island and to: its places are Spark Harbour's, except the ship, which every island has.
static func _with_island(g: Dictionary, island: String) -> Dictionary:
	var out := g.duplicate()
	out["island"] = island if g["place"] == "ship" else "harbour"
	out["to"] = ""
	return out


## The goal that removes a refusal of GameFlow.refusal on `island` (LE-205): Goals.for_refusal points at Spark Harbour
## spots, which do not exist elsewhere. In the harbour it is Goals.for_refusal with island "harbour". Away:
## provisions and the plan are bought and made in Spark Harbour, so the goal is to sail home; FLOW_NO_SAME has nothing
## to remove, so the goal is the island's own next one (next(), with `ctx` as there); FLOW_NEED_ANCHOR keeps
## SET_ANCHOR in the harbour's Exchange hall (the known gap of LE-204); the rest keep their Goals.for_refusal goal with
## the island of its place, like anywhere(). An unknown key gets Goals.for_refusal's error and EXPLORE.
static func for_refusal(key: String, island: String, ctx: Dictionary = {}) -> Dictionary:
	if island == "harbour":
		var g := Goals.for_refusal(key)
		g["island"] = "harbour"
		return g
	match key:
		"FLOW_NEED_PROVISIONS", "FLOW_NEED_PLAN":
			return _goal(SAIL_HOME, island, "ship", GameFlow.State.SAILING, "harbour")
		"FLOW_NO_SAME":
			return next(island, ctx)
	return _with_island(Goals.for_refusal(key), island)
