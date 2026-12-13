## LE-223: edge cases of `CaptainGlossary` — repeated unlocks, ids unlocked before the terms arrive, odd entries in
## the server list, locale fallback and missing fields.
extends GutTest


func _term(id: String, real_ru: String, real_en: String = "") -> Dictionary:
	var real := {"ru": real_ru}
	if real_en != "":
		real["en"] = real_en
	return {"id": id, "real": real, "lore": {"ru": "лор " + id, "en": "lore " + id},
		"definition": {"ru": "опр " + id, "en": "def " + id}}


func _ids(rows: Array[Dictionary]) -> Array:
	return rows.map(func(r: Dictionary) -> String: return str(r["id"]))


func test_unlock_twice_emits_once() -> void:
	var g := CaptainGlossary.new()
	watch_signals(g)
	assert_true(g.unlock("bid"))
	assert_false(g.unlock("bid"))
	assert_signal_emit_count(g, "unlocked", 1)
	assert_signal_emitted_with_parameters(g, "unlocked", ["bid"])
	assert_eq(g.opened, ["bid"] as Array[String])


func test_unlock_all_with_duplicates_returns_each_new_id_once_in_order() -> void:
	var g := CaptainGlossary.new()
	g.unlock("ask")
	watch_signals(g)
	var fresh := g.unlock_all(["bid", "ask", "spread", "bid", "spread", "lot"])
	assert_eq(fresh, ["bid", "spread", "lot"] as Array[String])
	assert_signal_emit_count(g, "unlocked", 3)
	assert_eq(g.opened, ["ask", "bid", "spread", "lot"] as Array[String])


func test_id_unlocked_before_terms_appears_in_its_position_once_they_arrive() -> void:
	var g := CaptainGlossary.new()
	g.unlock("bid")
	g.unlock("spread")
	g.unlock("ask")
	g.load_terms([_term("bid", "Бид"), _term("ask", "Аск")])
	assert_eq(_ids(g.rows("ru")), ["bid", "ask"])
	g.load_terms([_term("spread", "Спред")])
	assert_eq(_ids(g.rows("ru")), ["bid", "spread", "ask"])


func test_load_terms_skips_entries_without_id_and_non_dictionaries() -> void:
	var g := CaptainGlossary.new()
	g.load_terms([_term("bid", "Бид"), {"real": {"ru": "без id"}}, "ask", 42, null, ["spread"], _term("ask", "Аск")])
	assert_eq(g.terms.keys().size(), 2)
	assert_true(g.terms.has("bid"))
	assert_true(g.terms.has("ask"))


func test_second_load_terms_replaces_a_term() -> void:
	var g := CaptainGlossary.new()
	g.load_terms([_term("bid", "Старый")])
	g.load_terms([_term("bid", "Новый")])
	g.unlock("bid")
	assert_eq(g.real_name("bid", "ru"), "Новый")
	assert_eq(g.rows("ru")[0]["real"], "Новый")


func test_unknown_locale_falls_back_to_ru() -> void:
	var g := CaptainGlossary.new()
	g.load_terms([_term("bid", "Бид", "Bid")])
	g.unlock("bid")
	var row: Dictionary = g.rows("xx")[0]
	assert_eq(row["real"], "Бид")
	assert_eq(row["lore"], "лор bid")
	assert_eq(row["definition"], "опр bid")
	assert_eq(g.real_name("bid", "xx"), "Бид")


func test_term_without_definition_gives_empty_string() -> void:
	var g := CaptainGlossary.new()
	g.load_terms([{"id": "bid", "real": {"ru": "Бид", "en": "Bid"}, "lore": {"ru": "Л", "en": "L"}}])
	g.unlock("bid")
	assert_eq(g.rows("en")[0]["definition"], "")
	assert_eq(g.rows("ru")[0]["definition"], "")


func test_real_name_of_unknown_id_is_the_id() -> void:
	var g := CaptainGlossary.new()
	assert_eq(g.real_name("mystery", "ru"), "mystery")
	g.unlock("mystery")
	assert_eq(g.real_name("mystery", "en"), "mystery")
