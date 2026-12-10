## Pattern: Strategy by data — the camera of a rendered comic panel chosen by its shot, and the comic post-effect's
## strength by the island's technique (ADR-0045). Pure: frame sizes, where the people stand and face, the camera rig;
## no scene. scripts/comic_render.gd puts it to work. See docs/adr/0045-game3d-comic-panels-rendered-in-the-engine.md
class_name ComicShot
extends RefCounted

const SHEET := Vector2(1240, 780)  ## the page on a 1920×1080 screen (ComicPage._paint)
const SCALE := 2.0  ## a render is twice the frame's size on that page
const SHOTS: Array[String] = ["wide", "two", "low", "close"]
const MAX_DIST := 3.4  ## the farthest a `two` camera goes: beyond it the shot is a wide one
const TOP_ROOM := 0.04  ## a cut figure's top (hat or hair) never starts above this share of the frame

## Per shot: vertical field of view (degrees); camera height above the ground (m); distance from the people (m;
## 0 = the distance at which two people `apart` metres apart stand where ComicFrame expects them, half the frame
## apart); where the heads sit (share of the frame's height from the top; the top third stays for the balloons);
## how far the people stand apart (m); how much they turn from each other towards the camera (radians).
const CAMERA := {
	"wide": {"fov": 46.0, "height": 2.6, "dist": 9.0, "head_y": 0.56, "apart": 1.8, "turn": 1.0},  # ¾ to the camera
	"two": {"fov": 36.0, "height": 1.45, "dist": 0.0, "head_y": 0.66, "apart": 1.2, "turn": 1.0},
	"low": {"fov": 54.0, "height": 0.5, "dist": 2.3, "head_y": 0.36, "apart": 1.1, "turn": 1.0},
	"close": {"fov": 30.0, "height": 1.6, "dist": 1.6, "head_y": 0.47, "apart": 0.9, "turn": 1.0},
}

## Where the heads would be (share of the height from the top) when drawn faces are laid over the place: low, so the
## camera looks a little down and the place behind fills the frame rather than the sky.
const FACES_HEAD_Y := 0.2

## The post-effect per technique (IslandStyle.TECHNIQUES): what each keeps of its own look.
const POST := {
	"ink": {"steps": 5.0, "line": 0.9, "dots": 0.6, "hatch": 0.6, "paper_light": 0.35, "saturation": 1.15},
	"katazome": {"steps": 4.0, "line": 0.6, "dots": 0.45, "hatch": 0.3, "paper_light": 0.3, "saturation": 1.05},
	"aquarelle": {"steps": 0.0, "line": 0.55, "dots": 0.35, "hatch": 0.45, "paper_light": 0.45, "saturation": 1.0},
	"noir": {"steps": 3.0, "line": 1.0, "dots": 0.8, "hatch": 0.9, "paper_light": 0.2, "saturation": 1.0},
	"pixel": {"steps": 0.0, "line": 0.35, "dots": 0.35, "hatch": 0.15, "paper_light": 0.0, "saturation": 1.0},
	"toy": {"steps": 5.0, "line": 0.55, "dots": 0.4, "hatch": 0.1, "paper_light": 0.25, "saturation": 1.0},
	"deco": {"steps": 4.0, "line": 0.8, "dots": 0.6, "hatch": 0.4, "paper_light": 0.3, "saturation": 1.1},
	"oil": {"steps": 0.0, "line": 0.5, "dots": 0.35, "hatch": 0.35, "paper_light": 0.2, "saturation": 1.0},
}

## The island a backdrop of data/talks.json stands on (Game.island).
const ISLAND := {"wharf": "harbour", "square": "harbour", "dusk": "harbour", "silk": "silk", "amber": "amber",
	"amber_in": "amber", "noir": "shorts", "neon": "crypto", "pastel": "pyramid", "deco": "race", "oil": "index",
	"fair": "pyramid"}


static func rig(shot: String) -> Dictionary:
	return CAMERA.get(shot, CAMERA["two"])


## The frame's size on the page, pixels: frame `index` of a page with `count` frames (mirroring does not change it).
static func frame_size(count: int, index: int) -> Vector2:
	var layout: Array = ComicPage.LAYOUTS[clampi(count, 1, 4)]
	var inner := SHEET - Vector2(ComicPage.GUTTER, ComicPage.GUTTER)
	return ((layout[index] as Rect2).size * inner - Vector2(ComicPage.GUTTER, ComicPage.GUTTER)).round()


static func render_size(count: int, index: int) -> Vector2i:
	return Vector2i(frame_size(count, index) * SCALE)


## Where ComicFrame stands person `i` of `people` across the frame (share of its width).
static func slot(people: int, i: int) -> float:
	return 0.27 if people == 1 else (0.25 if i == 0 else 0.75)


## How far the camera stands from the people for `shot` in a frame of width/height `aspect`.
## A tall frame cannot hold two people half its width apart from the waist up: they stand closer, the camera stops
## at MAX_DIST and the frame cuts their outer shoulders.
static func distance(shot: String, aspect: float) -> float:
	var r := rig(shot)
	if float(r["dist"]) > 0.0:
		return float(r["dist"])
	var half_h := tan(deg_to_rad(float(r["fov"])) * 0.5) * aspect  # tan of half the horizontal field of view
	return minf(apart(shot, aspect) / maxf(half_h, 0.05), MAX_DIST)  # two people = half the frame's width apart


