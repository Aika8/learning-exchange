## Pattern: Scripted playtest (a bot player) — plays one whole game day the way a player does, through the game's own
## keys, buttons and HUD goals, and stops loudly at the first step the game cannot complete. It exists because «after
## Mara approved, the ship refused» (PR #380) slipped through when nothing played the whole day.
## See game3d/README.md («Playtest») and DECISIONS.md (2026-12-10, a scripted playtest).
##
## `godot --path game3d --fixed-fps 60 -- --playtest=<dir> --server=http://localhost:8091 [--scenario=day|refusals]`
## (or `make playtest`). The bot never sets the game's state: it walks the captain along the navmesh with the move
## keys, presses E, Enter and Esc, clicks buttons where they are drawn, steers the ship with the wheel and sail keys
## (the compass helmsman `Ports.steer` says which), and only *reads* the game to check it. After every step:
## no script error, the expected flow state, the HUD goal is the game's goal and its place is reachable, and the money
## the game shows equals what the exchange's `/me` says. Each step writes a line to `<dir>/playtest.log`, a record to
## `<dir>/steps.json` and, when there is a window to draw in, `<dir>/NN-step.png`. Exit code 0 = the day was played.
class_name Playtest
extends Node

## Errors and script errors from anywhere in the engine, gathered per step (warnings are not failures).
class Errors extends Logger:
	var _seen: Array[String] = []
	var _lock := Mutex.new()

	func _log_error(_function: String, file: String, line: int, code: String, rationale: String, _editor_notify: bool,
			error_type: int, _script_backtraces: Array[ScriptBacktrace]) -> void:
		if error_type == Logger.ERROR_TYPE_WARNING:
			return
		_lock.lock()
		_seen.append("%s:%d %s %s" % [file, line, code, rationale])
		_lock.unlock()

	func _log_message(_message: String, _error: bool) -> void:
		pass

	func take() -> Array[String]:
		_lock.lock()
		var out: Array[String] = []
		out.assign(_seen)
		_seen.clear()
		_lock.unlock()
		return out


## What E does to the day at each Spark Harbour place (harbour.gd interact): the test's own oracle, so a goal that
## names a place and a move can be checked to be one the place really makes.
const PLACE_MOVES := {"mara": GameFlow.State.PLAN, "exchange": GameFlow.State.TRADING, "ship": GameFlow.State.SAILING,
	"chronicler": GameFlow.State.CHRONICLE}

const MAX_WALK_S := 60.0  ## game seconds for one walk across an island
const MAX_FLIGHT_S := 420.0  ## game seconds for one voyage
const WAIT_S := 20.0  ## real seconds for a scene to load or the exchange to answer

var _dir := ""
var _errors := Errors.new()
var _steps: Array[Dictionary] = []
var _step := ""
var _problems: Array[String] = []
var _notes: Array[String] = []
var _findings: Array[String] = []  ## things worth a look that do not stop the day
var _refusals: Array[String] = []
var _started := 0
var _keys_down: Dictionary = {}
var _logging := false  ## playtest.log was started by this run
var _start_silk := -1  ## SILK the account held before the day's first order


static func start(tree: SceneTree) -> void:
	var bot := Playtest.new()
	bot.name = "Playtest"
	tree.root.add_child(bot)


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	_dir = Session.arg("playtest")
	if _dir == "1":
		_dir = "user://playtest"
	_dir = ProjectSettings.globalize_path(_dir)
	DirAccess.make_dir_recursive_absolute(_dir)
	OS.add_logger(_errors)
	Game.refused.connect(func(key: String) -> void: _refusals.append(key))
	_log("playtest: scenario %s, server %s, %s, fixed fps %d" % [_scenario(), ExchangeApi.base_url,
		"no window: no screenshots" if _headless() else "window", Engine.physics_ticks_per_second])
	if ExchangeApi.base_url.contains(":8080/"):
		_log("FAIL: the playtest never plays on 8080 (Aika's exchange): pass --server=http://localhost:8091")
		get_tree().quit(2)
		return
	_run.call_deferred()


func _scenario() -> String:
	var s := Session.arg("scenario")
	return "day" if s.is_empty() else s


func _headless() -> bool:
	return DisplayServer.get_name() == "headless"


# ---------------------------------------------------------------- the scenarios

func _run() -> void:
	_started = Time.get_ticks_msec()
	var plan: Array[Array] = _day() if _scenario() == "day" else _refusal_paths()
	for s: Array in plan:
		if not await _do(s[0], s[1]):
			_finish(false)
			return
	_finish(true)


## The day as a player plays it: Port → Plan with Mara → Trading in the hall → Sailing to Silk Reach and back →
## Evening chronicle → the next morning.
func _day() -> Array[Array]:
	return [
		["menu-login", _login.bind("playtest")],
		["buy-provisions", _provisions],
		["plan-with-mara", _mara],
		["enter-hall", _enter_hall],
		["first-order", _order.bind(true)],
		["drop-anchor", _anchor],
		["leave-hall", _leave_hall],
		["chart-to-silk", _chart_to.bind("silk")],
		["voyage-to-silk", _voyage.bind("silk")],
		["ashore-silk", _ashore.bind("silk")],
		["chart-home", _chart_to.bind("harbour")],
		["voyage-home", _voyage.bind("harbour")],
		["ashore-home", _ashore.bind("harbour")],
		["open-chronicle", _chronicle],
		["next-morning", _next_day],
	]


