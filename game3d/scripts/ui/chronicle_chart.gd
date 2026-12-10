## The small chart of the evening chronicle: the captain's result and Бабушка Ветла's basket (the index fund) over the
## day, both in % of where they started, after each event of the day log (ChronicleComic.series). Draws what
## happened; it is no forecast and says nothing about what to buy.
class_name ChronicleChart
extends Control

const YOU := Color("d9a441")  ## Hud.BRASS: the captain, as on the flow bar
const BASKET := Color("5fb98a")  ## Hud.BID: the basket
const PAD := Vector2(64, 30)

var points: Array = []  ## [[t, you bps, basket bps]]


func set_points(p: Array) -> void:
	points = p
	queue_redraw()


func _draw() -> void:
	var font := get_theme_default_font()
	var box := Rect2(PAD, size - PAD * Vector2(1.4, 2.2))
	draw_rect(box, Color(0, 0, 0, 0.18))
	if points.size() < 2:
		draw_string(font, box.position + Vector2(10, box.size.y * 0.5), tr("CHC_CHART_EMPTY"), HORIZONTAL_ALIGNMENT_LEFT, box.size.x - 20, 15, Hud.MUTED)
		return
	var lo := 0
	var hi := 0
	for p: Array in points:
		lo = mini(lo, mini(int(p[1]), int(p[2])))
		hi = maxi(hi, maxi(int(p[1]), int(p[2])))
	var span := maxf(float(hi - lo), 20.0)  # at least 0.2 %: a flat day stays a flat line, not noise blown up
	var mid := (hi + lo) * 0.5
	lo = int(mid - span * 0.6)
	hi = int(mid + span * 0.6)
	var t0 := float(points[0][0])
	var t1 := maxf(float(points[-1][0]), t0 + 1.0)
	var at := func(t: float, bps: float) -> Vector2:
		return box.position + Vector2((t - t0) / (t1 - t0) * box.size.x, (1.0 - (bps - lo) / float(hi - lo)) * box.size.y)
	var zero: Vector2 = at.call(t0, 0.0)
	draw_line(Vector2(box.position.x, zero.y), Vector2(box.end.x, zero.y), Hud.MUTED, 1.0)
	draw_string(font, Vector2(4, zero.y + 5), "0%", HORIZONTAL_ALIGNMENT_LEFT, PAD.x - 8, 13, Hud.MUTED)
	for v: int in [hi, lo]:
		var y: float = (at.call(t0, float(v)) as Vector2).y
		draw_string(font, Vector2(4, y + 5), Chronicler.arg_text({"dbps": v}, tr, Locale.current()), HORIZONTAL_ALIGNMENT_LEFT, PAD.x - 8, 13, Hud.MUTED)
	for k in [2, 1]:  # the basket under the captain
		var line := PackedVector2Array()
		for p: Array in points:
			line.append(at.call(float(p[0]), float(p[k])))
		draw_polyline(line, BASKET if k == 2 else YOU, 3.0, true)
		draw_circle(line[-1], 4.5, BASKET if k == 2 else YOU)
	var legend := Vector2(box.position.x, size.y - 14)
	draw_rect(Rect2(legend + Vector2(0, -9), Vector2(18, 4)), YOU)
	draw_string(font, legend + Vector2(24, 0), tr("CHC_CHART_YOU"), HORIZONTAL_ALIGNMENT_LEFT, -1, 15, Hud.TEXT)
	draw_rect(Rect2(legend + Vector2(110, -9), Vector2(18, 4)), BASKET)
	draw_string(font, legend + Vector2(134, 0), tr("CHC_CHART_BASKET"), HORIZONTAL_ALIGNMENT_LEFT, -1, 15, Hud.TEXT)
