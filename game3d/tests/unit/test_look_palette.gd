## The look follows the sheets (docs/design/README.md, docs/design/look-check.md): every colour a costume role or an
## island paints with is near a swatch of its sheets' palette (data/look/sheets.json), or is an exception written in
## DECISIONS.md. What the check flagged when it was written is in data/look/known.json: the follow-ups. A new
## off-palette colour fails here; so does a known one that was fixed (take it out of known.json: the list only shrinks).
extends GutTest


func test_every_sheet_named_is_a_concept_sheet_with_a_palette() -> void:
	var data := LookCheck.sheets()
	var concepts := ProjectSettings.globalize_path("res://").path_join("../docs/design/concepts")
	for table: String in ["roles", "islands"]:
		for who: String in data[table]:
			for sheet: String in data[table][who]:
				assert_true(FileAccess.file_exists(concepts.path_join(sheet)), "%s: %s is in docs/design/concepts" % [who, sheet])
				assert_gt((data["sheets"].get(sheet, {}).get("palette", []) as Array).size(), 0, sheet + ": its palette is transcribed")
	for sheet: String in data["sheets"]:
		for hex: String in data["sheets"][sheet]["palette"]:
			assert_true(hex.is_valid_hex_number() and hex.length() == 6, "%s: %s is a six-digit hex" % [sheet, hex])
	for role: String in data.get("crops", {}):
		var c: Array = data["crops"][role]
		assert_true(c[0] >= 0.0 and c[1] >= 0.0 and c[0] + c[2] <= 1.0 and c[1] + c[3] <= 1.0, role + ": its crop is inside the sheet")


func test_every_costume_role_is_checked_against_a_sheet() -> void:
	var source := FileAccess.get_file_as_string("res://scripts/costume.gd")
	var re := RegEx.create_from_string("(?m)^func _r_([a-z0-9_]+)\\(")
	var roles: Dictionary = LookCheck.sheets()["roles"]
	var found := 0
	for m in re.search_all(source):
		found += 1
		assert_true(roles.has(m.get_string(1)), "role %s has its sheet in data/look/sheets.json" % m.get_string(1))
	assert_gt(found, 30)
	for island: String in IslandStyle.TABLE:
		if island in Audit.VIEWS:
			assert_true((LookCheck.sheets()["islands"] as Dictionary).has(island), "island %s has its sheets" % island)


func test_a_colour_off_the_palette_is_caught_and_a_shade_of_it_is_not() -> void:
	var used := {"22324f": "navy as written", "1d2740": "the hat: a darker navy", "00ff00": "a green on no sheet"}
	var off := LookCheck.off_palette("captain", used)
	assert_true(off.has("00ff00"), "a hue the sheet does not have")
	assert_false(off.has("22324f"))
	assert_false(off.has("1d2740"), "within the tolerance of a swatch")
	assert_eq(LookCheck.off_palette("captain", used, ["00ff00"] as Array[String]).size(), 0, "an exception lets it through")
	assert_false(LookCheck.off_palette("noir_broker", {"808080": "grey"}).has("808080"), "noir: every grey of black and white")
	assert_true(LookCheck.off_palette("noir_broker", {"2050c0": "blue"}).has("2050c0"), "noir: but no blue")
	assert_almost_eq(LookCheck.delta_e(Color("ffffff"), Color("000000")), 100.0, 0.5)


func test_colours_follow_the_palette_of_their_sheets() -> void:
	var known: Dictionary = LookCheck.known().get("palette", {})
	for scope in LookCheck.scopes():
		var used := LookCheck.used(scope, self)
		assert_gt(used.size(), 0, scope + " paints with something")
		var off := LookCheck.off_palette(scope, used, LookCheck.exceptions(scope))
		var was: Array = known.get(scope, [])
		for hex: String in LookCheck.representatives(off):
			if not hex in was:
				fail_test("%s paints #%s (%s), ΔE %s from the nearest swatch #%s of %s: take a palette colour, or write the exception in DECISIONS.md ('- palette exception: %s #%s — why')" % [
					scope, hex, off[hex]["where"], off[hex]["de"], off[hex]["nearest"], ", ".join(LookCheck.sheets()[("islands" if scope.begins_with("island:") else "roles")][scope.trim_prefix("island:")]), scope, hex])
		for hex: String in was:
			assert_true(hex in LookCheck.representatives(off), "%s: #%s is on the palette now — take it out of data/look/known.json" % [scope, hex])


func test_palette_exceptions_are_read_from_decisions() -> void:
	var text := FileAccess.get_file_as_string(ProjectSettings.globalize_path("res://").path_join("../DECISIONS.md"))
	assert_true(text.contains("palette exception:"), "DECISIONS.md says how an exception is written")
	assert_eq(LookCheck.exceptions("no-such-scope").size(), 0)
	var lines := "- palette exception: island:crypto #7FB069 — grass of the base, Aika 2026-12-11\n- palette exception: captain #00ff00 — x"
	assert_eq(LookCheck.exceptions_in(lines, "island:crypto"), ["7fb069"] as Array[String], "read, in lower case")
	var used := {"7fb069": "grass", "7cac66": "a jittered shade of it"}
	assert_eq(LookCheck.off_palette("island:crypto", used, LookCheck.exceptions_in(lines, "island:crypto")).size(), 0, "the exception covers its shades")
	assert_gt(LookCheck.off_palette("island:crypto", used).size(), 0, "without it both are off")


func test_colours_left_at_a_shaders_default_are_read() -> void:
	var used := LookCheck.used("island:ship", self)
	var sails := used.values().filter(func(w: String) -> bool: return w.contains("Sail") or w.contains("Flag") or w.contains("Membrane"))
	assert_gt(sails.size(), 0, "the sails' and the flag's shader colours are among the ship's")
