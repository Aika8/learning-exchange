## ADR-0045: the pure framing of the rendered comic panels — frame sizes as ComicPage lays them out, every shot and
## technique of the data has its numbers, people stand where ComicFrame expects them, and the tails stay in frame.
extends GutTest


func test_frame_sizes_match_the_page() -> void:
	assert_eq(ComicShot.frame_size(1, 0), Vector2(1212, 752))
	var three_big := ComicShot.frame_size(3, 0)
	var three_small := ComicShot.frame_size(3, 1)
	assert_gt(three_big.y, three_big.x, "the big frame of three is tall")
	assert_gt(three_small.x, three_small.y, "the small ones are wide")
	assert_eq(ComicShot.render_size(3, 1), Vector2i(three_small * ComicShot.SCALE))


func test_every_shot_and_backdrop_of_the_talks_is_known() -> void:
	var data := ComicScript.read()
	for id: String in data.talks:
		var talk: Dictionary = data.talks[id]
		assert_true(ComicShot.ISLAND.has(str(talk["backdrop"])), "%s: backdrop %s has no island" % [id, talk["backdrop"]])
		for page: Dictionary in talk["pages"]:
			for panel: Dictionary in page["panels"]:
				assert_has(ComicShot.SHOTS, str(panel.get("shot", "two")), id)


func test_every_island_technique_has_post_numbers() -> void:
	for island: String in IslandStyle.TABLE:
		assert_true(ComicShot.POST.has(str(IslandStyle.TABLE[island]["technique"])), island)
	for island: String in ComicShot.ISLAND.values():
		assert_true(IslandStyle.TABLE.has(island), island)


func test_two_people_stand_left_and_right_facing_each_other() -> void:
	var right := Vector3.RIGHT
	var toward := Vector3.BACK  # the camera is at +z
	var s := ComicShot.stand(2, Vector3.ZERO, right, toward, "two")
	assert_lt((s[0]["pos"] as Vector3).x, 0.0, "the first on the left")
	assert_gt((s[1]["pos"] as Vector3).x, 0.0, "the second on the right")
	var face0 := Vector3(sin(float(s[0]["yaw"])), 0, cos(float(s[0]["yaw"])))
	var face1 := Vector3(sin(float(s[1]["yaw"])), 0, cos(float(s[1]["yaw"])))
	assert_gt(face0.x, 0.0, "the first looks right, at the second")
	assert_lt(face1.x, 0.0, "the second looks left, at the first")
	assert_gt(face0.z, 0.0, "turned a little to the camera")
	assert_gt(face1.z, 0.0, "turned a little to the camera")


func test_a_tall_frame_brings_two_people_closer_and_the_camera_stops() -> void:
	assert_lt(ComicShot.apart("two", 0.67), ComicShot.apart("two", 1.8))
	assert_lte(ComicShot.distance("two", 0.67), ComicShot.MAX_DIST)
	assert_eq(ComicShot.distance("wide", 0.67), float(ComicShot.CAMERA["wide"]["dist"]))


func test_two_shot_distance_puts_them_half_a_frame_apart() -> void:
	var aspect := 16.0 / 9.0
	var d := ComicShot.distance("two", aspect)
	var width := 2.0 * d * tan(deg_to_rad(float(ComicShot.CAMERA["two"]["fov"])) * 0.5) * aspect
	assert_almost_eq(ComicShot.apart("two", aspect) / width, 0.5, 0.01)


func test_the_first_try_is_the_speakers_facing_and_all_are_flat() -> void:
	var t := ComicShot.tries(Vector3(0, 0.3, -2))
	assert_almost_eq(t[0], Vector3(0, 0, -1), Vector3(0.001, 0.001, 0.001))
	assert_eq(t.size(), 8)
	for v in t:
		assert_almost_eq(v.y, 0.0, 0.001)
		assert_almost_eq(v.length(), 1.0, 0.001)
	assert_eq(ComicShot.tries(Vector3.ZERO)[0], Vector3.BACK, "no facing: from the front")


func test_cutout_rect_matches_comic_frame() -> void:
	var size := Vector2(697, 369)
	var r := ComicShot.cutout_rect(size, 1, 0, 0.8, true)
	assert_almost_eq(r.size.y, size.y * float(ComicFrame.HEIGHT["close"]), 0.01)
	assert_almost_eq(r.get_center().x, size.x * 0.27, 0.5)
	assert_gt(r.end.y, size.y, "the frame cuts the bust")
	var two := ComicShot.cutout_rect(size, 2, 1, 1.4, false)
	assert_lte(two.size.x, size.x * 0.5 + 0.01, "two busts share the frame")


