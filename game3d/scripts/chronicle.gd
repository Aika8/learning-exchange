## Evening chronicle (GameFlow state CHRONICLE): the Chronicler narrates SessionFacts computed from the day log —
## R per voyage, expectancy, fees and spread paid, the day against Бабушка Ветла's basket, each lesson's real name.
## «Перечитать летопись» replays the day: the same fold over the first n events (ADR-0023). M4: the remote «Летописец» (server assistant) adds a narration; the template lines stay as the fallback.
## The exchange's session review of the day (`GET /session-review`, one call) adds its measures and, in the margin,
## the field guide's trading mistakes it found (ReviewLines); without the exchange the chronicle goes on without it.
## The evening opens as a comic page (ChronicleComic): the Chronicler tells the result, the mistakes and the day
## against Бабушка Ветла's basket, with a small chart of both on the right; «All facts» shows everything above.
extends Node3D

var _cam: Camera3D
var _t := 0.0
var _lines: VBoxContainer
var _facts: Label
var _replay_box: VBoxContainer
var _events: Label
var _slider: HSlider
var _playing := false
var _cursor := -1  ## -1 = the whole day
var _play_t := 0.0
var _hud: GameHud
var chronicler: Chronicler = Chronicler.Remote.new()
var _narration: Dictionary = {}  ## the remote «Летописец» answer for the whole day; {} = template only
var _asked_lang := ""
var _review: Dictionary = {}  ## the exchange's session review of the day; {} = not (yet) available
var _scroll: ScrollContainer
var _page_mode := true  ## the comic page (true) or all the facts as text (false)
var _lp: PanelContainer  ## the Chronicler's text: all the facts
var _sheet: Panel  ## the comic page in the same place
var _frames: Array[ComicFrame] = []
var _voice: ComicPage  ## not shown: it words the page's frames, as for any talk
var _facts_panel: PanelContainer
var _chart: ChronicleChart
var _chart_panel: PanelContainer
var _mode: Button


func _ready() -> void:
	Archipelago.sky(self)
	Archipelago.build(self)
	Archipelago.weather(self, 0.0, 1.0)
	for i in 6:  # lanterns on the square at night
		var l := OmniLight3D.new()
		l.light_color = Color("ffb35c")
		l.light_energy = 2.5
		l.omni_range = 9.0
		l.position = Vector3(cos(i * 1.05) * 14, 3, sin(i * 1.05) * 14)
		add_child(l)
	_cam = Camera3D.new()
	_cam.fov = 55
	add_child(_cam)
	_build_ui()
	_hud = GameHud.new()
	add_child(_hud)
	Locale.locale_changed.connect(func(_c: String) -> void:
		_narration = {}
		render())
	await Game.sync()
	Game.lesson("CHRONICLE")
	render()
	_review = await fetch_review()
	if is_inside_tree():
		render()
	if Session.active():
		Demo.chronicle(self)


func _process(delta: float) -> void:
	_t += delta
	var a := 2.2 + _t * 0.02
	_cam.position = Vector3(cos(a) * 70, 30, sin(a) * 70)
	_cam.look_at(Vector3(10, 0, 0))
	if _playing:
		_play_t -= delta
		if _play_t <= 0.0:
			_play_t = 0.6
			if _cursor >= Game.daylog.size():
				_playing = false
			else:
				_slider.value = _cursor + 1


