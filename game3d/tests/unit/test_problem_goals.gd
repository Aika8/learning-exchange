## intent/04-guide-the-player.md: every refusal code of the exchange contract is either a goal the player can do or
## listed as not player-fixable — never both, never neither.
extends GutTest

const HARBOUR := preload("res://scripts/harbour.gd")


## The Problem `code` enum of api/openapi.yaml, read the way test_i18n reads the file.
func _contract_codes() -> PackedStringArray:
	var spec := FileAccess.get_file_as_string("res://../api/openapi.yaml")
	if spec.is_empty():
		spec = FileAccess.get_file_as_string(ProjectSettings.globalize_path("res://").path_join("../api/openapi.yaml"))
	assert_ne(spec, "", "api/openapi.yaml must be readable from the game folder")
	var at := spec.find("\n    Problem:\n      type: object")
	assert_gt(at, -1, "Problem schema not found")
	var open := spec.find("enum: [", at)
	var close := spec.find("]", open)
	var out := PackedStringArray()
	for part in spec.substr(open + 7, close - open - 7).split(","):
		var code := part.strip_edges()
		if code != "":
			out.append(code)
	return out


func _all_codes() -> PackedStringArray:
	var codes := _contract_codes()
	codes.append("NETWORK")
	return codes


func test_contract_has_codes() -> void:
	var codes := _contract_codes()
	assert_gt(codes.size(), 10)
	assert_has(codes, "INSUFFICIENT_FUNDS")
	assert_has(codes, "UNAUTHORIZED")


func test_every_code_is_fixable_or_listed_never_both() -> void:
	var cat := Locale.load_catalogue(Locale.CATALOGUE)
	var ru: Translation = cat["ru"]
	var en: Translation = cat["en"]
	for code: String in _all_codes():
		var g := ProblemGoals.for_code(code)
		var listed := ProblemGoals.NOT_PLAYER_FIXABLE.has(code)
		assert_ne(g.is_empty(), not listed, code + ": exactly one of goal / NOT_PLAYER_FIXABLE")
		if g.is_empty():
			continue
		assert_eq(g["hint_key"], "GOAL_" + g["id"], code)
		assert_has(HARBOUR.HARBOUR_SPOTS, g["place"], code + ": place is a harbour spot")
		assert_eq(g["action"], Goals.NONE, code)
		var key: String = g["hint_key"]
		for t: Translation in [ru, en]:
			var text := str(t.get_message(key))
			assert_ne(text, "", code + " has no text for " + key)
			assert_ne(text, key, code + " text is the key itself: " + key)


func test_listed_codes_are_real() -> void:
	var codes := _all_codes()
	for code: String in ProblemGoals.NOT_PLAYER_FIXABLE:
		assert_has(codes, code, "NOT_PLAYER_FIXABLE names a code the contract does not have")


func test_fixable_goals() -> void:
	assert_eq(ProblemGoals.for_code("INSUFFICIENT_FUNDS")["id"], "SMALLER_ORDER")
	assert_eq(ProblemGoals.for_code("NO_LIQUIDITY")["id"], "LIMIT_ON_LADDER")
	assert_eq(ProblemGoals.for_code("NOT_OPEN")["id"], "CHECK_OPEN_ORDERS")
	assert_eq(ProblemGoals.for_code("UNKNOWN_ORDER")["id"], "CHECK_OPEN_ORDERS")
	assert_eq(ProblemGoals.for_code("INSUFFICIENT_FUNDS")["place"], "exchange")


func test_unknown_code_returns_empty() -> void:
	assert_eq(ProblemGoals.for_code("NO_SUCH_CODE"), {})
	assert_eq(ProblemGoals.for_code(""), {})
	assert_eq(ProblemGoals.for_code("ERR_INSUFFICIENT_FUNDS"), {}, "the code comes without the ERR_ prefix")