## Each refusal of the day loop, met the way a hasty player meets it; every one must name a goal whose place the
## captain can walk to, and doing that goal must clear the refusal.
func _refusal_paths() -> Array[Array]:
	return [
		["menu-login", _login.bind("playtest-refusals")],
		["mara-before-provisions", _mara_too_early],
		["chronicler-in-the-morning", _chronicler_early],
		["buy-provisions", _provisions],
		["hall-before-the-plan", _hall_too_early],
		["plan-with-mara", _mara],
		["wheel-before-the-hall", _refused_at_wheel.bind("FLOW_PLAN_EXCHANGE_FIRST", _id(Goals.Id.FIRST_ORDER))],
		["enter-hall", _enter_hall],
		["order-without-anchor", _order.bind(false)],
		["leave-hall", _leave_hall],
		["wheel-without-anchor", _refused_at_wheel.bind("FLOW_NEED_ANCHOR", _id(Goals.Id.SET_ANCHOR))],
		["back-to-hall", _enter_hall],
		["drop-anchor", _anchor],
		["leave-hall-again", _leave_hall],
		["chart-to-silk", _chart_to.bind("silk")],
	]


# ---------------------------------------------------------------- steps

func _login(captain: String) -> void:
	var menu := await _scene("main_menu")
	if menu == null:
		return
	var name_edit := _find(menu, func(n: Node) -> bool: return n is LineEdit) as LineEdit
	if not _must(name_edit != null, "the menu has a name field"):
		return
	await _click(name_edit, "the name field")
	name_edit.clear()
	name_edit.insert_text_at_caret(captain)
	if not await _click(_button(menu, "MENU_START"), "Set sail"):
		return
	var h := await _scene("harbour")
	if h == null:
		return
	_must(ExchangeApi.account.get("name", "") == captain, "logged in as %s (got %s)" % [captain, ExchangeApi.account.get("name", "")])
	_must(Game.daylog.size() > 0 and Game.daylog.events[0]["kind"] == "DAY_START", "the day log starts with DAY_START")
	_start_silk = _held(await _me(), "SILK")
	await _expect(h, GameFlow.State.PORT, _id(Goals.Id.BUY_PROVISIONS))


func _provisions() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "provisions"):
		return
	await _press(KEY_E)
	await _until(func() -> bool: return Game.facts().lessons.has("CUSHION"), WAIT_S)
	_must(Game.provisions, "E at the provisions buys them")
	_must(Game.facts().lessons.has("CUSHION"), "and the cushion lesson is met")
	await _close_cards(h)
	await _expect(h, GameFlow.State.PORT, _id(Goals.Id.PLAN_WITH_MARA))


func _mara() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "mara"):
		return
	await _press(KEY_E)
	await _read_comic(h)
	var panel: PlanPanel = h.call("plan_panel")
	if not _must(await _until(func() -> bool: return panel.visible and panel.plan.entry > 0 and panel.plan.capital > 0 and panel.plan.stop > 0, WAIT_S),
			"Mara's plan opens with an entry price, an Anchor and the capital"):
		return
	_must(Game.flow.state == GameFlow.State.PLAN, "talking to Mara moves the day to PLAN")
	var me := await _me()
	var spark := _held(me, "SPARK")
	_must(panel.plan.capital == spark - Lessons.cushion(Game.MONTHLY_COSTS),
		"the plan's capital %d = the exchange's SPARK %d minus the provisions %d" % [panel.plan.capital, spark, Lessons.cushion(Game.MONTHLY_COSTS)])
	if not await _click(_named(panel, "Max"), "Max size"):
		return
	_must(panel.plan.qty > 0, "Max gives a size Mara can approve (qty %d; entry %d, stop %d, capital %d)" % [panel.plan.qty,
		panel.plan.entry, panel.plan.stop, panel.plan.capital])
	if not await _click(_named(panel, "Check"), "Show the plan to Mara"):
		return
	if not _must(await _until(func() -> bool: return Game.approved, WAIT_S), "Mara approves the plan (%s)" % _label_text(panel, "verdict")):
		return
	await _close_cards(h)
	await _until(func() -> bool: return not panel.visible, 5.0)
	_must(not panel.visible, "the plan panel closes after the approval")
	_must((h.get("_captain") as Captain).controlled, "the captain walks on after the approval")
	_note("plan: %s entry %d stop %d qty %d risk %d" % [Game.plan.instrument, Game.plan.entry, Game.plan.stop, Game.plan.qty, Game.plan.risk()])
	await _expect(h, GameFlow.State.PLAN, _id(Goals.Id.FIRST_ORDER))


func _mara_too_early() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "mara"):
		return
	_refusals.clear()
	await _press(KEY_E)
	await _read_comic(h)
	await _until(func() -> bool: return not _refusals.is_empty(), 5.0)
	_must(_refusals == ["FLOW_NEED_PROVISIONS"], "Mara before the provisions is refused with FLOW_NEED_PROVISIONS (got %s)" % [_refusals])
	_must(not (h.call("plan_panel") as PlanPanel).visible, "and no plan opens")
	await _refusal_names_a_reachable_goal(h, _refusals[-1] if not _refusals.is_empty() else "FLOW_NEED_PROVISIONS")
	await _expect(h, GameFlow.State.PORT, _id(Goals.Id.BUY_PROVISIONS))


## The Chronicler before any trade: walk up and read what E would do, without pressing it (pressing ends the day).
func _chronicler_early() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "chronicler"):
		return
	if Game.flow.can(GameFlow.State.CHRONICLE, Game.ctx()):
		_finding("before any trade E at the Chronicler opens the evening chronicle and ends the day (PORT → CHRONICLE has no guard), so his «chronicler_day» talk (come back in the evening) is never reached")
	await _expect(h, GameFlow.State.PORT, _id(Goals.Id.BUY_PROVISIONS))