func _build_ui() -> void:
	var layer := CanvasLayer.new()
	add_child(layer)
	var root := Control.new()
	root.theme = Hud.theme()
	root.set_anchors_preset(Control.PRESET_FULL_RECT)
	root.mouse_filter = Control.MOUSE_FILTER_IGNORE
	layer.add_child(root)
	var top := HBoxContainer.new()
	top.set_anchors_preset(Control.PRESET_TOP_WIDE)
	top.offset_left = 28
	top.offset_right = -28
	top.offset_top = 22
	root.add_child(top)
	var titles := VBoxContainer.new()
	var title := Hud.text("CHRONICLE_TITLE", 36, Hud.BRASS)
	title.add_theme_font_override("font", Hud.serif())
	titles.add_child(title)
	titles.add_child(Hud.lore("CHRONICLE_LORE"))
	top.add_child(titles)
	var spacer := Control.new()
	spacer.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	top.add_child(spacer)
	var book := Hud.button("BOOK_BUTTON")
	book.pressed.connect(func() -> void: _hud.toggle_book())
	top.add_child(book)
	top.add_child(Hud.lang_switch())

	# left: the Chronicler's text
	var left := VBoxContainer.new()
	left.add_theme_constant_override("separation", 8)
	var lp := Hud.panel(left)
	lp.set_anchors_preset(Control.PRESET_LEFT_WIDE)
	lp.offset_left = 28
	lp.offset_right = 960
	lp.offset_top = 170
	lp.offset_bottom = -110
	root.add_child(lp)
	_lp = lp
	_sheet = Panel.new()
	_sheet.name = "ChroniclePage"
	_sheet.set_anchors_preset(Control.PRESET_LEFT_WIDE)
	_sheet.offset_left = 28
	_sheet.offset_right = 960
	_sheet.offset_top = 170
	_sheet.offset_bottom = -110
	_sheet.add_theme_stylebox_override("panel", Hud.box(ComicPage.PAPER, ComicPage.INK, 3, 4))
	root.add_child(_sheet)
	_voice = ComicPage.new()
	_voice.script_data = ComicScript.read()
	add_child(_voice)
	left.add_child(Hud.text("CHRONICLE_VOICE", 18, Hud.BRASS))
	_scroll = ScrollContainer.new()
	_scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	_scroll.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED
	left.add_child(_scroll)
	_lines = VBoxContainer.new()
	_lines.add_theme_constant_override("separation", 8)
	_lines.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	_scroll.add_child(_lines)

	# right: the facts and the replay
	var right := VBoxContainer.new()
	right.add_theme_constant_override("separation", 10)
	right.set_anchors_preset(Control.PRESET_RIGHT_WIDE)
	right.offset_left = -900
	right.offset_right = -28
	right.offset_top = 170
	right.offset_bottom = -110
	root.add_child(right)
	var cb := VBoxContainer.new()
	_chart_panel = Hud.panel(cb)
	right.add_child(_chart_panel)
	cb.add_child(Hud.text("CHC_CHART_TITLE", 18, Hud.BRASS))
	_chart = ChronicleChart.new()
	_chart.name = "Chart"
	_chart.custom_minimum_size = Vector2(0, 330)
	cb.add_child(_chart)
	var fb := VBoxContainer.new()
	_facts_panel = Hud.panel(fb)
	right.add_child(_facts_panel)
	fb.add_child(Hud.text("FACTS_TITLE", 18, Hud.BRASS))
	fb.add_child(Hud.lore("FACTS_LORE"))
	_facts = Hud.text("", 16)
	_facts.add_theme_font_override("font", Hud.mono())
	fb.add_child(_facts)
	_replay_box = VBoxContainer.new()
	var rp := Hud.panel(_replay_box)
	_replay_box.visibility_changed.connect(func() -> void: rp.visible = _replay_box.visible)  # no empty panel
	rp.size_flags_vertical = Control.SIZE_EXPAND_FILL
	right.add_child(rp)
	_replay_box.add_child(Hud.text("REPLAY_TITLE", 18, Hud.BRASS))
	_replay_box.add_child(Hud.lore("REPLAY_LORE"))
	_slider = HSlider.new()
	_slider.min_value = 0
	_slider.step = 1
	_slider.value_changed.connect(func(v: float) -> void: _cursor = int(v); render())
	_replay_box.add_child(_slider)
	var ev_scroll := ScrollContainer.new()
	ev_scroll.size_flags_vertical = Control.SIZE_EXPAND_FILL
	ev_scroll.custom_minimum_size = Vector2(0, 200)
	_replay_box.add_child(ev_scroll)
	_events = Hud.text("", 14, Hud.MUTED)
	_events.autowrap_mode = TextServer.AUTOWRAP_WORD
	_events.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	ev_scroll.add_child(_events)
	_replay_box.visible = false

	var bottom := HBoxContainer.new()
	bottom.set_anchors_preset(Control.PRESET_BOTTOM_WIDE)
	bottom.offset_left = 28
	bottom.offset_right = -28
	bottom.offset_top = -86
	bottom.offset_bottom = -30
	bottom.add_theme_constant_override("separation", 14)
	root.add_child(bottom)
	var replay := Hud.button("CHRONICLE_REPLAY")
	replay.name = "Replay"
	replay.pressed.connect(start_replay)
	bottom.add_child(replay)
	var whole := Hud.button("CHRONICLE_WHOLE")
	whole.pressed.connect(func() -> void: _playing = false; _cursor = -1; _replay_box.visible = false; render())
	bottom.add_child(whole)
	_mode = Hud.button("CHRONICLE_ALL_FACTS")
	_mode.name = "Facts"
	_mode.pressed.connect(func() -> void: show_page(not _page_mode))
	bottom.add_child(_mode)
	var sp := Control.new()
	sp.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	bottom.add_child(sp)
	bottom.add_child(Hud.text("CHRONICLE_NO_ADVICE", 14, Hud.MUTED))
	var next := Hud.button("CHRONICLE_NEXT_DAY")
	next.name = "NextDay"
	next.pressed.connect(next_day)
	bottom.add_child(next)


