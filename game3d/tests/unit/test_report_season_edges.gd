## LE-218: ReportSeason at its edges — zero and negative inputs, ties, missing fields. No case may crash.
extends GutTest

const P := ReportSeason.Phase


func test_surprise_with_zero_consensus_is_zero() -> void:
	assert_eq(ReportSeason.surprise_bps(120, 0), 0)
	assert_eq(ReportSeason.surprise_bps(-50, 0), 0)


func test_surprise_with_negative_consensus_is_measured_on_its_size() -> void:
	# expected a loss of 1.00, lost only 0.50: a positive surprise
	assert_eq(ReportSeason.surprise_bps(-50, -100), 5000)
	# expected a loss of 1.00, lost 1.50: a negative surprise
	assert_eq(ReportSeason.surprise_bps(-150, -100), -5000)


func test_surprise_when_eps_meets_consensus_is_zero() -> void:
	assert_eq(ReportSeason.surprise_bps(100, 100), 0)
	assert_eq(ReportSeason.surprise_bps(-100, -100), 0)


func test_gap_with_zero_or_negative_close_is_zero() -> void:
	assert_eq(ReportSeason.gap_bps(0, 500), 0)
	assert_eq(ReportSeason.gap_bps(-100, 500), 0)


func test_gap_when_open_equals_close_is_zero() -> void:
	assert_eq(ReportSeason.gap_bps(1000, 1000), 0)


func test_record_needs_an_earlier_report() -> void:
	assert_eq(ReportSeason.record_kind({"season": 1, "revenue": 10, "netProfit": 5}, []), "")


func test_a_tie_with_an_earlier_report_is_not_a_record() -> void:
	var earlier := [{"season": 1, "revenue": 100, "netProfit": 50}]
	assert_eq(ReportSeason.record_kind({"season": 2, "revenue": 100, "netProfit": 50}, earlier), "")
	assert_eq(ReportSeason.record_kind({"season": 2, "revenue": 100, "netProfit": 60}, earlier), "PROFIT")
	assert_eq(ReportSeason.record_kind({"season": 2, "revenue": 110, "netProfit": 50}, earlier), "REVENUE")


func test_a_report_without_revenue_cannot_set_a_revenue_record() -> void:
	var earlier := [{"season": 1, "revenue": -100, "netProfit": 50}]
	assert_eq(ReportSeason.record_kind({"season": 2, "netProfit": 40}, earlier), "")
	assert_eq(ReportSeason.record_kind({"season": 2, "netProfit": 60}, earlier), "PROFIT")


func test_an_earlier_report_without_net_profit_is_not_beaten() -> void:
	var earlier := [{"season": 1, "revenue": 100}, {"season": 2, "revenue": 120, "netProfit": 10}]
	var report := {"season": 3, "revenue": 90, "netProfit": 500}
	assert_eq(ReportSeason.record_kind(report, earlier), "")
	assert_eq(ReportSeason.record_kind({"season": 3, "revenue": 130, "netProfit": 500}, earlier), "REVENUE")


func test_a_report_without_net_profit_does_not_crash() -> void:
	var earlier := [{"season": 1, "revenue": 100, "netProfit": 10}]
	assert_eq(ReportSeason.record_kind({"season": 2, "revenue": 90}, earlier), "")


func test_outcome_with_no_gap_and_no_surprise_is_other() -> void:
	var earlier := [{"season": 1, "revenue": 100, "netProfit": 50}]
	var report := {"season": 2, "revenue": 90, "netProfit": 40, "eps": 100, "consensusEps": 100}
	assert_eq(ReportSeason.outcome(report, earlier, 0), ReportSeason.OTHER)
	var beat := {"season": 2, "revenue": 90, "netProfit": 40, "eps": 120, "consensusEps": 100}
	assert_eq(ReportSeason.outcome(beat, earlier, 0), ReportSeason.OTHER, "a beat that does not move the open")
	assert_eq(ReportSeason.outcome(report, earlier, 300), ReportSeason.OTHER, "a move without a surprise")


func test_through_anchor_at_the_limit_or_the_trigger_is_not_through() -> void:
	# stop at 950, limit 940
	assert_false(ReportSeason.through_anchor(940, 950, 940), "open at the limit still fills")
	assert_false(ReportSeason.through_anchor(950, 950, 940), "open at the trigger fills at or above the limit")
	assert_true(ReportSeason.through_anchor(939, 950, 940))


func test_phase_without_trading_open_counts_as_open() -> void:
	assert_eq(ReportSeason.phase({}, 0), P.WAITING)
	assert_eq(ReportSeason.phase({"consensus": {"eps": 100}}, 0), P.CONSENSUS)


func test_phase_with_a_last_report_without_season_does_not_crash() -> void:
	assert_eq(ReportSeason.phase({"tradingOpen": true, "lastReport": {"eps": 100}}, 3), P.WAITING)
	assert_eq(ReportSeason.phase({"lastReport": {"eps": 100}, "consensus": {"eps": 90}}, 3), P.CONSENSUS)


func test_phase_with_the_seen_season_reported_is_not_opened() -> void:
	var co := {"tradingOpen": true, "lastReport": {"season": 4}, "consensus": {"eps": 100}}
	assert_eq(ReportSeason.phase(co, 4), P.CONSENSUS)
	assert_eq(ReportSeason.phase(co, 3), P.OPENED)


func test_earlier_with_an_unordered_list() -> void:
	var co := {"reports": [{"season": 3}, {"season": 1}, {"season": 5}, {"season": 2}, {"season": 4}]}
	var seasons := []
	for r: Dictionary in ReportSeason.earlier(co, {"season": 4}):
		seasons.append(int(r["season"]))
	seasons.sort()
	assert_eq(seasons, [1, 2, 3])


func test_earlier_without_reports_is_empty() -> void:
	assert_eq(ReportSeason.earlier({}, {"season": 4}), [])