## The hall before Mara approved: it opens, but the day stays in PORT, the ticket and the Anchor cannot be used, and
## the HUD names Mara; Back returns to the harbour.
func _hall_too_early() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "exchange"):
		return
	await _press(KEY_E)
	var hall := await _scene("hall")
	if hall == null:
		return
	await _close_cards(hall)
	_must((_named(hall, "Submit") as Button).disabled, "the order ticket cannot be sent without a plan")
	_must((_named(hall, "Anchor") as Button).disabled, "the Anchor cannot be dropped without a plan")
	await _expect(hall, GameFlow.State.PORT, _id(Goals.Id.PLAN_WITH_MARA))
	if not await _click(_named(hall, "Back"), "Back to the harbour"):
		return
	h = await _scene("harbour")
	if h != null:
		await _expect(h, GameFlow.State.PORT, _id(Goals.Id.PLAN_WITH_MARA))


func _enter_hall() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "exchange"):
		return
	await _press(KEY_E)
	var hall := await _scene("hall")
	if hall == null:
		return
	if not _must(await _until(func() -> bool: return (hall.call("book") as BookModel).best_bid() > 0, WAIT_S), "the hall shows a live book"):
		return
	await _close_cards(hall)
	var holding: bool = Game.ctx()["holding"]
	await _expect(hall, GameFlow.State.TRADING, _id(Goals.Id.SET_ANCHOR) if holding else _id(Goals.Id.FIRST_ORDER))
	await _balances_shown(hall)


func _order(then_anchor_goal: bool) -> void:
	var hall := _current("hall")
	if hall == null:
		return
	var qty := _named(hall, "Qty") as LineEdit
	_must(qty != null and qty.text == str(Game.plan.qty), "the ticket holds the plan's size %d (%s)" % [Game.plan.qty, qty.text if qty else "?"])
	if not await _click(_named(hall, "FormMarket"), "Market"):
		return
	var before := _held(await _me(), "SILK")
	var known := await _order_ids()
	if not await _click(_named(hall, "Submit"), "Place the order"):
		return
	if not _must(await _until(func() -> bool: return bool(Game.ctx()["traded_today"]) and _label_text(hall, "result") != "FORM_SENDING", WAIT_S),
			"the order fills (%s)" % _label_text(hall, "result")):
		return
	var ticket := _label_text(hall, "result")
	_note("ticket: %s" % ticket)
	_must((hall.call("hud") as GameHud).is_modal(), "the fees card is up when the ticket answers (the Enter that closes it is the one under test)")
	await _close_cards(hall)
	# The ticket's answer is what the player last sent: if closing the cards changed it, something sent again —
	# whether or not the market had sellers for it (2026-12-11: Enter on a card re-pressed «Отправить заявку»).
	_must(_label_text(hall, "result") == ticket, "closing the lesson cards sends nothing (the ticket now says «%s», was «%s»)" % [
		_label_text(hall, "result"), ticket])
	# One click, one order: the exchange's own list says how many the ticket sent and what each filled.
	var orders: Variant = await _api("/orders")
	var placed: Array[Dictionary] = []
	for o: Variant in (orders if orders is Array else []):
		if o is Dictionary and not known.has(int(o["orderId"])):
			placed.append(o)
	var filled := 0
	for o: Dictionary in placed:
		filled += int(o.get("filledQty", 0))
	_must(placed.size() == 1, "one click on «Place the order» sends one order (the exchange got %d: %s)" % [placed.size(),
		", ".join(placed.map(func(o: Dictionary) -> String: return "№%d %s %s filled %d" % [int(o["orderId"]), o["side"], o["status"], int(o.get("filledQty", 0))]))])
	var after := _held(await _me(), "SILK")
	var bought := 0
	for v: Dictionary in Game.facts().voyages:
		bought += int(v["qty"])
	_must(after - before == filled, "the exchange holds what its orders filled (held %d → %d, filled %d)" % [before, after, filled])
	_must(after > before, "the exchange holds more SILK after the buy (held %d → %d)" % [before, after])
	if after - before < Game.plan.qty:
		_finding("a market order for the plan's %d SILK filled %d: the book was thin" % [Game.plan.qty, after - before])
	_must(bought == after - before, "the game's day log holds what the exchange filled (%d vs %d)" % [bought, after - before])
	await _expect(hall, GameFlow.State.TRADING, _id(Goals.Id.SET_ANCHOR))
	await _balances_shown(hall)
	if then_anchor_goal:
		_must(not (_named(hall, "Anchor") as Button).disabled, "the Anchor button is there to press")


func _anchor() -> void:
	var hall := _current("hall")
	if hall == null:
		return
	if not await _click(_named(hall, "Anchor"), "Drop the Anchor"):
		return
	if not _must(await _until(func() -> bool: return Game.anchor_id > 0, WAIT_S), "the Anchor is set (%s)" % _label_text(hall, "result")):
		return
	await _close_cards(hall)
	var conds: Variant = await _api("/conditional-orders")
	var mine := false
	for c: Dictionary in (conds if conds is Array else []):
		mine = mine or int(c["conditionalId"]) == Game.anchor_id
	_must(mine, "the exchange keeps the Anchor %d" % Game.anchor_id)
	await _expect(hall, GameFlow.State.TRADING, _id(Goals.Id.SAIL_OR_STAY))
	await _balances_shown(hall)