## Replay: the facts and the chronicle as they stood after each event of the day.
func start_replay() -> void:
	_page_mode = false
	_replay_box.visible = true
	_slider.max_value = Game.daylog.size()
	_slider.set_value_no_signal(0)
	_cursor = 0
	_playing = true
	_play_t = 0.3
	render()


func render() -> void:
	var f := Game.facts(_cursor)
	for c in _lines.get_children():
		c.queue_free()
	for l in with_review(chronicler.review(f), _review if _cursor < 0 else {}):
		var key: String = l["key"]
		var size := 20 if key == "CHR_INTRO" else 17
		var color := Hud.MUTED if key == "CHR_DISCLAIMER" or key == "CHR_FEW_TRADES" else Hud.TEXT
		if key == "CHR_LESSON":
			color = Hud.BRASS.lightened(0.2)
		elif key == "REV_HEAD" or key == "REV_MARGIN":
			color = Hud.BRASS
		elif key.begins_with("REV_B") or key == "REV_OTHER":
			color = Hud.ASK.lightened(0.35)
		var lab := Hud.text(Chronicler.render(l, tr, Locale.current()), size, color)
		lab.autowrap_mode = TextServer.AUTOWRAP_WORD
		lab.custom_minimum_size = Vector2(880, 0)
		if key == "REV_HEAD":
			lab.set_meta("review", true)
		_lines.add_child(lab)
	if _cursor < 0 and not _narration.is_empty():
		var who := tr("CHR_REMOTE_MODEL") % _narration["model"] if _narration["source"] == "CLAUDE" else tr("CHR_REMOTE_TEMPLATE")
		var head := Hud.text(who, 15, Hud.BRASS.lightened(0.2))
		_lines.add_child(head)
		var lab := Hud.text(str(_narration["text"]), 17, Hud.TEXT)
		lab.autowrap_mode = TextServer.AUTOWRAP_WORD
		lab.custom_minimum_size = Vector2(880, 0)
		_lines.add_child(lab)
		_lines.add_child(Hud.text(str(_narration["disclaimer"]), 14, Hud.MUTED))
	elif _cursor < 0 and _asked_lang != Locale.current() and chronicler is Chronicler.Remote:
		_ask_remote(f)
	_facts.text = _facts_text(f)
	if _replay_box.visible:
		_events.text = _events_text(_cursor)
	var page := _page_mode and _cursor < 0
	_sheet.visible = page
	_lp.visible = not page
	_facts_panel.visible = not page
	_mode.text = "CHRONICLE_ALL_FACTS" if page else "CHRONICLE_PAGE"
	_chart_panel.visible = not _replay_box.visible  # the replay's events need the column's height
	if _chart_panel.visible:
		_chart.set_points(ChronicleComic.series(Game.daylog))
	if page:
		_paint_page(f)


## The comic page (true) or all the facts (false).
func show_page(on: bool) -> void:
	_page_mode = on
	if on:
		_playing = false
		_cursor = -1
		_replay_box.visible = false
	render()


func page_shown() -> bool:
	return _sheet.visible


func frames() -> Array[ComicFrame]:
	return _frames


## The day told in 2–4 frames on the page (ChronicleComic.layout), every balloon shown.
func _paint_page(f: SessionFacts) -> void:
	for fr in _frames:
		fr.queue_free()
	_frames.clear()
	var panels := ChronicleComic.panels(f, _review, tr, Locale.current())
	var n := panels.size()
	var layout := ChronicleComic.layout(n)
	var area := Vector2(932, 1080 - 170 - 110)  # the sheet's size on the 1920×1080 canvas (its offsets above)
	var inner := area - Vector2(ComicPage.GUTTER, ComicPage.GUTTER)
	var backdrop: Dictionary = _voice.script_data.backdrops.get("dusk", {})
	var met := {}  # a name plate the first time somebody is seen on the page
	for i in n:
		var r: Rect2 = layout[i]
		var fr := ComicFrame.new()
		fr.position = (Vector2(ComicPage.GUTTER, ComicPage.GUTTER) + r.position * inner).round()
		fr.size = (r.size * inner - Vector2(ComicPage.GUTTER, ComicPage.GUTTER)).round()
		_sheet.add_child(fr)
		var newcomers := []
		for who: String in panels[i]["cast"]:
			if not met.has(who):
				met[who] = true
				newcomers.append(who)
		fr.setup(_voice, panels[i], _voice.script_data.cast, backdrop, i, newcomers, null)
		fr.show_lines((panels[i]["lines"] as Array).size())
		_frames.append(fr)


## The day's lines with the session review's lines before the closing disclaimer (the disclaimer covers them too).
static func with_review(lines: Array[Dictionary], review: Dictionary) -> Array[Dictionary]:
	var extra := ReviewLines.lines(review)
	if extra.is_empty():
		return lines
	var out: Array[Dictionary] = lines.duplicate()
	var at := out.size()
	if at > 0 and out[at - 1]["key"] == "CHR_DISCLAIMER":
		at -= 1
	for i in extra.size():
		out.insert(at + i, extra[i])
	return out


