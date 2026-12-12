## LE-210, intent/04-guide-the-player.md item 4: a report season of the Forge gives a goal the player can reach.
extends GutTest

const P := ReportSeason.Phase
const HARBOUR := preload("res://scripts/harbour.gd")


func _contexts() -> Array:
	var out := []
	for heard: bool in [false, true]:
		for holding: bool in [false, true]:
			out.append({"heard_olva": heard, "holding_forge": holding})
	return out


func test_every_phase_and_fact_gives_nothing_or_a_reachable_goal_with_text() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	var checked := 0
	for phase: int in P.values():
		for ctx: Dictionary in _contexts():
			var g := ReportGoals.next(phase, ctx)
			checked += 1
			if g.is_empty():
				continue
			var where := "%s %s" % [P.keys()[phase], ctx]
			assert_has(ReportGoals.IDS, g["id"], where)
			assert_eq(g["hint_key"], "GOAL_" + str(g["id"]), where)
			assert_eq(int(g["action"]), Goals.NONE, where)
			assert_true(HARBOUR.HARBOUR_SPOTS.has(g["place"]), where + " place " + str(g["place"]))
			for lang: String in ["ru", "en"]:
				var text := str((cat[lang] as Translation).get_message(g["hint_key"]))
				assert_ne(text, "", lang + " missing " + str(g["hint_key"]))
				assert_ne(text, str(g["hint_key"]), lang + " text is the key itself: " + str(g["hint_key"]))
	assert_eq(checked, P.size() * 4)


func test_goals_per_phase() -> void:
	assert_eq(ReportGoals.next(P.WAITING, {}), {})
	assert_eq(ReportGoals.next(P.CONSENSUS, {})["id"], "HEAR_OLVA")
	assert_eq(ReportGoals.next(P.CONSENSUS, {})["place"], "olva")
	assert_eq(ReportGoals.next(P.CONSENSUS, {"heard_olva": true}), {})
	assert_eq(ReportGoals.next(P.NIGHT, {"holding_forge": true})["id"], "REPORT_NIGHT_ANCHOR")
	assert_eq(ReportGoals.next(P.NIGHT, {"holding_forge": true})["place"], "exchange")
	assert_eq(ReportGoals.next(P.NIGHT, {})["id"], "REPORT_NIGHT_WAIT")
	assert_eq(ReportGoals.next(P.NIGHT, {})["place"], "olva")
	assert_eq(ReportGoals.next(P.OPENED, {"heard_olva": true})["id"], "READ_REPORT")
	assert_eq(ReportGoals.next(P.OPENED, {})["place"], "chronicler")


func test_company_snapshots_lead_through_the_season() -> void:
	var last := {"season": 1, "eps": 250, "consensusEps": 240, "netProfit": 1000, "revenue": 9000}
	var consensus := {"tradingOpen": true, "consensus": {"eps": 283, "revenue": 50000}, "lastReport": last}
	var halted := {"tradingOpen": false, "consensus": {"eps": 283, "revenue": 50000}, "lastReport": last}
	var reported := {"tradingOpen": true,
		"lastReport": {"season": 2, "eps": 256, "consensusEps": 283, "netProfit": 900, "revenue": 9500}}
	var seen := 1
	assert_eq(ReportGoals.next(ReportSeason.phase(consensus, seen), {})["id"], "HEAR_OLVA")
	var night_ids := ["REPORT_NIGHT_ANCHOR", "REPORT_NIGHT_WAIT"]
	assert_has(night_ids, ReportGoals.next(ReportSeason.phase(halted, seen), {})["id"])
	assert_has(night_ids, ReportGoals.next(ReportSeason.phase(halted, seen), {"holding_forge": true})["id"])
	assert_eq(ReportGoals.next(ReportSeason.phase(reported, seen), {"heard_olva": true})["id"], "READ_REPORT")
