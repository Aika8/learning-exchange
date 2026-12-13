## ADR-0014: each language's text is written in that language — en has no Cyrillic, ru is not left in English.
extends GutTest

## Keys whose text is on purpose in the other script.
const ALLOWLIST := {
	"LANG_RU": "the language button shows each language in itself: «Русский» in en too",
	"LANG_EN": "the language button shows each language in itself: «English» in ru too",
}
const PLACEHOLDER_RE := "%[-+0-9.]*[a-z%]"


func _catalogue() -> Dictionary:
	return Locale.load_catalogue(Locale.CATALOGUE)


func _keys(cat: Dictionary) -> PackedStringArray:
	var out := PackedStringArray()
	for k: StringName in (cat["ru"] as Translation).get_message_list():
		out.append(str(k))
	return out


static func _has_cyrillic(s: String) -> bool:
	for i in s.length():
		var c := s.unicode_at(i)
		if c >= 0x0400 and c <= 0x04FF:
			return true
	return false


func _has_letters(s: String) -> bool:
	var stripped := RegEx.create_from_string(PLACEHOLDER_RE).sub(s, "", true)
	return RegEx.create_from_string("\\p{L}").search(stripped) != null


func test_helpers() -> void:
	assert_true(_has_cyrillic("Купить"))
	assert_false(_has_cyrillic("Buy — «quote» №1 ×"))
	assert_false(_has_letters("№%s %s × %s — %.2f"), "placeholders are not letters")
	assert_true(_has_letters("Buy %s"))


func test_en_has_no_cyrillic() -> void:
	var cat := _catalogue()
	var en: Translation = cat["en"]
	var keys := _keys(cat)
	assert_gt(keys.size(), 50)
	for k in keys:
		if ALLOWLIST.has(k):
			continue
		var text := str(en.get_message(k))
		assert_false(_has_cyrillic(text), "en %s has Cyrillic: %s" % [k, text])


func test_ru_with_letters_has_cyrillic() -> void:
	var cat := _catalogue()
	var ru: Translation = cat["ru"]
	for k in _keys(cat):
		if ALLOWLIST.has(k):
			continue
		var text := str(ru.get_message(k))
		if _has_letters(text):
			assert_true(_has_cyrillic(text), "ru %s is left untranslated: %s" % [k, text])


func test_allowlist_keys_exist() -> void:
	var keys := _keys(_catalogue())
	for k: String in ALLOWLIST:
		assert_has(keys, k, "allowlisted key no longer in the catalogue")
