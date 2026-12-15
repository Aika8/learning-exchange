## Pattern: Strategy — the second way a person moves, behind the same calls as `Walker` (step, look, head_world):
## a modelled person (`People`) is played from animation clips blended by an AnimationTree, where `Walker` computes
## a gait for the figures built in code. See docs/adr/0048-game3d-people-are-modelled-and-animated.md
##
## Locomotion is idle, walk, jog and run. Each moving clip knows the pace it was animated at (from the library's
## root motion, scaled to this body's legs), and is played faster or slower so that its feet keep step with the
## ground: a stroll is the walk clip a little quicker, the captain's pace the jog a little slower. Two clips are
## mixed only in the narrow bands where one gait turns into the next (`mix`).
##
## What no clip of the free libraries has is made here, over the clips: turning on the spot (the feet stay where
## they stand and step round one at a time, `Walker._turn_feet`, the legs set by IK), starting and stopping (the
## body leans into the push-off and back as it brakes), a wave and a pointing arm (the arm's bones aimed where
## they should go, eased in and out). Over it: talking (the upper body only), one-shot gestures (the whole body), the look at somebody (`look`,
## the same eased, limited turn as Walker's), a face (the comic's six moods on shape keys) and blinking.
class_name Actor
extends Walker

const CLIPS: AnimationLibrary = preload("res://people/clips.res")
const UPPER: Array[String] = ["spine_02", "spine_03", "neck_01", "head", "clavicle_l", "clavicle_r", "upperarm_l", "upperarm_r",
	"lowerarm_l", "lowerarm_r", "hand_l", "hand_r"]
