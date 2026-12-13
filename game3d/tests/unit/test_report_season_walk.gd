## LE-236: one report season walked from `Company` snapshots (api/openapi.yaml), the way `Game.watch_report` reads
## `GET /companies/{id}`: no consensus → consensus → trading halted for the night → open with a new `lastReport`.
## `seen_season` is kept as game.gd keeps it: taken from the first snapshot's `lastReport`, moved on at OPENED.
extends GutTest

const P := ReportSeason.Phase
const FORGE := "FORGE"


func _report(season: int, ts: int, revenue: int, net_profit: int, eps: int, consensus_eps: int) -> Dictionary:
	return {"ts": ts, "season": season, "revenue": revenue, "netProfit": net_profit, "eps": eps, "debt": 0,
		"operatingCashFlow": net_profit, "dividendPerShare": 0, "guidanceEps": eps, "sharesOutstanding": 1000,
		"consensusEps": consensus_eps}


func _consensus(season: int, ts: int, report_at: int, eps: int) -> Dictionary:
	return {"ts": ts, "season": season, "reportAt": report_at, "revenue": 0, "netProfit": 0, "eps": eps}


func _company(last_price: Variant, trading_open: bool, last_report: Variant, consensus: Variant, reports: Array) -> Dictionary:
	return {"instrument": FORGE, "sharesOutstanding": 1000, "lastPrice": last_price, "tradingOpen": trading_open,
		"lastReport": last_report, "consensus": consensus, "insiderTrades": [], "dividends": [], "reports": reports}


## Season 2 after a season-1 report: waiting → consensus → night → open with the season-2 report → next season.
func _season(rep2: Dictionary, next_consensus: Variant) -> Array:
	var rep1 := _report(1, 100, 1000, 100, 100, 90)
	var cons2 := _consensus(2, 200, 300, int(rep2["consensusEps"]))
	return [
		_company(1000, true, rep1, null, [rep1]),
		_company(1000, true, rep1, cons2, [rep1]),
		_company(1000, false, rep1, cons2, [rep1]),
		_company(1000, true, rep2, null, [rep2, rep1]),
		_company(990, true, rep2, next_consensus, [rep2, rep1]),
	]


## The phase sequence game.gd would compute, updating seen_season the way `watch_report` does.
func _walk(snapshots: Array) -> Array:
	var seen := 0
	var phases: Array = []
	for co: Dictionary in snapshots:
		if seen == 0 and co.get("lastReport") is Dictionary:
			seen = int(co["lastReport"]["season"])
		var ph := ReportSeason.phase(co, seen)
		phases.append(ph)
		if ph == P.OPENED:
			seen = int(co["lastReport"]["season"])
	return phases


func test_a_season_walks_waiting_consensus_night_opened() -> void:
	var phases := _walk(_season(_report(2, 300, 1100, 110, 105, 100), null))
	assert_eq(phases.slice(0, 4), [P.WAITING, P.CONSENSUS, P.NIGHT, P.OPENED])


func test_after_the_open_the_next_snapshot_starts_a_new_season() -> void:
	var rep2 := _report(2, 300, 1100, 110, 105, 100)
	assert_eq(_walk(_season(rep2, null))[4], P.WAITING)
	assert_eq(_walk(_season(rep2, _consensus(3, 400, 500, 110)))[4], P.CONSENSUS)


func test_phases_never_go_backwards_within_a_season() -> void:
	var phases := _walk(_season(_report(2, 300, 1100, 110, 105, 100), _consensus(3, 400, 500, 110)))
	var opened := phases.find(P.OPENED)
	assert_gt(opened, 0)
	for i in range(1, opened + 1):
		assert_true(int(phases[i]) >= int(phases[i - 1]), "phase %d after %d at step %d" % [phases[i], phases[i - 1], i])


func test_a_repeated_snapshot_keeps_the_phase() -> void:
	var s := _season(_report(2, 300, 1100, 110, 105, 100), null)
	var phases := _walk([s[0], s[0], s[1], s[1], s[2], s[2], s[3]])
	assert_eq(phases, [P.WAITING, P.WAITING, P.CONSENSUS, P.CONSENSUS, P.NIGHT, P.NIGHT, P.OPENED])


## The OPENED snapshot's outcome, computed as `watch_report` computes it.
func _outcome_at_open(rep2: Dictionary, close: int, open: int) -> String:
	var co: Dictionary = _season(rep2, null)[3]
	var rep: Dictionary = co["lastReport"]
	return ReportSeason.outcome(rep, ReportSeason.earlier(co, rep), ReportSeason.gap_bps(close, open))


func test_a_record_with_a_lower_open_is_record_but_fell() -> void:
	# record revenue and profit, EPS above consensus, yet the open is below the close
	assert_eq(_outcome_at_open(_report(2, 300, 1500, 150, 105, 100), 1000, 950), ReportSeason.RECORD_BUT_FELL)


func test_a_beat_without_a_record_that_rises_is_beat_rose() -> void:
	assert_eq(_outcome_at_open(_report(2, 300, 900, 90, 105, 100), 1000, 1050), ReportSeason.BEAT_ROSE)


func test_a_miss_that_falls_is_miss_fell() -> void:
	assert_eq(_outcome_at_open(_report(2, 300, 900, 90, 95, 100), 1000, 950), ReportSeason.MISS_FELL)


func test_other_sign_combinations_are_other() -> void:
	assert_eq(_outcome_at_open(_report(2, 300, 900, 90, 105, 100), 1000, 950), ReportSeason.OTHER, "beat, fell")
	assert_eq(_outcome_at_open(_report(2, 300, 900, 90, 95, 100), 1000, 1050), ReportSeason.OTHER, "miss, rose")
	assert_eq(_outcome_at_open(_report(2, 300, 900, 90, 100, 100), 1000, 1050), ReportSeason.OTHER, "met, rose")
	assert_eq(_outcome_at_open(_report(2, 300, 900, 90, 105, 100), 1000, 1000), ReportSeason.OTHER, "beat, flat")
	assert_eq(_outcome_at_open(_report(2, 300, 1500, 150, 105, 100), 1000, 1050), ReportSeason.BEAT_ROSE, "record, rose")


func test_a_stop_limit_between_the_close_and_a_lower_open_is_gapped_through() -> void:
	var close := 1000
	var open := 900
	# a sell Anchor resting between the night's close and the open: the market never trades at its limit
	for stop: Array in [[990, 980], [960, 950], [910, 901]]:
		assert_true(ReportSeason.through_anchor(open, stop[0], stop[1]), "trigger %d limit %d" % stop)
		assert_true(stop[0] < close and stop[1] > open)


func test_a_stop_limit_outside_the_gap_is_not_gapped_through() -> void:
	# below the open: the price never reached it
	assert_false(ReportSeason.through_anchor(900, 880, 870))
	# a gap up: a sell Anchor under the close is never touched
	assert_false(ReportSeason.through_anchor(1100, 960, 950))
	# limit under the open: it can still fill at the open
	assert_false(ReportSeason.through_anchor(900, 960, 890))
