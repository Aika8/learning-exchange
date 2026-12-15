# Builds one person of «Летопись Ветров» as a rigged GLB, offline, from data (roles.json):
#
#   blender -b --python game3d/tools/people/build_role.py -- <role> <out.glb> [roles.json]
#
# Blender 4.5 LTS + MPFB 2 with the MakeHuman CC0 packs (system assets, faceunits01) in MPFB's user data
# (game3d/ASSETS.md). What comes out is ours (CC0 inputs): a MakeHuman body reshaped towards the concept sheet
# (bigger head and eyes, the sheet's build), on the MakeHuman "game engine" rig (the bone names the game uses),
# with ARKit-style face shape keys, painted in flat colours of the sheet's palette. Clothes are not downloaded:
#   - what lies on the body (shirt, breeches, boots) IS the body's surface, pushed out a little and coloured, so it
#     bends exactly like the body and nothing pokes through;
#   - what stands off the body (coat and its skirt, cuffs, collar, sash, hat, hair, gear) is modelled here from
#     measurements of this body and weighted to its bones.
# No textures at all: the face is drawn as geometry and as colours of the body's own faces.
import bpy, bmesh, sys, os, json, math, gzip
from mathutils import Vector

argv = sys.argv[sys.argv.index("--") + 1:]
ROLE, OUT = argv[0], argv[1]
HERE = os.path.dirname(os.path.abspath(__file__))
SPEC = json.load(open(argv[2] if len(argv) > 2 else os.path.join(HERE, "roles.json")))[ROLE]

from bl_ext.blender_org.mpfb.services.humanservice import HumanService
from bl_ext.blender_org.mpfb.services.targetservice import TargetService
from bl_ext.blender_org.mpfb.services.locationservice import LocationService

FACE_KEYS = ["eyeBlinkLeft", "eyeBlinkRight", "eyeWideLeft", "eyeWideRight", "eyeSquintLeft", "eyeSquintRight",
             "browDownLeft", "browDownRight", "browInnerUp", "browOuterUpLeft", "browOuterUpRight",
             "jawOpen", "mouthSmileLeft", "mouthSmileRight", "mouthFrownLeft", "mouthFrownRight", "mouthPucker",
             "mouthFunnel", "mouthPressLeft", "mouthPressRight", "mouthStretchLeft", "mouthStretchRight",
             "mouthUpperUpLeft", "mouthUpperUpRight", "mouthLowerDownLeft", "mouthLowerDownRight",
             "cheekSquintLeft", "cheekSquintRight", "noseSneerLeft", "noseSneerRight", "cheekPuff"]


def rgb(h):
    h = h.lstrip("#")
    c = [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]
    return [x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c] + [1.0]


_mats = {}


def mat(name, two_sided=False):
    key = (name, two_sided)
    if key not in _mats:
        m = bpy.data.materials.new("%s_%s" % (ROLE, name))
        m.use_nodes = True
        b = m.node_tree.nodes["Principled BSDF"]
        b.inputs["Base Color"].default_value = rgb(SPEC["colours"][name])
        b.inputs["Roughness"].default_value = 0.8
        b.inputs["Metallic"].default_value = 0.0
        m.use_backface_culling = not two_sided
        _mats[key] = m
    return _mats[key]


# ---------------------------------------------------------------- the body

for o in list(bpy.data.objects):
    bpy.data.objects.remove(o)
hi = HumanService._create_default_human_info_dict()
hi["phenotype"].update({k: v for k, v in SPEC["body"].items() if k != "race"})
hi["phenotype"]["race"] = SPEC["body"].get("race", dict(asian=0.2, caucasian=0.7, african=0.1))
hi.update(name=ROLE, rig="game_engine", proxy="", skin_mhmat="", skin_material_type="NONE",
          eyes="low-poly/low-poly.mhclo", eyes_material_type="MAKESKIN", eyebrows="",
          eyelashes="", hair="", clothes=[], targets=[dict(target=t, value=v) for t, v in SPEC.get("shape", {}).items()])
settings = HumanService.get_default_deserialization_settings()
settings.update(subdiv_levels=0, load_clothes=True)
body = HumanService.deserialize_from_dict(hi, settings)
rig = body.parent
TargetService.bake_targets(body)  # the build and the stylisation become the mesh itself: the only keys left are the face's
for m in list(body.modifiers):
    if m.type == "MASK":
        body.modifiers.remove(m)
# The face units are files of vertex numbers of the whole base mesh, so they are read now, while the mesh still
# has those numbers, and kept as offsets by number; the shape keys are made at the very end, when helper geometry
# and bare feet are gone and vertices have new numbers (a key loaded after a deletion moves the wrong vertices).
UNIT_DIR = os.path.join(LocationService.get_user_data(), "targets", "faceunits")
FACE_OFFSETS = {}
for key in FACE_KEYS:
    path = os.path.join(UNIT_DIR, key + ".target")
    if not os.path.exists(path):
        continue
    TargetService.load_target(body, path, weight=0.0, name="unit")
    block = body.data.shape_keys.key_blocks["unit"]
    basis = body.data.shape_keys.key_blocks[0]
    FACE_OFFSETS[key] = {i: (block.data[i].co - basis.data[i].co).copy() for i in range(len(block.data)) if (block.data[i].co - basis.data[i].co).length > 1e-6}
    body.shape_key_remove(block)
if body.data.shape_keys:
    body.shape_key_clear()
bm = bmesh.new()
bm.from_mesh(body.data)
number = bm.verts.layers.int.new("number")  # each vertex's number in the whole base mesh, kept through every deletion
for v in bm.verts:
    v[number] = v.index
layer = bm.verts.layers.deform.verify()
keep = body.vertex_groups["body"].index
bmesh.ops.delete(bm, geom=[v for v in bm.verts if v[layer].get(keep, 0.0) < 0.5], context="VERTS")  # helper geometry
bm.to_mesh(body.data)
bm.free()
body.data.update()

# The face is drawn, not photographed: MakeHuman's textured eyeballs and eyebrow cards only say where the eyes are.
EYES = []  # [centre, radius] of each eyeball, the person's left first
for child in list(rig.children):
    if child is body:
        continue
    if "low-poly" in child.name or "eye" in child.name and "brow" not in child.name:
        pts = [child.matrix_world @ v.co for v in child.data.vertices]
        for sign in (1, -1):
            half = [q for q in pts if q.x * sign > 0]
            xs = [q.x for q in half]
            zs = [q.z for q in half]
            radius = (max(xs) - min(xs)) / 2  # MakeHuman's eye is the front of a ball: as wide as the ball, its front at min y
            EYES.append((Vector(((max(xs) + min(xs)) / 2, min(q.y for q in half) + radius, (max(zs) + min(zs)) / 2)), radius))
    bpy.data.objects.remove(child)

BONES = {b.name for b in rig.data.bones}
GROUP = {g.index: g.name for g in body.vertex_groups}
W = body.matrix_world


def bone(name):
    b = rig.data.bones[name]
    return rig.matrix_world @ b.head_local, rig.matrix_world @ b.tail_local


def weights_of(v):
    return {GROUP[g.group]: g.weight for g in v.groups if GROUP[g.group] in BONES and g.weight > 0.001}


VERTS = [(W @ v.co, weights_of(v)) for v in body.data.vertices]
NORMALS = [(W.to_3x3() @ v.normal).normalized() for v in body.data.vertices]


def lead(w):
    return max(w, key=w.get) if w else ""


