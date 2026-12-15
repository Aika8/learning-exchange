## Bakes animation clips made for one humanoid skeleton onto ours (the MakeHuman game rig), offline:
##
##   godot --headless --path game3d -s tools/people/bake_clips.gd -- --body=<body.glb> --out=<clips.res> \
##       --clips=<clips.json> <library.glb> [<library.glb> …]
##
## The libraries (Quaternius Universal Animation Library 1 and 2, CC0; game3d/ASSETS.md) stand in a T-pose at rest,
## our bodies with the arms down and the feet apart, and the bones' own axes differ, so a clip cannot be played
## as it is. For every frame the tool poses the library's skeleton, takes each bone's turn in the world since the
## library's rest, and gives our bone the same turn from the pose in which our body stands like the library's rest
## (each bone turned the shortest way onto its counterpart's direction). Only rotations and the hips' position are
## kept, so one baked clip fits bodies of every build. Two corrections of posture: the libraries' rest stands with
## a straighter back than any of their clips (every clip leans the chest and the head ~15° on from it), while our
## rest already has a standing person's back, so the trunk's forward lean in the library's own standing idle
## (`--neutral`, frame 0) is taken off every clip; and a clip marked `"face": true` (standing ones) is turned to face
## straight ahead (the libraries' idles stand a little sideways, like a fighter). The hips' position is kept too; the hips' height is in units of the reference body's hip
## height (`Actor` scales it to each body). `clips.json` says which clips to take, under which name, whether a clip
## loops, and for walking clips the pace they were animated at (`speed`, m/s on the library's own body: the travel
## of the root in the libraries' root-motion files `*_RM.glb`, which are not kept here); the tool scales it to the
## reference body's legs and stores it on the clip, so the game can play it in step with the ground.
extends SceneTree

const FPS := 30.0
const TRUNK: Array[String] = ["pelvis", "spine_01", "spine_02", "spine_03", "neck_01", "head"]
## The bone each limb bone points at, to line the two rests up; a bone that is not here takes its parent's turn.
## The trunk and the head are not lined up: both bodies stand upright at rest, and our spine's own curve stays.
const TOWARDS := {
	"clavicle_": "upperarm_", "upperarm_": "lowerarm_", "lowerarm_": "hand_", "hand_": "middle_01_",
	"thigh_": "calf_", "calf_": "foot_", "foot_": "ball_",
	"index_01_": "index_02_", "index_02_": "index_03_", "middle_01_": "middle_02_", "middle_02_": "middle_03_",
	"ring_01_": "ring_02_", "ring_02_": "ring_03_", "pinky_01_": "pinky_02_", "pinky_02_": "pinky_03_",
	"thumb_01_": "thumb_02_", "thumb_02_": "thumb_03_",
}


func _init() -> void:
	_run.call_deferred()


func _run() -> void:
	await process_frame  # players pose their skeletons only once the tree runs
	var args := {}
	var libraries: Array[String] = []
	for a in OS.get_cmdline_user_args():
		if a.begins_with("--"):
			var kv := a.trim_prefix("--").split("=", true, 1)
			args[kv[0]] = kv[1] if kv.size() > 1 else ""
		else:
			libraries.append(a)
	var wanted: Dictionary = JSON.parse_string(FileAccess.get_file_as_string(str(args["clips"])))
	var body := _load(str(args["body"]))
	root.add_child(body)
	var ours: Skeleton3D = body.find_children("*", "Skeleton3D", true, false)[0]
	var library := AnimationLibrary.new()
	var report := {}
	for path in libraries:
		var scene := _load(path)
		root.add_child(scene)
		await process_frame
		var theirs: Skeleton3D = scene.find_children("*", "Skeleton3D", true, false)[0]
		var player: AnimationPlayer = scene.find_children("*", "AnimationPlayer", true, false)[0]
		var pairs := _pairs(ours, theirs)
		var stand := str(args.get("neutral", "Idle_Loop"))
		if _neutral.is_empty() and player.has_animation(stand):
			_pose(player, stand, 0.0, theirs)
			for b in theirs.get_bone_count():
				if theirs.get_bone_name(b).to_lower() in TRUNK:
					_neutral[theirs.get_bone_name(b).to_lower()] = _since_rest(theirs, b).get_euler().x
			player.stop()
		for source: String in player.get_animation_list():
			if not wanted.has(source):
				continue
			var spec: Dictionary = wanted[source]
			var clip: Animation = _bake(player, source, theirs, ours, pairs, bool(spec.get("loop", source.ends_with("_Loop"))), bool(spec.get("face", false)))
			if spec.has("speed"):
				# The library's own pace (root motion) scaled to our legs is the expectation; what the clip really
				# walks at on our body is measured where it shows: how fast a foot goes back while it is down.
				var their_hips := theirs.get_bone_global_rest(theirs.find_bone("pelvis")).origin.y
				var expected := float(spec["speed"]) * ours.get_bone_global_rest(ours.find_bone("pelvis")).origin.y / their_hips
				var measured := _contact_pace(clip, ours)
				if absf(measured / expected - 1.0) > 0.3:
					push_error("bake_clips: '%s' walks at %.2f m/s on our body, %.2f was expected from the library's root motion" % [source, measured, expected])
				clip.set_meta("speed", snappedf(measured, 0.01))
				clip.set_meta("speed_expected", snappedf(expected, 0.01))
			library.add_animation(str(spec["as"]), clip)
			report[str(spec["as"])] = {"from": source, "length": snappedf(clip.length, 0.01), "speed": clip.get_meta("speed", 0.0)}
		scene.queue_free()
	for source: String in wanted:
		if not report.has(str((wanted[source] as Dictionary)["as"])):
			push_error("bake_clips: no library has the clip '%s'" % source)
	var hip := ours.get_bone_global_rest(ours.find_bone("pelvis")).origin.y
	library.set_meta("hip_height", hip)
	ResourceSaver.save(library, str(args["out"]), ResourceSaver.FLAG_COMPRESS)
	print("bake_clips: %d clips → %s (reference hip height %.3f m)" % [library.get_animation_list().size(), args["out"], hip])
	print("bake_clips: ", JSON.stringify(report))
	quit()