func test_tails_are_shares_inside_the_frame() -> void:
	assert_eq(ComicShot.share(Vector2(100, 50), Vector2(200, 100)), [0.5, 0.5])
	assert_eq(ComicShot.share(Vector2(-30, 500), Vector2(200, 100)), [0.02, 0.98])
	assert_eq(ComicShot.key("mara_first", 0, 2), "mara_first/1-3")


## The rendered set (make comic-panels) is whole: a picture for every panel, and a mouth for everybody in it.
func test_every_panel_has_its_picture_and_its_mouths() -> void:
	var data := ComicScript.read()
	var tails: Dictionary = JSON.parse_string(FileAccess.get_file_as_string(ComicPage.TAILS_FILE))
	for id: String in data.talks:
		var pages: Array = data.talks[id]["pages"]
		for p in pages.size():
			var panels: Array = pages[p]["panels"]
			for i in mini(panels.size(), 4):
				var key := ComicShot.key(id, p, i)
				assert_true(FileAccess.file_exists("%s/%s.jpg" % [ComicPage.ART_DIR, key]), key + ": no picture")
				assert_true(tails.has(key), key + ": no tails")
				for who: String in panels[i].get("cast", []):
					assert_true((tails.get(key, {}) as Dictionary).has(who), "%s: no mouth for %s" % [key, who])


func test_a_rendered_panel_gives_its_tails_unless_the_data_sets_one() -> void:
	ComicPage._tails = null
	var t := ComicPage.art_tails("mara_first", 0, 2)
	assert_has(t, "mara")
	assert_has(t, "captain")
	assert_eq(ComicPage.art_tails("no_such_talk", 0, 0), {})


func test_medium_and_close_shots_are_drawn_faces_and_wide_ones_are_bodies() -> void:
	for shot: String in ["close", "two", "low"]:
		assert_has(ComicShot.FACES_SHOTS, shot)
	assert_does_not_have(ComicShot.FACES_SHOTS, "wide")


func test_a_head_is_never_cut_at_the_top_and_a_card_is_never_cut() -> void:
	var size := Vector2(697, 369)
	var cut := ComicShot.cutout_rect(size, 1, 0, 0.8, true, "close")
	assert_gte(cut.position.y, size.y * ComicShot.TOP_ROOM - 0.01, "the hat starts inside the frame")
	var card := ComicShot.cutout_rect(size, 1, 0, 0.75, true, "close", "card")
	assert_lte(card.size.y, size.y * 0.8 + 0.01)
	assert_lte(card.end.y, size.y, "a card stands inside the frame")
	assert_gte(card.position.y, 0.0)


func test_people_in_a_wide_shot_turn_three_quarters_to_the_camera() -> void:
	var s := ComicShot.stand(2, Vector3.ZERO, Vector3.RIGHT, Vector3.BACK, "wide")
	for p: Dictionary in s:
		var face := Vector3(sin(float(p["yaw"])), 0, cos(float(p["yaw"])))
		assert_gt(face.dot(Vector3.BACK), 0.5, "more towards the camera than towards each other: never the back of the head")


func test_a_balloon_over_a_face_is_found_and_one_beside_it_is_not() -> void:
	var face := ComicShot.face_box(Rect2(100, 40, 200, 400), 0.3)
	assert_almost_eq(face.position.y, 40.0 + 400 * 0.3 * 0.45, 0.01, "from the forehead…")
	assert_almost_eq(face.end.y, 40.0 + 400 * 0.36, 0.01, "…to a little below the mouth")
	var over: Array[Rect2] = [Rect2(80, 0, 200, 150)]
	assert_eq(ComicShot.balloons_over(over, face), 150.0, "the face must go below 150")
	var beside: Array[Rect2] = [Rect2(400, 0, 200, 300)]
	assert_eq(ComicShot.balloons_over(beside, face), face.position.y, "nothing to move")


func test_bad_tails_never_reach_the_frame() -> void:
	ComicPage._tails = {"t/1-1": {"a": [0.5, 0.5], "b": 5, "c": ["x", 1]}, "t/1-2": []}
	assert_eq(ComicPage.art_tails("t", 0, 0), {"a": [0.5, 0.5]})
	assert_eq(ComicPage.art_tails("t", 0, 1), {})
	ComicPage._tails = null
