## Procedural gait with foot IK for the MakeHuman people (game-engine rig: pelvis, thigh_l, calf_l, foot_l,
## upperarm_l, …). No downloaded animation: the cycle is computed — each foot is planted while it carries the body
## (it moves back exactly as fast as the body moves forward, so it does not slide: `gait` shortens the time on the
## ground and then the cycle when the leg could not reach that far), swings forward in an arc, and
## is put on the ground it finds under it (stairs, slopes). A two-bone IK bends the knee; the pelvis drops and
## sways, the spine leans into a run, the arms swing against the legs. Standing still it breathes and shifts weight.
## Walk, run and idle are one cycle blended by speed. Our own code (game3d/ASSETS.md).
## `look(point)` turns the head, neck and chest to a point in the world (somebody's face) as far as a neck goes;
## turning on the spot (`step`'s third argument) leaves each planted foot where it stands in the world and brings the
## feet round one at a time in small steps, instead of twisting them on the ground with the body.
## Without a skeleton (the procedural figure) it does nothing and `bob()` stands in.
class_name Walker
extends RefCounted

const LEGS: Array[String] = ["l", "r"]
const REACH := 0.62  ## the furthest a planted foot goes ahead of or behind the hip, as a share of the leg
const MIN_STANCE := 0.34  ## a sprinter's foot is still on the ground a third of the cycle
const WALK_STANCE := 0.55  ## a walk keeps both feet down part of the time, whatever the leg
const LEG := 0.85  ## metres hip to ankle, until a skeleton says otherwise
const GAZE_YAW := 1.15  ## how far the head turns to a side, radians (chest, neck and head together)
const GAZE_PITCH := 0.45
const GAZE_BEHIND := 2.1  ## past this the point is behind the back: nobody twists round, the head goes back
const TURN_LAG := 0.35  ## a planted foot is left this far behind the turning body, radians, then steps round
const TURN_STEP := 0.2  ## seconds a step round takes
const TURN_LIFT := 0.07  ## metres the foot is lifted for it
const TURN_RATE := 2.2  ## rad/s a standing body turns to face somebody: slow enough for the feet to keep up
const GAZE_SHARE := {"spine_02": 0.15, "neck_01": 0.35, "head": 0.5}

var skeleton: Skeleton3D
var figure: Node3D
var ground: Callable  ## optional: func(world: Vector3) -> float, the ground height under a point
var _b: Dictionary = {}  ## bone name → index
var _rest: Dictionary = {}  ## bone name → global rest Transform3D (skeleton space)
var _side: Dictionary = {}  ## bone name → the model's side axis in that bone's frame
var _to_body := Transform3D()  ## skeleton space → figure space
var _up := Vector3.UP  ## figure axes in skeleton space
var _fwd := Vector3.BACK
var _right := Vector3.RIGHT
var _unit := 1.0  ## skeleton units per metre
var _phase := 0.0  ## 0..1, one full cycle = two steps
var _amount := 0.0  ## 0 standing .. 1 moving
var _speed := 0.0
var _time := 0.0
var _feet: Dictionary = {"l": 0.0, "r": 0.0}  ## smoothed ground offset under each foot, metres
var _leg_len := LEG  ## this person's leg, metres
var _gaze_at: Variant = null  ## the world point looked at (Vector3), or null: straight ahead
var _gaze := Vector2.ZERO  ## the head's turn now: x to the side, y up, radians
var _lag: Dictionary = {"l": 0.0, "r": 0.0}  ## how far each foot is left behind the turning body, radians about up
var _lag_from: Dictionary = {"l": 0.0, "r": 0.0}  ## the lag a foot had when it lifted for its step round
var _stride: Dictionary = {"l": -1.0, "r": -1.0}  ## 0 .. 1 through a step round; −1 = planted


static func attach(person: Node3D) -> Walker:
	if person.has_meta("rigged"):  # a modelled person is played from clips, behind the same calls (Actor)
		return (load("res://scripts/actor.gd") as GDScript).call("rig", person)
	var w := Walker.new()
	w._bind(person)
	return w


