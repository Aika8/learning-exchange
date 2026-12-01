## LE-046: every literal key passed to tr() in game3d/scripts/** is in one of the i18n CSV files with non-empty ru and en.
## Reads the CSV sources themselves (not the imported Translation), like the mobile test "every t('…') key exists".
extends GutTest

const SCRIPTS := "res://scripts"
const CSV_FILES := ["res://i18n/strings.csv", "res://i18n/talk.csv", "res://i18n/amber.csv"]
const TR_RE := "\\btr\\(\\s*(?:\"([^\"\\\\]*)\"|'([^'\\\\]*)')\\s*\\)"


func _gd_files(dir: String) -> PackedStringArray:
	var out := PackedStringArray()
	for f in DirAccess.get_files_at(dir):
		if f.ends_with(".gd"):
			out.append(dir.path_join(f))
	for d in DirAccess.get_directories_at(dir):
		out.append_array(_gd_files(dir.path_join(d)))
	return out


## key -> {"ru": text, "en": text}, from every CSV file.
func _rows() -> Dictionary:
	var rows := {}
	for path: String in CSV_FILES:
		var f := FileAccess.open(path, FileAccess.READ)
		assert_not_null(f, "cannot open " + path)
		if f == null:
			continue
		var header := f.get_csv_line()
		var ru := header.find("ru")
		var en := header.find("en")
		assert_true(ru > 0 and en > 0, path + " has ru and en columns")
		while not f.eof_reached():
			var line := f.get_csv_line()
			if line.size() == 0 or line[0].strip_edges().is_empty():
				continue
			rows[line[0]] = {
				"ru": line[ru] if line.size() > ru else "",
				"en": line[en] if line.size() > en else "",
			}
	return rows


func _used_keys() -> Dictionary:
	var re := RegEx.create_from_string(TR_RE)
	var used := {}
	for path in _gd_files(SCRIPTS):
		var src := FileAccess.get_file_as_string(path)
		for m in re.search_all(src):
			var k := m.get_string(1) if m.get_string(1) != "" else m.get_string(2)
			if k != "":
				used[k] = path
	return used


func test_scan_finds_the_scripts_and_keys() -> void:
	assert_gt(_gd_files(SCRIPTS).size(), 10, "scripts/** is scanned recursively")
	assert_gt(_used_keys().size(), 30, "tr(\"…\") calls are found")


func test_every_used_key_exists_with_ru_and_en() -> void:
	var rows := _rows()
	var used := _used_keys()
	var missing := PackedStringArray()
	for k: String in used:
		if not rows.has(k):
			missing.append("%s (%s): no row" % [k, used[k]])
		elif str(rows[k]["ru"]).strip_edges().is_empty() or str(rows[k]["en"]).strip_edges().is_empty():
			missing.append("%s (%s): empty ru or en" % [k, used[k]])
	assert_eq(missing.size(), 0, "missing keys: " + ", ".join(missing))
