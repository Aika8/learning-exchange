## Pattern: Strategy — the second way a person moves, behind the same calls as `Walker` (step, look, head_world):
## a modelled person (`People`) is played from animation clips blended by an AnimationTree, where `Walker` computes
## a gait for the figures built in code. See docs/adr/0048-game3d-people-are-modelled-and-animated.md
##
## Locomotion is idle, walk, jog and run. Each moving clip knows the pace it was animated at (from the library's
## root motion, scaled to this body's legs), and is played faster or slower so that its feet keep step with the
## ground: a stroll is the walk clip a little quicker, the captain's pace the jog a little slower. Two clips are
## mixed only in the narrow bands where one gait turns into the next (`mix`). Over it: talking (the upper body only), one-shot gestures (the whole body), the look at somebody (`look`,
## the same eased, limited turn as Walker's), a face (the comic's six moods on shape keys) and blinking.
class_name Actor
extends Walker

const CLIPS: AnimationLibrary = preload("res://people/clips.res")
const UPPER: Array[String] = ["spine_02", "spine_03", "neck_01", "head", "clavicle_l", "clavicle_r", "upperarm_l", "upperarm_r",
	"lowerarm_l", "lowerarm_r", "hand_l", "hand_r"]
## The comic's moods (ComicFaces.EMOTIONS) as face shape keys.
const MOODS := {
	"neutral": {},
	"happy": {"mouthSmileLeft": 0.8, "mouthSmileRight": 0.8, "cheekSquintLeft": 0.5, "cheekSquintRight": 0.5, "eyeSquintLeft": 0.25, "eyeSquintRight": 0.25},
	"surprised": {"eyeWideLeft": 1.0, "eyeWideRight": 1.0, "browInnerUp": 0.8, "browOuterUpLeft": 0.8, "browOuterUpRight": 0.8, "jawOpen": 0.35},
	"sly": {"mouthSmileLeft": 0.7, "browDownRight": 0.6, "eyeSquintRight": 0.5, "browOuterUpLeft": 0.6},
	"worried": {"browInnerUp": 1.0, "mouthFrownLeft": 0.5, "mouthFrownRight": 0.5, "eyeWideLeft": 0.2, "eyeWideRight": 0.2},
	"angry": {"browDownLeft": 1.0, "browDownRight": 1.0, "noseSneerLeft": 0.6, "noseSneerRight": 0.6, "mouthPressLeft": 0.5, "mouthPressRight": 0.5, "eyeSquintLeft": 0.3, "eyeSquintRight": 0.3},
}

var tree: AnimationTree
var _player: AnimationPlayer
var _hips := 1.0  ## this body's hip height over the reference body's: scales the clips' paces and the hips' travel
var _pace: Dictionary = {}  ## clip → the ground speed it keeps step with on this body, m/s
var _face: MeshInstance3D
var _mood_to: Dictionary = {}
var _talk := 0.0
var _talking := false
var _blink := 2.0

const BRISK := 2.2  ## × the walk clip's pace: up to here a body walks faster rather than breaks into a jog
const EASY := 0.56  ## × the jog clip's pace: from here on it is a jog
const HARD := 1.3  ## × the jog clip's pace: beyond it the jog turns into the run, over a short band (the two do not mix well)
const FLAT_OUT := 1.42  ## × the jog clip's pace: from here it is the run


static func rig(person: Node3D) -> Actor:
	var a := Actor.new()
	a._bind(person)
	a._build()
	return a


func _build() -> void:
	var holder := skeleton.get_parent()
	_player = AnimationPlayer.new()
	_player.name = "Clips"
	holder.add_child(_player)
	_player.add_animation_library("", CLIPS)
	var pelvis := skeleton.find_bone("pelvis")
	_hips = skeleton.get_bone_global_rest(pelvis).origin.y / float(CLIPS.get_meta("hip_height", 1.0))
	for clip: String in ["walk", "jog", "run"]:
		_pace[clip] = float(CLIPS.get_animation(clip).get_meta("speed", 1.0)) * _hips
	var blend := AnimationNodeBlendTree.new()
	var move := AnimationNodeBlendSpace1D.new()
	move.sync = true
	move.min_space = 0.0
	move.max_space = 3.0
	for point: Array in [["idle", 0.0], ["walk", 1.0], ["jog", 2.0], ["run", 3.0]]:
		var node := AnimationNodeAnimation.new()
		node.animation = point[0]
		move.add_blend_point(node, float(point[1]), -1, str(point[0]))
	blend.add_node("move", move)
	blend.add_node("pace", AnimationNodeTimeScale.new())
	var talk := AnimationNodeAnimation.new()
	talk.animation = "talk"
	blend.add_node("talk_clip", talk)
	var upper := AnimationNodeBlend2.new()
	upper.filter_enabled = true
	for bone in UPPER:
		upper.set_filter_path(NodePath("Skeleton3D:" + bone), true)
	blend.add_node("talk", upper)
	var gesture := AnimationNodeAnimation.new()
	gesture.animation = "nod"
	blend.add_node("gesture_clip", gesture)
	var shot := AnimationNodeOneShot.new()
	shot.fadein_time = 0.2
	shot.fadeout_time = 0.3
	blend.add_node("gesture", shot)
	blend.connect_node("pace", 0, "move")
	blend.connect_node("talk", 0, "pace")
	blend.connect_node("talk", 1, "talk_clip")
	blend.connect_node("gesture", 0, "talk")
	blend.connect_node("gesture", 1, "gesture_clip")
	blend.connect_node("output", 0, "gesture")
	tree = AnimationTree.new()
	tree.name = "Moves"
	tree.tree_root = blend
	tree.callback_mode_process = AnimationMixer.ANIMATION_CALLBACK_MODE_PROCESS_MANUAL  # `step` drives it: a tool poses a person at once
	holder.add_child(tree)
	tree.anim_player = tree.get_path_to(_player)
	tree.active = true
	for mi: MeshInstance3D in figure.find_children("*", "MeshInstance3D", true, false):
		if mi.mesh != null and mi.mesh.get_blend_shape_count() > 0:
			_face = mi