## Finds the skeleton, the bones the gait and the look use, and the person's axes in the skeleton's space.
func _bind(person: Node3D) -> void:
	var w := self
	w.figure = person
	var found := person.find_children("*", "Skeleton3D", true, false)
	if found.is_empty():
		return
	w.skeleton = found[0]
	var sk := w.skeleton
	for n: String in ["pelvis", "spine_01", "spine_02", "neck_01", "head", "thigh_l", "thigh_r", "calf_l", "calf_r", "foot_l", "foot_r",
			"upperarm_l", "upperarm_r", "lowerarm_l", "lowerarm_r"]:
		var i := sk.find_bone(n)
		if i < 0:
			continue
		w._b[n] = i
		w._rest[n] = sk.get_bone_global_rest(i)
		w._side[n] = ((w._rest[n] as Transform3D).basis.orthonormalized().inverse() * Vector3.RIGHT).normalized()
	w._to_body = Solid._relative(person, sk)
	var inv := w._to_body.basis.orthonormalized().inverse()
	w._up = inv * Vector3.UP
	w._fwd = inv * Vector3.BACK  # the people face +z
	w._right = inv * Vector3.RIGHT
	w._unit = 1.0 / maxf(0.001, w._to_body.basis.get_scale().y)
	if w._rest.has("thigh_l") and w._rest.has("foot_l"):
		w._leg_len = (w._rest["thigh_l"] as Transform3D).origin.distance_to((w._rest["foot_l"] as Transform3D).origin) / w._unit


## A ground probe for `walker.ground`: a ray straight down through the world, ignoring `body` itself.
static func ground_under(body: CollisionObject3D) -> Callable:
	return func(world: Vector3) -> float:
		var q := PhysicsRayQueryParameters3D.create(world + Vector3(0, 0.7, 0), world + Vector3(0, -0.9, 0))
		q.exclude = [body.get_rid()]
		var hit := body.get_world_3d().direct_space_state.intersect_ray(q)
		return (hit["position"] as Vector3).y if not hit.is_empty() else body.global_position.y


func animated() -> bool:
	return skeleton != null and _b.has("thigh_l") and _b.has("calf_l") and _b.has("foot_l") and _b.has("pelvis")


## Looks at a point in the world (a Vector3) from now on; null looks straight ahead again.
func look(at: Variant) -> void:
	_gaze_at = at


## Where this person's head is in the world: what somebody else looks at.
func head_world() -> Vector3:
	if skeleton != null and _b.has("head"):
		return figure.global_transform * (_to_body * skeleton.get_bone_global_pose(_b["head"]).origin)
	return figure.global_position + Vector3(0, 1.55, 0)


## The head of whoever `node` is: its `walker`'s, or a point at head height above it.
static func head_of(node: Node3D) -> Vector3:
	var w: Variant = node.get("walker")
	return (w as Walker).head_world() if w is Walker else node.global_position + Vector3(0, 1.55, 0)


## Advances the cycle. `speed` in m/s (0 = stand), `turning` in rad/s (the body turning on the spot); call every frame.
func step(delta: float, speed: float, turning: float = 0.0) -> void:
	_time += delta
	_speed = lerpf(_speed, speed, minf(1.0, 10.0 * delta))
	_amount = lerpf(_amount, 1.0 if speed > 0.25 else 0.0, minf(1.0, 7.0 * delta))
	_turn_feet(delta, speed, turning)
	if _speed > 0.1:
		_phase = fposmod(_phase + delta / gait(_speed, _leg_len).x, 1.0)
	if animated():
		_pose(delta)


## Turns a standing body's angle `from` towards `to` at no more than TURN_RATE: what callers use to face somebody.
static func turned(from: float, to: float, delta: float) -> float:
	return from + clampf(angle_difference(from, to), -TURN_RATE * delta, TURN_RATE * delta)