## The exchange's review of the captain's orders since the day began; {} when the exchange cannot be reached.
func fetch_review() -> Dictionary:
	var path := "/session-review" + ("?from=%d" % Game.day_start if Game.day_start > 0 else "")
	var r: Dictionary = await ExchangeApi.call_api(HTTPClient.METHOD_GET, path)
	return r["data"] if r["ok"] and r["data"] is Dictionary else {}


## Scrolls the Chronicler's page to the session review (the demo's screenshots).
func show_review() -> void:
	await get_tree().process_frame
	for c in _lines.get_children():
		if c.has_meta("review"):
			_scroll.ensure_control_visible(c)
			_scroll.scroll_vertical = int((c as Control).position.y)
			return


func _ask_remote(f: SessionFacts) -> void:
	_asked_lang = Locale.current()
	var lang := _asked_lang
	var n: Dictionary = await (chronicler as Chronicler.Remote).narrate(f, lang)
	if not n.is_empty() and lang == Locale.current() and is_inside_tree():
		_narration = n
		render()


func _facts_text(f: SessionFacts) -> String:
	var loc := Locale.current()
	var rows: PackedStringArray = []
	for v in f.traded():
		rows.append(tr("FACTS_VOYAGE") % [str(v["n"]), str(v["instrument"]), Chronicler.arg_text({"d": v["pnl"]}, tr, loc),
			Chronicler.arg_text({"r": v["r_x100"]}, tr, loc), tr("FACTS_OPEN") if v["open"] else ""])
	if rows.is_empty():
		rows.append(tr("FACTS_NONE"))
	rows.append(tr("FACTS_EXPECTANCY") % Chronicler.arg_text({"r": f.expectancy_x100}, tr, loc))
	rows.append(tr("FACTS_FEES") % Money.format(f.fees, 2, loc))
	rows.append(tr("FACTS_SPREAD") % Money.format(f.spread, 2, loc))
	rows.append(tr("FACTS_YOU") % [Chronicler.arg_text({"d": f.pnl}, tr, loc), Chronicler.arg_text({"dbps": f.return_bps()}, tr, loc)])
	rows.append(tr("FACTS_BASKET") % [Chronicler.arg_text({"d": f.basket_pnl()}, tr, loc), Chronicler.arg_text({"dbps": f.basket_bps()}, tr, loc)])
	rows.append(tr("FACTS_EVENTS") % [str(_cursor if _cursor >= 0 else Game.daylog.size()), str(Game.daylog.size())])
	return "\n".join(rows)


func _events_text(n: int) -> String:
	var out: PackedStringArray = []
	var loc := Locale.current()
	for e in Game.daylog.upto(n):
		var d: Dictionary = e["data"]
		var t := SimClock.format_time(int(e["t"]))
		var what := ""
		match str(e["kind"]):
			"STATE":
				what = tr("EV_STATE") % tr("FLOW_" + str(d["state"]))
			"LESSON":
				what = tr("EV_LESSON") % [tr(Lessons.title_key(str(d["id"]))), tr(Lessons.real_key(str(d["id"])))]
			"PLAN":
				what = tr("EV_PLAN") % [str(d["instrument"]), Money.format(int(d["entry"]), 2, loc), Money.format(int(d["stop"]), 2, loc), str(d["qty"]), Money.format(int(d["risk"]), 2, loc)]
			"FILL":
				what = tr("EV_FILL") % [tr("SIDE_" + str(d["side"])), str(d["qty"]), str(d["instrument"]), Money.format(int(d["price"]), 2, loc), Money.format(int(d["fee"]), 2, loc)]
			"ANCHOR":
				what = tr("EV_ANCHOR") % [Money.format(int(d["trigger"]), 2, loc), Money.format(int(d["limit"]), 2, loc)]
			"STOP_FIRED":
				what = tr("EV_STOP_FIRED") % [Money.format(int(d["trigger"]), 2, loc), Money.format(int(d["trade"]), 2, loc), str(d.get("filled", 0)), str(d.get("qty", 0))]
			"REPORT":
				what = tr("EV_REPORT") % [Chronicler.arg_text({"dbps": d["surpriseBps"]}, tr, loc), Chronicler.arg_text({"dbps": d["gapBps"]}, tr, loc)]
			_:
				what = tr("EV_" + str(e["kind"]))
		out.append("%s  %s" % [t, what])
	out.reverse()  # newest first
	return "\n".join(out)


func next_day() -> void:
	Game.move(GameFlow.State.PORT)
	await Game.start_day()
	Session.spawn = "start"
	Session.go("harbour")


func hud() -> GameHud:
	return _hud
