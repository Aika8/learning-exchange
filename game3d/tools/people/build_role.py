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
    if name == "skin":
        if all(vi in brows for vi in poly.vertices):
            name = "brow"
        elif sum(vi in lashes for vi in poly.vertices) >= len(poly.vertices) - 1:
            name = "lash"
        elif sum(vi in lips for vi in poly.vertices) >= 2:
            name = "lips"
    if name not in slots:
        body.data.materials.append(mat(name))
        slots[name] = len(body.data.materials) - 1
    poly.material_index = slots[name]
    poly.use_smooth = True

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
        piece.cap(centre, look, r, FACE.get("iris", 0.62), 1.012, w, "iris")
        piece.cap(centre, look, r, FACE.get("iris", 0.62) * 0.48, 1.024, w, "ink")
        piece.cap(centre, (look + Vector((0.22, 0, 0.26))).normalized(), r, 0.1, 1.04, w, "eye_white", segs=6)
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
    for dz in (0.0, 0.05):
        c2, rx2, ry2 = section(WAIST + 0.01 + dz)
        back.append(ellipse(c2, rx2 + 0.036, ry2 + 0.036, 9, math.pi - 0.62, math.pi + 0.62, closed=False))
    piece.band(back, {"pelvis": 0.5, "spine_01": 0.5}, "coat", closed=False)
    for end in (back[0][0].lerp(back[1][0], 0.5), back[0][-1].lerp(back[1][-1], 0.5)):
        piece.blob(end + (end - Vector((0, section(WAIST)[0].y, end.z))).normalized() * 0.008, 0.013, {"pelvis": 0.5, "spine_01": 0.5}, "trim", rings=3, segs=6)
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
    """A neckcloth tied at the throat (sheet 07): a band round the neck, a knot, two ends down the shirt front."""
    piece = Piece("cravat")
    c, rx, ry = section(NECK + 0.005, -0.1, 0.1)
    rings = [ellipse(c + Vector((0, 0.008, dz)), rx + grow, ry + grow, 14) for dz, grow in ((-0.028, 0.014), (-0.012, 0.012), (0.004, 0.008))]
    piece.band(rings, {"spine_03": 0.5, "neck_01": 0.5}, "sash")
    front = Vector((0, c.y - ry - 0.022, NECK - 0.03))
    piece.blob(front, 0.024, {"spine_03": 1.0}, "sash", squash=0.8, rings=4, segs=7)
    for sx, long in ((-1, 0.17), (1, 0.13)):
        strip = []
        for r in range(4):
            f = r / 3
            z = front.z - 0.015 - long * f
            cc, rxx, ryy = section(z)
            y = cc.y - ryy - 0.016
            strip.append([Vector((sx * 0.004 + sx * 0.012 * f - 0.022, y, z)), Vector((sx * 0.004 + sx * 0.012 * f + 0.022, y - 0.004, z))])
        piece.band(strip, {"spine_03": 1.0}, "sash", closed=False)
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
    base = TOP - 0.05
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
        side = Vector((math.cos(a), math.sin(a), 0)) * sway
        pts = [root,
               root + away * (0.03 + out) + Vector((0, 0, -long * 0.25)) + side * 0.3,
               root + away * (0.035 + out * 1.3) + Vector((0, 0, -long * 0.65)) + side,
               root + away * (0.06 + out * 1.6) + Vector((0, 0, -long)) + side * 1.6]
        piece.tube(pts, [thick * 1.0, thick * 1.15, thick * 0.95, thick * 0.5], w, tone, sides=8)

    count = cfg.get("locks", 34)
    for k in range(count):
        a = math.radians(88 + (360 - 176) * (k + rnd.uniform(-0.4, 0.4)) / (count - 1))  # round the back, behind the ears: off the cheeks
        tone = "hair" if rnd.random() < 0.6 else "hair_light"
        tuft(a, TOP - 0.035 - rnd.uniform(0.0, 0.05), reach * rnd.uniform(0.55, 1.0), rnd.uniform(0.0, 0.025), rnd.uniform(-0.035, 0.035), tone)
    for k in range(7):  # the fringe: short tufts swept across the top of the brow, out from under the brim
        a = math.radians(-58 + 116 * k / 6 + rnd.uniform(-5, 5))
        tuft(a, TOP - 0.052, rnd.uniform(0.02, 0.038), 0.002, rnd.uniform(0.015, 0.03) * (1 if k % 2 else -1), "hair" if k % 2 else "hair_light")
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
                          export_image_format="JPEG", export_jpeg_quality=80)
print("BUILT", json.dumps(dict(role=ROLE, tris=tris, bytes=os.path.getsize(OUT), height=round(TOP, 3),
                               parts=[o.name for o in objs], keys=len(body.data.shape_keys.key_blocks) - 1 if body.data.shape_keys else 0,
                               lips=len(lips), bones=len(rig.data.bones))))