## Standing and turning: a planted foot stays where it is in the world, so it falls behind the body by the turn;
## past TURN_LAG (or when the turn is over) the foot that is furthest behind lifts and steps round, one at a time.
## Walking, the gait places the feet and nothing is left behind.
func _turn_feet(delta: float, speed: float, turning: float) -> void:
	if speed > 0.25:
		for s in LEGS:
			_lag[s] = lerpf(_lag[s], 0.0, minf(1.0, 12.0 * delta))
			_stride[s] = -1.0
		return
	var busy := false
	for s in LEGS:
		if _stride[s] >= 0.0:
			_stride[s] += delta / TURN_STEP
			if _stride[s] >= 1.0:
				_stride[s] = -1.0
				_lag[s] = 0.0
			else:  # it travels only while it is off the ground: the ends of the step go straight up and down
				_lag[s] = _lag_from[s] * (1.0 - smoothstep(0.15, 0.85, _stride[s]))
				busy = true
		else:
			_lag[s] = wrapf(_lag[s] - turning * delta, -PI, PI)
	if busy:
		return
	var far := "l" if absf(_lag["l"]) >= absf(_lag["r"]) else "r"
	if absf(_lag[far]) > (TURN_LAG if absf(turning) > 0.2 else 0.02):
		_stride[far] = 0.0
		_lag_from[far] = _lag[far]


## Seconds per full cycle (two steps) at a speed: a stroll is slow and long, a run is quick.
static func period(speed: float) -> float:
	return lerpf(1.15, 0.56, clampf((speed - 1.0) / 6.0, 0.0, 1.0))


## Share of the cycle a foot spends on the ground: more than half walking (double support), less running (flight).
static func stance(speed: float) -> float:
	return lerpf(0.62, 0.4, smoothstep(2.6, 5.6, speed))


## The cycle a leg of `leg` metres can really walk at a speed: [seconds per cycle, stance share]. While planted the
## foot travels speed × stance × period under the body; when that is more than the leg reaches (a short person, a
## fast pace) the foot spends less of the cycle on the ground, then the cadence quickens. Never a slide. Below the
## pace where a body of that leg breaks into a run it stays a walk: quicker steps, both feet still down in between.
static func gait(speed: float, leg: float) -> Vector2:
	var t := period(speed)
	var share := stance(speed)
	var most := 2.0 * REACH * maxf(leg, 0.05)
	if speed * share * t > most:
		share = maxf(WALK_STANCE if speed < run_from(leg) else MIN_STANCE, most / (speed * t))
		t = minf(t, most / (speed * share))
	return Vector2(t, share)


## The pace, m/s, at which a body with a leg of `leg` metres changes from walking to running (Froude number 0.5).
static func run_from(leg: float) -> float:
	return sqrt(0.5 * 9.81 * leg)


## Where a foot is in its cycle at phase `p` (0 = heel strike): [forward offset −1..1 of the half stride, lift 0..1].
static func foot_cycle(p: float, stance_share: float) -> Vector2:
	if p < stance_share:
		return Vector2(1.0 - 2.0 * p / stance_share, 0.0)
	var u := (p - stance_share) / (1.0 - stance_share)
	return Vector2(-1.0 + 2.0 * smoothstep(0.0, 1.0, u), sin(PI * u))


