## intent/04-guide-the-player.md in the running game: Game.ctx() gives Goals the day and today's trades, the HUD's
## "What next?" line follows the player through day one, and a refusal names the goal that removes it (LE-055).
## The day log is filled directly (not through Game.record), so the test never writes the player's save file.
extends GutTest

const S := GameFlow.State

var _hud: GameHud
var _lang := ""


func before_each() -> void:
	_lang = Locale.current()
	Locale.set_locale("en")
	_reset_game()
	_hud = GameHud.new()
	add_child_autofree(_hud)


func after_each() -> void:
	_reset_game()
	Locale.set_locale(_lang)


func _reset_game() -> void:
	Game.daylog = DayLog.new()
	Game.flow = GameFlow.new()
	Game.flow.changed.connect(func(_f: int, to: int) -> void: Game.flow_changed.emit(to))
	Game.provisions = false
	Game.approved = false
	Game.anchor_id = -1


func _go(to: S) -> void:
	assert_eq(Game.flow.go(to, Game.ctx()), "", "move to %s refused" % GameFlow.name_of(to))


## The plan Mara approved (Game.approve records it): fills of its instrument make the voyage's cargo.
func _plan() -> void:
	Game.daylog.append("PLAN", 900, {"instrument": "FORGE-SPARK", "entry": 10000, "stop": 9500, "qty": 2, "risk": 1000})
	Game.approved = true


func _fill(side: String, qty: int) -> void:
	Game.daylog.append("FILL", 1000 + Game.daylog.size(), {"instrument": "FORGE-SPARK", "side": side, "price": 10000,
		"qty": qty, "fee": 10, "spread": 5})
	Game.log_changed.emit()


func _hint(id: String) -> String:
	return tr("GOAL_" + id)


func test_ctx_gives_the_day_and_todays_trades() -> void:
	Game.daylog.day = 3
	assert_eq(Game.ctx()["day"], 3)
	assert_false(Game.ctx()["traded_today"])
	_plan()
	_fill("BUY", 2)
	assert_true(Game.ctx()["traded_today"])
	assert_true(Game.ctx()["holding"])


func test_the_line_follows_day_one() -> void:
	var seen: Array = []
	seen.append(_hud.goal_id())
	Game.provisions = true
	seen.append(_hud.goal_id())
	_plan()
	seen.append(_hud.goal_id())
	_go(S.TRADING)
	seen.append(_hud.goal_id())
	_fill("BUY", 2)
	seen.append(_hud.goal_id())
	Game.anchor_id = 7
	seen.append(_hud.goal_id())
	_go(S.PORT)
	seen.append(_hud.goal_id())
	_go(S.CHRONICLE)
	seen.append(_hud.goal_id())
	assert_eq(seen, ["BUY_PROVISIONS", "PLAN_WITH_MARA", "FIRST_ORDER", "FIRST_ORDER", "SET_ANCHOR", "SAIL_OR_STAY",
		"READ_CHRONICLE", "NEW_DAY"])


func test_the_line_shows_the_hint_text() -> void:
	assert_eq(_hud.goal_text(), tr("GOAL_NEXT") % _hint("BUY_PROVISIONS"))
	assert_string_contains(_hud.goal_text(), "What next?")


func test_the_line_follows_the_language() -> void:
	Locale.set_locale("ru")
	assert_eq(_hud.goal_text(), tr("GOAL_NEXT") % _hint("BUY_PROVISIONS"))
	assert_string_contains(_hud.goal_text(), "Что дальше?")


func test_a_fill_outside_the_plan_still_counts_as_traded() -> void:
	_fill("BUY", 1)
	assert_true(Game.ctx()["traded_today"])


func test_after_day_one_without_trades_the_goal_is_to_explore() -> void:
	Game.daylog.day = 2
	Game.provisions = true
	Game.approved = true
	assert_eq(Game.goal()["id"], "EXPLORE")


func test_a_refusal_names_the_goal_that_removes_it() -> void:
	Game.refused.emit("FLOW_NEED_PROVISIONS")
	assert_string_contains(_hud.toast_text(), tr("FLOW_NEED_PROVISIONS"))
	assert_string_contains(_hud.toast_text(), _hint("BUY_PROVISIONS"))
	_hud.toast("FLOW_NEED_ANCHOR")
	assert_string_contains(_hud.toast_text(), _hint("SET_ANCHOR"))


func test_a_refusal_from_the_flow_reaches_the_toast_with_its_goal() -> void:
	var why := Game.flow.go(S.SAILING, {"holding": true})
	assert_eq(why, "FLOW_NEED_ANCHOR")
	Game.refused.emit(why)
	assert_string_contains(_hud.toast_text(), _hint("SET_ANCHOR"))


func test_already_here_and_plain_messages_get_no_goal() -> void:
	_hud.toast("FLOW_NO_SAME")
	assert_eq(_hud.toast_text(), tr("FLOW_NO_SAME"))
	_hud.toast("Anchor fired")
	assert_eq(_hud.toast_text(), "Anchor fired")
