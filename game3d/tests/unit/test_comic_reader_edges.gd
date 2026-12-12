## ADR-0027: the reader at its edges — empty talks, caption-only panels, the end of the talk.
extends GutTest


func _panel(lines: int) -> Dictionary:
	var out: Array = []
	for i in lines:
		out.append(["captain", "talk.line%d" % i, "neutral"])
	return {"shot": "wide", "caption": "talk.caption", "lines": out}


func test_a_talk_with_no_pages_is_over_at_once() -> void:
	for talk: Dictionary in [{}, {"pages": []}]:
		var r := ComicReader.new(talk)
		assert_eq(r.pages(), 0)
		assert_true(r.last())
		assert_true(r.page_full())
		assert_false(r.step())
		assert_eq(r.panels(), [])
		assert_eq(r.shown(0), -1)
		assert_eq(r.page(), 0)


func test_a_caption_only_panel_takes_one_step_and_shows_no_balloon() -> void:
	var r := ComicReader.new({"pages": [{"panels": [_panel(0), _panel(2)]}]})
	assert_eq(r.shown(0), 0, "the caption panel is drawn with no balloons")
	assert_eq(r.shown(1), -1, "the next panel is not drawn yet")
	assert_true(r.step())
	assert_eq(r.shown(0), 0, "an earlier caption panel keeps 0 balloons")
	assert_eq(r.shown(1), 1)


func test_a_panel_with_two_lines_takes_two_steps() -> void:
	var r := ComicReader.new({"pages": [{"panels": [_panel(2), _panel(1)]}]})
	assert_eq(r.shown(0), 1)
	assert_true(r.step())
	assert_eq(r.shown(0), 2)
	assert_eq(r.shown(1), -1)
	assert_true(r.step())
	assert_eq(r.shown(0), 2, "an earlier panel shows all its lines")
	assert_eq(r.shown(1), 1)
	assert_true(r.last())


func test_the_page_is_full_on_the_last_beat_of_each_page() -> void:
	var r := ComicReader.new({"pages": [{"panels": [_panel(1), _panel(2)]}, {"panels": [_panel(0)]}]})
	var full: Array = [r.page_full()]
	var pages: Array = [r.page()]
	while r.step():
		full.append(r.page_full())
		pages.append(r.page())
	assert_eq(pages, [0, 0, 0, 1])
	assert_eq(full, [false, false, true, true])


func test_a_step_after_the_end_does_not_move() -> void:
	var r := ComicReader.new({"pages": [{"panels": [_panel(1)]}, {"panels": [_panel(2)]}]})
	while r.step():
		pass
	for i in 3:
		assert_false(r.step())
		assert_true(r.last())
		assert_eq(r.page(), 1)
		assert_eq(r.shown(0), 2)


func test_every_real_talk_is_read_balloon_by_balloon() -> void:
	var s := ComicScript.read()
	assert_gt(s.talks.size(), 0)
	for id: String in s.talks:
		var beats := 0
		for page: Dictionary in s.talks[id].get("pages", []):
			for panel: Dictionary in page.get("panels", []):
				beats += maxi((panel.get("lines", []) as Array).size(), 1)
		var r := s.reader(id)
		var seen := 1
		while r.step():
			seen += 1
		assert_eq(seen, beats, "every balloon of %s is one beat (a caption-only panel is one)" % id)