func _load(path: String) -> Node3D:
	var doc := GLTFDocument.new()
	var state := GLTFState.new()
	if doc.append_from_file(path, state) != OK:
		push_error("bake_clips: cannot read " + path)
		quit(1)
	return doc.generate_scene(state) as Node3D


## Our bone index → [their bone index, the turn (in skeleton space) that stands our rest like theirs].
func _pairs(ours: Skeleton3D, theirs: Skeleton3D) -> Dictionary:
	var by_name := {}
	for i in theirs.get_bone_count():
		by_name[theirs.get_bone_name(i).to_lower()] = i
	var out := {}
	for i in ours.get_bone_count():
		var name := ours.get_bone_name(i).to_lower()
		if not by_name.has(name):
			continue
		out[i] = [by_name[name], Quaternion.IDENTITY]
	for i: int in out:  # parents come first in a skeleton, so a bone without a direction can copy its parent
		var name := ours.get_bone_name(i).to_lower()
		var to := _towards(name)
		var mine := ours.find_bone(to) if to != "" else -1
		if mine < 0 and to != "":
			for j in ours.get_bone_count():
				if ours.get_bone_name(j).to_lower() == to:
					mine = j
		if mine >= 0 and by_name.has(to):
			var a := (ours.get_bone_global_rest(mine).origin - ours.get_bone_global_rest(i).origin).normalized()
			var b := (theirs.get_bone_global_rest(by_name[to]).origin - theirs.get_bone_global_rest((out[i] as Array)[0]).origin).normalized()
			(out[i] as Array)[1] = Quaternion(a, b) if a.dot(b) < 0.99999 else Quaternion.IDENTITY
		else:
			var p := ours.get_bone_parent(i)
			(out[i] as Array)[1] = (out[p] as Array)[1] if out.has(p) else Quaternion.IDENTITY
	return out


func _towards(bone: String) -> String:
	if TOWARDS.has(bone):
		return TOWARDS[bone]
	for side: String in ["l", "r"]:
		if bone.ends_with("_" + side) and TOWARDS.has(bone.trim_suffix(side)):
			return str(TOWARDS[bone.trim_suffix(side)]) + side
	return ""


var _neutral: Dictionary = {}  ## trunk bone (lower case) → the forward lean, radians, of the library's standing idle


func _pose(player: AnimationPlayer, clip: String, time: float, theirs: Skeleton3D) -> void:
	player.play(clip)
	player.speed_scale = 0.0
	player.seek(time, true)
	player.advance(0.0)
	theirs.force_update_all_bone_transforms()


## How far a bone of theirs has turned, in skeleton space, since the rest.
func _since_rest(theirs: Skeleton3D, bone: int) -> Quaternion:
	return theirs.get_bone_global_pose(bone).basis.get_rotation_quaternion() * theirs.get_bone_global_rest(bone).basis.get_rotation_quaternion().inverse()


