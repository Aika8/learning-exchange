## ADR-0028: IslandTongue edge cases — which island speaks what, unknown tongues and keys, the fallback to the game's words.
extends GutTest

var _locale_before := ""


func before_each() -> void:
	_locale_before = Locale.current()


func after_each() -> void:
	Locale.set_locale(_locale_before)


func test_only_amber_has_its_own_tongue() -> void:
	for island: String in Ports.ORDER:
		var want := "fr" if island == "amber" else ""
		assert_eq(IslandTongue.of(island), want, "tongue of %s" % island)


func test_unknown_island_speaks_the_games_language() -> void:
	assert_eq(IslandTongue.of("atlantis"), "")
	assert_eq(IslandTongue.of(""), "")


func test_say_without_a_known_tongue_is_empty() -> void:
	assert_eq(IslandTongue.say("AMB_TITLE", ""), "")
	assert_eq(IslandTongue.say("AMB_TITLE", "xx"), "")


func test_say_of_a_key_amber_lacks_is_empty() -> void:
	assert_eq(IslandTongue.say("GAME_TITLE", "fr"), "")
	assert_eq(IslandTongue.say("NO_SUCH_KEY_ANYWHERE", "fr"), "")


func test_amber_words_are_french_in_either_game_locale() -> void:
	for code: String in Locale.LOCALES:
		Locale.set_locale(code)
		assert_eq(IslandTongue.shown("AMB_TITLE", "amber"), "La Falaise d'Ambre", "locale %s" % code)


func test_amber_falls_back_to_the_games_translation() -> void:
	for code: String in Locale.LOCALES:
		Locale.set_locale(code)
		var game := TranslationServer.translate("GAME_TITLE")
		assert_ne(game, "GAME_TITLE", "the game has a translation in %s" % code)
		assert_eq(IslandTongue.shown("GAME_TITLE", "amber"), game, "locale %s" % code)


func test_harbour_shows_the_games_translation() -> void:
	Locale.set_locale("ru")
	assert_eq(IslandTongue.shown("GAME_TITLE", "harbour"), "Летопись Ветров")
	assert_eq(IslandTongue.shown("AMB_TITLE", "harbour"), TranslationServer.translate("AMB_TITLE"))
	Locale.set_locale("en")
	assert_eq(IslandTongue.shown("GAME_TITLE", "harbour"), "Chronicle of Winds")


func test_catalogues_load_each_file_once() -> void:
	var first: Dictionary = IslandTongue.catalogues()
	# `first` is the static cache itself: copy each per-file catalogue before the second call can replace it.
	var before := {}
	for path: String in first:
		before[path] = first[path]
	var second: Dictionary = IslandTongue.catalogues()
	assert_true(is_same(first, second), "the same Dictionary on a second call")
	for locale: String in IslandTongue.WORDS:
		var path: String = IslandTongue.WORDS[locale]
		assert_true(before.has(path), "catalogue for %s" % path)
		assert_true(is_same(before[path], second[path]), "%s is loaded once" % path)
