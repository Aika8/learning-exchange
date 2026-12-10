## Aika, 2026-12-10: "I try to fly and can't". The ways into the air from the harbour — Tab (the free camera) and
## the ship's wheel (the chart) — before and after Mara approves a plan.
extends GutTest

const HARBOUR := preload("res://scenes/harbour.tscn")

var _refusals: Array = []


func before_each() -> void:
	Game.island = "harbour"
	Game.flow = GameFlow.new()
	Game.approved = false
	Game.provisions = false
	Game.anchor_id = -1
	_refusals = []
	Game.refused.connect(_on_refused)


func after_each() -> void:
	Game.refused.disconnect(_on_refused)
	Game.flow = GameFlow.new()
	Game.approved = false
	Game.provisions = false


func _on_refused(key: String) -> void:
	_refusals.append(key)


func _tab() -> InputEventKey:
	var e := InputEventKey.new()
	e.physical_keycode = KEY_TAB
	e.keycode = KEY_TAB
	e.pressed = true
	return e


func _harbour() -> Node3D:
	var scene: Node3D = HARBOUR.instantiate()
	add_child_autofree(scene)
	return scene


func test_tab_flies_on_a_fresh_day() -> void:
	var scene := _harbour()
	await wait_physics_frames(3)
	get_viewport().push_input(_tab())
	await wait_process_frames(2)
	assert_true(scene.get("_flying"), "Tab lifts the free camera")


func test_tab_flies_after_the_plan_panel_was_open() -> void:
	var scene := _harbour()
	await wait_physics_frames(3)
	var plan: Control = scene.get("_plan")
	plan.visible = true
	var field := _focusable(plan)
	assert_not_null(field, "the plan panel has a field to type in")
	field.grab_focus()
	await wait_process_frames(1)
	scene.call("_close_plan")
	await wait_process_frames(2)
	get_viewport().push_input(_tab())
	await wait_process_frames(2)
	assert_true(scene.get("_flying"), "Tab lifts the free camera after Mara's plan")


func test_the_ship_sails_on_a_fresh_day() -> void:
	Game.provisions = true
	assert_true(Game.flow.can(GameFlow.State.SAILING, Game.ctx()))


func test_the_wheel_after_mara_approved_names_the_exchange_not_the_port() -> void:
	var scene := _harbour()
	await wait_physics_frames(3)
	Game.provisions = true
	assert_true(Game.move(GameFlow.State.PLAN))
	Game.approved = true  # what Game.approve leaves behind: the panel closes, the day stays in PLAN
	_refusals.clear()
	scene.call("_on_chart", "silk")  # the chart at the wheel: a course is chosen
	await wait_process_frames(2)
	assert_eq(_refusals, ["FLOW_PLAN_EXCHANGE_FIRST"], "not «go back to port» — the captain is in port")
	assert_eq(Game.flow.state, GameFlow.State.PLAN, "and the ship stays")
	var toast: String = (scene.get("_hud") as GameHud).toast_text()
	assert_string_contains(toast, tr("FLOW_PLAN_EXCHANGE_FIRST"))
	assert_string_contains(toast, tr("GOAL_FIRST_ORDER"), "the goal it names is the Exchange hall")
	assert_true(scene.get("_captain").controlled, "the captain walks on after the refusal")


func test_the_way_the_refusal_names_leads_to_the_ship() -> void:
	Game.provisions = true
	Game.move(GameFlow.State.PLAN)
	Game.approved = true
	var g := Goals.for_refusal(Game.flow.refusal(GameFlow.State.SAILING, Game.ctx()))
	assert_true(Game.move(g["action"]), "the hall's door moves the day to TRADING")
	assert_true(Game.flow.can(GameFlow.State.SAILING, Game.ctx()), "and from there an empty hold may sail")


func test_no_state_in_the_harbour_says_go_back_to_port() -> void:
	for to: int in GameFlow.State.values():
		var f := GameFlow.new()
		f.state = GameFlow.State.PLAN
		assert_ne(f.refusal(to, {"cushion": true, "approved": true}), "FLOW_NO_EDGE", "PLAN -> " + GameFlow.name_of(to))


func _focusable(n: Node) -> Control:
	for c in n.get_children():
		if c is Control and (c as Control).focus_mode != Control.FOCUS_NONE:
			return c
		var deeper := _focusable(c)
		if deeper != null:
			return deeper
	return null