## Which clips show at a ground speed and how fast they play: [place between idle 0, walk 1, jog 2 and run 3,
## playback scale]. Where one clip shows alone its scale is speed over the clip's pace: its feet match the ground.
static func mix(speed: float, walk: float, jog: float, run: float) -> Vector2:
	if speed <= walk:
		return Vector2(speed / walk, 1.0)
	var brisk := minf(walk * BRISK, jog * EASY)
	var easy := jog * EASY
	if speed <= brisk:
		return Vector2(1.0, speed / walk)
	if speed < easy:
		var t := (speed - brisk) / (easy - brisk)
		return Vector2(1.0 + t, lerpf(speed / walk, speed / jog, t))
	if speed <= jog * HARD:
		return Vector2(2.0, speed / jog)
	var flat_out := minf(run, jog * FLAT_OUT)
	if speed < flat_out:
		var t := (speed - jog * HARD) / (flat_out - jog * HARD)
		return Vector2(2.0 + t, lerpf(speed / jog, speed / run, t))
	return Vector2(3.0, speed / run)


func animated() -> bool:
	return true


func bob() -> float:
	return 0.0


func step(delta: float, speed: float, turning: float = 0.0) -> void:
	_time += delta
	_speed = lerpf(_speed, speed, minf(1.0, 10.0 * delta))
	# turning on the spot is a few small steps: a little of the walk, in place
	var shown := maxf(_speed, 0.35 * float(_pace["walk"]) if absf(turning) > 0.4 and speed <= 0.25 else 0.0)
	var how := mix(shown, _pace["walk"], _pace["jog"], _pace["run"])
	tree.set("parameters/move/blend_position", how.x)
	tree.set("parameters/pace/scale", how.y)
	_talk = move_toward(_talk, 1.0 if _talking and speed <= 0.25 else 0.0, 4.0 * delta)
	tree.set("parameters/talk/blend_amount", _talk)
	tree.advance(delta)
	var pelvis: int = _b["pelvis"]
	if _hips != 1.0:  # the clips keep the hips' travel for the reference body
		skeleton.set_bone_pose_position(pelvis, skeleton.get_bone_pose_position(pelvis) * _hips)
	_look(delta)
	_show_face(delta)


## The ground speed, m/s, at which this body's `clip` (walk, jog, run) keeps step with the ground when played as it is.
func pace(clip: String) -> float:
	return _pace.get(clip, 0.0)


## Starts or stops talking: the upper body gestures while the legs stand.
func talk(on: bool) -> void:
	_talking = on


## Plays a clip once over everything else (nod, no, interact, pick_up, …); false when there is no such clip.
func gesture(clip: String) -> bool:
	if not CLIPS.has_animation(clip):
		return false
	((tree.tree_root as AnimationNodeBlendTree).get_node("gesture_clip") as AnimationNodeAnimation).animation = clip
	tree.set("parameters/gesture/request", AnimationNodeOneShot.ONE_SHOT_REQUEST_FIRE)
	return true


## Shows a mood of the comic (neutral, happy, surprised, sly, worried, angry) on the face; eased in `step`.
func emote(mood: String) -> void:
	_mood_to = MOODS.get(mood, {})


## How much of a face shape key shows now (0 when the body has no such key).
func face_value(key: String) -> float:
	if _face == null:
		return 0.0
	var i := _face.find_blend_shape_by_name(key)
	return _face.get_blend_shape_value(i) if i >= 0 else 0.0


func _show_face(delta: float) -> void:
	if _face == null:
		return
	_blink -= delta
	if _blink < -0.12:
		_blink = 2.0 + fposmod(_time * 7.3, 3.5)
	var shut := 1.0 if _blink < 0.0 else 0.0
	for i in _face.mesh.get_blend_shape_count():
		var key := str(_face.mesh.get_blend_shape_name(i))
		var want := float(_mood_to.get(key, 0.0))
		if key.begins_with("eyeBlink"):
			want = maxf(want, shut)
		_face.set_blend_shape_value(i, move_toward(_face.get_blend_shape_value(i), want, (14.0 if key.begins_with("eyeBlink") else 5.0) * delta))