func _pose(delta: float) -> void:
	var sk := skeleton
	for n: String in _b:
		sk.reset_bone_pose(_b[n])
	var a := _amount
	var run := smoothstep(2.6, 5.6, _speed)
	var cycle := gait(_speed, _leg_len)
	var share := cycle.y
	var half := _speed * share * cycle.x * 0.5 * a
	var breath := sin(_time * 1.7)
	# the ground under each foot, relative to the body's feet
	var lowest := 0.0
	for s in LEGS:
		var want := 0.0
		if ground.is_valid():
			var cyc := foot_cycle(fposmod(_phase + (0.0 if s == "l" else 0.5), 1.0), share)
			var rest_s: Vector3 = (_rest["foot_" + s] as Transform3D).origin + _fwd * cyc.x * half * _unit
			var world := figure.global_transform * (_to_body * rest_s)
			want = clampf(float(ground.call(world)) - figure.global_position.y, -0.5, 0.5)
		_feet[s] = lerpf(_feet[s], want, minf(1.0, 14.0 * delta))
		lowest = minf(lowest, _feet[s])
	# pelvis: sinks at heel strike, rises over the standing leg, sways to it; drops to let the lower foot reach
	var bob := -cos(_phase * 2.0 * TAU) * lerpf(0.018, 0.045, run) * a - lerpf(0.02, 0.1, run) * a
	var sway := sin(_phase * TAU) * lerpf(0.025, 0.01, run) * a + sin(_time * 0.45) * 0.012 * (1.0 - a)
	var offset := (_up * (bob + breath * 0.004 + lowest) + _right * sway) * _unit
	var pelvis: int = _b["pelvis"]
	var parent := sk.get_bone_parent(pelvis)
	var parent_basis := sk.get_bone_global_rest(parent).basis if parent >= 0 else Basis()
	sk.set_bone_pose_position(pelvis, sk.get_bone_rest(pelvis).origin + parent_basis.inverse() * offset)
	_turn_about("pelvis", _up, sin(_phase * TAU) * 0.09 * a)
	_turn("spine_01", lerpf(0.05, 0.2, run) * a + breath * 0.012)
	_turn_about("spine_02", _up, -sin(_phase * TAU) * 0.12 * a)
	_turn("neck_01", -lerpf(0.02, 0.1, run) * a)
	_look(delta)
	# legs
	for s in LEGS:
		var cyc := foot_cycle(fposmod(_phase + (0.0 if s == "l" else 0.5), 1.0), share)
		var rest: Vector3 = (_rest["foot_" + s] as Transform3D).origin
		var side := rest.dot(_right)
		var target := rest - _right * side * 0.3 * run * a  # a runner's feet land nearer the middle line
		target += _fwd * cyc.x * half * _unit
		target += _up * (cyc.y * lerpf(0.1, 0.3, run) * a + float(_feet[s])) * _unit
		var lag: float = _lag[s]
		if lag != 0.0:  # left behind by a turn on the spot: about the body's own axis, so it stays put in the world
			var axis := _to_body.affine_inverse() * Vector3.ZERO
			target = axis + Basis(_up, lag) * (target - axis)
		if _stride[s] >= 0.0:
			target += _up * sin(PI * float(_stride[s])) * TURN_LIFT * _unit
		var pitch := 0.0  # toes down as the foot pushes off and trails, up for the heel strike
		if cyc.y > 0.0:
			pitch = lerpf(0.55, -0.3, smoothstep(0.0, 1.0, (cyc.x + 1.0) * 0.5)) * a * lerpf(0.6, 1.0, run)
		elif cyc.x < -0.5:
			pitch = (-cyc.x - 0.5) * 0.8 * a
		_leg(s, target, pitch, lag)
	# arms swing against the legs; a runner bends the elbows
	var swing := cos(_phase * TAU) * lerpf(0.3, 0.75, run) * a
	_turn("upperarm_l", swing + sin(_time * 0.8) * 0.02)
	_turn("upperarm_r", -swing - sin(_time * 0.8) * 0.02)
	_turn("lowerarm_l", -lerpf(0.2, 1.25, run) * a - 0.12 * maxf(0.0, -swing))
	_turn("lowerarm_r", -lerpf(0.2, 1.25, run) * a - 0.12 * maxf(0.0, swing))