func _bake(player: AnimationPlayer, source: String, theirs: Skeleton3D, ours: Skeleton3D, pairs: Dictionary, loops: bool, face: bool) -> Animation:
	var from := player.get_animation(source)
	var clip := Animation.new()
	clip.length = from.length
	clip.loop_mode = Animation.LOOP_LINEAR if loops else Animation.LOOP_NONE
	var tracks := {}
	for i: int in pairs:
		var t := clip.add_track(Animation.TYPE_ROTATION_3D)
		clip.track_set_path(t, "Skeleton3D:" + ours.get_bone_name(i))
		tracks[i] = t
	var pelvis := ours.find_bone("pelvis")
	var hips := clip.add_track(Animation.TYPE_POSITION_3D)
	clip.track_set_path(hips, "Skeleton3D:pelvis")
	var their_pelvis: int = (pairs[pelvis] as Array)[0]
	var ratio := ours.get_bone_global_rest(pelvis).origin.y / theirs.get_bone_global_rest(their_pelvis).origin.y
	var frames := maxi(1, int(round(from.length * FPS)))
	_pose(player, source, 0.0, theirs)
	var ahead := Quaternion(Vector3.UP, -_since_rest(theirs, their_pelvis).get_euler().y) if face else Quaternion.IDENTITY
	for f in frames + 1:
		var time := minf(from.length, f / FPS)
		_pose(player, source, time, theirs)
		var turned := {}  # our bone → its rotation in skeleton space this frame
		for i in ours.get_bone_count():
			var p := ours.get_bone_parent(i)
			var parent: Quaternion = turned.get(p, Quaternion.IDENTITY)
			if not pairs.has(i):
				turned[i] = parent * ours.get_bone_rest(i).basis.get_rotation_quaternion()
				continue
			var pair: Array = pairs[i]
			var their: int = pair[0]
			var since_rest := ahead * _since_rest(theirs, their)
			var bone_name := ours.get_bone_name(i).to_lower()
			if _neutral.has(bone_name):
				since_rest = since_rest * Quaternion(Vector3.RIGHT, -float(_neutral[bone_name]))
			turned[i] = (since_rest * (pair[1] as Quaternion) * ours.get_bone_global_rest(i).basis.get_rotation_quaternion()).normalized()
			clip.rotation_track_insert_key(tracks[i], time, (parent.inverse() * (turned[i] as Quaternion)).normalized())
		var at := ahead * (theirs.get_bone_global_pose(their_pelvis).origin * ratio)
		var above := ours.get_bone_parent(pelvis)
		clip.position_track_insert_key(hips, time, ours.get_bone_global_rest(above).affine_inverse() * at if above >= 0 else at)
	player.stop()
	return clip


## The pace a walking clip keeps step with on our body, m/s: the median speed at which a foot's lowest point (ankle
## or ball) goes back under the body while that point is within 3 cm of the lowest it ever gets — while it is down.
func _contact_pace(clip: Animation, ours: Skeleton3D) -> float:
	var sides: Array[Array] = [[ours.find_bone("foot_l"), ours.find_bone("ball_l")], [ours.find_bone("foot_r"), ours.find_bone("ball_r")]]
	var steps := maxi(8, int(round(clip.length * 240.0)))
	var dt := clip.length / steps
	var track: Array[Array] = [[], []]
	var floor_y := 9.0
	for f in steps + 1:
		var time := f * dt
		for t in clip.get_track_count():
			var bone := ours.find_bone(str(clip.track_get_path(t)).get_slice(":", 1))
			if clip.track_get_type(t) == Animation.TYPE_ROTATION_3D:
				ours.set_bone_pose_rotation(bone, clip.rotation_track_interpolate(t, time))
			else:
				ours.set_bone_pose_position(bone, clip.position_track_interpolate(t, time))
		ours.force_update_all_bone_transforms()
		for side in 2:
			var a := ours.get_bone_global_pose(sides[side][0]).origin
			var b := ours.get_bone_global_pose(sides[side][1]).origin
			var low := a if a.y < b.y else b
			track[side].append(low)
			floor_y = minf(floor_y, low.y)
	ours.reset_bone_poses()
	var back: Array[float] = []
	for side in 2:
		for f in range(1, steps + 1):
			var now: Vector3 = track[side][f]
			var was: Vector3 = track[side][f - 1]
			if now.y < floor_y + 0.03 and was.y < floor_y + 0.03:
				back.append((was.z - now.z) / dt)  # people face +z: a foot that is down goes towards −z under the body
	back.sort()
	return back[back.size() / 2] if not back.is_empty() else 0.0
