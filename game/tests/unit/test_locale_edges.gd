## Locale autoload edges (ADR-0014): catalogue parsing, region codes, toggle and the change event.
extends GutTest

const TMP := "user://test_locale_edges.csv"

var _saved := ""


func before_each() -> void:
	_saved = Locale.current()


func after_each() -> void:
	Locale.set_locale(_saved)
	if FileAccess.file_exists(TMP):
		DirAccess.remove_absolute(ProjectSettings.globalize_path(TMP))


func _write(text: String) -> void:
	var f := FileAccess.open(TMP, FileAccess.WRITE)
	f.store_string(text)
	f.close()


func test_missing_catalogue_is_empty_with_error() -> void:
	var cat := Locale.load_catalogue("user://no_such_catalogue.csv")
	assert_eq(cat, {})
	assert_push_error("i18n catalogue not found")


func test_only_whole_rows_load() -> void:
	_write("keys,ru,en\nGOOD,да,yes\nSHORT,только\n,пусто,empty\nCOMMA,\"раз, два\",\"one, two\"\n")
	var cat := Locale.load_catalogue(TMP)
	var ru: Translation = cat["ru"]
	var en: Translation = cat["en"]
	assert_eq(ru.get_message_count(), 2, "short row and empty key are skipped")
	assert_eq(str(ru.get_message("GOOD")), "да")
	assert_eq(str(en.get_message("GOOD")), "yes")
	assert_eq(str(ru.get_message("COMMA")), "раз, два", "a quoted comma stays inside the cell")
	assert_eq(str(en.get_message("COMMA")), "one, two")
	assert_eq(str(ru.get_message("SHORT")), "", "short row is not a message")
	assert_eq(en.get_message_count(), 2)


func test_three_languages_make_three_translations() -> void:
	_write("keys,ru,en,kk\nHELLO,привет,hello,сәлем\n")
	var cat := Locale.load_catalogue(TMP)
	assert_eq(cat.size(), 3)
	for code: String in ["ru", "en", "kk"]:
		assert_has(cat, code)
		assert_eq((cat[code] as Translation).locale, code)
	assert_eq(str((cat["kk"] as Translation).get_message("HELLO")), "сәлем")


func test_region_code_maps_to_its_language() -> void:
	Locale.set_locale("ru")
	Locale.set_locale("en_US")
	assert_eq(Locale.current(), "en", "en_US is English (DECISIONS.md, LE-232)")
	Locale.set_locale("ru")
	Locale.set_locale("en-GB")
	assert_eq(Locale.current(), "en")
	Locale.set_locale("en")
	Locale.set_locale("ru_RU")
	assert_eq(Locale.current(), "ru")
	Locale.set_locale("en")
	Locale.set_locale("de_DE")
	assert_eq(Locale.current(), "ru", "an unknown language still falls back to ru")


func test_toggle_goes_ru_en_ru() -> void:
	Locale.set_locale("ru")
	Locale.toggle()
	assert_eq(Locale.current(), "en")
	Locale.toggle()
	assert_eq(Locale.current(), "ru")


func test_locale_changed_once_per_set_locale() -> void:
	watch_signals(Locale)
	Locale.set_locale("en")
	assert_signal_emit_count(Locale, "locale_changed", 1)
	Locale.set_locale("en")
	assert_signal_emit_count(Locale, "locale_changed", 2, "setting the same locale again still notifies once")
	Locale.set_locale("en_US")
	assert_signal_emit_count(Locale, "locale_changed", 3)
	assert_signal_emitted_with_parameters(Locale, "locale_changed", ["en"])
