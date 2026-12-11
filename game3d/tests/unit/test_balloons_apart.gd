## Two balloons of one speaker in one frame never touch (Aika, 2026-12-10, on the chronicle page: «Покупка…» and
## «Сделка без причины…» touched): the second goes under the first, and grows wider rather than over it. (A question
## and its answer on opposite sides interlock at their inner edges by design: "the answer hangs lower".) Checked as ComicFrame lays them out: every talk panel in every language it is shown in, and the
## evening chronicle's debrief page in ru and en.
extends GutTest

const GAP := 4.0  ## clear space between two ovals, px


func _tr(lang: String) -> Callable:
	var t: Translation = Locale.load_catalogue(Locale.CATALOGUE)[lang]
	return func(k: String) -> String:
		var m := str(t.get_message(k))
		return m if not m.is_empty() else k


## The pairs of balloons of a laid-out frame closer than GAP: ["i×j", …].
static func touching(f: ComicFrame) -> Array:
	var out := []
	for i in f.balloons.size():
		for j in range(i + 1, f.balloons.size()):
			var a: Rect2 = f.balloons[i]["rect"]
			var b: Rect2 = f.balloons[j]["rect"]
			var same := str(f.balloons[i]["who"]) == str(f.balloons[j]["who"])
			if same and a.grow(GAP * 0.5).intersects(b.grow(GAP * 0.5)):
				out.append("%d×%d" % [i, j])
	return out


func _page(data: ComicScript, id: String = "") -> ComicPage:
	var page := ComicPage.new()
	page.script_data = data
	page.id = id
	if not id.is_empty():
		page.speak = data.tongue(id)
		page._vars = ComicRender.SAMPLE
	return page


## A day like the demo's: Mara's plan buy (averaging down inside it), a whim buy with no reason and no exit plan.
func _review() -> Dictionary:
	var e1 := {"orderId": 1, "instrument": "SILK-SPARK", "side": "BUY", "placedAt": 1000, "qty": 315, "filledQty": 126,
		"avgPrice": 10212, "markPrice": 10202, "fees": 1287, "result": -2660, "resultRx100": -7, "note": null}
	var e2 := {"orderId": 2, "instrument": "SILK-SPARK", "side": "BUY", "placedAt": 2000, "qty": 1, "filledQty": 1,
		"avgPrice": 10185, "markPrice": 10202, "fees": 10, "result": 7, "resultRx100": null, "note": null}
	var m := [{"code": "B6_AVERAGING_DOWN", "instrument": "SILK-SPARK", "at": 1001, "detail": ""},
		{"code": "B6_AVERAGING_DOWN", "instrument": "SILK-SPARK", "at": 2001, "detail": ""},
		{"code": "B3_NO_REASON", "instrument": "SILK-SPARK", "at": 2000, "detail": ""},
		{"code": "B7_NO_EXIT_PLAN", "instrument": "SILK-SPARK", "at": 9000, "detail": ""}]
	return {"orders": 2, "annotated": 1, "wins": 1, "result": -2653, "expectancyRx100": -7, "entries": [e1, e2], "mistakes": m}


func _facts() -> SessionFacts:
	var log := DayLog.new()
	log.append("DAY_START", 0, {"capital": 7000000, "basket": 10000})
	log.append("PLAN", 10, {"instrument": "SILK-SPARK", "entry": 10212, "stop": 9915, "qty": 315, "risk": 50000})
	log.append("FILL", 20, {"instrument": "SILK-SPARK", "side": "BUY", "price": 10212, "qty": 126, "fee": 1287, "spread": 4155})
	log.append("BASKET", 40, {"price": 9995})
	return SessionFacts.from_events(log.events)


func test_the_debrief_page_keeps_its_balloons_apart() -> void:
	var data := ComicScript.read()
	var was := Locale.current()
	for lang: String in ["ru", "en"]:
		TranslationServer.set_locale(lang)
		var page := _page(data)
		var old := _review()
		old["entries"] = []  # a review with no orders in it: the mistake frames of before
		var panels := ChronicleComic.panels(_facts(), _review(), _tr(lang), lang)
		panels.append_array(ChronicleComic.panels(_facts(), old, _tr(lang), lang))
		panels.append_array(ChronicleComic.panels(_facts(), {}, _tr(lang), lang))
		var clean := _review()
		clean["mistakes"] = []  # a decision and «not one mistake» in one frame
		panels.append_array(ChronicleComic.panels(_facts(), clean, _tr(lang), lang))
		var rects := ChronicleComic.frame_rects(4)
		for i in panels.size():
			var f := ComicFrame.new()
			f.size = rects[i % 4].size
			f.setup(page, panels[i], data.cast, data.backdrops.get("dusk", {}), i, [], null)
			assert_eq(touching(f), [], "%s frame %d: %s" % [lang, i, panels[i]["lines"]])
			for b: Dictionary in f.balloons:
				assert_true(Rect2(Vector2.ZERO, f.size).encloses(b["rect"]), "%s frame %d: a balloon leaves the frame" % [lang, i])
				for w: String in f.actors:
					var head := ComicShot.face_box(f.actors[w]["rect"], ComicFaces.mouth(str(f.actors[w].get("face", ""))))
					assert_false((b["rect"] as Rect2).intersects(head), "%s frame %d: a balloon covers %s's face: balloon %s head %s frame %s caption %s" % [lang, i, w, b["rect"], head, f.size, f.caption.length()])
			f.free()
		page.free()
	TranslationServer.set_locale(was)


func test_no_talk_panel_has_touching_balloons() -> void:
	var data := ComicScript.read()
	var was := Locale.current()
	var bad := []
	var checked := 0
	for id: String in data.talks:
		var page := _page(data, id)
		var pages: Array = data.talks[id]["pages"]
		for p in pages.size():
			var panels: Array = pages[p]["panels"]
			var n := mini(panels.size(), 4)
			for i in n:
				if (panels[i].get("lines", []) as Array).size() < 2:
					continue
				for lang: String in (["ru", "en"] if page.speak.is_empty() else [page.speak]):
					TranslationServer.set_locale(lang)
					var f := ComicFrame.new()
					f.size = ComicShot.frame_size(n, i)
					f.setup(page, panels[i], data.cast, {}, 0, [])
					checked += 1
					for t: String in touching(f):
						bad.append("%s %s p%d f%d %s" % [lang, id, p, i, t])
					f.free()
		page.free()
	TranslationServer.set_locale(was)
	gut.p("frames with two or more balloons checked: %d; touching: %d" % [checked, bad.size()])
	for b: String in bad:
		gut.p("  " + b)
	assert_gt(checked, 20)
	assert_eq(bad, [])
