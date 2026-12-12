## LE-214: every spot on every island opens a talk that exists. `harbour.gd` `interact()` turns a spot into a talk id
## (Amber Cliff and the other new islands: `<island>_<spot>`; the crypto island: the spot's own name; Silk Reach "post":
## `keeper_first`; Spark Harbour "mara": `mara_first`; "ship" opens the chart, not a talk). A spot whose talk is missing
## would open an empty comic; a prompt key without text would show the key itself.
extends GutTest

const HARBOUR := preload("res://scripts/harbour.gd")
const AMBER_WORDS := "res://i18n/amber.csv"


## island id → its spots (id → [position, prompt key, radius]).
func _islands() -> Dictionary:
	return {
		AmberCliff.ID: HARBOUR.amber_spots(),
		ShortIsle.ID: HARBOUR.shorts_spots(),
		CryptoIsle.ID: HARBOUR.crypto_spots(),
		IndexIsle.ID: HARBOUR.index_spots(),
		RaceIsle.ID: HARBOUR.race_spots(),
		PyramidIsle.ID: HARBOUR.pyramid_spots(),
		"silk": HARBOUR.SILK_SPOTS,
	}


## The talk `interact()` opens for `spot` on `island` — the same mapping, written out.
func _talk_of(island: String, spot: String) -> String:
	if island == CryptoIsle.ID:
		return spot
	if island == "silk":
		return {"post": "keeper_first"}.get(spot, "")
	return island + "_" + spot


func test_every_island_has_spots() -> void:
	for island: String in _islands():
		var spots: Dictionary = _islands()[island]
		assert_has(spots, "ship", "%s has no ship" % island)
		assert_gt(spots.size(), 1, "%s has only the ship" % island)


func test_every_spot_opens_a_talk_that_exists() -> void:
	var script := ComicScript.read()
	assert_gt(script.talks.size(), 10, "the talks were read")
	var checked := 0
	var islands := _islands()
	for island: String in islands:
		for spot: String in islands[island]:
			if spot == "ship":
				continue
			var id := _talk_of(island, spot)
			assert_false(id.is_empty(), "%s/%s maps to no talk" % [island, spot])
			assert_true(script.has(id), "%s/%s opens talk '%s', which does not exist" % [island, spot, id])
			checked += 1
	assert_gt(checked, 10)


func test_harbour_mara_opens_her_talk() -> void:
	assert_has(HARBOUR.HARBOUR_SPOTS, "mara")
	assert_true(ComicScript.read().has("mara_first"), "harbour/mara opens 'mara_first', which does not exist")


func test_every_prompt_has_text_in_ru_and_en() -> void:
	var catalogues := {Locale.CATALOGUE: Locale.load_catalogue(Locale.CATALOGUE), AMBER_WORDS: Locale.load_catalogue(AMBER_WORDS)}
	var islands := _islands()
	for island: String in islands:
		var spots: Dictionary = islands[island]
		for spot: String in spots:
			var key: String = spots[spot][1]
			# Amber Cliff's own words live in amber.csv; everything else in the game's catalogue.
			var path: String = AMBER_WORDS if key.begins_with("AMB_") else Locale.CATALOGUE
			for lang: String in ["ru", "en"]:
				var t: Translation = (catalogues[path] as Dictionary).get(lang)
				assert_not_null(t, "%s has no %s column" % [path, lang])
				if t == null:
					continue
				assert_ne(str(t.get_message(key)), "", "%s/%s: prompt %s has no %s text in %s" % [island, spot, key, lang, path.get_file()])