func _leave_hall() -> void:
	var hall := _current("hall")
	if hall == null or not await _click(_named(hall, "Back"), "Back to the harbour"):
		return
	var h := await _scene("harbour")
	if h == null:
		return
	var ctx := Game.ctx()
	var goal := _id(Goals.Id.SET_ANCHOR) if ctx["holding"] and not ctx["anchored"] else _id(Goals.Id.READ_CHRONICLE)
	await _expect(h, GameFlow.State.PORT, goal)


## The wheel at the pier, a course for Silk Reach, and a refusal that must name a reachable goal.
func _refused_at_wheel(refusal: String, goal: String) -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "ship"):
		return
	var state := Game.flow.state
	_refusals.clear()
	await _press(KEY_E)
	var chart: FlightChartPanel = h.call("chart")
	if not _must(await _until(func() -> bool: return chart.visible, 5.0), "E at the ship opens the chart"):
		return
	await _click(_named(chart, "To_silk"), "Silk Reach on the chart")
	await _until(func() -> bool: return not _refusals.is_empty(), 5.0)
	_must(_refusals == [refusal], "the ship refuses with %s (got %s)" % [refusal, _refusals])
	_must(Game.flow.state == state, "and the day stays in %s" % GameFlow.name_of(state))
	_must(get_tree().current_scene == h, "and the ship stays at the pier")
	_must((h.get("_captain") as Captain).controlled, "the captain walks on after the refusal")
	var got: String = _refusals[-1] if not _refusals.is_empty() else refusal
	_must(Goals.for_refusal(got)["id"] == goal, "the refusal's goal is %s (got %s)" % [goal, Goals.for_refusal(got)["id"]])
	await _refusal_names_a_reachable_goal(h, got)


func _chart_to(to: String) -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "ship"):
		return
	_refusals.clear()
	await _press(KEY_E)
	var chart: FlightChartPanel = h.call("chart")
	if not _must(await _until(func() -> bool: return chart.visible, 5.0), "E at the ship opens the chart"):
		return
	if not await _click(_named(chart, "To_" + to), "%s on the chart" % to):
		return
	if not _must(_refusals.is_empty(), "the ship casts off (refused: %s, toast «%s»)" % [_refusals, (h.call("hud") as GameHud).toast_text()]):
		return
	var v := await _scene("voyage")
	if v == null:
		return
	_must(Game.destination == to, "the chart marks %s" % to)
	await _expect(v, GameFlow.State.SAILING, _id(Goals.Id.SAIL_OR_STAY))


## Steers to `to` with the wheel, sail and climb keys the compass helmsman asks for, closes the lesson cards that
## come up at sea, and moors with E when the pier is alongside.
func _voyage(to: String) -> void:
	var v := _current("voyage")
	if v == null:
		return
	var hud: GameHud = v.call("hud")
	var frames := 0
	var limit := int(MAX_FLIGHT_S * Engine.physics_ticks_per_second)
	var storm_seen := false
	while not bool(v.call("arrived")) and frames < limit:
		if hud.is_modal():
			_helm(Vector3.ZERO)
			storm_seen = storm_seen or Game.facts().storms > 0
			await _press(KEY_ENTER)
		elif str(v.get("_at")) == to:
			_helm(Vector3.ZERO)
			await _press(KEY_E)
		else:
			_helm(Ports.steer(v.get("model") as FlightModel, to))
			await get_tree().physics_frame
		frames += 1
	_helm(Vector3.ZERO)
	_note("flown %.0f m in %.1f game s%s" % [(v.get("model") as FlightModel).flown, frames / float(Engine.physics_ticks_per_second),
		", met the storm" if storm_seen else ""])
	if not _must(bool(v.call("arrived")), "the ship moors at %s within %d game seconds (at %s, %.0f m off the berth)" % [to,
			int(MAX_FLIGHT_S), str((v.get("model") as FlightModel).position.snapped(Vector3.ONE)),
			(v.get("model") as FlightModel).distance_to(Ports.berth(to))]):
		return
	_must(Game.island == to, "the ship lies at %s (Game.island = %s)" % [to, Game.island])
	await _close_cards(v)
	await _shot("moored-" + to)
	await _expect(v, GameFlow.State.SAILING, _id(Goals.Id.SAIL_OR_STAY))
	await _balances_match()


func _ashore(at: String) -> void:
	var v := _current("voyage")
	if v == null:
		return
	if not _must(await _until(func() -> bool: return _button(v, "VOYAGE_ASHORE") != null and _button(v, "VOYAGE_ASHORE").is_visible_in_tree(), WAIT_S),
			"the «ashore» button shows after mooring"):
		return
	await _click(_button(v, "VOYAGE_ASHORE"), "Ashore")
	var h := await _scene("harbour")
	if h == null:
		return
	_must(Game.island == at, "ashore on %s" % at)
	await _settle_in(h)
	var traded: bool = Game.ctx()["traded_today"]
	await _expect(h, GameFlow.State.PORT, _id(Goals.Id.READ_CHRONICLE) if traded else "")
	await _balances_match()