# The comic's eyes are larger than a real face's: everything round each eye (lids, socket, the eyeball itself) is
# grown about the eye's centre, fading out towards the nose, the brow and the cheek, and what the face units do
# there grows with it, so a blink still closes the larger eye.
GROW = SPEC.get("face", {}).get("eyes_bigger", 0.0)
P0 = [p.copy() for p, _ in VERTS]  # where the face's vertices and eyes were before the eyes were grown: the paint is
E0 = list(EYES)                    # laid out on that face (the unwrapping is its), and grows with the skin
if GROW and EYES:
    to_local = W.inverted()
    number_of = [int(a.value) for a in body.data.attributes["number"].data]
    reach = EYES[0][1] * 2.7
    grown = {}
    for i, v in enumerate(body.data.vertices):
        p = VERTS[i][0]
        centre, radius = min(EYES, key=lambda e: (Vector((p.x, 0, p.z)) - Vector((e[0].x, 0, e[0].z))).length)
        d = (Vector((p.x, 0, p.z)) - Vector((centre.x, 0, centre.z))).length
        if d > reach or p.y > centre.y + radius * 1.5:
            continue
        fade = 1.0 if d < radius * 1.2 else 0.5 + 0.5 * math.cos(math.pi * (d - radius * 1.2) / (reach - radius * 1.2))
        f = 1.0 + GROW * fade
        v.co = to_local @ Vector((centre.x + (p.x - centre.x) * f, p.y, centre.z + (p.z - centre.z) * f))
        grown[number_of[i]] = f
    for offsets in FACE_OFFSETS.values():
        for n in offsets:
            if n in grown:
                offsets[n] = offsets[n] * grown[n]
    body.data.update()
    EYES = [(c, r * (1.0 + GROW * 0.92)) for c, r in EYES]
    VERTS = [(W @ v.co, VERTS[i][1]) for i, v in enumerate(body.data.vertices)]
    NORMALS = [(W.to_3x3() @ v.normal).normalized() for v in body.data.vertices]


def kind(name):
    n = name.rsplit("_", 1)[0] if name.endswith(("_l", "_r")) else name
    if n in ("head", "neck_01"):
        return "head"
    if n == "hand" or n[:-3] in ("index", "middle", "ring", "pinky", "thumb"):
        return "hand"
    if n in ("upperarm", "lowerarm"):
        return "arm"
    if n in ("thigh", "calf"):
        return "leg"
    if n in ("foot", "ball"):
        return "foot"
    return "torso"


KNEE = bone("calf_l")[0].z
WAIST = bone("spine_01")[0].z + 0.035
NECK = bone("neck_01")[0].z
TOP = max(p.z for p, _ in VERTS)
WEAR = SPEC["wear"]


def region(p, w):
    """What a point of the body's surface is: skin, or the garment that lies on it."""
    k = kind(lead(w))
    if k == "head":
        return "skin"
    if k == "hand":
        return "skin"
    if k == "arm":
        return "shirt" if "shirt" in WEAR else "skin"
    if k == "foot":
        return "boots" if "boots" in WEAR else ("shoes" if "shoes" in WEAR else "skin")
    if k == "leg":
        if "boots" in WEAR and p.z < KNEE - 0.05:
            return "boots"
        if "long_skirt" in WEAR:
            return "stockings"
        return "breeches" if p.z > KNEE - 0.09 or "slops" in WEAR else "stockings"
    return "shirt" if p.z > WAIST else ("breeches" if "long_skirt" not in WEAR else "stockings")


PUFF = dict(skin=0.0, shirt=0.007, breeches=0.02, boots=0.008, shoes=0.006, stockings=0.003)
vert_region = [region(p, w) for p, w in VERTS]
for i, v in enumerate(body.data.vertices):
    puff = PUFF[vert_region[i]]
    if vert_region[i] == "breeches":  # baggy at mid-thigh, gathered at the waist and under the knee
        p = VERTS[i][0]
        f = (p.z - (KNEE - 0.09)) / max(0.01, WAIST - (KNEE - 0.09))
        puff = 0.008 + 0.03 * math.sin(math.pi * min(1.0, max(0.0, f))) ** 0.7
    if puff:
        v.co = v.co + v.normal * puff
body.data.update()
VERTS = [(W @ v.co, VERTS[i][1]) for i, v in enumerate(body.data.vertices)]

# The drawn face: which vertices a face unit moves most tells where a feature is. The inner ring of the lips is the
# mouth's line, the upper lid's edge the lash line, what the brow units move the eyebrow; each becomes a colour of
# the body's own faces, so it moves with every expression.
def moved_by(unit_name, share):
    moved = {NOW[i]: d.length for i, d in FACE_OFFSETS.get(unit_name, {}).items() if i in NOW}
    most = max(moved.values()) if moved else 1.0
    return {i for i, d in moved.items() if d > share * most}