## The head follows `_gaze_at`: the turn is shared by chest, neck and head, eased, and never past what a neck does.
func _look(delta: float) -> void:
	var want := Vector2.ZERO
	if _gaze_at != null and _b.has("head"):
		var head := skeleton.get_bone_global_pose(_b["head"]).origin
		var to := (figure.global_transform * _to_body).affine_inverse() * (_gaze_at as Vector3) - head
		var side := to.dot(_right)
		var ahead := to.dot(_fwd)
		var yaw := atan2(side, ahead)
		if absf(yaw) < GAZE_BEHIND and to.length() > 0.05:
			want = Vector2(clampf(yaw, -GAZE_YAW, GAZE_YAW), clampf(atan2(to.dot(_up), Vector2(side, ahead).length()), -GAZE_PITCH, GAZE_PITCH))
	_gaze = _gaze.lerp(want, minf(1.0, 5.0 * delta))
	for bone: String in GAZE_SHARE:
		_turn_about(bone, _up, _gaze.x * float(GAZE_SHARE[bone]))
	_turn_about("neck_01", _right, -_gaze.y * 0.4)
	_turn_about("head", _right, -_gaze.y * 0.6)


## Two-bone IK: puts the ankle of leg `s` at `target` (skeleton space), the knee bending forward; `twist` turns the
## foot about the body's up (a foot left behind by a turn).
func _leg(s: String, target: Vector3, pitch: float, twist: float = 0.0) -> void:
	var sk := skeleton
	var thigh: int = _b["thigh_" + s]
	var calf: int = _b["calf_" + s]
	var foot: int = _b["foot_" + s]
	var r_hip: Transform3D = _rest["thigh_" + s]
	var r_knee: Transform3D = _rest["calf_" + s]
	var r_ankle: Transform3D = _rest["foot_" + s]
	var l1 := r_hip.origin.distance_to(r_knee.origin)
	var l2 := r_knee.origin.distance_to(r_ankle.origin)
	var hip := sk.get_bone_global_pose(thigh).origin
	var to := target - hip
	var reach := clampf(to.length(), 0.05 * (l1 + l2), 0.999 * (l1 + l2))
	var dir := to.normalized()
	var bend := acos(clampf((l1 * l1 + reach * reach - l2 * l2) / (2.0 * l1 * reach), -1.0, 1.0))
	var axis := dir.cross(_fwd)
	axis = _right if axis.length() < 0.001 else axis.normalized()
	var knee_dir := dir.rotated(axis, bend)
	if dir.rotated(axis, -bend).dot(_fwd) > knee_dir.dot(_fwd):
		knee_dir = dir.rotated(axis, -bend)
	var hip_pose := sk.get_bone_global_pose(thigh)
	var q1 := Quaternion((r_knee.origin - r_hip.origin).normalized(), knee_dir)
	sk.set_bone_global_pose(thigh, Transform3D(Basis(q1) * r_hip.basis, hip_pose.origin))
	var knee_pose := sk.get_bone_global_pose(calf)
	var ankle_now := sk.get_bone_global_pose(foot).origin
	var q2 := Quaternion((ankle_now - knee_pose.origin).normalized(), (hip + dir * reach - knee_pose.origin).normalized())
	sk.set_bone_global_pose(calf, Transform3D(Basis(q2) * knee_pose.basis, knee_pose.origin))
	var ankle_pose := sk.get_bone_global_pose(foot)
	sk.set_bone_global_pose(foot, Transform3D(Basis(_up, twist) * Basis(_right, pitch) * r_ankle.basis, ankle_pose.origin))


## Turns a bone about the model's side axis (positive = the hanging limb goes back).
func _turn(bone: String, angle: float) -> void:
	if _b.has(bone):
		skeleton.set_bone_pose_rotation(_b[bone], skeleton.get_bone_pose_rotation(_b[bone]) * Quaternion(_side[bone], angle))


## Turns a bone about an axis given in skeleton space.
func _turn_about(bone: String, axis: Vector3, angle: float) -> void:
	if _b.has(bone):
		var local := ((_rest[bone] as Transform3D).basis.orthonormalized().inverse() * axis).normalized()
		skeleton.set_bone_pose_rotation(_b[bone], skeleton.get_bone_pose_rotation(_b[bone]) * Quaternion(local, angle))


## Vertical bob of the body for the procedural figure (no skeleton).
func bob() -> float:
	return absf(sin(_phase * TAU)) * 0.06 * _amount