func _chronicle() -> void:
	var h := await _harbour()
	if h == null or not await _walk(h, "chronicler"):
		return
	await _press(KEY_E)
	await _read_comic(h)
	var c := await _scene("chronicle")
	if c == null:
		return
	await _until(func() -> bool: return not (c.get("_review") as Dictionary).is_empty(), WAIT_S)
	var review: Dictionary = c.get("_review")
	_must(not review.is_empty(), "the exchange's session review of the day arrives")
	var codes: PackedStringArray = []
	for m: Variant in (review.get("mistakes", []) if review.get("mistakes") is Array else []):
		codes.append("%s %s" % [str(m.get("code", "?")), str(m.get("detail", ""))])
	_note("review margin: %s" % (", ".join(codes) if not codes.is_empty() else "none"))
	var buys := 0
	var orders: Variant = await _api("/orders")
	for o: Variant in (orders if orders is Array else []):
		if o is Dictionary and str(o["side"]) == "BUY" and int(o.get("filledQty", 0)) > 0:
			buys += 1
	for m: String in codes:
		if m.begins_with("B6_AVERAGING_DOWN") and buys <= 1:
			_finding("the session review calls one BUY order «averaging down» (%s): its own fills, split over the book, count as buying more of a losing holding" % m)
	await _close_cards(c)
	_must(bool(c.call("page_shown")), "the evening opens as a comic page")
	var f := Game.facts()
	_must(f.voyages.size() >= 1, "the chronicle counts a voyage (%d)" % f.voyages.size())
	var st: Variant = await _api("/statement?from=%d" % Game.day_start)
	var fees := 0
	for l: Dictionary in (st.get("lines", []) if st is Dictionary else []):
		if str(l["kind"]) == "TRADE" and l.get("instrument") != null:
			fees += int(l["fee"])
	_must(f.fees == fees, "the chronicle's fees %d = the exchange statement's %d" % [f.fees, fees])
	await _expect(c, GameFlow.State.CHRONICLE, _id(Goals.Id.NEW_DAY))


func _next_day() -> void:
	var c := _current("chronicle")
	if c == null or not await _click(_button(c, "CHRONICLE_NEXT_DAY"), "Next day"):
		return
	var h := await _scene("harbour")
	if h == null:
		return
	_must(Game.daylog.day == 2, "a new day begins (day %d)" % Game.daylog.day)
	await _settle_in(h)
	await _expect(h, GameFlow.State.PORT, _id(Goals.Id.PLAN_WITH_MARA))
	var me := await _me()
	_must(Game.facts().voyages.is_empty(), "the new day's log starts without voyages")
	_must(int(Game.daylog.events[0]["data"].get("capital", -1)) == _held(me, "SPARK") - Lessons.cushion(Game.MONTHLY_COSTS),
		"the new day's capital %d = the exchange's SPARK %d minus the provisions" % [int(Game.daylog.events[0]["data"].get("capital", -1)), _held(me, "SPARK")])


# ---------------------------------------------------------------- checks

## The flow state, the HUD's goal line, and that the goal's place is one the captain can get to from here.
func _expect(scene: Node, state: int, goal: String) -> void:
	_must(Game.flow.state == state, "the day is in %s (got %s)" % [GameFlow.name_of(state), GameFlow.name_of(Game.flow.state)])
	var g := Game.goal()
	if not goal.is_empty():
		_must(g["id"] == goal, "the goal is %s (got %s)" % [goal, g["id"]])
	var hud: GameHud = scene.call("hud")
	await get_tree().process_frame
	_must(hud.goal_text() == tr("GOAL_NEXT") % tr(g["hint_key"]), "the HUD shows the goal «%s» (shows «%s»)" % [tr(g["hint_key"]), hud.goal_text()])
	_note("goal %s @ %s" % [g["id"], g["place"]])
	var path := scene.scene_file_path
	if path.ends_with("harbour.tscn"):
		_goal_reachable(scene, g)
	elif path.ends_with("hall.tscn"):  # the hall is the Exchange; every other place is through its Back door
		_must(g["place"] == "exchange" or _visible(_named(scene, "Back")), "from the hall the goal's place «%s» is reachable (Back)" % g["place"])
	elif path.ends_with("voyage.tscn"):  # at sea the goal is the ship's: mooring, or ashore once moored
		_must(g["place"] == "ship", "at sea the goal is at the ship (got «%s»)" % g["place"])
		if bool(scene.call("arrived")):
			_must(_visible(_button(scene, "VOYAGE_ASHORE")), "moored: the way ashore is shown")
	elif path.ends_with("chronicle.tscn"):
		_must(_visible(_button(scene, "CHRONICLE_NEXT_DAY")), "the chronicle shows the way to the next day")


## A goal's place is a spot of Spark Harbour. On this island it must be walkable; on another one the ship must be.
func _goal_reachable(h: Node, g: Dictionary) -> void:
	var spots: Dictionary = h.call("_spots")
	var place: String = g["place"]
	if spots.has(place):
		_must(_way(h, place).size() > 0, "the goal's place «%s» can be walked to" % place)
		var action: int = g["action"]
		if action != Goals.NONE:
			_must(PLACE_MOVES.get(place, -1) == action, "the goal %s wants %s at «%s», and E there does %s" % [g["id"],
				GameFlow.name_of(action), place, GameFlow.name_of(PLACE_MOVES[place]) if PLACE_MOVES.has(place) else "no move"])
			_must(Game.flow.can(action, Game.ctx()), "the goal's move %s → %s is allowed now (%s)" % [GameFlow.name_of(Game.flow.state),
				GameFlow.name_of(action), Game.flow.refusal(action, Game.ctx())])
		return
	_finding("on %s the goal %s points at «%s», which is not on this island: the HUD does not say to sail home first" % [Game.island, g["id"], place])
	_must(_way(h, "ship").size() > 0, "the ship (the way to «%s») can be walked to" % place)


