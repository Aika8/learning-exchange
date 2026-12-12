## LE-213, intent/04-guide-the-player.md: following only IslandGoals.anywhere from the first morning in Spark Harbour,
## a new captain gets through day 1, walks every island chain and lands on every island of Ports.ORDER — never stuck,
## never sent round in a circle. The goals are done the way the hint would lead them (like test_first_day.gd).
extends GutTest

const S := GameFlow.State
const MAX_STEPS := 150
const MAX_IN_A_ROW := 3


## What doing a goal with no flow action changes in the context: the day's facts or a spot of an island chain.
func _apply(g: Dictionary, ctx: Dictionary) -> void:
	match str(g["id"]):
		"BUY_PROVISIONS":
			ctx["cushion"] = true
		"PLAN_WITH_MARA":
			ctx["approved"] = true
		"FIRST_ORDER":
			ctx["holding"] = true
			ctx["traded_today"] = true
		"SET_ANCHOR":
			ctx["anchored"] = true
		_:
			var island: String = g["island"]
			if not IslandGoals.CHAINS.get(island, []).has(g["place"]):
				fail_test("goal %s has no action and no effect" % g["id"])
				return
			(ctx["done"] as Dictionary)["%s/%s" % [island, g["place"]]] = true


func _all_chains_done(ctx: Dictionary) -> bool:
	var done: Dictionary = ctx["done"]
	for island: String in IslandGoals.CHAINS:
		for spot: String in IslandGoals.CHAINS[island]:
			if not done.get(island + "/" + spot, false):
				return false
	return true


## The island the captain stands on counts as visited, as in IslandGoals.next.
func _all_islands_visited(ctx: Dictionary) -> bool:
	var visits: Dictionary = ctx["visits"]
	for island: String in Ports.ORDER:
		if island != ctx["island"] and int(visits.get(island, 0)) <= 0:
			return false
	return true


func _walk() -> Dictionary:
	var flow := GameFlow.new()
	var ctx := {"day": 1, "island": "harbour", "done": {}, "visits": {}}
	var trace: Array = []
	var refused := ""
	while trace.size() < MAX_STEPS and not (_all_chains_done(ctx) and _all_islands_visited(ctx)):
		var g := IslandGoals.anywhere(flow.state, ctx)
		var action := int(g["action"])
		trace.append({"key": "%s@%s" % [g["id"], g["island"]], "at": "d%d %s %s" % [ctx["day"], ctx["island"],
			GameFlow.name_of(flow.state)], "to": g["to"]})
		if action == Goals.NONE:
			_apply(g, ctx)
			continue
		var why := flow.go(action as GameFlow.State, ctx)
		if not why.is_empty():
			refused = "%s → %s refused: %s" % [g["id"], GameFlow.name_of(action), why]
			break
		if action == S.SAILING and not str(g["to"]).is_empty():
			ctx["island"] = g["to"]
			var visits: Dictionary = ctx["visits"]
			visits[g["to"]] = int(visits.get(g["to"], 0)) + 1
			why = flow.go(S.PORT, ctx)
			if not why.is_empty():
				refused = "landing on %s refused: %s" % [g["to"], why]
				break
		elif action == S.PORT and str(g["id"]) == Goals.IDS[Goals.Id.NEW_DAY]:
			ctx["day"] = int(ctx["day"]) + 1
			ctx["traded_today"] = false
			# The position is closed overnight: no cargo, so no Anchor on it either.
			ctx["holding"] = false
			ctx["anchored"] = false
	return {"flow": flow, "ctx": ctx, "trace": trace, "refused": refused}


func _tail(trace: Array) -> String:
	return "\n".join(trace.slice(maxi(0, trace.size() - 20)).map(func(t: Dictionary) -> String:
		return "%s  %s%s" % [t["at"], t["key"], "" if str(t["to"]).is_empty() else " → " + str(t["to"])]))


func test_every_goal_is_one_the_flow_allows() -> void:
	var run := _walk()
	assert_eq(run["refused"], "", "last steps:\n" + _tail(run["trace"]))


func test_first_week_walks_every_chain_and_island() -> void:
	var run := _walk()
	var ctx: Dictionary = run["ctx"]
	assert_true(_all_chains_done(ctx), "chains not done; done %s\nlast steps:\n%s" % [ctx["done"], _tail(run["trace"])])
	assert_true(_all_islands_visited(ctx),
		"islands not visited; visits %s\nlast steps:\n%s" % [ctx["visits"], _tail(run["trace"])])
	assert_lte((run["trace"] as Array).size(), MAX_STEPS, _tail(run["trace"]))


func test_first_week_gets_past_day_one() -> void:
	var run := _walk()
	assert_gt(int((run["ctx"] as Dictionary)["day"]), 1, "last steps:\n" + _tail(run["trace"]))


func test_no_goal_comes_more_than_three_times_in_a_row() -> void:
	var run := _walk()
	var trace: Array = run["trace"]
	var streak := 0
	var last := ""
	for t: Dictionary in trace:
		streak = streak + 1 if t["key"] == last else 1
		last = t["key"]
		assert_lte(streak, MAX_IN_A_ROW, "%s ×%d\nlast steps:\n%s" % [last, streak, _tail(trace)])
