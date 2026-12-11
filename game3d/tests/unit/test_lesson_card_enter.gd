## 2026-12-11: closing a lesson card with Enter (as the card says) pressed the button the player had clicked just
## before — in the hall, «Отправить заявку» sent the order a second time. A card takes the keys from the scene.
extends GutTest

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


func test_enter_still_presses_a_focused_button_when_no_card_is_up() -> void:
	_button.grab_focus()
	await _enter()
	assert_eq(_presses, 1, "keyboard use of the scene's buttons is unchanged without a card")