func _refusal_names_a_reachable_goal(h: Node, refusal: String) -> void:
	var hud: GameHud = h.call("hud")
	var g := Goals.for_refusal(refusal)
	var toast := hud.toast_text()
	_must(toast.contains(tr(refusal)), "the toast says why: «%s» (shows «%s»)" % [tr(refusal), toast])
	_must(toast.contains(tr(g["hint_key"])), "the toast names the goal «%s»" % tr(g["hint_key"]))
	_goal_reachable(h, g)


## The balances the hall shows equal the exchange's `/me`, line by line, in the hall's own words.
func _balances_shown(hall: Node) -> void:
	var me := await _me()
	var want: PackedStringArray = []
	for b: Dictionary in me.get("balances", []):
		var asset := str(b["asset"])
		var scale := 2 if asset == "SPARK" else 0
		want.append(tr("BALANCE_ROW") % [asset, Money.format(int(b["available"]), scale, Locale.current()),
			Money.format(int(b["reserved"]), scale, Locale.current())])
	var shown := func() -> String: return _label_text(hall, "balances")
	await _until(func() -> bool: return shown.call() == "\n".join(want), 5.0)
	_must(shown.call() == "\n".join(want), "the hall's balances equal the exchange's /me:\n  shown: %s\n  /me:   %s" % [
		str(shown.call()).replace("\n", " | "), " | ".join(want)])
	await _balances_match()


## What the game holds as facts agrees with the exchange: SILK bought today = the voyages' quantity.
func _balances_match() -> void:
	# A fired Anchor shows on /me at once and in the day log at the game's next sync: give it a few seconds.
	var gap := [0, 0]
	var agree := func() -> bool:
		var held := 0
		for v: Dictionary in Game.facts().voyages:
			held += int(v["qty"])
		gap[0] = held
		return held == gap[1] - _start_silk
	var end := Time.get_ticks_msec() + 8000
	while true:
		gap[1] = _held(await _me(), "SILK")
		if agree.call() or Time.get_ticks_msec() > end:
			break
		await get_tree().create_timer(0.5, true, false, true).timeout
	_must(agree.call(), "the voyages hold %d SILK, the exchange %d more than at the start" % [gap[0], gap[1] - _start_silk])


## A goal's id as Goals names it (an enum, not a literal: test_i18n reads quoted "PLAN_…" as translation keys).
func _id(goal: Goals.Id) -> String:
	return Goals.IDS[goal]


func _held(me: Dictionary, asset: String) -> int:
	for b: Dictionary in me.get("balances", []):
		if b["asset"] == asset:
			return int(b["available"]) + int(b["reserved"])
	return 0


# ---------------------------------------------------------------- the player's hands

func _press(key: Key) -> void:
	for down: bool in [true, false]:
		var e := InputEventKey.new()
		e.keycode = key
		e.physical_keycode = key
		e.pressed = down
		Input.parse_input_event(e)
		await get_tree().process_frame
	await get_tree().process_frame


func _hold(key: Key, down: bool) -> void:
	if bool(_keys_down.get(key, false)) == down:
		return
	_keys_down[key] = down
	var e := InputEventKey.new()
	e.keycode = key
	e.physical_keycode = key
	e.pressed = down
	Input.parse_input_event(e)


## A stick: `value` > 0 presses `plus` that hard, < 0 presses `minus`.
func _axis(plus: String, minus: String, value: float) -> void:
	if value > 0.02:
		Input.action_press(plus, clampf(value, 0.0, 1.0))
		Input.action_release(minus)
	elif value < -0.02:
		Input.action_press(minus, clampf(-value, 0.0, 1.0))
		Input.action_release(plus)
	else:
		Input.action_release(plus)
		Input.action_release(minus)


## Wheel (x > 0 = to port), sail (y > 0 = let out), climb (z) — as `FlightModel.step` takes them.
func _helm(k: Vector3) -> void:
	_axis("move_left", "move_right", k.x)
	_axis("move_forward", "move_back", k.y)
	_hold(KEY_SPACE, k.z > 0.15)
	_hold(KEY_SHIFT, k.z < -0.15)


## A mouse click in the middle of the control, where it is drawn; fails if the control is hidden, disabled or
## something else takes the click.
func _click(c: Control, what: String) -> bool:
	if not _must(c != null, "%s: there is no such control" % what):
		return false
	if not _must(c.is_visible_in_tree(), "%s: not shown" % what):
		return false
	if c is BaseButton and not _must(not (c as BaseButton).disabled, "%s: disabled" % what):
		return false
	var hit := [false]
	var mark := func(_a: Variant = null) -> void: hit[0] = true
	if c is BaseButton:
		(c as BaseButton).pressed.connect(mark, CONNECT_ONE_SHOT)
	else:
		c.focus_entered.connect(mark, CONNECT_ONE_SHOT)
	var at := c.get_global_transform_with_canvas() * (c.size * 0.5)
	var vp := c.get_viewport()
	var move := InputEventMouseMotion.new()
	move.position = at
	move.global_position = at
	vp.push_input(move, true)
	for down: bool in [true, false]:
		var e := InputEventMouseButton.new()
		e.button_index = MOUSE_BUTTON_LEFT
		e.position = at
		e.global_position = at
		e.pressed = down
		vp.push_input(e, true)
		await get_tree().process_frame
	await get_tree().process_frame
	if not hit[0]:
		if c is BaseButton and (c as BaseButton).pressed.is_connected(mark):
			(c as BaseButton).pressed.disconnect(mark)
		elif c.focus_entered.is_connected(mark):
			c.focus_entered.disconnect(mark)
	return _must(hit[0], "%s: a click at %s did not reach it (%s on top?)" % [what, str(at), _under(vp, at)])