## How far apart the people stand for `shot` in a frame of width/height `aspect`: closer in a tall frame.
static func apart(shot: String, aspect: float) -> float:
	return float(rig(shot)["apart"]) * clampf(aspect, 0.6, 1.0)


## Where the people stand and which way they face: `mid` is the middle between them on the ground, `right` the
## screen's right in the world, `toward` the way to the camera. Returns [{pos, yaw}] in cast order: the first on the
## left, the second on the right, turned to each other and a little to the camera; a third and fourth behind.
static func stand(people: int, mid: Vector3, right: Vector3, toward: Vector3, shot: String, aspect: float = 1.0) -> Array:
	var r := rig(shot)
	var gap := apart(shot, aspect)
	var turn := tan(float(r["turn"]))
	var out := []
	if people == 1:
		out.append({"pos": mid, "yaw": yaw_of(toward + right * 0.55)})
		return out
	for i in people:
		var side := -1.0 if i % 2 == 0 else 1.0
		var back := -toward * 0.9 * float(i / 2)
		var spread := gap * (1.0 + 0.6 * float(i / 2))
		out.append({"pos": mid + right * side * spread * 0.5 + back, "yaw": yaw_of(-right * side + toward * turn)})
	return out


## The yaw that turns a person (who faces +z) to look along `dir` on the ground.
static func yaw_of(dir: Vector3) -> float:
	return atan2(dir.x, dir.z)


## The candidate ways to the camera, best first: the speaker's own facing, then turned by 45° steps either side.
static func tries(facing: Vector3) -> Array[Vector3]:
	var f := Vector3(facing.x, 0, facing.z)
	if f.length() < 0.01:
		f = Vector3.BACK
	f = f.normalized()
	var out: Array[Vector3] = [f]
	for k in [1, -1, 2, -2, 3, -3, 4]:
		out.append(f.rotated(Vector3.UP, PI / 4.0 * k))
	return out


## Shots whose people are drawn faces laid over the rendered place rather than 3D bodies (`--faces=` overrides).
## Everybody who speaks at medium or close range is Aika's drawn face; the faceless 3D bodies only in wide shots,
## where faces are small (the coordinator's review of the first batch, 2026-12-10).
const FACES_SHOTS: Array[String] = ["close", "two", "low"]

## The rect a cut-out face stands in for `shot`, as ComicFrame.setup would stand it: frame size `size`,
## person `i` of `people`, the portrait's width/height `aspect`, `first` when this one speaks first.
## `kind` is ComicFaces.kind: a "cut" figure stands on the frame's edge and the frame cuts it; a "card" or an
## "oval" is a picture in the frame, never taller than 0.8 of it and never cut. A head is never cut at the top.
static func cutout_rect(size: Vector2, people: int, i: int, aspect: float, first: bool, shot: String = "close", kind: String = "cut") -> Rect2:
	var h := size.y * float(ComicFrame.HEIGHT.get(shot, ComicFrame.HEIGHT["close"])) * (1.0 if people == 1 or first else 0.9)
	if kind != "cut":
		h = minf(h, size.y * 0.8)
	var w := h * aspect
	if people == 2 and w > size.x * 0.5:
		w = size.x * 0.5
		h = w / aspect
	var cx := clampf(size.x * slot(people, i), w * 0.5 + 6.0, size.x - w * 0.5 - 6.0)
	var bottom := size.y + h * ComicFrame.SINK if kind == "cut" else size.y - 14.0
	var top := maxf(bottom - h, TOP_ROOM * size.y if kind == "cut" else 8.0)  # the head stays inside the frame
	return Rect2(Vector2(cx - w * 0.5, top), Vector2(w, h))


## The face part of a drawn portrait standing in `rect`: from the forehead to a little below the mouth (`mouth` =
## how far down the picture the mouth is), the middle half of its width.
static func face_box(rect: Rect2, mouth: float) -> Rect2:
	var top := rect.size.y * mouth * 0.45  # the hat and the hair may sit under a balloon; the face may not
	return Rect2(rect.position.x + rect.size.x * 0.25, rect.position.y + top, rect.size.x * 0.5, rect.size.y * minf(mouth + 0.06, 1.0) - top)


## How far down the balloons that overlap `face` reach (frame pixels); `face`'s top when none does.
static func balloons_over(balloons: Array[Rect2], face: Rect2) -> float:
	var low := face.position.y
	for b in balloons:
		if b.intersects(face):
			low = maxf(low, b.end.y)
	return low


## A point in the frame as the shares of its size ComicFrame reads as a tail, kept inside the frame.
static func share(at: Vector2, size: Vector2) -> Array:
	return [snappedf(clampf(at.x / size.x, 0.02, 0.98), 0.001), snappedf(clampf(at.y / size.y, 0.02, 0.98), 0.001)]


## "talk/page-panel" counted from 1, as art/comic names the files.
static func key(talk: String, page: int, panel: int) -> String:
	return "%s/%d-%d" % [talk, page + 1, panel + 1]