## The comic's moods (ComicFaces.EMOTIONS) as face shape keys, pushed past 1 where the sheet's faces are bolder
## than a real face: they have to read from across a wharf.
const MOODS := {
	"neutral": {"mouthSmileLeft": 0.3, "mouthSmileRight": 0.3},
	"happy": {"mouthSmileLeft": 1.4, "mouthSmileRight": 1.4, "cheekSquintLeft": 0.9, "cheekSquintRight": 0.9, "eyeSquintLeft": 0.5, "eyeSquintRight": 0.5, "browOuterUpLeft": 0.6, "browOuterUpRight": 0.6, "jawOpen": 0.3},
	"surprised": {"eyeWideLeft": 1.8, "eyeWideRight": 1.8, "browInnerUp": 1.8, "browOuterUpLeft": 1.8, "browOuterUpRight": 1.8, "jawOpen": 0.7, "mouthFunnel": 0.5},
	"sly": {"mouthSmileLeft": 1.3, "mouthSmileRight": 0.2, "browDownRight": 1.6, "eyeSquintRight": 1.0, "browOuterUpLeft": 2.4, "eyeWideLeft": 0.4},
	"worried": {"browInnerUp": 2.6, "browOuterUpLeft": -0.8, "browOuterUpRight": -0.8, "mouthFrownLeft": 1.2, "mouthFrownRight": 1.2, "eyeWideLeft": 0.7, "eyeWideRight": 0.7, "mouthStretchLeft": 0.5, "mouthStretchRight": 0.5},
	"angry": {"browDownLeft": 2.2, "browDownRight": 2.2, "noseSneerLeft": 1.0, "noseSneerRight": 1.0, "mouthUpperUpLeft": 0.9, "mouthUpperUpRight": 0.9, "mouthFrownLeft": 0.6, "mouthFrownRight": 0.6, "eyeSquintLeft": 0.7, "eyeSquintRight": 0.7, "jawOpen": 0.2},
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
var _lean := 0.0  ## forward lean from speeding up (+) or braking (−), radians
var _was_speed := 0.0
var _arm := ""  ## the arm's own business now: "wave", "point" or nothing
var _arm_time := 0.0
var _arm_show := 0.0  ## 0 .. 1 how much of it shows
var _arm_at := Vector3.ZERO  ## what is pointed at, in the world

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
	_turn_feet(delta, speed, turning)
	var shown := _speed
	var how := mix(shown, _pace["walk"], _pace["jog"], _pace["run"])
	tree.set("parameters/move/blend_position", how.x)
	tree.set("parameters/pace/scale", how.y)
	_talk = move_toward(_talk, 1.0 if _talking and speed <= 0.25 else 0.0, 4.0 * delta)
	tree.set("parameters/talk/blend_amount", _talk)
	tree.advance(delta)
	var pelvis: int = _b["pelvis"]
	if _hips != 1.0:  # the clips keep the hips' travel for the reference body
		skeleton.set_bone_pose_position(pelvis, skeleton.get_bone_pose_position(pelvis) * _hips)
	_plant_turning_feet()
	_lean_into(delta, speed)
	_look(delta)
	_move_arm(delta)  # after the look: the chest's turn is done, the arm is aimed last and stays on its mark
	_show_face(delta)


## The ground speed, m/s, at which this body's `clip` (walk, jog, run) keeps step with the ground when played as it is.
func pace(clip: String) -> float:
	return _pace.get(clip, 0.0)


## A turn on the spot over the idle: a foot the turn has left behind stays where it stood (the leg reaches back
## to it), and the one stepping round is lifted on its way.
func _plant_turning_feet() -> void:
	var axis := _to_body.affine_inverse() * Vector3.ZERO
	for s in LEGS:
		var lag: float = _lag[s]
		var stride: float = _stride[s]
		if lag == 0.0 and stride < 0.0:
			continue
		var target := skeleton.get_bone_global_pose(_b["foot_" + s]).origin
		target = axis + Basis(_up, lag) * (target - axis)
		if stride >= 0.0:
			target += _up * sin(PI * stride) * TURN_LIFT * _unit
		_leg(s, target, 0.0, lag)


## Starting and stopping: the trunk leans into a push-off and back against a brake, and settles.
func _lean_into(delta: float, speed: float) -> void:
	var push := (speed - _was_speed) / maxf(delta, 0.0001)
	_was_speed = speed
	_lean = lerpf(_lean, clampf(push * 0.011, -0.16, 0.22), minf(1.0, 5.0 * delta))
	if absf(_lean) > 0.001:
		_turn("spine_01", _lean * 0.6)
		_turn("spine_02", _lean * 0.4)


## Waves the right hand: raised beside the head, the forearm swinging; about two seconds.
func wave() -> void:
	_arm = "wave"
	_arm_time = 0.0


## Points the right arm at a place in the world until `rest_arm` (or for `seconds`).
func point(at: Vector3, seconds: float = 1.8) -> void:
	_arm = "point"
	_arm_at = at
	_arm_time = -maxf(0.0, seconds - 1.8)


func rest_arm() -> void:
	_arm = ""


func _move_arm(delta: float) -> void:
	if _arm != "":
		_arm_time += delta
		if _arm_time > 1.8:
			_arm = ""
	_arm_show = move_toward(_arm_show, 1.0 if _arm != "" else 0.0, delta / 0.28)
	if _arm_show <= 0.0:
		_arm_upper = Vector3.ZERO
		_arm_lower = Vector3.ZERO
		return
	var w := smoothstep(0.0, 1.0, _arm_show)
	var upper := skeleton.find_bone("upperarm_r")
	var lower := skeleton.find_bone("lowerarm_r")
	var hand := skeleton.find_bone("hand_r")
	var finger := skeleton.find_bone("middle_01_r")
	var side := -_right  # the person's right
	var shoulder := skeleton.get_bone_global_pose(upper).origin
	var upper_to := (side * 0.8 + _up * 0.55 + _fwd * 0.2).normalized()
	var lower_to := (side * (0.2 + 0.4 * sin(_time * 9.0)) + _up + _fwd * 0.15).normalized()
	if _arm == "point" or (_arm == "" and _was_pointing):
		var at := (figure.global_transform * _to_body).affine_inverse() * _arm_at
		var to := (at - shoulder).normalized()
		if to.dot(_fwd) < -0.5:  # as far round as an arm goes (120° from ahead), no further
			var flat := (to - _fwd * to.dot(_fwd)).normalized()
			to = (flat * 0.866 - _fwd * 0.5).normalized()
		upper_to = to
		lower_to = to
	_was_pointing = _arm == "point" or (_arm == "" and _was_pointing and _arm_show > 0.0)
	# one business follows another without a jump: where the arm is going is eased too
	var ease := 1.0 if _arm_upper == Vector3.ZERO else minf(1.0, 9.0 * delta)
	_arm_upper = _arm_upper.lerp(upper_to, ease).normalized() if _arm_upper != Vector3.ZERO else upper_to
	_arm_lower = _arm_lower.lerp(lower_to, ease).normalized() if _arm_lower != Vector3.ZERO else lower_to
	_aim(upper, lower, _arm_upper, w)
	_aim(lower, hand, _arm_lower, w)
	_aim(hand, finger, _arm_lower, w)


var _arm_upper := Vector3.ZERO
var _arm_lower := Vector3.ZERO
var _was_pointing := false


## Turns a bone so that the next one lies in direction `to` (skeleton space), by `weight`; the bones below follow.
func _aim(bone: int, child: int, to: Vector3, weight: float) -> void:
	var pose := skeleton.get_bone_global_pose(bone)
	var now := (skeleton.get_bone_global_pose(child).origin - pose.origin).normalized()
	if now.length() < 0.5 or now.dot(to) > 0.9999:
		return
	var turn := Quaternion.IDENTITY.slerp(Quaternion(now, to), weight)
	skeleton.set_bone_global_pose(bone, Transform3D(Basis(turn) * pose.basis, pose.origin))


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
		elif key.begins_with("eyeWide"):
			want *= 1.0 - shut  # a blink shuts the eyes whatever the mood holds them open to
		_face.set_blend_shape_value(i, move_toward(_face.get_blend_shape_value(i), want, (14.0 if key.begins_with("eyeBlink") or (shut > 0.0 and key.begins_with("eyeWide")) else 5.0) * delta))
