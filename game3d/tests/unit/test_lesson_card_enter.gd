## 2026-12-11: closing a lesson card with Enter (as the card says) pressed the button the player had clicked just
## before — in the hall, «Отправить заявку» sent the order a second time. A card takes the keys from the scene.
extends GutTest

## A scene's own key handling, as the hall's Esc.
class Ear extends Node:
	var heard := 0

	func _unhandled_input(event: InputEvent) -> void:
		if event is InputEventKey and event.pressed:
			heard += 1


var _hud: GameHud
var _button: Button
var _presses := 0


func before_each() -> void:
	_presses = 0
	_button = Button.new()
	_button.text = "FORM_SUBMIT"
	_button.pressed.connect(func() -> void: _presses += 1)
	add_child_autofree(_button)
	_hud = GameHud.new()
	add_child_autofree(_hud)
	await wait_process_frames(1)


func _enter() -> void:
	for down: bool in [true, false]:
		var e := InputEventKey.new()
		e.keycode = KEY_ENTER
		e.physical_keycode = KEY_ENTER
		e.pressed = down
		get_viewport().push_input(e)
		await wait_process_frames(1)


func test_enter_closes_the_card_and_does_not_press_the_button_clicked_before() -> void:
	_button.grab_focus()
	_hud.show_lesson("CUSHION", [{"m": 500000}, {"m": 3000000}, {"m": 7000000}])
	assert_true(_hud.is_modal(), "the card is up")
	await _enter()
	assert_false(_hud.is_modal(), "Enter closes the card")
	assert_eq(_presses, 0, "and the focused button was not pressed")


func test_a_button_clicked_while_the_card_is_up_is_not_pressed_by_the_enter_that_closes_it() -> void:
	_hud.show_lesson("CUSHION", [{"m": 500000}, {"m": 3000000}, {"m": 7000000}])
	_button.grab_focus()  # the card does not cover the order ticket: the player clicked it with the card up
	await _enter()
	assert_false(_hud.is_modal(), "Enter closes the card")
	assert_eq(_presses, 0, "and the button clicked meanwhile was not pressed again")


func test_esc_closes_the_card_and_reaches_nothing_else() -> void:
	var ear := Ear.new()  # like the hall, whose Esc leaves the hall
	add_child_autofree(ear)
	_hud.show_lesson("CUSHION", [{"m": 500000}, {"m": 3000000}, {"m": 7000000}])
	var e := InputEventKey.new()
	e.keycode = KEY_ESCAPE
	e.physical_keycode = KEY_ESCAPE
	e.pressed = true
	get_viewport().push_input(e)
	await wait_process_frames(1)
	assert_false(_hud.is_modal(), "Esc closes the card")
	assert_eq(ear.heard, 0, "and the scene does not hear it")


func test_enter_still_presses_a_focused_button_when_no_card_is_up() -> void:
	_button.grab_focus()
	await _enter()
	assert_eq(_presses, 1, "keyboard use of the scene's buttons is unchanged without a card")
