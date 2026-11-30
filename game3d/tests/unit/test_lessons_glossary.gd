## LE-045: every glossary id a lesson unlocks (`Lessons.ALL`) is a term of docs/lore/glossary.yaml — the source the
## game BFF serves to `CaptainGlossary` (ADR-0012) — with a real name, a lore name and a definition in ru and en.
extends GutTest

const FIELDS := ["real", "lore", "definition"]


## The glossary file as the BFF reads it, from the repository next to the game folder.
func _glossary_text() -> String:
	var text := FileAccess.get_file_as_string("res://../docs/lore/glossary.yaml")
	if text.is_empty():
		text = FileAccess.get_file_as_string(ProjectSettings.globalize_path("res://").path_join("../docs/lore/glossary.yaml"))
	return text


## A small reader for the file's one fixed shape: `- id: x` then `field: { ru: "…", en: "…" }` lines.
## Returns id → {field → {ru, en}} — the GlossaryTerm shape `CaptainGlossary.load_terms` takes.
func _terms() -> Dictionary:
	var out := {}
	var id_re := RegEx.create_from_string("^\\s*-\\s*id:\\s*([a-z0-9-]+)\\s*$")
	var field_re := RegEx.create_from_string("^\\s*(real|lore|definition):\\s*\\{\\s*ru:\\s*\"([^\"]*)\",\\s*en:\\s*\"([^\"]*)\"\\s*\\}\\s*$")
	var current := ""
	for line in _glossary_text().split("\n"):
		var m := id_re.search(line)
		if m:
			current = m.get_string(1)
			out[current] = {"id": current}
			continue
		var f := field_re.search(line)
		if f and current != "":
			out[current][f.get_string(1)] = {"ru": f.get_string(2), "en": f.get_string(3)}
	return out


func _lesson_term_ids() -> Array[String]:
	var ids: Array[String] = []
	for lesson: String in Lessons.ALL:
		for t: Variant in Lessons.terms(lesson):
			if not ids.has(str(t)):
				ids.append(str(t))
	return ids


func test_glossary_file_is_readable_and_parsed() -> void:
	assert_ne(_glossary_text(), "", "docs/lore/glossary.yaml must be readable from the game folder")
	assert_gt(_terms().size(), 10, "the reader found too few terms: the file's shape changed?")


func test_lessons_name_at_least_one_term() -> void:
	for lesson: String in Lessons.ALL:
		assert_gt(Lessons.terms(lesson).size(), 0, "lesson %s unlocks no term" % lesson)


func test_every_lesson_term_is_in_the_glossary_in_both_locales() -> void:
	var terms := _terms()
	var missing: Array[String] = []
	for lesson: String in Lessons.ALL:
		for t: Variant in Lessons.terms(lesson):
			var id := str(t)
			if not terms.has(id):
				missing.append("%s: %s (no entry)" % [lesson, id])
				continue
			for field: String in FIELDS:
				for locale in ["ru", "en"]:
					var s := str(terms[id].get(field, {}).get(locale, ""))
					if s.strip_edges().is_empty():
						missing.append("%s: %s.%s.%s" % [lesson, id, field, locale])
	assert_eq(missing, [] as Array[String], "glossary terms the lessons name but the glossary lacks")


func test_captain_glossary_shows_every_lesson_term_with_real_data() -> void:
	var g := CaptainGlossary.new()
	g.load_terms(_terms().values())
	var ids := _lesson_term_ids()
	g.unlock_all(ids)
	for locale in ["ru", "en"]:
		var rows := g.rows(locale)
		assert_eq(rows.size(), ids.size(), "the book skips a lesson term in %s" % locale)
		for row in rows:
			for field: String in FIELDS:
				assert_false(str(row[field]).is_empty(), "%s has no %s in %s" % [row["id"], field, locale])
		for id in ids:
			assert_ne(g.real_name(id, locale), id, "%s has no real name in %s" % [id, locale])
