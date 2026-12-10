## No balloon covers a drawn face on a comic panel (docs/design/look-check.md): the face is ComicShot.face_box of the
## portrait where the panel renderer put it, the balloons are laid out as the page lays them in every language.
## data/look/known.json lists what was flagged when the check was written; a new one fails, a fixed one must leave it.
extends GutTest


func test_no_balloon_covers_a_face_on_a_rendered_panel() -> void:
	var known := LookCheck.known()
	var r := LookCheck.covered_faces(true)
	assert_gt(int(r["checked"]), 100, "the check looked at the drawn faces of the panels (not a silent pass)")
	_against(r["covered"], known.get("balloons", []), "a balloon covers a face on")
	_against(r["stale"], known.get("stale", []), "the picture is out of date (re-render with make comic-panels ONLY=<talk>):")


func test_without_pictures_the_page_keeps_balloons_off_faces() -> void:
	var r := LookCheck.covered_faces(false)
	assert_gt(int(r["checked"]), 100)
	_against(r["covered"], LookCheck.known().get("balloons_without_art", []), "with art/comic deleted, a balloon covers a face on")


func test_a_balloon_over_a_face_is_seen() -> void:
	var face := ComicShot.face_box(Rect2(0, 0, 200, 400), 0.4)
	assert_true(Rect2(80, 90, 60, 40).intersects(face), "over the face")
	assert_false(Rect2(0, 0, 200, 20).intersects(face), "over the hat only")


func _against(now: Array, was: Array, what: String) -> void:
	for k: String in now:
		if not k in was:
			fail_test("%s %s" % [what, k])
	for k: String in was:
		assert_true(k in now, "%s is fixed — take it out of data/look/known.json" % k)