func _under(vp: Viewport, at: Vector2) -> String:
	var c := vp.gui_get_hovered_control()
	return c.get_path() if c != null else "nothing"


## Walks the captain to `spot` along the navmesh with the move keys (running), until its prompt shows.
func _walk(h: Node, spot: String) -> bool:
	var cap: Captain = h.get("_captain")
	if (h.call("hud") as GameHud).is_modal():
		_note("a lesson card was up before walking to «%s»" % spot)
		await _close_cards(h)
	var path := _way(h, spot)
	if not _must(path.size() > 0, "a way on the navmesh to «%s» on %s" % [spot, Game.island]):
		return false
	var frames := 0
	var limit := int(MAX_WALK_S * Engine.physics_ticks_per_second)
	var i := 0
	var mark := cap.global_position
	var start := mark
	var mark_t := 0
	Input.action_press("run")
	while str(h.get("_target")) != spot and frames < limit:
		if not cap.controlled:
			break
		var p := cap.global_position
		while i < path.size() - 1 and Vector2(path[i].x - p.x, path[i].z - p.z).length() < 0.7:
			i += 1
		var to := Vector3(path[i].x - p.x, 0, path[i].z - p.z)
		if i == path.size() - 1 and to.length() < 0.4:
			_axis("move_right", "move_left", 0.0)
			_axis("move_back", "move_forward", 0.0)  # at the end: wait for a stroller to step out of the prompt
		else:
			var wish := Basis(Vector3.UP, -cap.yaw) * to.normalized()  # the stick that walks this way, as the captain looks
			_axis("move_right", "move_left", wish.x)
			_axis("move_back", "move_forward", wish.z)
		await get_tree().physics_frame
		frames += 1
		if frames - mark_t >= 2 * Engine.physics_ticks_per_second:
			if cap.global_position.distance_to(mark) < 0.5 and to.length() >= 0.4:
				break
			mark = cap.global_position
			mark_t = frames
	_axis("move_right", "move_left", 0.0)
	_axis("move_back", "move_forward", 0.0)
	Input.action_release("run")
	await get_tree().physics_frame
	if str(h.get("_target")) == spot:
		_note("walked to %s: %.0f m in %.1f game s" % [spot, start.distance_to(cap.global_position), frames / float(Engine.physics_ticks_per_second)])
	return _must(str(h.get("_target")) == spot, "the captain reaches «%s» and its prompt shows (at %s after %.1f game s; prompt target «%s»; controlled %s)" % [
		spot, str(cap.global_position.snapped(Vector3.ONE * 0.1)), frames / float(Engine.physics_ticks_per_second), h.get("_target"), cap.controlled])


## The navmesh way from the captain to `spot`, or [] when its end does not come within the spot's reach.
func _way(h: Node, spot: String) -> PackedVector3Array:
	var spots: Dictionary = h.call("_spots")
	if not spots.has(spot):
		return PackedVector3Array()
	var goal: Vector3 = spots[spot][0]
	var reach := float(spots[spot][2])
	var cap: Captain = h.get("_captain")
	var here := cap.global_position
	if Vector2(here.x - goal.x, here.z - goal.z).length() < reach:
		return PackedVector3Array([here])  # already there
	var map := cap.get_world_3d().navigation_map
	var path := NavigationServer3D.map_get_path(map, cap.global_position, goal, true)
	if path.is_empty() or Vector2(path[-1].x - goal.x, path[-1].z - goal.z).length() > reach * 0.9:
		return PackedVector3Array()
	return path


func _close_cards(scene: Node) -> void:
	var hud: GameHud = scene.call("hud")
	await get_tree().process_frame
	for i in 12:
		if not hud.is_modal():
			return
		await _press(KEY_ENTER)
	_must(not hud.is_modal(), "Enter closes the lesson cards")


## Turns the pages of a talk with E until it closes.
func _read_comic(h: Node) -> void:
	var page: ComicPage = h.call("comic")
	await get_tree().process_frame
	if not page.is_open():
		return
	_note("talk «%s»" % page.id)
	for i in 80:
		if not page.is_open():
			return
		await _press(KEY_E)
	_must(not page.is_open(), "E turns the talk «%s» to its end" % page.id)


## A landing restyles the captain in the island's wind (ADR-0025): let it finish before walking.
func _settle_in(_h: Node) -> void:
	await _until(func() -> bool: return not Session.attuning(), 10.0)


# ---------------------------------------------------------------- scenes and the exchange

func _scene(scene: String) -> Node:
	var ok := await _until(func() -> bool:
		var s := get_tree().current_scene
		return s != null and s.scene_file_path.ends_with("/%s.tscn" % scene) and s.is_node_ready(), WAIT_S)
	if not _must(ok, "the %s scene opens (now: %s)" % [scene, get_tree().current_scene.scene_file_path if get_tree().current_scene else "none"]):
		return null
	for i in 5:
		await get_tree().physics_frame
	# The navigation map is built over the first physics frames after a scene opens (measured: up to 5), so a path
	# asked for now may come back empty and a reachable place look unreachable. Wait until the map answers.
	var opened := get_tree().current_scene
	var cap: Variant = opened.get("_captain")
	if cap is Node3D:
		await _until(func() -> bool:
			var map := (cap as Node3D).get_world_3d().navigation_map
			return NavigationServer3D.map_get_iteration_id(map) > 0 and not NavigationServer3D.map_get_path(map, (cap as Node3D).global_position, (cap as Node3D).global_position + Vector3(1.5, 0, 0), true).is_empty(), WAIT_S)
	return get_tree().current_scene


