## ADR-0023: edge cases of the DayLog event log — bad saves load as an empty day, unknown kinds in old saves are
## skipped, idempotency keys and seq survive a reload, and money up to 2^53 survives JSON exactly.
extends GutTest


func _assert_empty_day_one(dl: DayLog, why: String) -> void:
	assert_not_null(dl, why)
	assert_eq(dl.size(), 0, why + ": no events")
	assert_eq(dl.day, 1, why + ": day 1")


func test_bad_text_gives_empty_day_one() -> void:
	for text: String in ["", "[]", "null", "{}", "not json", "42", "\"str\""]:
		_assert_empty_day_one(DayLog.from_json(text), "from_json(%s)" % text)


func test_events_not_an_array_gives_empty_log() -> void:
	for events: String in ["\"abc\"", "5", "{\"a\": 1}", "null", "true"]:
		var dl := DayLog.from_json("{\"day\": 1, \"events\": %s}" % events)
		_assert_empty_day_one(dl, "events = " + events)


func test_event_without_kind_or_t_is_skipped() -> void:
	var text := JSON.stringify({"day": 2, "events": [
		{"t": 1, "data": {}},
		{"kind": "NOTE", "data": {}},
		{"kind": 7, "t": 1},
		{"kind": "NOTE", "t": "soon"},
		"not an event",
		{"kind": "NOTE", "t": 3, "data": {"text": "kept"}},
	]})
	var dl := DayLog.from_json(text)
	assert_eq(dl.day, 2)
	assert_eq(dl.size(), 1, "only the whole event is kept")
	assert_eq(dl.events[0]["t"], 3)
	assert_eq(dl.events[0]["data"]["text"], "kept")


func test_unknown_kind_in_saved_json_is_skipped() -> void:
	var text := JSON.stringify({"day": 1, "events": [
		{"kind": "DAY_START", "t": 0, "data": {"capital": 100}},
		{"kind": "OLD_KIND_FROM_ANOTHER_BUILD", "t": 1, "data": {}, "key": "x"},
		{"kind": "NOTE", "t": 2, "data": {}},
	]})
	var dl := DayLog.from_json(text)
	assert_eq(dl.size(), 2)
	assert_eq(dl.events[0]["kind"], "DAY_START")
	assert_eq(dl.events[1]["kind"], "NOTE")
	assert_true(dl.append("NOTE", 3, {}, "x"), "the skipped event's key was not registered")


func test_data_not_a_dictionary_becomes_empty() -> void:
	var dl := DayLog.from_json(JSON.stringify({"events": [{"kind": "NOTE", "t": 1, "data": [1, 2]}]}))
	assert_eq(dl.size(), 1)
	assert_eq(dl.events[0]["data"], {})


func test_reload_keeps_idempotency() -> void:
	var dl := DayLog.new()
	assert_true(dl.append("FILL", 1, {"price": 100}, "fill-1"))
	assert_true(dl.append("NOTE", 2))
	var back := DayLog.from_json(dl.to_json())
	assert_false(back.append("FILL", 3, {"price": 100}, "fill-1"), "a key from before the save is refused")
	assert_eq(back.size(), 2)
	assert_true(back.append("FILL", 3, {"price": 101}, "fill-2"))
	assert_true(back.append("NOTE", 4), "an empty key is never a duplicate")


func test_upto_clamps() -> void:
	var dl := DayLog.new()
	for i in 3:
		dl.append("NOTE", i)
	assert_eq(dl.upto(-1).size(), 0)
	assert_eq(dl.upto(0).size(), 0)
	assert_eq(dl.upto(2).size(), 2)
	assert_eq(dl.upto(dl.size() + 5).size(), 3)


func test_last_of_absent_kind_is_empty() -> void:
	var dl := DayLog.new()
	assert_eq(dl.last_of("STORM"), {}, "empty log")
	dl.append("NOTE", 1)
	assert_eq(dl.last_of("STORM"), {})
	assert_eq(dl.last_of("NOTE")["t"], 1)


func test_seq_is_one_to_n_after_reload() -> void:
	var dl := DayLog.new()
	for i in 5:
		dl.append("NOTE", i)
	var back := DayLog.from_json(dl.to_json())
	assert_eq(back.size(), 5)
	for i in back.size():
		assert_eq(back.events[i]["seq"], i + 1)
	back.append("NOTE", 9)
	assert_eq(back.events[5]["seq"], 6)


func test_day_and_ints_survive_reload() -> void:
	var dl := DayLog.new()
	dl.day = 4
	dl.append("FILL", 7, {"price": 12345, "qty": 3, "nested": {"fee": 50}, "list": [1, 2]}, "k")
	var back := DayLog.from_json(dl.to_json())
	assert_eq(back.day, 4)
	var e: Dictionary = back.events[0]
	assert_typeof(e["t"], TYPE_INT)
	assert_typeof(e["data"]["price"], TYPE_INT)
	assert_typeof(e["data"]["nested"]["fee"], TYPE_INT)
	assert_typeof(e["data"]["list"][0], TYPE_INT)
	assert_eq(e["data"]["price"], 12345)


func test_money_up_to_2_pow_53_survives_json_exactly() -> void:
	var limit := 9007199254740992  # 2^53: the largest whole number a JSON double holds exactly
	var dl := DayLog.new()
	dl.append("DAY_START", 0, {"capital": limit, "loss": -limit, "near": limit - 1})
	var back := DayLog.from_json(dl.to_json())
	var data: Dictionary = back.events[0]["data"]
	assert_eq(data["capital"], limit)
	assert_eq(data["loss"], -limit)
	assert_eq(data["near"], limit - 1)
