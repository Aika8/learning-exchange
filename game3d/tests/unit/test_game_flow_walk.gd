## LE-215 / ADR-0023: a seeded random walk over the day loop never breaks a guard of GameFlow.
extends GutTest

const S := GameFlow.State
const SEEDS := 20
const STEPS := 2000
const FACTS := ["cushion", "approved", "holding", "anchored"]


## One walk: returns {"history": …, "error": "" or the first broken check with seed and step}.
func _walk(walk_seed: int) -> Dictionary:
	var rng := RandomNumberGenerator.new()
	rng.seed = walk_seed
	var f := GameFlow.new()
	var emitted: Array = []
	f.changed.connect(func(from: int, to: int) -> void: emitted.append([from, to]))
	var states: Array = S.values()
	for step in STEPS:
		var to: int = states[rng.randi_range(0, states.size() - 1)]
		var ctx := {}
		for fact: String in FACTS:
			ctx[fact] = rng.randi_range(0, 1) == 1
		var from: int = f.state
		var before: Array = f.history.duplicate(true)
		var expected := f.refusal(to, ctx)
		emitted.clear()
		var got := f.go(to, ctx)
		var where := "seed %d step %d: %s -> %s %s" % [walk_seed, step, GameFlow.name_of(from), GameFlow.name_of(to), ctx]
		if got != expected:
			return _broken(f, where + " go returned '%s' but refusal gives '%s'" % [got, expected])
		if got.is_empty():
			if f.state != to:
				return _broken(f, where + " allowed move did not change state")
			if f.history.size() != before.size() + 1 or f.history.back() != [from, to]:
				return _broken(f, where + " allowed move did not append [from, to] to history")
			if emitted != [[from, to]]:
				return _broken(f, where + " changed emitted %s instead of once" % [emitted])
			if not (GameFlow.EDGES[from] as Array).has(to):
				return _broken(f, where + " allowed move is not an edge")
			if to == S.SAILING and ctx.holding and not ctx.anchored:
				return _broken(f, where + " sailed with cargo and no Anchor")
			if to == S.PLAN and not ctx.cushion:
				return _broken(f, where + " planned without provisions")
			if to == S.TRADING and not ctx.approved:
				return _broken(f, where + " traded without an approved plan")
		else:
			if f.state != from:
				return _broken(f, where + " refused move ('%s') changed state" % got)
			if f.history != before:
				return _broken(f, where + " refused move ('%s') changed history" % got)
			if not emitted.is_empty():
				return _broken(f, where + " refused move ('%s') emitted changed" % got)
	return {"history": f.history, "error": ""}


func _broken(f: GameFlow, error: String) -> Dictionary:
	return {"history": f.history, "error": error}


func test_random_walk_never_breaks_a_guard() -> void:
	var moved := 0
	for walk_seed in range(1, SEEDS + 1):
		var r := _walk(walk_seed)
		assert_eq(r.error, "", "walk seed %d" % walk_seed)
		if not r.error.is_empty():
			return
		moved += (r.history as Array).size()
	assert_gt(moved, 0, "the walks made some allowed moves")


func test_same_seed_gives_same_history() -> void:
	for walk_seed in range(1, SEEDS + 1):
		var a := _walk(walk_seed)
		var b := _walk(walk_seed)
		assert_eq(a.history, b.history, "seed %d replays the same history" % walk_seed)