NOW = {int(a.value): i for i, a in enumerate(body.data.attributes["number"].data)}  # base-mesh number → vertex now
FACE = SPEC.get("face", {})
lips = moved_by("mouthPucker", 0.45)
if lips:  # the mouth is a line: of what puckers, only the band where the lips meet
    ranked = sorted(moved_by("mouthPucker", 0.9), key=lambda i: VERTS[i][0].z)
    meet = VERTS[ranked[len(ranked) // 2]][0].z if ranked else 0.0
    wide = abs(EYES[0][0].x) * FACE.get("mouth_width", 0.8) if EYES else 0.03  # corners under the pupils, not on the cheeks
    lips = {i for i in lips if abs(VERTS[i][0].z - meet) < FACE.get("mouth", 0.0045) and abs(VERTS[i][0].x) < wide}
lashes = moved_by("eyeBlinkLeft", FACE.get("lash", 0.72)) | moved_by("eyeBlinkRight", FACE.get("lash", 0.72))
brows = moved_by("browDownLeft", FACE.get("brow", 0.6)) | moved_by("browDownRight", FACE.get("brow", 0.6))
brow_floor = max((p.z for p, r in EYES), default=0.0)
brows = {i for i in brows if VERTS[i][0].z > brow_floor + (EYES[0][1] if EYES else 0.012) * 0.9}  # above the eye, not the lid

slots = {}
for poly in body.data.polygons:
    votes = {}
    for vi in poly.vertices:
        votes[vert_region[vi]] = votes.get(vert_region[vi], 0) + 1
    name = max(votes, key=votes.get)
    if name == "skin" and "paint" in SPEC and all(kind(lead(VERTS[vi][1])) == "head" for vi in poly.vertices):
        name = "face"  # the head is painted (below); its features are in the paint, not in the faces' colours
    elif name == "skin":
        if all(vi in brows for vi in poly.vertices):
            name = "brow"
        elif sum(vi in lashes for vi in poly.vertices) >= len(poly.vertices) - 1:
            name = "lash"
        elif sum(vi in lips for vi in poly.vertices) >= 2:
            name = "lips"
    if name not in slots:
        body.data.materials.append(mat("skin" if name == "face" else name) if name != "face" else bpy.data.materials.new("%s_face" % ROLE))
        slots[name] = len(body.data.materials) - 1
    poly.material_index = slots[name]
    poly.use_smooth = True


def paint_face():
    """The face as a drawing, after the comic's sheet: one small picture laid over the head, painted here from the
    sheet's own colours (skin, shade, ink, blush, taken from its pixels) and in its manner — thick tapering brows,
    a dark line on the upper lid, the side of the nose, the line of the mouth and the lower lip's shade, a blush on
    the cheeks. It is painted where this head's own features are (the lid's edge, where the lips meet, the brow
    above the eye), so it sits on any build of head and moves with every expression."""
    import numpy as np
    cfg = SPEC["paint"]
    # --- colours out of the sheet
    sheet = bpy.data.images.load(os.path.join(HERE, "..", "..", "..", cfg["sheet"]))
    w_px, h_px = sheet.size
    pix = np.array(sheet.pixels[:], dtype=np.float32).reshape(h_px, w_px, 4)[::-1, :, :3]  # top row first
    x0, y0, x1, y1 = cfg["face_box"]  # a face on the sheet, in its pixels
    box = pix[y0:y1, x0:x1].reshape(-1, 3)
    bright = box.mean(axis=1)
    warm = (box[:, 0] > box[:, 1]) & (box[:, 1] > box[:, 2]) & (bright > 0.45)
    skin_px = box[warm]
    order = np.argsort(skin_px.mean(axis=1))
    skin = np.median(skin_px[order[int(len(order) * 0.55):int(len(order) * 0.9)]], axis=0)  # the lit skin
    shade = np.median(skin_px[order[int(len(order) * 0.05):int(len(order) * 0.25)]], axis=0)  # the skin in shade
    ink = np.median(box[np.argsort(bright)[:max(8, len(box) // 40)]], axis=0)  # the pen's line
    rosy = skin_px[(skin_px[:, 0] - skin_px[:, 2]) > np.percentile(skin_px[:, 0] - skin_px[:, 2], 90)]
    blush = np.median(rosy, axis=0)
    brow_colour = np.array(rgb_srgb(SPEC["colours"].get("brow", "#5e3b28")))
    print("PAINT colours from the sheet:", {k: "#%02x%02x%02x" % tuple(int(round(c * 255)) for c in v) for k, v in dict(skin=skin, shade=shade, ink=ink, blush=blush).items()})
    # --- the head's own unwrapping; the front of the face will be cut out of it and fill the picture
    mesh = body.data
    uv = mesh.uv_layers.active.data
    head = [p for p in mesh.polygons if p.material_index == slots["face"]]
    spots = {}  # vertex → every place it has on the unwrapping (a vertex on a seam has several)
    for p in head:
        for l, vi in zip(p.loop_indices, p.vertices):
            spots.setdefault(vi, []).append(np.array(uv[l].uv[:]))
    def stroke(points, widths, colour, strength=1.0, soft=0.0015):
        """A line through `points` (picture coordinates), as wide as `widths` at each, laid over the canvas."""
        best = np.full((size, size), 9.0, dtype=np.float32)
        for (a, wa), (b, wb) in zip(zip(points[:-1], widths[:-1]), zip(points[1:], widths[1:])):
            ab = b - a
            t = np.clip(((px - a[0]) * ab[0] + (py - a[1]) * ab[1]) / max(1e-9, float(ab @ ab)), 0.0, 1.0)
            d = np.hypot(px - (a[0] + ab[0] * t), py - (a[1] + ab[1] * t)) - (wa + (wb - wa) * t)
            best = np.minimum(best, d)
        cover = np.clip(-best / soft, 0.0, 1.0)[..., None] * strength
        canvas[:] = canvas * (1 - cover) + np.array(colour, dtype=np.float32) * cover

    def line_of(verts, bins):
        """The middle line of a long patch of vertices, end to end, whichever way it lies on the picture."""
        pts = np.array([at[v] for v in verts if v in at])
        if len(pts) < 3:
            return []
        centre = pts.mean(axis=0)
        _, _, axes = np.linalg.svd(pts - centre)
        along = (pts - centre) @ axes[0]
        across = (pts - centre) @ axes[1]
        curve = np.polyfit(along, across, 2)  # a patch of vertices is ragged; its middle line is a smooth arc
        lo_a, hi_a = np.percentile(along, 3), np.percentile(along, 97)
        return [centre + axes[0] * t + axes[1] * np.polyval(curve, t) for t in np.linspace(lo_a, hi_a, bins)]

    # --- where metres on the face are on the picture: fitted on the front of this face (eyes to mouth), the
    # vertices that sit on another piece of the unwrapping thrown out and the fit made again
    eye_z = E0[0][0].z
    front = [(P0[v], q) for v, places in spots.items() for q in places
             if abs(P0[v].x) < 0.06 and P0[v].y < E0[0][0].y + 0.01 and eye_z - 0.08 < P0[v].z < eye_z + 0.045]
    fit = None
    for again in range(4):
        A = np.array([[p.x, p.z, 1.0] for p, _ in front])
        B = np.array([q for _, q in front])
        fit, *_ = np.linalg.lstsq(A, B, rcond=None)
        miss = np.linalg.norm(A @ fit - B, axis=1)
        keep = miss < max(0.01, np.percentile(miss, 80))
        front = [f for f, k in zip(front, keep) if k]
    print("PAINT fit: %d vertices, mean miss %.4f of the picture" % (len(front), float(miss[keep].mean())))
    raw = lambda x, z: np.array([x, z, 1.0]) @ fit
    # the faces of the front of the face: every corner where the fit expects it, between brow and chin
    def on_front(p):
        for l, vi in zip(p.loop_indices, p.vertices):
            q = P0[vi]
            if abs(q.x) > 0.075 or not (eye_z - 0.105 < q.z < eye_z + 0.06) or q.y > E0[0][0].y + 0.035:
                return False
            if np.linalg.norm(np.array(uv[l].uv[:]) - raw(q.x, q.z)) > 0.02:
                return False
        return True
    front_polys = [p for p in head if on_front(p)]
    if "skin" not in slots:
        body.data.materials.append(mat("skin"))
        slots["skin"] = len(body.data.materials) - 1
    chosen = {p.index for p in front_polys}
    for p in head:
        if p.index not in chosen:
            p.material_index = slots["skin"]  # the rest of the head (scalp, ears, neck) is plain skin
    corners = np.array([uv[l].uv[:] for p in front_polys for l in p.loop_indices])
    lo = corners.min(axis=0)
    span = float((corners.max(axis=0) - lo).max()) * 1.04
    lo = lo - (span - (corners.max(axis=0) - lo)) / 2  # a square cut, the face in its middle
    norm = lambda q: (np.array(q) - lo) / span
    at = {}
    for p in front_polys:
        for l, vi in zip(p.loop_indices, p.vertices):
            uv[l].uv = tuple(norm(uv[l].uv[:]))
            at.setdefault(vi, np.array(uv[l].uv[:]))
    place = lambda x, z: norm(raw(x, z))
    print("PAINT the face is %d faces, cut %.3f of the unwrapping wide" % (len(front_polys), span))
    size = cfg.get("size", 1024)
    canvas = np.tile(skin, (size, size, 1)).astype(np.float32)
    yy, xx = np.mgrid[0:size, 0:size]
    px = (xx + 0.5) / size
    py = (yy + 0.5) / size  # row 0 is v = 0: Blender's pictures start at the bottom
    eye_l, eye_r = E0[0][0], E0[1][0]
    unit = float(np.linalg.norm(place(eye_l.x, eye_l.z) - place(eye_r.x, eye_r.z)))  # the eyes' distance on the picture
    r_eye = E0[0][1]
    # cheeks: a blush under each eye
    for eye in (eye_l, eye_r):
        c = place(eye.x * 1.25, eye.z - r_eye * 3.2)
        stroke([c, c + np.array([1e-4, 0])], [unit * 0.2, unit * 0.2], blush, strength=0.45, soft=unit * 0.16)
    # under the jaw and the brow's ridge: the sheet's shade
    for eye in (eye_l, eye_r):
        sign = 1 if eye.x > 0 else -1
        stroke([place(eye.x - sign * r_eye * 1.3, eye.z + r_eye * 1.25), place(eye.x + sign * r_eye * 1.4, eye.z + r_eye * 1.35)], [unit * 0.05, unit * 0.03], shade, strength=0.55, soft=unit * 0.04)
    # brows: thick by the nose, tapering out and a little up, as the comic draws them
    lift = cfg.get("brow_lift", 1.9)
    for eye in (eye_l, eye_r):
        sign = 1 if eye.x > 0 else -1
        pts = [place(eye.x - sign * r_eye * 1.25, eye.z + r_eye * (lift - 0.25)), place(eye.x - sign * r_eye * 0.3, eye.z + r_eye * (lift + 0.1)),
               place(eye.x + sign * r_eye * 0.8, eye.z + r_eye * (lift + 0.15)), place(eye.x + sign * r_eye * 1.75, eye.z + r_eye * (lift - 0.2))]
        stroke(pts, [unit * 0.062, unit * 0.058, unit * 0.045, unit * 0.014], brow_colour)
    # lids: the pen's line along the upper lid's edge, a flick at the outer corner
    for sign, unit_name in ((1, "eyeBlinkLeft"), (-1, "eyeBlinkRight")):
        lid = [v for v in moved_by(unit_name, cfg.get("lid", 0.55)) if v in at]
        pts = line_of(lid, 11)
        if len(pts) >= 2:  # a heavy line the whole length of the lid, thickest in the middle, as the comic inks an eye
            stroke(pts, [unit * (0.022 + 0.03 * math.sin(math.pi * i / (len(pts) - 1))) for i in range(len(pts))], ink)
    # the nose: its shaded side and the nostril's line, on the side away from the light
    tip = min((P0[v] for v in at if abs(P0[v].x) < 0.012 and eye_z - 0.07 < P0[v].z < eye_z), key=lambda q: q.y)
    stroke([place(-0.012, eye_l.z - r_eye * 0.6), place(-0.016, tip.z + 0.012), place(-0.013, tip.z - 0.004)], [unit * 0.012, unit * 0.018, unit * 0.012], shade, strength=0.9, soft=unit * 0.02)
    stroke([place(-0.014, tip.z - 0.008), place(-0.003, tip.z - 0.013), place(0.008, tip.z - 0.009)], [unit * 0.012, unit * 0.014, unit * 0.008], ink, strength=0.85)
    # the mouth: the line where the lips meet, and the lower lip's shade under it
    pts = line_of(lips, 11)
    if len(pts) >= 2:
        middle = len(pts) // 2
        stroke(pts, [unit * (0.008 + 0.014 * (1 - abs(i - middle) / max(1, middle))) for i in range(len(pts))], ink * 0.6 + shade * 0.4)
        under = [q + (place(0, -0.011) - place(0, 0)) for q in pts[2:-2]]
        if len(under) >= 2:
            stroke(under, [unit * 0.03] * len(under), shade, strength=0.6, soft=unit * 0.03)
    # --- the picture becomes the face's material
    if os.environ.get("PAINT_DEBUG"):
        dbg = bpy.data.images.new("dbg", size, size, alpha=False)
        dbg.pixels = np.concatenate([canvas, np.ones((size, size, 1), dtype=np.float32)], axis=2).reshape(-1).tolist()
        dbg.filepath_raw = os.environ["PAINT_DEBUG"]
        dbg.file_format = "PNG"
        dbg.save()
    image = bpy.data.images.new("%s_face" % ROLE, size, size, alpha=False)
    rgba = np.concatenate([canvas, np.ones((size, size, 1), dtype=np.float32)], axis=2)
    image.pixels = rgba.reshape(-1).tolist()
    image.pack()
    m = body.data.materials[slots["face"]]
    m.use_nodes = True
    bsdf = m.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Roughness"].default_value = 0.8
    tex = m.node_tree.nodes.new("ShaderNodeTexImage")
    tex.image = image
    m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
    return dict(skin="#%02x%02x%02x" % tuple(int(round(c * 255)) for c in skin))


def rgb_srgb(h):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)]


PAINTED = paint_face() if "paint" in SPEC and "face" in slots else {}
if PAINTED:  # the hands and the neck are the colour the sheet's skin is
    SPEC["colours"]["skin"] = PAINTED["skin"]
    for m in body.data.materials:
        if m.name == "%s_skin" % ROLE:
            m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = rgb(PAINTED["skin"])

# ---------------------------------------------------------------- measuring this body


def section(z, x_min=-9.0, x_max=9.0, slab=0.02):
    """The body's outline at a height: centre and half-widths (x: side to side, y: front to back)."""
    pts = [p for p, w in VERTS if abs(p.z - z) < slab and x_min <= p.x <= x_max and kind(lead(w)) in ("torso", "leg", "head")]
    if not pts:
        return Vector((0, 0, z)), 0.1, 0.1
    xs = [p.x for p in pts]
    ys = [p.y for p in pts]
    return Vector(((min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2, z)), (max(xs) - min(xs)) / 2, (max(ys) - min(ys)) / 2


def limb(name, t, slab=0.02):
    """A limb's bone at `t` along it: the point, the bone's direction, two axes across it, and the limb's radius."""
    head, tail = bone(name)
    axis = (tail - head).normalized()
    p = head.lerp(tail, t)
    family = {"lowerarm": ("lowerarm", "upperarm", "hand"), "upperarm": ("upperarm", "lowerarm"), "calf": ("calf", "thigh", "foot"), "thigh": ("thigh", "calf")}[name[:-2]]
    side = name[-2:]
    radii = sorted(((q - p) - axis * (q - p).dot(axis)).length for q, w in VERTS
                   if abs((q - p).dot(axis)) < slab and lead(w) in [f + side for f in family])
    r = radii[int(len(radii) * 0.9)] if radii else 0.05
    u = axis.cross(Vector((0, 1, 0))).normalized()
    v = axis.cross(u).normalized()
    return p, axis, u, v, r


def nearest_weights(p):
    best = min(range(len(VERTS)), key=lambda i: (VERTS[i][0] - p).length_squared)
    return dict(VERTS[best][1])


# ---------------------------------------------------------------- making a garment

parts = []


class Piece:
    def __init__(self, name):
        self.name, self.verts, self.faces, self.face_mats, self.weights = name, [], [], [], []

    def vert(self, p, w):
        self.verts.append(Vector(p))
        self.weights.append(w)
        return len(self.verts) - 1

    def face(self, idx, material):
        self.faces.append(idx)
        self.face_mats.append(material)

    def band(self, rings, weight, material, closed=True, flip=False, edge=None, edge_rows=()):
        """Rings of points (all as long) joined into a surface. `weight`: dict, or a function of (ring, i, point)."""
        first = len(self.verts)
        n = len(rings[0])
        for r, ring in enumerate(rings):
            for i, p in enumerate(ring):
                self.vert(p, weight(r, i, p) if callable(weight) else weight)
        for r in range(len(rings) - 1):
            for i in range(n if closed else n - 1):
                j = (i + 1) % n
                quad = (first + r * n + i, first + r * n + j, first + (r + 1) * n + j, first + (r + 1) * n + i)
                on_edge = edge and (r in edge_rows or (not closed and i in (0, n - 2)))
                self.face(quad[::-1] if flip else quad, edge if on_edge else material)

    def blob(self, c, r, weight, material, squash=1.0, rings=4, segs=7):
        first = len(self.verts)
        top = self.vert(c + Vector((0, 0, r * squash)), weight)
        for i in range(1, rings):
            lat = math.pi * i / rings
            for s in range(segs):
                lon = 2 * math.pi * (s + 0.5 * (i % 2)) / segs
                self.vert(c + Vector((math.sin(lat) * math.cos(lon) * r, math.sin(lat) * math.sin(lon) * r, math.cos(lat) * r * squash)), weight)
        bottom = self.vert(c - Vector((0, 0, r * squash)), weight)
        row = lambda i: first + 1 + (i - 1) * segs
        for s in range(segs):
            n = (s + 1) % segs
            self.face((top, row(1) + s, row(1) + n), material)
            self.face((bottom, row(rings - 1) + n, row(rings - 1) + s), material)
            for i in range(1, rings - 1):
                self.face((row(i) + s, row(i + 1) + s, row(i + 1) + n, row(i) + n), material)

    def tube(self, points, radii, weight, material, sides=6):
        """A tapering lock along `points` (a list of Vectors), round, closed at both ends."""
        rings = []
        for i, p in enumerate(points):
            along = (points[min(i + 1, len(points) - 1)] - points[max(i - 1, 0)]).normalized()
            u = along.cross(Vector((0, 0, 1)) if abs(along.z) < 0.9 else Vector((1, 0, 0))).normalized()
            v = along.cross(u)
            rings.append(circle(p, u, v, radii[i], sides))
        first = len(self.verts)
        self.band(rings, weight, material, flip=True)
        a = self.vert(points[0], weight(0, 0, points[0]) if callable(weight) else weight)
        b = self.vert(points[-1], weight(len(points) - 1, 0, points[-1]) if callable(weight) else weight)
        last = first + (len(points) - 1) * sides
        for i in range(sides):
            self.face((a, first + i, first + (i + 1) % sides), material)
            self.face((b, last + (i + 1) % sides, last + i), material)

    def cap(self, centre, towards, radius, half_angle, lift, weight, material, segs=12):
        """A round patch on a ball: the part of the sphere of `radius` round `centre` within `half_angle` of `towards`."""
        towards = towards.normalized()
        u = towards.cross(Vector((0, 0, 1))).normalized()
        v = towards.cross(u)
        mid = self.vert(centre + towards * radius * lift, weight)
        rim = [self.vert(centre + (towards * math.cos(half_angle) + (u * math.cos(2 * math.pi * i / segs) + v * math.sin(2 * math.pi * i / segs)) * math.sin(half_angle)) * radius * lift, weight) for i in range(segs)]
        for i in range(segs):
            self.face((mid, rim[i], rim[(i + 1) % segs]), material)

    def box(self, c, size, weight, material, turn=0.0):
        first = len(self.verts)
        ca, sa = math.cos(turn), math.sin(turn)
        for dx in (-1, 1):
            for dy in (-1, 1):
                for dz in (-1, 1):
                    x, y = dx * size[0] / 2, dy * size[1] / 2
                    self.vert(c + Vector((x * ca - y * sa, x * sa + y * ca, dz * size[2] / 2)), weight)
        for q in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)):
            self.face(tuple(first + i for i in q), material)

    def build(self, two_sided=False, smooth=True):
        if not self.verts:
            return None
        mesh = bpy.data.meshes.new("%s.%s" % (ROLE, self.name))
        mesh.from_pydata([tuple(v) for v in self.verts], [], self.faces)
        names = []
        for m in self.face_mats:
            if m not in names:
                names.append(m)
                mesh.materials.append(mat(m, two_sided))
        for poly, m in zip(mesh.polygons, self.face_mats):
            poly.material_index = names.index(m)
            poly.use_smooth = smooth
        mesh.update()
        obj = bpy.data.objects.new("%s.%s" % (ROLE, self.name), mesh)
        bpy.context.scene.collection.objects.link(obj)
        for i, w in enumerate(self.weights):
            total = sum(w.values()) or 1.0
            for b, x in w.items():
                g = obj.vertex_groups.get(b) or obj.vertex_groups.new(name=b)
                g.add([i], x / total, "REPLACE")
        obj.parent = rig
        mod = obj.modifiers.new("Armature", "ARMATURE")
        mod.object = rig
        parts.append(obj)
        return obj


def ellipse(c, rx, ry, n, start=0.0, end=2 * math.pi, closed=True, hem=0.0):
    """Points round a centre, seen from above; angle 0 is the person's front (−y), going to their left (+x).
    `hem` > 0 (an open band): the first and last columns are that wide in metres — a narrow edge for a trim."""
    out = []
    count = n if closed else n - 1
    for i in range(n):
        a = start + (end - start) * i / count
        if hem and not closed:
            narrow = hem / max(rx, ry, 0.01)
            if i == 1:
                a = start + narrow
            elif i == n - 2:
                a = end - narrow
        out.append(Vector((c.x + math.sin(a) * rx, c.y - math.cos(a) * ry, c.z)))
    return out


def circle(p, u, v, r, n):
    return [p + (u * math.cos(2 * math.pi * i / n) + v * math.sin(2 * math.pi * i / n)) * r for i in range(n)]


def side_of(p):
    return "_l" if p.x >= 0 else "_r"


# ---------------------------------------------------------------- the wardrobe (each reads like its drawing)


def eyes():
    """Drawn eyes: a white ball, a clear iris, a pupil and a point of light, as the comic's faces have them."""
    piece = Piece("eyes")
    w = {"head": 1.0}
    look = Vector((0, -1, 0))
    for centre, radius in EYES:
        r = radius * FACE.get("eye_size", 1.0)
        piece.blob(centre, r, w, "eye_white", rings=6, segs=10)
        piece.cap(centre, look, r, FACE.get("iris", 0.62), 1.03, w, "iris", segs=16)
        piece.cap(centre, look, r, FACE.get("iris", 0.62) * 0.48, 1.05, w, "ink", segs=14)
        piece.cap(centre, (look + Vector((0.22, 0, 0.26))).normalized(), r, 0.1, 1.07, w, "eye_white", segs=6)
    if lips:  # behind the lips: the dark of the mouth and a row of teeth under the upper lip, seen when it opens
        pts = [VERTS[i][0] for i in lips]
        mid = sum(pts, Vector()) / len(pts)
        front = min(q.y for q in pts)
        wide = max(abs(q.x) for q in pts)
        piece.box(Vector((0, front + 0.034, mid.z - 0.004)), (wide * 1.05, 0.02, 0.022), w, "ink")  # well inside the head
        piece.box(Vector((0, front + 0.021, mid.z + 0.003)), (wide * 0.95, 0.004, 0.006), w, "eye_white")
    piece.build()


def boot_tops():
    piece = Piece("boot_tops")
    for s in ("_l", "_r"):
        rings = []
        for t, grow in ((0.2, 0.012), (0.1, 0.03), (0.035, 0.046), (0.07, 0.056), (0.17, 0.05)):  # up, out, and folded down
            p, axis, u, v, r = limb("calf" + s, t)
            rings.append(circle(p, u, v, min(r, 0.075) + grow, 12))
        piece.band(rings, {"calf" + s: 1.0}, "boot_top")
    piece.build(two_sided=True)


def boot_feet():
    """The foot of a boot or shoe: the bare foot is taken away and a shoe is built over where it was."""
    piece = Piece("feet")
    material = "boots" if "boots" in WEAR else "shoes"
    for s in ("_l", "_r"):
        pts = [p for p, w in VERTS if lead(w) in ("foot" + s, "ball" + s)]
        ankle = bone("foot" + s)[0]
        x0, x1 = min(p.x for p in pts), max(p.x for p in pts)
        y0, y1 = min(p.y for p in pts), max(p.y for p in pts)  # y0: the toes (the person faces −y)
        cx, half = (x0 + x1) / 2, (x1 - x0) / 2 * 0.66 + 0.005
        rings = []
        # from the heel to the toe: [how far along, half width, height of the top]
        for t, wide, high in ((-0.06, 0.55, 0.11), (0.0, 0.8, 0.125), (0.22, 0.95, 0.125), (0.45, 1.0, 0.07), (0.7, 0.95, 0.045), (0.86, 0.75, 0.034), (0.93, 0.4, 0.022)):
            y = (y1 + 0.006) + (y0 + 0.012 - (y1 + 0.006)) * max(0.0, t) + (0.012 if t < 0 else 0.0)
            w = half * wide
            top = ankle.z + 0.05 if t <= 0.22 else high
            rings.append([Vector((cx - w, y, 0.012)), Vector((cx - w, y, top * 0.6)), Vector((cx - w * 0.6, y, top)), Vector((cx + w * 0.6, y, top)),
                          Vector((cx + w, y, top * 0.6)), Vector((cx + w, y, 0.012)), Vector((cx + w * 0.7, y, 0.0)), Vector((cx - w * 0.7, y, 0.0))])
        piece.band(rings, lambda r, i, p, s=s: {"foot" + s: 1.0} if r < 4 else {"foot" + s: 0.4, "ball" + s: 0.6}, material, flip=True)
        first = len(piece.verts) - 8 * len(rings)
        piece.face(tuple(first + i for i in range(8)), material)  # the back of the heel
        piece.face(tuple(first + 8 * (len(rings) - 1) + i for i in reversed(range(8))), material)  # the toe cap
        heel = [Vector((cx - half * 0.6, y1 + 0.03, 0.0)), Vector((cx + half * 0.6, y1 + 0.03, 0.0)), Vector((cx + half * 0.6, y1 - 0.05, 0.0)), Vector((cx - half * 0.6, y1 - 0.05, 0.0))]
        piece.band([[q + Vector((0, 0, -0.0)) for q in heel], [q + Vector((0, 0, 0.022)) for q in heel]], {"foot" + s: 1.0}, "boot_top")
    piece.build(two_sided=True, smooth=False)


def cuffs():
    piece = Piece("cuffs")
    for s in ("_l", "_r"):
        rings = []
        for t, grow in ((0.5, 0.014), (0.62, 0.03), (0.9, 0.05), (0.93, 0.05)):
            p, axis, u, v, r = limb("lowerarm" + s, t)
            rings.append(circle(p, u, v, r + grow, 12))
        piece.band(rings, {"lowerarm" + s: 1.0}, "coat", edge="trim", edge_rows=(2,))
        for k in range(3):  # the turn-back is buttoned: three brass buttons along its outside
            p, axis, u, v, r = limb("lowerarm" + s, 0.66 + 0.09 * k)
            out = Vector((1 if s == "_l" else -1, -0.25, 0)).normalized()
            out = (out - axis * out.dot(axis)).normalized()
            piece.blob(p + out * (r + 0.034 + 0.007 * k), 0.01, {"lowerarm" + s: 1.0}, "trim", rings=3, segs=6)
        if "lace" in WEAR:
            rings = []
            for t, grow in ((0.86, 0.012), (0.97, 0.03), (1.04, 0.04)):
                p, axis, u, v, r = limb("lowerarm" + s, t)
                rings.append(circle(p, u, v, r + grow, 10))
            piece.band(rings, {"lowerarm" + s: 0.6, "hand" + s: 0.4}, "shirt")
    piece.build(two_sided=True)


def coat():
    """The long coat: a shell over the shirt and sleeves, open down the front, and a flared skirt to `hem`."""
    cfg = WEAR["coat"]
    gap = cfg.get("open", 0.05)
    piece = Piece("coat")
    index = {}
    for poly in body.data.polygons:
        centre = sum((VERTS[i][0] for i in poly.vertices), Vector()) / len(poly.vertices)
        if any(vert_region[i] != "shirt" for i in poly.vertices):
            continue
        k = kind(lead(VERTS[poly.vertices[0]][1]))
        if k == "torso" and centre.y < section(centre.z)[0].y and abs(centre.x) < gap + max(0.0, centre.z - (NECK - 0.2)) * 0.25:
            continue  # the open front; it widens into lapels towards the neck
        if k == "torso" and centre.z > NECK - 0.035:
            continue
        if k == "arm":
            head, tail = bone("lowerarm" + side_of(centre))
            if (centre - head).dot((tail - head).normalized()) > (tail - head).length * 0.93:
                continue
        for i in poly.vertices:
            if i not in index:
                index[i] = piece.vert(VERTS[i][0] + NORMALS[i] * 0.022, dict(VERTS[i][1]))
        piece.face(tuple(index[i] for i in poly.vertices), "coat")
        if "coat" not in slots:
            body.data.materials.append(mat("coat"))
            slots["coat"] = len(body.data.materials) - 1
        poly.material_index = slots["coat"]  # under the coat the body is the coat's colour: nothing shows through a bend
    # the skirt: from the waist, flaring out to the hem, open in front
    hem = KNEE + cfg.get("hem", -0.06)
    hip_c, hip_x, hip_y = section(bone("thigh_l")[0].z - 0.03)
    waist_c, waist_x, waist_y = section(WAIST + 0.03)
    open_angle = math.atan2(gap + 0.01, waist_y)
    rows = 8
    rings = []
    for r in range(rows):
        f = min(1.0, r / (rows - 2))
        z = (WAIST + 0.05) + (hem - (WAIST + 0.05)) * f - (0.022 if r == rows - 1 else 0.0)  # the last row is the trim
        c = waist_c.lerp(hip_c, min(1.0, f * 2.5))
        rx = (waist_x + (hip_x - waist_x) * min(1.0, f * 2.5)) + 0.03 + cfg.get("flare", 0.11) * f
        ry = (waist_y + (hip_y - waist_y) * min(1.0, f * 2.5)) + 0.03 + cfg.get("flare", 0.11) * f * 0.8
        spread = open_angle * (1.0 + 0.9 * f)  # the fronts fall away from each other towards the hem
        rings.append(ellipse(Vector((c.x, c.y, z)), rx, ry, 28, spread, 2 * math.pi - spread, closed=False, hem=0.022))

    def skirt_weight(r, i, p):
        f = min(1.0, r / (rows - 2))
        leg = min(0.7, f * 0.9)
        if abs(p.x) < 0.05:
            return {"pelvis": 1.0 - leg, "thigh_l": leg / 2, "thigh_r": leg / 2}
        return {"pelvis": 1.0 - leg, "thigh" + side_of(p): leg}

    piece.band(rings, skirt_weight, "coat", closed=False, edge="trim", edge_rows=(rows - 2,))
    # the facings: a clean edge down each front, from the collar to the waist, over where the shell was cut
    for sx in (-1, 1):
        rows_f = []
        for k in range(9):
            z = WAIST + 0.05 + (NECK - 0.06 - WAIST - 0.05) * k / 8
            c2, rx2, ry2 = section(z)
            spread_up = max(0.0, z - (NECK - 0.2)) * 0.25  # the fronts open into lapels towards the neck
            row = []
            for x in (gap - 0.014 + spread_up, gap + 0.004 + spread_up, gap + 0.04 + spread_up):
                y = c2.y - ry2 * math.sqrt(max(0.0, 1.0 - min(1.0, x / max(rx2, 0.01)) ** 2)) - 0.03
                row.append(Vector((sx * x, y, z)))
            rows_f.append(row)
        piece.band(rows_f, lambda r, i, p: nearest_weights(p), "coat", closed=False, flip=sx > 0)
    # the half-belt across the small of the back, a brass button at each end
    back = []
    for dz in (-0.012, 0.0, 0.06, 0.072):  # a broad tab with a piped edge above and below
        c2, rx2, ry2 = section(WAIST + 0.005 + dz)
        back.append(ellipse(c2, rx2 + 0.05, ry2 + 0.05, 11, math.pi - 0.7, math.pi + 0.7, closed=False))
    piece.band(back, {"pelvis": 0.5, "spine_01": 0.5}, "coat", closed=False, edge="trim", edge_rows=(0, 2))
    for end in (back[1][1].lerp(back[2][1], 0.5), back[1][-2].lerp(back[2][-2], 0.5)):
        piece.blob(end + (end - Vector((0, section(WAIST)[0].y, end.z))).normalized() * 0.012, 0.017, {"pelvis": 0.5, "spine_01": 0.5}, "trim", rings=4, segs=7)
    piece.build(two_sided=True)
    # buttons down both fronts
    if cfg.get("buttons", 0):
        buttons = Piece("buttons")
        for k in range(cfg["buttons"]):
            z = WAIST + 0.06 + (NECK - 0.22 - WAIST - 0.06) * k / max(1, cfg["buttons"] - 1)
            c, rx, ry = section(z)
            for sx in (-1, 1, -1.9, 1.9):  # in pairs down each front, as on the sheet
                x = sx * (gap + 0.022)
                y = c.y - ry * math.sqrt(max(0.0, 1.0 - (x / max(rx, 0.01)) ** 2)) - 0.03
                buttons.blob(Vector((x, y, z)), 0.011, nearest_weights(Vector((x, y, z))), "trim", rings=3, segs=6)
        buttons.build()


def collar():
    piece = Piece("collar")
    c0, rx0, ry0 = section(NECK - 0.03, -0.12, 0.12)
    c1, rx1, ry1 = section(NECK + 0.035, -0.1, 0.1)
    gap = 1.25  # open under the chin
    rings = [ellipse(c1 + Vector((0, 0.012, -0.075)), rx1 + 0.04, ry1 + 0.03, 14, gap, 2 * math.pi - gap, closed=False),
             ellipse(c1 + Vector((0, 0.014, -0.03)), rx1 + 0.03, ry1 + 0.028, 14, gap, 2 * math.pi - gap, closed=False),
             ellipse(c1 + Vector((0, 0.018, 0.0)), rx1 + 0.04, ry1 + 0.036, 14, gap, 2 * math.pi - gap, closed=False)]
    piece.band(rings, {"spine_03": 0.6, "neck_01": 0.4}, "coat", closed=False)
    piece.build(two_sided=True)


def jabot():
    piece = Piece("jabot")
    c, rx, ry = section(NECK - 0.08)
    for k in range(2):
        z = NECK - 0.075 - k * 0.045
        cc, rxx, ryy = section(z)
        piece.blob(Vector((0, cc.y - ryy - 0.004, z)), 0.03 - k * 0.004, {"spine_03": 1.0}, "shirt", squash=0.9, rings=3, segs=6)
    piece.build()


def cravat():
    """A neckcloth knotted loosely at the throat (sheet 07): folds of cloth in the coat's opening, a soft knot, two
    ends that fall down the shirt front and under the coat."""
    piece = Piece("cravat")
    c, rx, ry = section(NECK - 0.02, -0.1, 0.1)
    front = Vector((0, c.y - ry - 0.012, NECK - 0.035))
    w = {"spine_03": 1.0}
    for dx, dz, r in ((-0.03, 0.02, 0.03), (0.03, 0.022, 0.03), (0.0, 0.03, 0.026)):  # the folds round the throat
        piece.blob(front + Vector((dx, 0.012 + abs(dx) * 0.5, dz)), r, {"spine_03": 0.6, "neck_01": 0.4}, "sash", squash=0.7, rings=4, segs=7)
    piece.blob(front, 0.027, w, "sash", squash=0.9, rings=4, segs=7)  # the knot
    for sx, long, wide in ((-1, 0.2, 0.034), (1, 0.15, 0.03)):
        strip = []
        for r in range(5):
            f = r / 4
            z = front.z - 0.012 - long * f
            cc, rxx, ryy = section(z)
            y = cc.y - ryy - 0.014 + 0.004 * math.sin(f * 7 + sx)
            mid = sx * (0.006 + 0.022 * f)
            half = wide * (0.7 + 0.5 * f)
            strip.append([Vector((mid - half, y + 0.003, z)), Vector((mid, y - 0.006, z)), Vector((mid + half, y + 0.003, z))])
        piece.band(strip, w, "sash", closed=False)
    piece.build(two_sided=True)


def sash():
    cfg = WEAR["sash"]
    piece = Piece("sash")
    rings = []
    for dz, grow in ((-0.045, 0.012), (-0.05, 0.02), (0.0, 0.024), (0.04, 0.02), (0.035, 0.012)):
        c, rx, ry = section(WAIST + dz)
        rings.append(ellipse(c, rx + grow, ry + grow, 20))
    piece.band(rings, {"pelvis": 0.5, "spine_01": 0.5}, "sash")
    c, rx, ry = section(WAIST)
    side = cfg.get("knot", 1)  # 1 = the person's left hip
    knot = Vector((side * rx * 0.55, c.y - ry * 0.8 - 0.03, WAIST - 0.01))
    piece.blob(knot, 0.045, {"pelvis": 1.0}, "sash", squash=0.8)
    for k, (dx, length) in enumerate(((0.0, 0.34), (0.035, 0.27))):
        top = knot + Vector((side * dx, -0.005, -0.02))
        strip = []
        for r in range(5):
            f = r / 4
            z = top.z - length * f
            half = 0.03 + 0.012 * f
            strip.append([Vector((top.x - half, top.y - 0.012 * f + 0.004 * k, z)), Vector((top.x + half, top.y - 0.03 * f - 0.004 * k, z))])
        piece.band(strip, lambda r, i, p: {"pelvis": 1.0 - 0.6 * r / 4, "thigh" + ("_l" if side > 0 else "_r"): 0.6 * r / 4}, "sash", closed=False)
    if "belt" in WEAR:
        rings = []
        for dz in (0.03, 0.062):
            c, rx, ry = section(WAIST + dz)
            rings.append(ellipse(c, rx + 0.028, ry + 0.028, 20))
        piece.band(rings, {"pelvis": 0.4, "spine_01": 0.6}, "leather")
        c, rx, ry = section(WAIST + 0.046)
        piece.box(Vector((0, c.y - ry - 0.034, WAIST + 0.046)), (0.06, 0.012, 0.05), {"spine_01": 1.0}, "trim")
    piece.build(two_sided=True)


def tricorn():
    """A cocked hat: a low crown and a wide brim turned up on three sides, a point over the brow and two behind."""
    cfg = WEAR["tricorn"]
    piece = Piece("hat")
    head_c, rx, ry = section(TOP - 0.07, -0.2, 0.2)
    base = TOP - 0.032  # high on the brow: the forehead and the eyebrows show under the brim
    w = {"head": 1.0}
    crown = []
    for dz, k in ((0.0, 1.0), (0.04, 0.98), (0.075, 0.8), (0.092, 0.45)):
        crown.append(ellipse(Vector((head_c.x, head_c.y, base + dz)), (rx + 0.012) * k, (ry + 0.012) * k, 18))
    piece.band(crown, w, "hat")
    top = piece.vert(Vector((head_c.x, head_c.y, base + 0.098)), w)
    n0 = len(piece.verts) - 1 - 18
    for i in range(18):
        piece.face((n0 + i, n0 + (i + 1) % 18, top), "hat")
    brim = []
    reach = cfg.get("brim", 0.13)
    for f in (0.0, 0.45, 0.8, 1.0):
        ring = []
        for i in range(36):
            a = 2 * math.pi * i / 36
            cocked = (1.0 - math.cos(3 * a)) / 2  # 0 at the three points (front, and two behind), 1 on the sides between
            out = reach * f * (1.0 - 0.5 * cocked * f)
            lift = 0.095 * cocked * f ** 1.4 - 0.012 * (1.0 - cocked) * f
            ring.append(Vector((head_c.x + math.sin(a) * (rx + 0.012 + out), head_c.y - math.cos(a) * (ry + 0.012 + out), base + 0.004 + lift)))
        brim.append(ring)
    piece.band(brim, w, "hat", edge="trim", edge_rows=(2,))
    piece.build(two_sided=True)


def hair():
    """Tousled hair: tapering tufts that spring from the scalp and fall each its own way — outwards, then down, the
    ends flicking out — over the back and sides to `length` below the crown, and a fringe over the brow under the hat."""
    import random
    cfg = WEAR["hair"]
    rnd = random.Random(sum(ord(ch) for ch in ROLE))
    piece = Piece("hair")
    c, rx, ry = section(TOP - 0.09, -0.2, 0.2)
    reach = cfg.get("length", 0.17)
    thick = 0.03 * cfg.get("curl", 1.0)
    w = {"head": 1.0}

    def tuft(a, top, long, out, sway, tone):
        root = Vector((c.x + math.sin(a) * rx * 0.86, c.y - math.cos(a) * ry * 0.86, top))
        away = Vector((math.sin(a), -math.cos(a), 0))
        side = Vector((math.cos(a), math.sin(a), 0))
        pts = []
        steps = 6
        for k in range(steps + 1):  # a wave: out from the scalp, down, swaying from side to side, the end turning out
            f = k / steps
            pts.append(root + away * (0.012 + (0.03 + out) * math.sin(f * math.pi * 0.6) + 0.03 * f * f)
                       + Vector((0, 0, -long * f)) + side * sway * math.sin(f * math.pi * 1.6))
        piece.tube(pts, [thick * (0.75 + 0.55 * math.sin(math.pi * min(1.0, k / steps * 1.25))) * (1.0 if k < steps else 0.45) for k in range(steps + 1)], w, tone, sides=10)

    count = cfg.get("locks", 34)
    for k in range(count):
        a = math.radians(88 + (360 - 176) * (k + rnd.uniform(-0.4, 0.4)) / (count - 1))  # round the back, behind the ears: off the cheeks
        tone = "hair" if rnd.random() < 0.6 else "hair_light"
        tuft(a, TOP - 0.035 - rnd.uniform(0.0, 0.04), reach * rnd.uniform(0.6, 1.0), rnd.uniform(0.0, 0.02), rnd.uniform(0.02, 0.04) * (1 if k % 2 else -1), tone)
    thick *= 0.55  # the fringe is finer than the mane
    for k in range(7):  # the fringe: short tufts swept across the top of the brow, out from under the brim
        a = math.radians(-58 + 116 * k / 6 + rnd.uniform(-5, 5))
        tuft(a, TOP - 0.034, rnd.uniform(0.012, 0.022), 0.0, rnd.uniform(0.008, 0.016) * (1 if k % 2 else -1), "hair" if k % 2 else "hair_light")
    piece.build()


def gear():
    piece = Piece("gear")
    c, rx, ry = section(WAIST - 0.06)
    if "pouch" in WEAR:
        side = WEAR["pouch"].get("side", 1)  # 1 = the person's left hip (+x)
        leg = "thigh_l" if side > 0 else "thigh_r"
        p = Vector((side * (rx + 0.045), c.y - ry * 0.35, WAIST - 0.11))
        piece.box(p, (0.05, 0.11, 0.12), {"pelvis": 0.7, leg: 0.3}, "leather", turn=-0.25 * side)
        piece.box(p + Vector((side * 0.012, 0, 0.03)), (0.045, 0.115, 0.06), {"pelvis": 0.7, leg: 0.3}, "leather_light", turn=-0.25 * side)
    if "spyglass" in WEAR:
        side = WEAR["spyglass"].get("side", -1)  # −1 = the person's right hip
        a = Vector((side * (rx + 0.05), c.y - ry * 0.5, WAIST - 0.03))
        b = a + Vector((side * 0.035, -0.06, -0.3))
        axis = (b - a).normalized()
        u = axis.cross(Vector((1, 0, 0))).normalized()
        v = axis.cross(u)
        rings = [circle(a.lerp(b, t), u, v, r, 8) for t, r in ((0.0, 0.016), (0.45, 0.019), (0.46, 0.024), (1.0, 0.03))]
        piece.band(rings, {"pelvis": 0.7, "thigh_l" if side > 0 else "thigh_r": 0.3}, "trim", flip=side < 0)
    piece.build(two_sided=True)


eyes()
for item in WEAR:
    if item in ("boots", "shoes"):
        boot_feet()
    fn = {"boots": boot_tops, "cuffs": cuffs, "coat": coat, "collar": collar, "jabot": jabot, "cravat": cravat, "sash": sash,
          "tricorn": tricorn, "hair": hair, "pouch": gear}.get(item)
    if fn:
        fn()

if "boots" in WEAR or "shoes" in WEAR:  # the bare feet are inside the shoes that were built over them
    bm = bmesh.new()
    bm.from_mesh(body.data)
    bm.verts.ensure_lookup_table()
    gone = [bm.verts[i] for i, (p, w) in enumerate(VERTS) if kind(lead(w)) == "foot" and p.z < bone("foot_l")[0].z + 0.02]
    bmesh.ops.delete(bm, geom=gone, context="VERTS")
    bm.to_mesh(body.data)
    bm.free()
    body.data.update()

# ---------------------------------------------------------------- the face: shape keys, eyes, brows

NOW = {int(a.value): i for i, a in enumerate(body.data.attributes["number"].data)}
body.shape_key_add(name="Basis")
for key, offsets in FACE_OFFSETS.items():
    block = body.shape_key_add(name=key)
    block.value = 0.0
    for number_was, offset in offsets.items():
        if number_was in NOW:
            block.data[NOW[number_was]].co = body.data.vertices[NOW[number_was]].co + offset

# ---------------------------------------------------------------- out

objs = [rig] + [o for o in rig.children]
bpy.ops.object.select_all(action="DESELECT")
for o in objs:
    o.hide_set(False)
    o.select_set(True)
bpy.context.view_layer.objects.active = rig
tris = sum(len(p.vertices) - 2 for o in objs if o.type == "MESH" for p in o.data.polygons)
bpy.ops.export_scene.gltf(filepath=OUT, export_format="GLB", use_selection=True, export_yup=True, export_apply=False,
                          export_skins=True, export_animations=False, export_morph=True, export_morph_normal=False,
                          export_image_format="AUTO")
print("BUILT", json.dumps(dict(role=ROLE, tris=tris, bytes=os.path.getsize(OUT), height=round(TOP, 3),
                               parts=[o.name for o in objs], keys=len(body.data.shape_keys.key_blocks) - 1 if body.data.shape_keys else 0,
                               lips=len(lips), bones=len(rig.data.bones))))