func _current(scene: String) -> Node:
	var s := get_tree().current_scene
	if not _must(s != null and s.scene_file_path.ends_with("/%s.tscn" % scene), "in the %s scene" % scene):
		return null
	return s


func _harbour() -> Node:
	return await _scene("harbour")


func _order_ids() -> Dictionary:
	var ids: Dictionary = {}
	var orders: Variant = await _api("/orders?limit=200")
	for o: Variant in (orders if orders is Array else []):
		if o is Dictionary:
			ids[int(o["orderId"])] = true
	return ids


func _me() -> Dictionary:
	var r: Variant = await _api("/me")
	return r if r is Dictionary else {}


## The exchange's answer, asked on the bot's own connection (not the game's client), or null.
func _api(path: String) -> Variant:
	var http := HTTPRequest.new()
	add_child(http)
	var headers := PackedStringArray(["Accept: application/json", "Authorization: Bearer " + ExchangeApi.token])
	if http.request(ExchangeApi.base_url + path, headers) != OK:
		http.queue_free()
		_must(false, "GET %s could not be sent" % path)
		return null
	var res: Array = await http.request_completed
	http.queue_free()
	if not _must(int(res[1]) == 200, "GET %s answers 200 (got %d)" % [path, int(res[1])]):
		return null
	return JSON.parse_string((res[3] as PackedByteArray).get_string_from_utf8())


## Polls `cond` every frame until true or `seconds` of real time pass (the exchange answers in real time).
func _until(cond: Callable, seconds: float) -> bool:
	var end := Time.get_ticks_msec() + int(seconds * 1000.0)
	while Time.get_ticks_msec() < end:
		if cond.call():
			return true
		await get_tree().process_frame
	return bool(cond.call())


func _find(root: Node, pred: Callable) -> Node:
	for c in root.get_children():
		if pred.call(c):
			return c
		var deeper := _find(c, pred)
		if deeper != null:
			return deeper
	return null


func _named(root: Node, node_name: String) -> Control:
	return _find(root, func(n: Node) -> bool: return n.name == node_name and n is Control) as Control


## A button by its text key (Hud.button sets the key; translation happens at draw time).
func _button(root: Node, key: String) -> Button:
	return _find(root, func(n: Node) -> bool: return n is Button and (n as Button).text == key) as Button


func _visible(c: Control) -> bool:
	return c != null and c.is_visible_in_tree()


func _label_text(scene: Node, key: String) -> String:
	var ui: Variant = scene.get("_ui")
	if ui is Dictionary and (ui as Dictionary).get(key) is Label:
		return ((ui as Dictionary)[key] as Label).text
	return ""


# ---------------------------------------------------------------- the step log

func _do(step_name: String, body: Callable) -> bool:
	_step = step_name
	_problems = []
	_notes = []
	for e: String in _errors.take():  # what happened before this step (start-up, the last screenshot) counts here
		_problems.append("error before the step: " + e)
	var t0 := Time.get_ticks_msec()
	await body.call()
	var n := _steps.size() + 1
	var shot := await _shot("%02d-%s" % [n, step_name])
	for e: String in _errors.take():
		_problems.append("error: " + e)
	var ok := _problems.is_empty()
	var rec := {"n": n, "step": step_name, "ok": ok, "state": GameFlow.name_of(Game.flow.state), "goal": Game.goal()["id"],
		"island": Game.island, "ms": Time.get_ticks_msec() - t0, "notes": _notes, "problems": _problems, "screenshot": shot}
	_steps.append(rec)
	_log("%s %02d %-24s %-10s goal %-15s %5d ms%s" % ["PASS" if ok else "FAIL", n, step_name, rec["state"], rec["goal"], rec["ms"],
		"" if _notes.is_empty() else "  · " + "; ".join(_notes)])
	for p: String in _problems:
		_log("     ✗ " + p)
	_write()
	return ok


func _must(cond: bool, what: String) -> bool:
	if not cond:
		_problems.append(what)
	return cond


func _note(what: String) -> void:
	_notes.append(what)


func _finding(what: String) -> void:
	if not _findings.has(what):
		_findings.append(what)


func _shot(file: String) -> String:
	if _headless():
		return ""
	await RenderingServer.frame_post_draw
	var img := get_viewport().get_texture().get_image()
	if img == null:
		return ""
	var path := _dir.path_join(file + ".png")
	img.save_png(path)
	return path.get_file()


func _log(line: String) -> void:
	print(line)
	var f := FileAccess.open(_dir.path_join("playtest.log"), FileAccess.READ_WRITE if _logging else FileAccess.WRITE)
	_logging = true
	if f != null:
		f.seek_end()
		f.store_line(line)


func _write() -> void:
	var f := FileAccess.open(_dir.path_join("steps.json"), FileAccess.WRITE)
	if f != null:
		f.store_string(JSON.stringify({"scenario": _scenario(), "server": ExchangeApi.base_url, "steps": _steps, "findings": _findings}, "  "))


func _finish(ok: bool) -> void:
	_helm(Vector3.ZERO)
	for e: String in _errors.take():  # after the last step
		_log("ERROR after the last step: " + e)
		ok = false
	for f: String in _findings:
		_log("FINDING " + f)
	_log("%s: %s — %d steps in %.1f s" % ["PLAYTEST PASSED" if ok else "PLAYTEST FAILED", _scenario(), _steps.size(),
		(Time.get_ticks_msec() - _started) / 1000.0])
	_write()
	get_tree().quit(0 if ok else 1)
